package uk.gov.justice.digital.hmpps.personrecord.message.listeners.probation

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_PERSON_DELETED
import uk.gov.justice.digital.hmpps.personrecord.config.E2ETestBase
import uk.gov.justice.digital.hmpps.personrecord.model.person.Address
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.model.types.UUIDStatusType
import uk.gov.justice.digital.hmpps.personrecord.service.eventlog.CPRLogEvents
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_DELETED
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_MERGED
import uk.gov.justice.digital.hmpps.personrecord.test.randomCrn
import uk.gov.justice.digital.hmpps.personrecord.test.randomDeliusAddressId
import uk.gov.justice.digital.hmpps.personrecord.test.randomPostcode
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetup
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupAddress
import kotlin.jvm.optionals.getOrNull

class ProbationMergeEventListenerE2ETest : E2ETestBase() {

  @Test
  fun `process offender merge event with source record having a review`() {
    val targetCrn = randomCrn()
    val sourceCrn = randomCrn()
    val targetPersonDetails = createRandomProbationCase(targetCrn)
    val sourcePerson = createPersonWithNewKey(Person.from(targetPersonDetails.copy(identifiers = targetPersonDetails.identifiers.copy(crn = sourceCrn))))
    val targetPerson = createPersonWithNewKey(Person.from(targetPersonDetails))

    // 1. merge the records
    probationMergeEventAndResponseSetup(
      sourceCrn = sourcePerson.crn!!,
      targetCrn = targetPerson.crn!!,
      apiResponseSetup = ApiResponseSetup.from(targetPersonDetails),
    )
    sourcePerson.assertMergedTo(targetPerson)

    // 2. unmerge the records
    val targetUnmergeSetup = ApiResponseSetup.from(targetPersonDetails)
    probationUnmergeEventAndResponseSetup(sourceCrn, targetCrn, reactivatedSetup = targetUnmergeSetup.copy(crn = sourceCrn), unmergedSetup = targetUnmergeSetup)
    sourcePerson.assertNotMerged()

    // 3. create new person with same target details - should match both
    val personThreeCrn = randomCrn()
    probationCreateEventAndResponseSetup(targetUnmergeSetup.copy(crn = personThreeCrn))
    val review = targetPerson.personKey!!.getReviews().first()
    review.assertReviewSize(3)

    // 4. merge again - should delete review
    probationMergeEventAndResponseSetup(
      sourceCrn = sourcePerson.crn!!,
      targetCrn = targetPerson.crn!!,
      apiResponseSetup = ApiResponseSetup.from(targetPersonDetails),
    )
    sourcePerson.assertMergedTo(targetPerson)
    sourcePerson.personKey!!.assertPersonKeyDeleted()
    review.assertRemoved()
  }

  @Test
  fun `should delete unmerged record when cluster is part of a review`() {
    val targetCrn = randomCrn()
    val sourceCrn = randomCrn()
    val targetPersonDetails = createRandomProbationCase(targetCrn)
    val sourcePerson = createPersonWithNewKey(Person.from(targetPersonDetails.copy(identifiers = targetPersonDetails.identifiers.copy(crn = sourceCrn))))
    val targetPerson = createPersonWithNewKey(Person.from(targetPersonDetails))

    // 1. merge the records
    probationMergeEventAndResponseSetup(
      sourceCrn = sourcePerson.crn!!,
      targetCrn = targetPerson.crn!!,
      apiResponseSetup = ApiResponseSetup.from(targetPersonDetails),
    )
    sourcePerson.assertMergedTo(targetPerson)

    // 2. unmerge the records
    val targetUnmergeSetup = ApiResponseSetup.from(targetPersonDetails).copy(crn = sourceCrn)
    probationUnmergeEventAndResponseSetup(sourceCrn, targetCrn, reactivatedSetup = targetUnmergeSetup, unmergedSetup = targetUnmergeSetup.copy(crn = sourceCrn))
    sourcePerson.assertNotMerged()

    // 3. create new person with same target details - should match both
    probationCreateEventAndResponseSetup(targetUnmergeSetup.copy(crn = randomCrn()))
    val review = targetPerson.personKey!!.getReviews().first()
    review.assertReviewSize(3)

    // 4. delete record
    val updateSourcePerson = personRepository.findByCrn(sourceCrn)!!
    publishProbationPersonDeletedEvent(PROBATION_PERSON_DELETED, sourceCrn)
    sourcePerson.assertPersonDeleted()
    review.assertRemoved()
    checkTelemetry(
      CPR_RECORD_DELETED,
      mapOf(
        "UUID" to updateSourcePerson.personKey!!.personUUID.toString(),
        "IS_OVERRIDE_MARKER_DELETE" to "true",
      ),
    )
  }

