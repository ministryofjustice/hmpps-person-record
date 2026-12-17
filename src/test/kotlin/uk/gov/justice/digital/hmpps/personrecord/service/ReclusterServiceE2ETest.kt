package uk.gov.justice.digital.hmpps.personrecord.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_PERSON_DELETED
import uk.gov.justice.digital.hmpps.personrecord.config.E2ETestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonKeyEntity
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.model.types.UUIDStatusReasonType.BROKEN_CLUSTER
import uk.gov.justice.digital.hmpps.personrecord.model.types.UUIDStatusReasonType.OVERRIDE_CONFLICT
import uk.gov.justice.digital.hmpps.personrecord.model.types.UUIDStatusType.ACTIVE
import uk.gov.justice.digital.hmpps.personrecord.model.types.UUIDStatusType.NEEDS_ATTENTION
import uk.gov.justice.digital.hmpps.personrecord.service.eventlog.CPRLogEvents
import uk.gov.justice.digital.hmpps.personrecord.service.recluster.ReclusterService
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECLUSTER_CLUSTER_RECORDS_NOT_LINKED
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECLUSTER_MERGE
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECLUSTER_SELF_HEALED
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_MERGED
import uk.gov.justice.digital.hmpps.personrecord.test.messages.CommonPlatformHearingSetup
import uk.gov.justice.digital.hmpps.personrecord.test.messages.CommonPlatformHearingSetupAddress
import uk.gov.justice.digital.hmpps.personrecord.test.messages.CommonPlatformHearingSetupAlias
import uk.gov.justice.digital.hmpps.personrecord.test.messages.commonPlatformHearing
import uk.gov.justice.digital.hmpps.personrecord.test.randomCommonPlatformSexCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomCrn
import uk.gov.justice.digital.hmpps.personrecord.test.randomCro
import uk.gov.justice.digital.hmpps.personrecord.test.randomDefendantId
import uk.gov.justice.digital.hmpps.personrecord.test.randomLongPnc
import uk.gov.justice.digital.hmpps.personrecord.test.randomName
import uk.gov.justice.digital.hmpps.personrecord.test.randomPostcode
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetup

class ReclusterServiceE2ETest : E2ETestBase() {

  @Autowired
  private lateinit var reclusterService: ReclusterService

  @Nested
  inner class ClusterAlreadySetAsNeedsAttention {

    @Test
    fun `should change from needs attention status with null reason to active when the non-matching record is updated to match the other records in the cluster above the join threshold`() {
      val basePersonData = createRandomProbationCase()

      val recordA = createProbationPerson(basePersonData)
      val matchesA = createMatchingRecord(basePersonData)
      val doesNotMatch = createProbationPerson()
      val cluster = createPersonKey(status = NEEDS_ATTENTION, reason = null)
        .addPerson(recordA)
        .addPerson(matchesA)
        .addPerson(doesNotMatch)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonData, crn = doesNotMatch.crn!!))

