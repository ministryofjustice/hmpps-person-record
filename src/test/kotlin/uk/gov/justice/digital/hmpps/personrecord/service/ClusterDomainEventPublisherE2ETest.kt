package uk.gov.justice.digital.hmpps.personrecord.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.Identifiers
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationCaseName
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_CLUSTER_CHANGED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PROBATION_PERSON_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PROBATION_PERSON_DELETED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PROBATION_PERSON_MERGED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PROBATION_PERSON_UNMERGED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PROBATION_PERSON_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprClusterChanged
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprPersonCreated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprPersonDeleted
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprPersonMerged
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprPersonUnmerged
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprPersonUpdated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_PERSON_DELETED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonIdentifier
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonReference
import uk.gov.justice.digital.hmpps.personrecord.config.E2ETestBase
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.COMMON_PLATFORM
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.DELIUS
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.LIBRA
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.service.eventlog.CPRLogEvents.CPR_RECORD_UNMERGED
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECLUSTER_MERGE
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_DELETED
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_MERGED
import uk.gov.justice.digital.hmpps.personrecord.test.randomCId
import uk.gov.justice.digital.hmpps.personrecord.test.randomCrn
import uk.gov.justice.digital.hmpps.personrecord.test.randomDefendantId
import uk.gov.justice.digital.hmpps.personrecord.test.randomName
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetup

class ClusterDomainEventPublisherE2ETest : E2ETestBase() {