  @Test
  fun `should delete cluster when reclustering a single record cluster is part of a review`() {
    val targetCrn = randomCrn()
    val sourceCrn = randomCrn()
    val targetPersonDetails = createRandomProbationCase(targetCrn)
    val sourcePerson = createPersonWithNewKey(Person.from(targetPersonDetails.copy(identifiers = targetPersonDetails.identifiers.copy(crn = sourceCrn))))
    val targetPerson = createPersonWithNewKey(Person.from(targetPersonDetails))

    // 1. merge the target and source records
    probationMergeEventAndResponseSetup(
      sourceCrn = sourcePerson.crn!!,
      targetCrn = targetPerson.crn!!,
      apiResponseSetup = ApiResponseSetup.from(targetPersonDetails),
    )
    sourcePerson.assertMergedTo(targetPerson)

    // 2. unmerge the target and source records
    val targetUnmergeSetup = ApiResponseSetup.from(targetPersonDetails).copy(crn = sourceCrn)
    probationUnmergeEventAndResponseSetup(
      sourceCrn,
      targetCrn,
      reactivatedSetup = targetUnmergeSetup,
      unmergedSetup = targetUnmergeSetup.copy(crn = sourceCrn),
    )
    sourcePerson.assertNotMerged()

    // 3. create person 3 to match both target and source records
    probationCreateEventAndResponseSetup(targetUnmergeSetup.copy(crn = randomCrn()))
    val review = targetPerson.personKey!!.getReviews().first()
    review.assertReviewSize(3)

    // 4. create person 4 that matches no other records
    val fourthPerson = randomCrn()
    probationCreateEventAndResponseSetup(ApiResponseSetup.from(createRandomProbationCase(fourthPerson)))

    // 5. make the target record no longer match the source record or person 3
    val matchTargetAndFourthPersonSetup = ApiResponseSetup.from(createRandomProbationCase(fourthPerson))
    probationUpdateEventAndResponseSetup(matchTargetAndFourthPersonSetup.copy(crn = targetCrn))
    targetPerson.personKey!!.assertClusterIsOfSize(1)

    // 6. make person 4 match the target record - recluster should delete the target cluster and delete the linked review
    probationUpdateEventAndResponseSetup(matchTargetAndFourthPersonSetup.copy(crn = fourthPerson))
    targetPerson.personKey!!.assertPersonKeyDeleted()
    review.assertRemoved()
  }

  @Test
  fun `when a cluster has multiple reviews, all are deleted when the cluster is deleted`() {
    val targetCrn = randomCrn()
    val sourceCrn = randomCrn()
    val targetPersonDetails = createRandomProbationCase(targetCrn)
    val sourcePerson = createPersonWithNewKey(Person.from(targetPersonDetails.copy(identifiers = targetPersonDetails.identifiers.copy(crn = sourceCrn))))
    val targetPerson = createPersonWithNewKey(Person.from(targetPersonDetails))

    // 1. merge the target and source records
    probationMergeEventAndResponseSetup(
      sourceCrn = sourcePerson.crn!!,
      targetCrn = targetPerson.crn!!,
      apiResponseSetup = ApiResponseSetup.from(targetPersonDetails),
    )
    sourcePerson.assertMergedTo(targetPerson)

    // 2. create person 3 to match target and join its cluster
    val person3Crn = randomCrn()
    probationCreateEventAndResponseSetup(ApiResponseSetup.from(targetPersonDetails).copy(crn = person3Crn))
    val targetCluster = targetPerson.personKey
    targetCluster?.assertClusterIsOfSize(2)

    // 3. change person 3 to not match target so cluster goes into review
    probationUpdateEventAndResponseSetup(ApiResponseSetup.from(createRandomProbationCase(crn = person3Crn)))
    val review = targetCluster!!.getReviews().first()
    review.assertReviewSize(1)

    // 4. unmerge the target and source records
    val targetUnmergeSetup = ApiResponseSetup.from(targetPersonDetails).copy(crn = sourceCrn)
    probationUnmergeEventAndResponseSetup(
      sourceCrn,
      targetCrn,
      reactivatedSetup = targetUnmergeSetup,
      unmergedSetup = targetUnmergeSetup.copy(crn = sourceCrn),
    )
    sourcePerson.assertNotMerged()

    //  5. create a person who matches both, it creates a 2nd review
    val person5Crn = randomCrn()
    probationCreateEventAndResponseSetup(ApiResponseSetup.from(targetPersonDetails).copy(crn = person5Crn))
    targetCluster.getReviews(2)

    // 6. delete the cluster with the target person by deleting both records on it
    publishProbationPersonDeletedEvent(PROBATION_PERSON_DELETED, targetCrn)
    targetPerson.assertPersonDeleted()
    publishProbationPersonDeletedEvent(PROBATION_PERSON_DELETED, person3Crn)
    targetCluster.assertPersonKeyDeleted()
  }