      cluster.assertClusterIsOfSize(3)
      cluster.assertClusterStatus(ACTIVE)
    }

    @Test
    fun `should change from needs attention status to active when the non-matching record is updated to match the other records in the cluster above the fracture threshold`() {
      val nonMatchingDefendantId = randomDefendantId()
      val basePersonSetup = CommonPlatformHearingSetup(
        middleName = randomName(),
        gender = randomCommonPlatformSexCode().key,
        pnc = randomLongPnc(),
        cro = randomCro(),
        defendantId = randomDefendantId(),
        aliases = listOf(CommonPlatformHearingSetupAlias(randomName(), randomName())),
        address = CommonPlatformHearingSetupAddress("", "", "", "", "", randomPostcode()),
      )
      publishCommonPlatformMessage(
        commonPlatformHearing(listOf(basePersonSetup, basePersonSetup.copy(defendantId = randomDefendantId()), basePersonSetup.copy(defendantId = nonMatchingDefendantId))),
      )
      val cluster = awaitNotNull { personRepository.findByDefendantId(nonMatchingDefendantId)?.personKey }
      cluster.assertClusterIsOfSize(3)
      cluster.assertClusterStatus(ACTIVE)

      publishCommonPlatformMessage(commonPlatformHearing(listOf(CommonPlatformHearingSetup(defendantId = nonMatchingDefendantId))))
      awaitAssert {
        personRepository.findByDefendantId(nonMatchingDefendantId)?.personKey
        cluster.assertClusterStatus(NEEDS_ATTENTION, BROKEN_CLUSTER)
      }

      publishCommonPlatformMessage(
        commonPlatformHearing(listOf(aboveFractureMatch(basePersonSetup, nonMatchingDefendantId))),
      )
      awaitAssert {
        personRepository.findByDefendantId(nonMatchingDefendantId)?.personKey
        cluster.assertClusterStatus(ACTIVE)
      }
    }

    @Test
    fun `should retain needs attention status when a record is updated which continues to match only one record out of 2 in the cluster`() {
      val basePersonData = createRandomProbationCase()

      val recordA = createProbationPerson(basePersonData)
      val matchesA = createMatchingRecord(basePersonData)

      val doesNotMatch = createProbationPerson()
      val cluster = createPersonKey(status = NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
        .addPerson(recordA)
        .addPerson(matchesA)
        .addPerson(doesNotMatch)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonData.withChangedMatchDetails(), recordA.crn))

      cluster.assertClusterIsOfSize(3)
      cluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
    }

    @Test
    fun `should cluster-merge upon update when removing cluster is active and joining cluster has status broken cluster`() {
      val basePersonData = createRandomProbationCase()
      val recordACrn = randomCrn()
      val recordBCrn = randomCrn()

      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonData, recordACrn))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonData, recordBCrn))
      val removingCluster = awaitNotNull { personRepository.findByCrn(recordACrn)!!.personKey!! }
      checkEventLogExist(recordACrn, CPRLogEvents.CPR_RECORD_CREATED)
      checkEventLogExist(recordBCrn, CPRLogEvents.CPR_RECORD_CREATED)

      val basePersonDataTwo = createRandomProbationCase()
      val recordCCrn = randomCrn()
      val recordDCrn = randomCrn()
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataTwo, recordCCrn))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataTwo, recordDCrn))
      val joiningCluster = awaitNotNull { personRepository.findByCrn(recordCCrn)!!.personKey!! }
      checkEventLogExist(recordCCrn, CPRLogEvents.CPR_RECORD_CREATED)
      checkEventLogExist(recordDCrn, CPRLogEvents.CPR_RECORD_CREATED)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(createRandomProbationCase(), recordDCrn))
      checkEventLogExist(recordDCrn, CPRLogEvents.CPR_RECORD_UPDATED)