  @Nested
  inner class PersonJoinedCluster {

    @Test
    fun `should publish domain event when creating a person which joins an existing cluster`() {
      val basePerson = createRandomProbationCase().copy(identifiers = Identifiers())
      val probationPerson = Person.from(basePerson).copy(crn = randomCrn(), sourceSystem = DELIUS)
      val prisonPerson = Person.from(basePerson).copy(prisonNumber = randomPrisonNumber(), sourceSystem = NOMIS)
      val commonPlatformPerson = Person.from(basePerson).copy(defendantId = randomDefendantId(), sourceSystem = COMMON_PLATFORM)
      val libraPerson = Person.from(basePerson).copy(cId = randomCId(), sourceSystem = LIBRA)

      createPersonKey()
        .addPerson(commonPlatformPerson)
        .addPerson(libraPerson)
        .addPerson(prisonPerson)
        .addPerson(probationPerson)

      val newPerson = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = randomCrn()))
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(newPerson))

      expectMessageCountMessagesOn(testOnlyCPRDomainEventsQueue, 2)
      val actualDomainEvents = receiveDomainEventMessages(listOf(CPR_CLUSTER_CHANGED, CPR_PROBATION_PERSON_CREATED)) // order of publishing is uncertain, usually CPR_CLUSTER_CHANGED first but not always
      val actualDomainEvent = actualDomainEvents.first { it.eventType == CPR_CLUSTER_CHANGED } as CprClusterChanged
      assertThat(actualDomainEvent.version).isEqualTo(1)
      assertThat(actualDomainEvent.occurredAt).isNotBlank
      assertThat(actualDomainEvent.description).isEqualTo("A person record match has changed")
      val expectedPersonIdentifiers = PersonReference(
        identifiers = listOf(
          PersonIdentifier(type = "CRN", value = probationPerson.crn!!),
          PersonIdentifier(type = "prisonNumber", value = prisonPerson.prisonNumber!!),
          PersonIdentifier(type = "defendantId", value = commonPlatformPerson.defendantId!!),
          PersonIdentifier(type = "cId", value = libraPerson.cId!!),
          PersonIdentifier(type = "CRN", value = newPerson.identifiers.crn!!),
        ),
      )
      assertThat(actualDomainEvent.personReference.identifiers).hasSameElementsAs(expectedPersonIdentifiers.identifiers)
    }

    @Test
    fun `should not publish domain event when creating a person which joins a newly created cluster`() {
      val person = createRandomProbationCase()

      probationCreateEventAndResponseSetup(ApiResponseSetup.from(person))

      expectOneMessageOn(testOnlyCPRDomainEventsQueue)
      val actualDomainEvent = receiveDomainEventMessage(CPR_PROBATION_PERSON_CREATED) as CprPersonCreated
      assertThat(actualDomainEvent.eventType).isEqualTo(CPR_PROBATION_PERSON_CREATED)
    }

    @Test
    fun `should publish a domain event when updating a person which results in a cluster merge`() {
      val basePerson = createRandomProbationCase()

      val personOne = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = randomCrn()))
      val personTwo = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = randomCrn()))
      val clusterOne = createPersonKey()
        .addPerson(Person.from(personOne))
        .addPerson(Person.from(personTwo))

      val personThree = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = randomCrn()))
      val personFour = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = randomCrn()))
      val clusterTwo = createPersonKey()
        .addPerson(Person.from(personThree))
        .addPerson(Person.from(personFour))

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(personThree.copy(name = ProbationCaseName(firstName = randomName()))))

      checkTelemetry(
        CPR_RECLUSTER_MERGE,
        mapOf(
          "FROM_UUID" to clusterOne.personUUID.toString(),
          "TO_UUID" to clusterTwo.personUUID.toString(),
        ),
      )

      receiveDomainEventMessage(CPR_PROBATION_PERSON_UPDATED) as CprPersonUpdated
      val actualDomainEvent = receiveDomainEventMessage(CPR_CLUSTER_CHANGED) as CprClusterChanged
      assertThat(actualDomainEvent.version).isEqualTo(1)
      assertThat(actualDomainEvent.occurredAt).isNotBlank
      assertThat(actualDomainEvent.description).isEqualTo("A person record match has changed")
      val expectedIdentifiers = listOf(
        PersonIdentifier(type = "CRN", value = personOne.identifiers.crn!!),
        PersonIdentifier(type = "CRN", value = personTwo.identifiers.crn!!),
        PersonIdentifier(type = "CRN", value = personThree.identifiers.crn!!),
        PersonIdentifier(type = "CRN", value = personFour.identifiers.crn!!),
      )
      assertThat(actualDomainEvent.personReference.identifiers).hasSameElementsAs(expectedIdentifiers)
    }

    @Test
    fun `should not publish domain event when updating a person which results in no cluster merge`() {
      val basePerson = createRandomProbationCase()

      val personOne = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = randomCrn()))
      val personTwo = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = randomCrn()))
      createPersonKey()
        .addPerson(Person.from(personOne))
        .addPerson(Person.from(personTwo))

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(personTwo.copy(name = ProbationCaseName(firstName = randomName()))))

      expectOneMessageOn(testOnlyCPRDomainEventsQueue)
      val actualDomainEvent = receiveDomainEventMessage(CPR_PROBATION_PERSON_UPDATED) as CprPersonUpdated
      assertThat(actualDomainEvent.eventType).isEqualTo(CPR_PROBATION_PERSON_UPDATED)
    }

    @Test
    fun `should publish domain event when performing an unmerge which results in reactivated person joining an existing cluster`() {
      val fromCrn = randomCrn()
      val toCrn = randomCrn()
      val basePerson = createRandomProbationCase()

      val fromPerson = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = fromCrn))
      val toPerson = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = toCrn))
      createPersonKey()
        .addPerson(Person.from(fromPerson))
        .addPerson(Person.from(toPerson))

      probationMergeEventAndResponseSetup(
        sourceCrn = fromCrn,
        targetCrn = toCrn,
        apiResponseSetup = ApiResponseSetup.from(createRandomProbationCase(toCrn)),
      )

      checkTelemetry(
        event = CPR_RECORD_MERGED,
        expected = mapOf(
          "FROM_SOURCE_SYSTEM_ID" to fromCrn,
          "TO_SOURCE_SYSTEM_ID" to toCrn,
        ),
      )

      receiveDomainEventMessage(CPR_PROBATION_PERSON_MERGED) as CprPersonMerged