  @Test
  fun `processes offender merge event with records on same cluster`() {
    val sourcePersonDetails = createRandomProbationPersonDetails()
    val targetPersonDetails = createRandomProbationPersonDetails()

    val sourceCrn = sourcePersonDetails.crn!!
    val targetCrn = targetPersonDetails.crn!!

    val cluster = createPersonKey()
      .addPerson(sourcePersonDetails)
      .addPerson(targetPersonDetails)
    val sourcePerson = personRepository.findByCrn(sourceCrn)!!
    val targetPerson = personRepository.findByCrn(targetCrn)!!
    probationMergeEventAndResponseSetup(
      sourceCrn = sourceCrn,
      targetCrn = targetCrn,
    )

    sourcePerson.assertMergedTo(targetPerson)
    sourcePerson.assertNotLinkedToCluster()

    cluster.assertClusterStatus(UUIDStatusType.ACTIVE)
    cluster.assertClusterIsOfSize(1)

    checkTelemetry(
      CPR_RECORD_MERGED,
      mapOf(
        "FROM_SOURCE_SYSTEM_ID" to sourceCrn,
        "TO_SOURCE_SYSTEM_ID" to targetCrn,
        "SOURCE_SYSTEM" to "DELIUS",
        "INCLUDE_OVERRIDE_LOST" to "false",
      ),
    )
    checkEventLog(sourceCrn, CPRLogEvents.CPR_RECORD_MERGED) { eventLogs ->
      assertThat(eventLogs).hasSize(1)
      assertThat(eventLogs.first().recordMergedTo).isEqualTo(targetPerson.id)
      assertThat(eventLogs.first().personUUID).isEqualTo(cluster.personUUID)
    }
  }

  @Test
  fun `moves addresses from source to target`() {
    val sourcePersonDetails = createRandomProbationPersonDetails().copy(addresses = listOf(Address(postcode = randomPostcode(), deliusAddressId = randomDeliusAddressId())))
    val targetPersonProbationCase = createRandomProbationCase()
    val targetPersonDetails = Person.from(targetPersonProbationCase).copy(addresses = listOf(Address(postcode = randomPostcode(), deliusAddressId = randomDeliusAddressId())))

    val sourceCrn = sourcePersonDetails.crn!!
    val targetCrn = targetPersonDetails.crn!!

    createPersonKey()
      .addPerson(sourcePersonDetails)
      .addPerson(targetPersonDetails)

    val sourcePerson = personRepository.findByCrn(sourceCrn)!!
    val sourceAddress = sourcePerson.addresses.first()
    val targetPerson = personRepository.findByCrn(targetCrn)!!

    val targetAddress = targetPerson.addresses.first()
    println("source crn $sourceCrn address ${sourceAddress.deliusAddressId} - ${sourceAddress.updateId}")
    println("target crn $targetCrn address ${targetAddress.deliusAddressId} - ${targetAddress.updateId}")
    probationMergeEventAndResponseSetup(
      sourceCrn = sourceCrn,
      targetCrn = targetCrn,
      apiResponseSetup = ApiResponseSetup.from(targetPersonProbationCase, crn = targetCrn).copy(
        addresses = listOf(
          ApiResponseSetupAddress(cprAddressId = sourceAddress.updateId.toString(), postcode = sourceAddress.postcode, deliusAddressId = sourceAddress.deliusAddressId),
          ApiResponseSetupAddress(cprAddressId = targetAddress.updateId.toString(), postcode = targetAddress.postcode, deliusAddressId = targetAddress.deliusAddressId),
        ),
      ),
    )

    checkTelemetry(
      CPR_RECORD_MERGED,
      mapOf(
        "FROM_SOURCE_SYSTEM_ID" to sourceCrn,
        "TO_SOURCE_SYSTEM_ID" to targetCrn,
        "SOURCE_SYSTEM" to "DELIUS",
        "INCLUDE_OVERRIDE_LOST" to "false",
      ),
    )

    val targetAddresses = personRepository.findByCrn(targetCrn)!!.addresses
    assertThat(targetAddresses.size).isEqualTo(2)
    assertThat(targetAddresses.find { it.deliusAddressId == sourceAddress.deliusAddressId && it.updateId == sourceAddress.updateId }).isNotNull()
  }