//      joiningCluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonData.withChangedMatchDetails(), recordCCrn))
      checkEventLogExist(recordCCrn, CPRLogEvents.CPR_RECORD_UPDATED)

      joiningCluster.assertClusterIsOfSize(4)
      joiningCluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
      removingCluster.assertPersonKeyDeleted()
      checkTelemetry(
        CPR_RECLUSTER_CLUSTER_RECORDS_NOT_LINKED,
        mapOf(
          "UUID" to joiningCluster.personUUID.toString(),
        ),
        times = 1,
      )
    }

    @Test
    fun `should cluster-merge upon update when removing cluster has status broken cluster and joining cluster is active`() {
      val basePersonData = createRandomProbationCase()
      val recordACrn = randomCrn()
      val recordBCrn = randomCrn()

      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonData, recordACrn))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonData, recordBCrn))
      val removingCluster = awaitNotNull { personRepository.findByCrn(recordACrn)!!.personKey!! }
      checkEventLogExist(recordACrn, CPRLogEvents.CPR_RECORD_CREATED)
      checkEventLogExist(recordBCrn, CPRLogEvents.CPR_RECORD_CREATED)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(createRandomProbationCase(), recordBCrn))
      removingCluster.assertClusterStatus(status = NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
      checkEventLogExist(recordBCrn, CPRLogEvents.CPR_RECORD_UPDATED)

      val basePersonDataTwo = createRandomProbationCase()
      val recordCCrn = randomCrn()
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataTwo, recordCCrn))
      val joiningCluster = awaitNotNull { personRepository.findByCrn(recordCCrn)!!.personKey!! }
      checkEventLogExist(recordCCrn, CPRLogEvents.CPR_RECORD_CREATED)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonData.withChangedMatchDetails(), recordCCrn))
      checkEventLogExist(recordCCrn, CPRLogEvents.CPR_RECORD_UPDATED)

      joiningCluster.assertClusterIsOfSize(3)
      joiningCluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
      removingCluster.assertPersonKeyDeleted()
    }

    @Test
    fun `should cluster-merge upon update when two clusters both have exclude markers but exclude markers don't match`() {
      // person create, merge and unmerge on cluster one
      val recordACrn = randomCrn()
      val recordBCrn = randomCrn()
      val basePersonDataOne = createRandomProbationCase()
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataOne, recordACrn))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataOne, recordBCrn))
      val clusterOne = awaitNotNull { personRepository.findByCrn(recordACrn)!!.personKey!! }
      checkEventLogExist(recordACrn, CPRLogEvents.CPR_RECORD_CREATED)
      checkEventLogExist(recordBCrn, CPRLogEvents.CPR_RECORD_CREATED)

      probationMergeEventAndResponseSetup(recordACrn, recordBCrn)
      checkTelemetry(
        CPR_RECORD_MERGED,
        mapOf(
          "FROM_SOURCE_SYSTEM_ID" to recordACrn,
          "TO_SOURCE_SYSTEM_ID" to recordBCrn,
        ),
      )

      val baseDateForUnmergedARecord = createRandomProbationCase()
      probationUnmergeEventAndResponseSetup(
        recordACrn,
        recordBCrn,
        reactivatedSetup = ApiResponseSetup.from(baseDateForUnmergedARecord, recordACrn), // update recordA during unmerge so we can match recordC later
        unmergedSetup = ApiResponseSetup.from(basePersonDataOne, recordBCrn),
      )
      checkEventLogExist(recordACrn, CPRLogEvents.CPR_RECORD_UNMERGED)

      val clusterTwo = awaitNotNull { personRepository.findByCrn(recordACrn)!!.personKey!! }
      clusterOne.assertClusterIsOfSize(1)
      clusterOne.assertClusterStatus(ACTIVE)
      clusterTwo.assertClusterIsOfSize(1)
      clusterTwo.assertClusterStatus(ACTIVE)

      // person create, merge and unmerge on cluster two
      val recordCCrn = randomCrn()
      val recordDCrn = randomCrn()
      val basePersonDataTwo = createRandomProbationCase()
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataTwo, recordCCrn))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataTwo, recordDCrn))
      val clusterThree = awaitNotNull { personRepository.findByCrn(recordCCrn)!!.personKey!! }
      checkEventLogExist(recordCCrn, CPRLogEvents.CPR_RECORD_CREATED)
      checkEventLogExist(recordDCrn, CPRLogEvents.CPR_RECORD_CREATED)

      probationMergeEventAndResponseSetup(recordCCrn, recordDCrn)
      checkTelemetry(
        CPR_RECORD_MERGED,
        mapOf(
          "FROM_SOURCE_SYSTEM_ID" to recordCCrn,
          "TO_SOURCE_SYSTEM_ID" to recordDCrn,
        ),
      )

      probationUnmergeEventAndResponseSetup(
        recordCCrn,
        recordDCrn,
        reactivatedSetup = ApiResponseSetup.from(basePersonDataTwo, recordCCrn),
        unmergedSetup = ApiResponseSetup.from(basePersonDataTwo, recordDCrn),
      )
      checkEventLogExist(recordCCrn, CPRLogEvents.CPR_RECORD_UNMERGED)

      val clusterFour = awaitNotNull { personRepository.findByCrn(recordCCrn)!!.personKey!! }
      clusterThree.assertClusterIsOfSize(1)
      clusterThree.assertClusterStatus(ACTIVE)
      clusterFour.assertClusterIsOfSize(1)
      clusterFour.assertClusterStatus(ACTIVE)

      // update recordC to match recordA (different exclude markers - should join)
      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(baseDateForUnmergedARecord, recordCCrn))
      checkEventLogExist(recordCCrn, CPRLogEvents.CPR_RECORD_UPDATED)

      clusterThree.assertClusterIsOfSize(1)
      clusterThree.assertClusterStatus(ACTIVE)
      clusterFour.assertClusterIsOfSize(2)
      clusterFour.assertClusterStatus(ACTIVE)
    }

    @Test
    fun `should not cluster-merge upon update when clusters have exclude markers that match and should raise all for review`() {
      val recordACrn = randomCrn()
      val recordBCrn = randomCrn()
      val basePersonDataOne = createRandomProbationCase()
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataOne, recordACrn))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataOne, recordBCrn))
      val clusterOne = awaitNotNull { personRepository.findByCrn(recordACrn)!!.personKey!! }
      checkEventLogExist(recordACrn, CPRLogEvents.CPR_RECORD_CREATED)
      checkEventLogExist(recordBCrn, CPRLogEvents.CPR_RECORD_CREATED)

      probationMergeEventAndResponseSetup(recordACrn, recordBCrn)
      checkTelemetry(
        CPR_RECORD_MERGED,
        mapOf(
          "FROM_SOURCE_SYSTEM_ID" to recordACrn,
          "TO_SOURCE_SYSTEM_ID" to recordBCrn,
        ),
      )

      probationUnmergeEventAndResponseSetup(
        recordACrn,
        recordBCrn,
        reactivatedSetup = ApiResponseSetup.from(basePersonDataOne, recordACrn),
        unmergedSetup = ApiResponseSetup.from(basePersonDataOne, recordBCrn),
      )
      checkEventLogExist(recordACrn, CPRLogEvents.CPR_RECORD_UNMERGED)
      val clusterTwo = awaitNotNull { personRepository.findByCrn(recordACrn)!!.personKey!! }

      clusterOne.assertClusterIsOfSize(1)
      clusterOne.assertClusterStatus(ACTIVE)
      clusterTwo.assertClusterIsOfSize(1)
      clusterTwo.assertClusterStatus(ACTIVE)

      val recordCCrn = randomCrn()
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(createRandomProbationCase(), recordCCrn))
      val clusterThree = awaitNotNull { personRepository.findByCrn(recordCCrn)!!.personKey!! }
      checkEventLogExist(recordCCrn, CPRLogEvents.CPR_RECORD_CREATED)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataOne, recordCCrn))
      checkEventLogExist(recordCCrn, CPRLogEvents.CPR_RECORD_UPDATED)
      clusterThree.assertClusterIsOfSize(1)
      clusterThree.assertClusterStatus(NEEDS_ATTENTION, OVERRIDE_CONFLICT)
      val clusterThreeReviews = clusterThree.getReviews()
      assertThat(clusterThreeReviews).hasSize(1)
      clusterThreeReviews.first().assertReviewSize(3)

      clusterOne.assertClusterIsOfSize(1)
      clusterOne.assertClusterStatus(NEEDS_ATTENTION, OVERRIDE_CONFLICT)
      val clusterOneReviews = clusterOne.getReviews()
      assertThat(clusterOneReviews).hasSize(1)
      clusterOneReviews.first().assertReviewSize(3)

      clusterTwo.assertClusterIsOfSize(1)
      clusterTwo.assertClusterStatus(NEEDS_ATTENTION, OVERRIDE_CONFLICT)
      val clusterTwoReviews = clusterTwo.getReviews()
      assertThat(clusterTwoReviews).hasSize(1)
      clusterTwoReviews.first().assertReviewSize(3)
    }

    @Test
    fun `should change from needs attention status to active when the non-matching record is updated to match the other records in the cluster plus another one which is added to the cluster`() {
      val basePersonData = createRandomProbationCase()
      val recordA = createProbationPerson(basePersonData)
      val matchesA = createMatchingRecord(basePersonData)

      val doesNotMatch = createProbationPerson()

      val recordToJoinCluster = createPersonWithNewKey(createMatchingRecord(basePersonData))
      val cluster = createPersonKey(status = NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
        .addPerson(recordA)
        .addPerson(matchesA)
        .addPerson(doesNotMatch)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonData, doesNotMatch.crn))

      recordToJoinCluster.assertLinkedToCluster(cluster)

      cluster.assertClusterIsOfSize(4)
      cluster.assertClusterStatus(ACTIVE)
      recordToJoinCluster.personKey?.assertPersonKeyDeleted()
    }

    @Test
    fun `should set a broken cluster to active if the cluster has one record in it after a delete`() {
      val basePersonData = createRandomProbationCase()

      val recordA = createProbationPerson(basePersonData)
      val recordToDelete = createMatchingRecord(basePersonData)
      val cluster = createPersonKey(status = NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
        .addPerson(recordA)
        .addPerson(recordToDelete)
      publishProbationPersonDeletedEvent(PROBATION_PERSON_DELETED, recordToDelete.crn!!)

      cluster.assertClusterIsOfSize(1)
      cluster.assertClusterStatus(ACTIVE)
    }

    @Test
    fun `should retain needs attention if the cluster has one record in it after a delete but was an override conflict`() {
      val basePersonData = createRandomProbationCase()

      val recordA = createProbationPerson(basePersonData)
      val recordToDelete = createMatchingRecord(basePersonData)
      val cluster = createPersonKey(status = NEEDS_ATTENTION, reason = OVERRIDE_CONFLICT)
        .addPerson(recordA)
        .addPerson(recordToDelete)

      publishProbationPersonDeletedEvent(PROBATION_PERSON_DELETED, recordToDelete.crn!!)

      cluster.assertClusterIsOfSize(1)
      cluster.assertClusterStatus(NEEDS_ATTENTION, reason = OVERRIDE_CONFLICT)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonData.withChangedMatchDetails()))

      cluster.assertClusterIsOfSize(1)
      cluster.assertClusterStatus(NEEDS_ATTENTION, reason = OVERRIDE_CONFLICT)
    }
  }

  private fun aboveFractureMatch(
    basePersonSetup: CommonPlatformHearingSetup,
    defendantId: String,
  ): CommonPlatformHearingSetup = basePersonSetup.copy(defendantId = defendantId, cro = "", pnc = "", masterDefendantId = defendantId)

  @Nested
  inner class ClusterWithExclusionOverride {

    @Test
    fun `should migrate records from matched clusters taking into account the exclusion marker`() {
      /*
      This test uses events to set up data
      Given three person records are created A B C
      And A and C match
      And A is merged into C
      And B is merged into C
      And B is unmerged from C, therefore B and C are excluded
      And A is unmerged from C, therefore A and C are excluded
      And B is updated to match A and C
      Then A joins B on the same cluster
      And C does not because it is excluded
       */
      val personAData = createRandomProbationCase()
      val personACrn = personAData.identifiers.crn!!
      val personBData = createRandomProbationCase()
      val personBCrn = personBData.identifiers.crn!!
      val personCCrn = randomCrn()
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(personAData))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(personBData))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(personAData, personCCrn))
      awaitNotNull { personRepository.findByCrn(personCCrn) }
      probationMergeEventAndResponseSetup(personACrn, personCCrn)
      probationMergeEventAndResponseSetup(personBCrn, personCCrn)

      probationUnmergeEventAndResponseSetup(personACrn, personCCrn, reactivatedSetup = ApiResponseSetup.from(personAData))
      probationUnmergeEventAndResponseSetup(personBCrn, personCCrn, reactivatedSetup = ApiResponseSetup.from(personBData))

      val clusterA = awaitNotNull { personRepository.findByCrn(personACrn)?.personKey }
      val clusterB = awaitNotNull { personRepository.findByCrn(personBCrn)?.personKey }
      val clusterC = awaitNotNull { personRepository.findByCrn(personCCrn)?.personKey }

      clusterA.assertClusterIsOfSize(1)
      clusterB.assertClusterIsOfSize(1)
      clusterC.assertClusterIsOfSize(1)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(personAData, personBCrn))

      clusterA.assertPersonKeyDeleted()

      val updatedClusterWithPersonB = awaitNotNull { personRepository.findByCrn(personBCrn)?.personKey }
      updatedClusterWithPersonB.assertClusterIsOfSize(2)
      updatedClusterWithPersonB.assertClusterStatus(ACTIVE)

      val updatedClusterWithPersonC = awaitNotNull { personRepository.findByCrn(personCCrn)?.personKey }
      updatedClusterWithPersonC.assertClusterIsOfSize(1)
      updatedClusterWithPersonC.assertClusterStatus(ACTIVE)
    }
  }

  @Nested
  inner class ClusterWithInclusionOverride {

    // We don't think this is actull possible!
    @Test
    fun `should set record to active when inclusive links within cluster`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personBData = createMatchingRecord(basePersonData)

      val cluster = personA.personKey!!
        .addPerson(personBData)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(createRandomProbationCase(crn = personBData.crn!!)))

      cluster.assertClusterIsOfSize(2)
      cluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)

      val personB = personRepository.findByCrn(personBData.crn)!!
      overrideService.systemInclude(personRepository.findByCrn(personA.crn!!)!!, personB)

      cluster.assertClusterIsOfSize(2)
      cluster.assertClusterStatus(ACTIVE)
    }
  }

  @Nested
  inner class NoChangeToCluster {

    @Test
    fun `should do nothing when only matches records in cluster above fracture threshold`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personB = createMatchingRecord(basePersonData.aboveFracture())
      val personC = createMatchingRecord(basePersonData.aboveFracture())
      val cluster = personA.personKey!!
        .addPerson(personB)
        .addPerson(personC)

      recluster(personA)

      cluster.assertClusterNotChanged(size = 3)
    }

    @Test
    fun `should do nothing when matches only one record in cluster with multiple records but is still a valid cluster`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personB = createMatchingRecord(basePersonData)
      val personC = createMatchingRecord(basePersonData.aboveFracture())
      val cluster = personA.personKey!!
        .addPerson(personB)
        .addPerson(personC)

      recluster(personA)

      cluster.assertClusterNotChanged(size = 3)
    }

    @Test
    fun `should do nothing when there is a mutual exclusion between updated record and a matched clusters`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personB = createMatchingRecord(basePersonData)
      val cluster1 = personA.personKey!!
        .addPerson(personB)

      val personC = createPersonWithNewKey(createMatchingRecord(basePersonData))
      val cluster2 = personC.personKey!!

      excludeRecord(personA, personC)

      recluster(personA)

      cluster1.assertClusterNotChanged(size = 2)
      cluster2.assertClusterNotChanged(size = 1)
    }

    @Test
    fun `should do nothing when there is a mutual exclusion between updated record and all records on matched cluster`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val cluster1 = personA.personKey!!

      val cluster2 = createPersonKey()
        .addPerson(createMatchingRecord(basePersonData))
        .addPerson(createMatchingRecord(basePersonData))
      val personB = cluster2.personEntities.first()
      val personC = cluster2.personEntities.last()

      excludeRecord(personA, personB)
      excludeRecord(personA, personC)

      recluster(personA)

      cluster1.assertClusterNotChanged(size = 1)
      cluster2.assertClusterNotChanged(size = 2)
    }

    @Test
    fun `should do nothing when cluster is valid but matches to other clusters below the join threshold`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personB = createMatchingRecord(basePersonData)
      val cluster1 = personA.personKey!!
        .addPerson(personB)

      val personC = createMatchingRecord(basePersonData.aboveFracture())
      val cluster2 = createPersonKey()
        .addPerson(personC)

      recluster(personA)

      cluster1.assertClusterNotChanged(size = 2)
      cluster2.assertClusterNotChanged(size = 1)
    }
  }

  @Nested
  inner class ShouldMergeClusters {

    @Test
    fun `should migrate records from 2 clusters to another cluster and delete the original clusters`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val cluster1 = personA.personKey!!

      val personB = createMatchingRecord(basePersonData)
      val cluster2 = createPersonKey()
        .addPerson(personB)

      val personC = createMatchingRecord(basePersonData)
      val cluster3 = createPersonKey()
        .addPerson(personC)

      recluster(personA)

      cluster1.assertClusterIsOfSize(3)
      cluster1.assertClusterStatus(ACTIVE)

      cluster2.assertPersonKeyDeleted()
      cluster3.assertPersonKeyDeleted()
    }

    @Test
    fun `should migrate records from 1 cluster to another when match score returns all records from the matched cluster, and delete the original cluster`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personB = createMatchingRecord(basePersonData)
      val cluster1 = personA.personKey!!
        .addPerson(personB)

      val personC = createMatchingRecord(basePersonData)
      val personD = createMatchingRecord(basePersonData)
      val cluster2 = createPersonKey()
        .addPerson(personC)
        .addPerson(personD)

      recluster(personA)

      cluster1.assertClusterIsOfSize(4)
      cluster1.assertClusterStatus(ACTIVE)

      cluster2.assertPersonKeyDeleted()
    }

    @Test
    fun `should migrate records from 2 active clusters when match score returns multiple clusters with a cluster that contains unmatched records below join threshold, and delete the original cluster`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val cluster1 = personA.personKey!!

      val personB = createMatchingRecord(basePersonData)
      val personC = createMatchingRecord(basePersonData.aboveFracture())
      val personD = createMatchingRecord(basePersonData.aboveFracture())
      val cluster2 = createPersonKey()
        .addPerson(personB)
        .addPerson(personC)
        .addPerson(personD)

      val personE = createMatchingRecord(basePersonData)
      val personF = createMatchingRecord(basePersonData.aboveFracture())
      val cluster3 = createPersonKey()
        .addPerson(personE)
        .addPerson(personF)

      recluster(personA)

      cluster1.assertClusterIsOfSize(6)
      cluster1.assertClusterStatus(ACTIVE)

      cluster2.assertPersonKeyDeleted()
      cluster3.assertPersonKeyDeleted()
    }

    @Test
    fun `should migrate records from 2 active clusters if matched cluster has a override marker to unrelated record`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val cluster1 = personA.personKey!!

      val cluster2 = createPersonKey()
        .addPerson(createMatchingRecord(basePersonData))
      val personB = cluster2.personEntities.first()

      val personC = createMatchingRecord(basePersonData)
      val cluster3 = createPersonKey()
        .addPerson(personC)

      val doesNotMatch = createPersonWithNewKey(createProbationPerson())
      val cluster4 = doesNotMatch.personKey!!

      excludeRecord(personB, doesNotMatch)

      recluster(personA)

      cluster1.assertClusterIsOfSize(3)
      cluster1.assertClusterStatus(ACTIVE)

      cluster2.assertPersonKeyDeleted()
      cluster3.assertPersonKeyDeleted()

      cluster4.assertClusterIsOfSize(1)
      cluster4.assertClusterStatus(ACTIVE)
    }

    @Test
    fun `should migrate records from a cluster when record in a cluster only matches above fracture threshold and matches another cluster above join`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personB = createMatchingRecord(basePersonData.aboveFracture())
      val personC = createMatchingRecord(basePersonData.aboveFracture())
      val cluster1 = personA.personKey!!
        .addPerson(personB)
        .addPerson(personC)

      val personD = createMatchingRecord(basePersonData)
      val cluster2 = createPersonKey()
        .addPerson(personD)

      recluster(personA)

      cluster1.assertClusterIsOfSize(4)
      cluster1.assertClusterStatus(ACTIVE)

      cluster2.assertPersonKeyDeleted()
    }
  }

  @Nested
  inner class ShouldMarkAsNeedsAttention {

    @Test
    fun `should mark as need attention when only matches one in cluster with multiple records`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personB = createMatchingRecord(basePersonData)
      val doesNotMatch = createProbationPerson()
      val cluster = personA.personKey!!
        .addPerson(personB)
        .addPerson(doesNotMatch)

      recluster(personA)

      cluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
    }

    @Test
    fun `should mark as need attention when matches less records in cluster and contains matches from another cluster`() {
      val basePersonData = createRandomProbationCase()
      val recordACrn = randomCrn()
      val recordBCrn = randomCrn()

      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonData, recordACrn))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonData, recordBCrn))
      val remainingCluster = awaitNotNull { personRepository.findByCrn(recordACrn)?.personKey }

      val basePersonDataTwo = createRandomProbationCase()
      val recordCCrn = randomCrn()
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataTwo, recordCCrn))
      val consumedCluster = awaitNotNull { personRepository.findByCrn(recordCCrn)?.personKey }

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonDataTwo, recordACrn))

      remainingCluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
      remainingCluster.assertClusterIsOfSize(3)
      consumedCluster.assertPersonKeyDeleted()
    }

    @Test
    fun `should mark as need attention when only matches one above fracture threshold cluster with multiple records`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personB = createMatchingRecord(
        basePersonData.aboveFracture(),
      )
      val personC = createProbationPerson()
      val cluster = personA.personKey!!
        .addPerson(personB)
        .addPerson(personC)

      recluster(personA)

      cluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
      cluster.assertClusterIsOfSize(3)
    }
  }

  @Nested
  inner class EventLog {

    @Test
    fun `should log record merged when records are migrated from 1 active cluster to another`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val personB = createMatchingRecord(basePersonData)
      val cluster1 = personA.personKey!!
        .addPerson(personB)

      val personC = createMatchingRecord(basePersonData)
      val personD = createMatchingRecord(basePersonData)
      val cluster2 = createPersonKey()
        .addPerson(personC)
        .addPerson(personD)

      recluster(personA)

      cluster1.assertClusterIsOfSize(4)
      cluster2.assertPersonKeyDeleted()

      checkTelemetry(
        CPR_RECLUSTER_MERGE,
        mapOf(
          "FROM_UUID" to cluster2.personUUID.toString(),
          "TO_UUID" to cluster1.personUUID.toString(),
        ),
      )

      checkEventLogExist(personC.crn!!, CPRLogEvents.CPR_RECLUSTER_RECORD_MERGED)
      checkEventLogExist(personD.crn!!, CPRLogEvents.CPR_RECLUSTER_RECORD_MERGED)
    }

    @Test
    fun `should log needs attention when changed record has no matches`() {
      val personData = createRandomProbationCase()
      val personA = createProbationPerson(personData)
      val personB = createProbationPerson()
      val personC = createProbationPerson()
      val cluster = createPersonKey()
        .addPerson(personA)
        .addPerson(personB)
        .addPerson(personC)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(personData.withChangedMatchDetails(), personA.crn!!))

      checkTelemetry(
        CPR_RECLUSTER_CLUSTER_RECORDS_NOT_LINKED,
        mapOf("UUID" to cluster.personUUID.toString()),
      )

      cluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)

      checkEventLog(personA.crn, CPRLogEvents.CPR_RECORD_UPDATED) { eventLogs ->
        assertThat(eventLogs).hasSize(1)
        val eventLog = eventLogs.first()
        assertThat(eventLog.personUUID).isEqualTo(cluster.personUUID)
        assertThat(eventLog.uuidStatusType).isEqualTo(NEEDS_ATTENTION)
        assertThat(eventLog.statusReason).isEqualTo(BROKEN_CLUSTER)
      }
    }

    @Test
    fun `should log back to active when cluster moves from needs attention to active`() {
      val basePersonData = createRandomProbationCase()
      val personA = createProbationPerson(basePersonData)
      val personB = createMatchingRecord(basePersonData)
      val personC = createMatchingRecord(basePersonData)
      val cluster = createPersonKey(status = NEEDS_ATTENTION, reason = BROKEN_CLUSTER)
        .addPerson(personA)
        .addPerson(personB)
        .addPerson(personC)

      cluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonData.withChangedMatchDetails(), crn = personA.crn!!))

      cluster.assertClusterStatus(ACTIVE)

      checkTelemetry(
        CPR_RECLUSTER_SELF_HEALED,
        mapOf("UUID" to cluster.personUUID.toString()),
      )

      checkEventLog(personA.crn, CPRLogEvents.CPR_RECORD_UPDATED) { eventLogs ->
        assertThat(eventLogs).hasSize(1)
        val eventLog = eventLogs.first()
        assertThat(eventLog.personUUID).isEqualTo(cluster.personUUID)
        assertThat(eventLog.uuidStatusType).isEqualTo(ACTIVE)
        assertThat(eventLog.statusReason).isNull()
      }
    }
  }

  @Nested
  inner class Review {

    @Test
    fun `should raise cluster for review when broken cluster and remove when self healed`() {
      val basePersonData = createRandomProbationCase()

      val personAData = Person.from(basePersonData)
      val personB = createMatchingRecord(basePersonData)
      val doesNotMatch = createProbationPerson()
      val cluster = createPersonKey()
        .addPerson(personAData)
        .addPerson(personB)
        .addPerson(doesNotMatch)

      recluster(personRepository.findByCrn(personAData.crn!!)!!)

      cluster.assertClusterStatus(NEEDS_ATTENTION, reason = BROKEN_CLUSTER)

      val review = cluster.getReviews().first()
        .assertReviewSize(1)
        .isPrimary(cluster)

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(basePersonData, doesNotMatch.crn))

      cluster.assertClusterStatus(ACTIVE)
      review.assertRemoved()
    }

    @Test
    fun `should raise cluster for review when override conflict`() {
      val basePersonData = createRandomProbationCase()

      val personA = createPersonWithNewKey(createProbationPerson(basePersonData))
      val cluster1 = personA.personKey!!

      val personB = createPersonWithNewKey(createMatchingRecord(basePersonData))
      val cluster2 = personB.personKey!!

      val personC = createPersonWithNewKey(createMatchingRecord(basePersonData))
      val cluster3 = personC.personKey!!

      excludeRecord(personB, personC)

      recluster(personA)

      cluster1.assertClusterStatus(NEEDS_ATTENTION, reason = OVERRIDE_CONFLICT)
      cluster2.assertClusterStatus(NEEDS_ATTENTION, reason = OVERRIDE_CONFLICT)
      cluster3.assertClusterStatus(NEEDS_ATTENTION, reason = OVERRIDE_CONFLICT)

      cluster1.getReviews().first()
        .assertReviewSize(3)
        .isPrimary(cluster1)
        .isAdditional(cluster2, cluster3)
    }
  }

  private fun recluster(person: PersonEntity) {
    personRepository.findByMatchId(person.matchId)?.let {
      reclusterService.recluster(it)
    }
  }

  private fun PersonKeyEntity.assertClusterNotChanged(size: Int) {
    assertClusterStatus(ACTIVE)
    assertClusterIsOfSize(size)
  }
}