//      receiveDomainEventMessage(CPR_CLUSTER_CHANGED) as CprClusterChanged // un-comment when merges publish cluster change events
      val personThreeCrn = randomCrn()
      val basePersonTwo = createRandomProbationCase()
      createPersonKey() // <- cluster 'fromPerson' will join once unmerged
        .addPerson(Person.from(basePersonTwo.copy(identifiers = basePersonTwo.identifiers.copy(crn = personThreeCrn))))

      probationUnmergeEventAndResponseSetup(
        fromCrn,
        toCrn,
        reactivatedSetup = ApiResponseSetup.from(basePersonTwo.copy(identifiers = basePersonTwo.identifiers.copy(crn = fromCrn), name = ProbationCaseName(firstName = randomName()))),
        unmergedSetup = ApiResponseSetup.from(toPerson),
      )

      checkEventLogExist(
        event = CPR_RECORD_UNMERGED,
        sourceSystemId = fromCrn,
      )

      val actualDomainEvents = receiveDomainEventMessages(listOf(CPR_CLUSTER_CHANGED, CPR_PROBATION_PERSON_UNMERGED)) // order of publishing is uncertain, usually CPR_CLUSTER_CHANGED first but not always
      val clusterChangedEvent = actualDomainEvents.first { it.eventType == CPR_CLUSTER_CHANGED } as CprClusterChanged
      assertThat(clusterChangedEvent.version).isEqualTo(1)
      assertThat(clusterChangedEvent.occurredAt).isNotBlank
      assertThat(clusterChangedEvent.description).isEqualTo("A person record match has changed")
      val expectedIdentifiers = listOf(
        PersonIdentifier(type = "CRN", value = personThreeCrn),
        PersonIdentifier(type = "CRN", value = fromCrn),
      )
      assertThat(clusterChangedEvent.personReference.identifiers).hasSameElementsAs(expectedIdentifiers)
    }

    @Test
    fun `should not publish domain event when performing an unmerge which results in reactivated person joining a new cluster`() {
      val fromCrn = randomCrn()
      val toCrn = randomCrn()
      val basePerson = createRandomProbationCase()

      val fromPerson = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = fromCrn))
      val toPerson = basePerson.copy(identifiers = basePerson.identifiers.copy(crn = toCrn))
      createPersonKey()
        .addPerson(Person.from(fromPerson))
        .addPerson(Person.from(toPerson))

      probationMergeEventAndResponseSetup(
        sourceCrn = fromCrn,
        targetCrn = toCrn,
        apiResponseSetup = ApiResponseSetup.from(createRandomProbationCase(toCrn)),
      )

      checkTelemetry(
        event = CPR_RECORD_MERGED,
        expected = mapOf(
          "FROM_SOURCE_SYSTEM_ID" to fromCrn,
          "TO_SOURCE_SYSTEM_ID" to toCrn,
        ),
      )

      receiveDomainEventMessage(CPR_PROBATION_PERSON_MERGED) as CprPersonMerged