  @Test
  fun `merge deletes source addresses which are not moved to target`() {
    val sourcePersonProbationCase = createRandomProbationCase()

    val sourcePersonDetails = Person.from(sourcePersonProbationCase).copy(addresses = listOf(Address(postcode = randomPostcode(), deliusAddressId = randomDeliusAddressId())))
    val targetPersonProbationCase = createRandomProbationCase()
    val targetPersonDetails = Person.from(targetPersonProbationCase).copy(addresses = listOf(Address(postcode = randomPostcode(), deliusAddressId = randomDeliusAddressId())))

    val sourceCrn = sourcePersonDetails.crn!!
    val targetCrn = targetPersonDetails.crn!!

    createPersonKey()
      .addPerson(sourcePersonDetails)
      .addPerson(targetPersonDetails)

    val sourcePerson = personRepository.findByCrn(sourceCrn)!!
    val sourceAddress = sourcePerson.addresses.first()
    val targetPerson = personRepository.findByCrn(targetCrn)!!

    val targetAddress = targetPerson.addresses.first()
    println("source crn $sourceCrn address ${sourceAddress.deliusAddressId} - ${sourceAddress.updateId}")
    println("target crn $targetCrn address ${targetAddress.deliusAddressId} - ${targetAddress.updateId}")
    // source address is not copied to target
    probationMergeEventAndResponseSetup(
      sourceCrn = sourceCrn,
      targetCrn = targetCrn,
      apiResponseSetup = ApiResponseSetup.from(targetPersonProbationCase, crn = targetCrn).copy(
        addresses = listOf(
          ApiResponseSetupAddress(cprAddressId = targetAddress.updateId.toString(), postcode = targetAddress.postcode, deliusAddressId = targetAddress.deliusAddressId),
        ),
      ),
    )

    checkTelemetry(
      CPR_RECORD_MERGED,
      mapOf(
        "FROM_SOURCE_SYSTEM_ID" to sourceCrn,
        "TO_SOURCE_SYSTEM_ID" to targetCrn,
        "SOURCE_SYSTEM" to "DELIUS",
        "INCLUDE_OVERRIDE_LOST" to "false",
      ),
    )

    assertThat(personRepository.findByCrn(sourceCrn)!!.addresses).isEmpty()
    assertThat(personRepository.findByCrn(targetCrn)!!.addresses).hasSize(1)
  }

  @Test
  fun `processes offender merge event with records on different cluster`() {
    val sourcePerson = createPersonWithNewKey(createRandomProbationPersonDetails())
    val targetPerson = createPersonWithNewKey(createRandomProbationPersonDetails())
    val sourceCluster = sourcePerson.personKey!!
    val targetCluster = targetPerson.personKey!!
    val sourceCrn = sourcePerson.crn!!
    val targetCrn = targetPerson.crn!!

    probationMergeEventAndResponseSetup(
      sourceCrn = sourceCrn,
      targetCrn = targetCrn,
    )

    sourcePerson.assertMergedTo(targetPerson)
    sourcePerson.assertNotLinkedToCluster()

    targetCluster.assertClusterStatus(UUIDStatusType.ACTIVE)
    targetCluster.assertClusterIsOfSize(1)

    // expect cluster to be deleted because no records exist after merge
    val sourceClusterPostMerge = personKeyRepository.findById(sourceCluster.id!!).getOrNull()
    assertThat(sourceClusterPostMerge).isNull()

    checkTelemetry(
      CPR_RECORD_MERGED,
      mapOf(
        "FROM_SOURCE_SYSTEM_ID" to sourceCrn,
        "TO_SOURCE_SYSTEM_ID" to targetCrn,
        "SOURCE_SYSTEM" to "DELIUS",
      ),
    )
    checkEventLog(sourceCrn, CPRLogEvents.CPR_RECORD_MERGED) { eventLogs ->
      assertThat(eventLogs).hasSize(1)
      assertThat(eventLogs.first().recordMergedTo).isEqualTo(targetPerson.id)
      assertThat(eventLogs.first().personUUID).isEqualTo(sourceCluster.personUUID)
    }
  }
}