//      receiveDomainEventMessage(CPR_CLUSTER_CHANGED) as CprClusterChanged // un-comment when merges publish cluster change events

      probationUnmergeEventAndResponseSetup(
        fromCrn,
        toCrn,
        reactivatedSetup = ApiResponseSetup.from(fromPerson),
        unmergedSetup = ApiResponseSetup.from(toPerson),
      )

      checkEventLogExist(
        event = CPR_RECORD_UNMERGED,
        sourceSystemId = fromCrn,
      )

      expectOneMessageOn(testOnlyCPRDomainEventsQueue)
      receiveDomainEventMessage(CPR_PROBATION_PERSON_UNMERGED) as CprPersonUnmerged
    }
  }

  @Nested
  inner class PersonLeftCluster {

    @Test
    fun `should publish domain event when deleting a person from a multi person cluster`() {
      val personOne = createRandomProbationCase()
      val personTwo = createRandomProbationCase()
      val cluster = createPersonKey()
        .addPerson(Person.from(personOne))
        .addPerson(Person.from(personTwo))

      publishProbationPersonDeletedEvent(PROBATION_PERSON_DELETED, personTwo.identifiers.crn!!)

      checkTelemetry(
        event = CPR_RECORD_DELETED,
        expected = mapOf(
          "UUID" to cluster.personUUID.toString(),
          "IS_OVERRIDE_MARKER_DELETE" to "false",
        ),
      )

      receiveDomainEventMessage(CPR_PROBATION_PERSON_DELETED) as CprPersonDeleted
      val actualDomainEvent = receiveDomainEventMessage(CPR_CLUSTER_CHANGED) as CprClusterChanged
      assertThat(actualDomainEvent.eventType).isEqualTo(CPR_CLUSTER_CHANGED)
      assertThat(actualDomainEvent.version).isEqualTo(1)
      assertThat(actualDomainEvent.occurredAt).isNotBlank
      assertThat(actualDomainEvent.description).isEqualTo("A person record match has changed")
      val expectedPersonReference = PersonReference(
        identifiers = listOf(
          PersonIdentifier(type = "CRN", value = personOne.identifiers.crn!!),
        ),
      )
      assertThat(actualDomainEvent.personReference).isEqualTo(expectedPersonReference)
    }

    @Test
    fun `should publish a domain event when deleting a person which results in a recluster-merge`() {
      val crnOne = randomCrn()
      val crnTwo = randomCrn()
      val crnThree = randomCrn()

      val basePerson = createRandomProbationCase()
      val toRemainCluster = createPersonKey()
        .addPerson(Person.from(basePerson.copy(identifiers = Identifiers(crnOne))))
        .addPerson(Person.from(basePerson.copy(identifiers = Identifiers(crnTwo))))

      val toBeMergedCluster = createPersonKey()
        .addPerson(Person.from(basePerson.copy(identifiers = Identifiers(crnThree))))

      publishProbationPersonDeletedEvent(PROBATION_PERSON_DELETED, crnOne)

      checkTelemetry(
        event = CPR_RECORD_DELETED,
        expected = mapOf(
          "UUID" to toRemainCluster.personUUID.toString(),
          "IS_OVERRIDE_MARKER_DELETE" to "false",
        ),
      )

      checkTelemetry(
        CPR_RECLUSTER_MERGE,
        mapOf(
          "FROM_UUID" to toBeMergedCluster.personUUID.toString(),
          "TO_UUID" to toRemainCluster.personUUID.toString(),
        ),
      )

      expectMessageCountMessagesOn(testOnlyCPRDomainEventsQueue, 3)
      receiveDomainEventMessage(CPR_PROBATION_PERSON_DELETED) as CprPersonDeleted
      val actualDomainEventFromClusterMerge = receiveDomainEventMessage(CPR_CLUSTER_CHANGED) as CprClusterChanged
      assertThat(actualDomainEventFromClusterMerge.eventType).isEqualTo(CPR_CLUSTER_CHANGED)
      assertThat(actualDomainEventFromClusterMerge.version).isEqualTo(1)
      assertThat(actualDomainEventFromClusterMerge.occurredAt).isNotBlank
      assertThat(actualDomainEventFromClusterMerge.description).isEqualTo("A person record match has changed")
      assertThat(actualDomainEventFromClusterMerge.personReference).isEqualTo(
        PersonReference(
          identifiers = listOf(
            PersonIdentifier(type = "CRN", value = crnTwo),
            PersonIdentifier(type = "CRN", value = crnThree),
          ),
        ),
      )

      val actualDomainEvent = receiveDomainEventMessage(CPR_CLUSTER_CHANGED) as CprClusterChanged
      assertThat(actualDomainEvent.eventType).isEqualTo(CPR_CLUSTER_CHANGED)
      assertThat(actualDomainEvent.version).isEqualTo(1)
      assertThat(actualDomainEvent.occurredAt).isNotBlank
      assertThat(actualDomainEvent.description).isEqualTo("A person record match has changed")
      assertThat(actualDomainEvent.personReference).isEqualTo(
        PersonReference(
          identifiers = listOf(
            PersonIdentifier(type = "CRN", value = crnTwo),
            PersonIdentifier(type = "CRN", value = crnThree),
          ),
        ),
      )
    }

    @Test
    fun `should not publish domain event when deleting a person from a single person cluster`() {
      val personOne = createRandomProbationCase()
      val cluster = createPersonKey()
        .addPerson(Person.from(personOne))

      publishProbationPersonDeletedEvent(PROBATION_PERSON_DELETED, personOne.identifiers.crn!!)

      checkTelemetry(
        event = CPR_RECORD_DELETED,
        expected = mapOf(
          "UUID" to cluster.personUUID.toString(),
          "IS_OVERRIDE_MARKER_DELETE" to "false",
        ),
      )

      expectOneMessageOn(testOnlyCPRDomainEventsQueue)
      val actualDomainEvent = receiveDomainEventMessage(CPR_PROBATION_PERSON_DELETED) as CprPersonDeleted
      assertThat(actualDomainEvent.eventType).isEqualTo(CPR_PROBATION_PERSON_DELETED)
    }
  }
//    @Test
//    fun `should publish a domain event when merging a person in a multi person cluster`() {
//      val fromCrn = randomCrn()
//      val toCrn = randomCrn()
//      createPersonKey()
//        .addPerson(Person.from(createRandomProbationCase(fromCrn)))
//        .addPerson(Person.from(createRandomProbationCase(toCrn)))
//
//      probationMergeEventAndResponseSetup(
//        sourceCrn = fromCrn,
//        targetCrn = toCrn,
//        apiResponseSetup = ApiResponseSetup.from(createRandomProbationCase(toCrn)),
//      )
//
//      checkTelemetry(
//        event = CPR_RECORD_MERGED,
//        expected = mapOf(
//          "FROM_SOURCE_SYSTEM_ID" to fromCrn,
//          "TO_SOURCE_SYSTEM_ID" to toCrn,
//        ),
//      )
//
//      receiveDomainEventMessage(CPR_PROBATION_PERSON_MERGED) as CprPersonMerged
//      val actualDomainEvent = receiveDomainEventMessage(CPR_CLUSTER_CHANGED) as CprClusterChanged
//      assertThat(actualDomainEvent.eventType).isEqualTo(CPR_CLUSTER_CHANGED)
//      assertThat(actualDomainEvent.version).isEqualTo(1)
//      assertThat(actualDomainEvent.occurredAt).isNotBlank
//      assertThat(actualDomainEvent.description).isEqualTo("A person record match has changed")
//      val expectedPersonReference = PersonReference(
//        identifiers = listOf(
//          PersonIdentifier(type = "CRN", value = toCrn),
//        ),
//      )
//      assertThat(actualDomainEvent.personReference).isEqualTo(expectedPersonReference)
//    }
//
//    @Test
//    fun `should not publish a domain event when merging a person in a single person cluster`() {
//      val fromCrn = randomCrn()
//      val toCrn = randomCrn()
//      createPersonKey().addPerson(Person.from(createRandomProbationCase(fromCrn)))
//      createPersonKey().addPerson(Person.from(createRandomProbationCase(toCrn)))
//
//      probationMergeEventAndResponseSetup(
//        sourceCrn = fromCrn,
//        targetCrn = toCrn,
//        apiResponseSetup = ApiResponseSetup.from(createRandomProbationCase(toCrn)),
//      )
//
//      checkTelemetry(
//        event = CPR_RECORD_MERGED,
//        expected = mapOf(
//          "FROM_SOURCE_SYSTEM_ID" to fromCrn,
//          "TO_SOURCE_SYSTEM_ID" to toCrn,
//        ),
//      )
//
//      expectOneMessageOn(testOnlyCPRDomainEventsQueue)
//      val actualDomainEvent = receiveDomainEventMessage(CPR_PROBATION_PERSON_MERGED) as CprPersonMerged
//      assertThat(actualDomainEvent.eventType).isEqualTo(CPR_PROBATION_PERSON_MERGED)
//    }
//
//    @Test
//    fun `should publish a domain event when merging a person which results in a recluster-merge`() {
//      val fromCrn = randomCrn()
//      val toCrn = randomCrn()
//      val crnThree = randomCrn()
//
//      val toRemainCluster = createPersonKey()
//        .addPerson(Person.from(createRandomProbationCase(fromCrn)))
//        .addPerson(Person.from(createRandomProbationCase(toCrn)))
//
//      val personThree = createRandomProbationCase(crnThree)
//      val toBeMergedCluster = createPersonKey()
//        .addPerson(Person.from(personThree))
//
//      val updatedToPerson = personThree.copy(identifiers = personThree.identifiers.copy(crn = toCrn))
//      probationMergeEventAndResponseSetup(
//        sourceCrn = fromCrn,
//        targetCrn = toCrn,
//        apiResponseSetup = ApiResponseSetup.from(updatedToPerson),
//      )
//
//      checkTelemetry(
//        CPR_RECLUSTER_MERGE,
//        mapOf(
//          "FROM_UUID" to toBeMergedCluster.personUUID.toString(),
//          "TO_UUID" to toRemainCluster.personUUID.toString(),
//        ),
//      )
//
//      expectMessageCountMessagesOn(testOnlyCPRDomainEventsQueue, 2)
//      receiveDomainEventMessage(CPR_PROBATION_PERSON_MERGED) as CprPersonMerged
//      val actualDomainEvent = receiveDomainEventMessage(CPR_CLUSTER_CHANGED) as CprClusterChanged
//      assertThat(actualDomainEvent.eventType).isEqualTo(CPR_CLUSTER_CHANGED)
//      assertThat(actualDomainEvent.version).isEqualTo(1)
//      assertThat(actualDomainEvent.occurredAt).isNotBlank
//      assertThat(actualDomainEvent.description).isEqualTo("A person record match has changed")
//      assertThat(actualDomainEvent.personReference).isEqualTo(
//        PersonReference(
//          identifiers = listOf(
//            PersonIdentifier(type = "CRN", value = toCrn),
//            PersonIdentifier(type = "CRN", value = crnThree),
//          ),
//        ),
//      )
//    }
//  }
}
