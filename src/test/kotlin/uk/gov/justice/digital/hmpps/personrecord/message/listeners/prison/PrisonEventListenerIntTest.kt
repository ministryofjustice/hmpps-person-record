package uk.gov.justice.digital.hmpps.personrecord.message.listeners.prison

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonIdentifier
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonReference
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PrisonPersonCreated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PrisonPersonUpdated
import uk.gov.justice.digital.hmpps.personrecord.config.MessagingTestBase
import uk.gov.justice.digital.hmpps.personrecord.model.person.Alias
import uk.gov.justice.digital.hmpps.personrecord.model.person.Reference
import uk.gov.justice.digital.hmpps.personrecord.model.types.ContactType
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.NINO
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.model.types.UUIDStatusType
import uk.gov.justice.digital.hmpps.personrecord.model.types.nationality.NationalityCode
import uk.gov.justice.digital.hmpps.personrecord.service.eventlog.CPRLogEvents
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_CREATED
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.test.randomCro
import uk.gov.justice.digital.hmpps.personrecord.test.randomDate
import uk.gov.justice.digital.hmpps.personrecord.test.randomEmail
import uk.gov.justice.digital.hmpps.personrecord.test.randomLongPnc
import uk.gov.justice.digital.hmpps.personrecord.test.randomLowerCaseString
import uk.gov.justice.digital.hmpps.personrecord.test.randomName
import uk.gov.justice.digital.hmpps.personrecord.test.randomNationalInsuranceNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomPhoneNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomPostcode
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonEthnicity
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNationalityCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonSexCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomReligionCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomShortPnc
import uk.gov.justice.digital.hmpps.personrecord.test.randomTitleCode
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetup
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupAddress
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupAlias
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupContact
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupIdentifier
import java.lang.Thread.sleep

class PrisonEventListenerIntTest : MessagingTestBase() {

  @Test
  fun `should put message on dlq when exception thrown`() {
    val prisonNumber = randomPrisonNumber()
    stub5xxResponse("/prisoner/$prisonNumber", currentScenarioState = "next request will fail", nextScenarioState = "next request will fail", scenarioName = "processing fail")
    stub5xxResponse("/prisoner/$prisonNumber", "next request will fail", scenarioName = "processing fail")
    stub5xxResponse("/prisoner/$prisonNumber", "next request will fail", scenarioName = "processing fail")
    publishPrisonPersonUpdatedEvent(prisonNumber)
    expectOneMessageOnDlq(prisonEventsQueue)
  }

  @Test
  fun `should discard message if prisoner search returns 404`() {
    val prisonNumber = randomPrisonNumber()
    stub404Response("/prisoner/$prisonNumber")
    publishPrisonPersonUpdatedEvent(prisonNumber)
    waitForMessageToBeProcessedAndDiscarded()
    expectNoMessagesOnQueueOrDlq(prisonEventsQueue)
  }

  @Test
  fun `should not create a person when prisoner created event published`() {
    val prisonNumber = randomPrisonNumber()
    stubPrisonResponse(ApiResponseSetup(prisonNumber = prisonNumber))
    publishDomainEvent(
      PrisonPersonCreated(
        personReference = PersonReference(listOf(PersonIdentifier("NOMS", prisonNumber))),
      ),
    )
    expectOneMessageOnDlq(prisonEventsQueue)
    assertThat(personRepository.findByPrisonNumber(prisonNumber)).isNull()
    checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to NOMIS.name, "PRISON_NUMBER" to prisonNumber), times = 0)
  }

  @Test
  fun `should try multiple times with an update message where the person does not exist yet in cpr`() {
    val prisonNumber = randomPrisonNumber()
    prisonUpdateEventAndResponseSetup(ApiResponseSetup(prisonNumber = prisonNumber))
    expectOneMessageOnDlq(prisonEventsQueue)
  }

  @Nested
  inner class AddressesAndContacts {
    @Test
    fun `should not save address and contact when saving person level data`() {
      val prisonNumber = randomPrisonNumber()
      createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber).copy(addresses = mutableListOf()))

      val addressResponse = ApiResponseSetupAddress(postcode = randomPostcode())
      val contactResponse = ApiResponseSetupContact(value = randomPhoneNumber(), type = ContactType.HOME)

      stubNoMatchesPersonMatch()
      stubPersonMatchUpsert()
      prisonUpdateEventAndResponseSetup(
        ApiResponseSetup(
          prisonNumber = prisonNumber,
          firstName = randomName(),
          addresses = listOf(addressResponse),
          contacts = listOf(contactResponse),
        ),
      )

      checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "NOMIS", "PRISON_NUMBER" to prisonNumber))
      val actualPersonEntity = personRepository.findByPrisonNumber(prisonNumber)!!
      assertThat(actualPersonEntity.addresses).isEmpty()
      assertThat(actualPersonEntity.contacts).isEmpty()
    }
  }

  @Nested
  inner class PseudonymsAndReferences {
    @Test
    fun `should not save pseudonyms and references when saving person level data`() {
      val prisonNumber = randomPrisonNumber()
      val existingPerson = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber).copy(aliases = emptyList(), references = emptyList()))

      val pseudonymResponse = ApiResponseSetupAlias(firstName = randomName(), middleName = randomName(), lastName = randomName(), dateOfBirth = randomDate())
      val referenceResponse = ApiResponseSetupIdentifier(type = NINO.name, value = randomNationalInsuranceNumber())

      stubNoMatchesPersonMatch()
      stubPersonMatchUpsert()
      prisonUpdateEventAndResponseSetup(
        ApiResponseSetup(
          prisonNumber = prisonNumber,
          firstName = randomName(),
          pnc = randomShortPnc(),
          cro = randomCro(),
          aliases = listOf(pseudonymResponse),
          identifiers = listOf(referenceResponse),
        ),
      )

      checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "NOMIS", "PRISON_NUMBER" to prisonNumber))
      val actualPersonEntity = personRepository.findByPrisonNumber(prisonNumber)!!
      assertThat(actualPersonEntity.getAliases()).isEmpty()
      assertThat(actualPersonEntity.references).isEmpty()
      assertThat(actualPersonEntity.pseudonyms).hasSize(1)
      assertThat(actualPersonEntity.getPrimaryName().updateId).isEqualTo(existingPerson.getPrimaryName().updateId)
      assertThat(actualPersonEntity.getPrimaryName().firstName).isEqualTo(existingPerson.getPrimaryName().firstName)
    }
  }

  @Nested
  inner class SuccessfulProcessing {

    @BeforeEach
    fun beforeEach() {
      stubPersonMatchUpsert()
    }

    @Test
    fun `should receive the message successfully when prisoner updated event published`() {
      val prisonNumber = randomPrisonNumber()
      createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
      val title = randomTitleCode()
      val firstName = randomName()
      val middleName = randomName()
      val lastName = randomName()
      val pnc = randomShortPnc()
      val email = randomEmail()
      val cro = randomCro()
      val nationality = randomPrisonNationalityCode()
      val religion = randomReligionCode()
      val personDateOfBirth = randomDate()
      val ethnicity = randomPrisonEthnicity()
      val sentenceStartDate = randomDate()
      val primarySentence = true
      val gender = randomPrisonSexCode()

      stubNoMatchesPersonMatch()
      prisonUpdateEventAndResponseSetup(
        ApiResponseSetup(
          title = title.key,
          gender = gender.key,
          aliases = listOf(), // These are ignored
          firstName = firstName,
          middleName = middleName,
          lastName = lastName,
          prisonNumber = prisonNumber,
          pnc = pnc,
          email = email,
          sentenceStartDate = sentenceStartDate,
          primarySentence = primarySentence,
          cro = cro,
          addresses = listOf(), // These are ignored
          dateOfBirth = personDateOfBirth,
          nationality = nationality,
          ethnicity = ethnicity,
          religion = religion.name,
          contacts = listOf(), // These are ignored
          identifiers = listOf(), // These are ignored
        ),
      )

      checkTelemetry(
        CPR_RECORD_UPDATED,
        mapOf("SOURCE_SYSTEM" to NOMIS.name, "PRISON_NUMBER" to prisonNumber),
      )
      awaitAssert {
        val personEntity = personRepository.findByPrisonNumber(prisonNumber)!!
        assertThat(personEntity.personKey).isNotNull()
        assertThat(personEntity.personKey?.status).isEqualTo(UUIDStatusType.ACTIVE)
        assertThat(personEntity.religion).isNull()

        assertThat(personEntity.sentenceInfo[0].sentenceDate).isEqualTo(sentenceStartDate)
        assertThat(personEntity.nationalities.size).isEqualTo(1)
        assertThat(personEntity.nationalities.first().nationalityCode.name).isEqualTo(NationalityCode.fromPrisonMapping(nationality)?.name)
        assertThat(personEntity.nationalities.first().nationalityCode.description).isEqualTo(NationalityCode.fromPrisonMapping(nationality)?.description)
      }

      checkEventLogExist(prisonNumber, CPRLogEvents.CPR_RECORD_UPDATED)
    }

    @Test
    fun `should check sentence start date is not populated when primary sentence is false`() {
      val prisonNumber = randomPrisonNumber()
      createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
      val sentenceStartDate = randomDate()

      stubNoMatchesPersonMatch()
      prisonUpdateEventAndResponseSetup(ApiResponseSetup(prisonNumber = prisonNumber, sentenceStartDate = sentenceStartDate, primarySentence = false))

      checkTelemetry(
        CPR_RECORD_UPDATED,
        mapOf("SOURCE_SYSTEM" to NOMIS.name, "PRISON_NUMBER" to prisonNumber),
      )

      awaitAssert {
        val personEntity = personRepository.findByPrisonNumber(prisonNumber)!!
        assertThat(personEntity.sentenceInfo.size).isEqualTo(0)
      }
    }

    @Test
    fun `should retry on retryable 500 error from prisoner search`() {
      val prisonNumber = randomPrisonNumber()
      createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
      stubNoMatchesPersonMatch()
      stub5xxResponse("/prisoner/$prisonNumber", nextScenarioState = "next request will succeed", scenarioName = "retry")
      stubPrisonResponse(ApiResponseSetup(prisonNumber = prisonNumber), scenarioName = "retry", currentScenarioState = "next request will succeed")

      publishPrisonPersonUpdatedEvent(prisonNumber)

      checkTelemetry(
        CPR_RECORD_UPDATED,
        mapOf("SOURCE_SYSTEM" to NOMIS.name, "PRISON_NUMBER" to prisonNumber),
      )
    }

    @Test
    fun `should retry message if person-match returns 404`() {
      val prisonNumber = randomPrisonNumber()
      createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
      stubPrisonResponse(ApiResponseSetup(gender = "Male", prisonNumber = prisonNumber))
      stubPersonMatchScores(status = 404, nextScenarioState = "will succeed")

      stubPrisonResponse(ApiResponseSetup(gender = "Male", prisonNumber = prisonNumber), currentScenarioState = "will succeed")
      stubPersonMatchUpsert(currentScenarioState = "will succeed")
      stubPersonMatchScores(currentScenarioState = "will succeed")
      publishPrisonPersonUpdatedEvent(prisonNumber)

      checkTelemetry(
        CPR_RECORD_UPDATED,
        mapOf("SOURCE_SYSTEM" to NOMIS.name, "PRISON_NUMBER" to prisonNumber),
      )
      expectNoMessagesOnQueueOrDlq(prisonEventsQueue)
    }
  }

  @Nested
  inner class EventLog {

    @Test
    fun `should save record details in event log on update`() {
      val prisonNumber = randomPrisonNumber()
      val existingPerson = createPersonWithNewKey(
        createRandomPrisonPersonDetails(prisonNumber).copy(
          aliases = listOf(Alias(firstName = randomLowerCaseString(), lastName = randomLowerCaseString(), dateOfBirth = randomDate())),
          references = listOf(Reference(IdentifierType.PNC, randomLongPnc()), Reference(IdentifierType.CRO, randomCro())),
        ),
      )
      val personDateOfBirth = randomDate()
      val sentenceStartDate = randomDate()

      stubPersonMatchUpsert()
      stubNoMatchesPersonMatch()
      prisonUpdateEventAndResponseSetup(
        ApiResponseSetup(
          aliases = listOf(), // These are ignored
          addresses = listOf(), // These are ignored
          dateOfBirth = personDateOfBirth,
          prisonNumber = prisonNumber,
          sentenceStartDate = sentenceStartDate,
          primarySentence = true,
        ),
      )

      checkEventLog(prisonNumber, CPRLogEvents.CPR_RECORD_UPDATED) { eventLogs ->
        assertThat(eventLogs.size).isEqualTo(1)
        val updateLog = eventLogs.first()
        val existingPrimaryPseudonym = existingPerson.getPrimaryName()
        val existingPseudonyms = existingPerson.getAliases()
        assertThat(updateLog.pncs).isEqualTo(listOf(existingPerson.getPnc()))
        assertThat(updateLog.cros).isEqualTo(listOf(existingPerson.getCro()))
        assertThat(updateLog.firstName).isEqualTo(existingPrimaryPseudonym.firstName)
        assertThat(updateLog.middleNames).isEqualTo(existingPrimaryPseudonym.middleNames)
        assertThat(updateLog.lastName).isEqualTo(existingPrimaryPseudonym.lastName)
        assertThat(updateLog.dateOfBirth).isEqualTo(existingPrimaryPseudonym.dateOfBirth)
        assertThat(updateLog.sourceSystem).isEqualTo(NOMIS)
        assertThat(updateLog.sentenceDates).isEqualTo(listOf(sentenceStartDate))
        assertThat(updateLog.firstNameAliases).isEqualTo(existingPseudonyms.mapNotNull { it.firstName }.sorted().distinct())
        assertThat(updateLog.lastNameAliases).isEqualTo(existingPseudonyms.mapNotNull { it.lastName }.sorted().distinct())
        assertThat(updateLog.dateOfBirthAliases).isEqualTo(existingPseudonyms.mapNotNull { it.dateOfBirth }.sorted().distinct())
        assertThat(updateLog.personUUID).isNotNull()
        assertThat(updateLog.uuidStatusType).isEqualTo(UUIDStatusType.ACTIVE)
      }
    }
  }

  private fun waitForMessageToBeProcessedAndDiscarded() {
    sleep(500)
  }

  private fun publishPrisonPersonUpdatedEvent(prisonNumber: String) {
    publishDomainEvent(
      PrisonPersonUpdated(
        personReference = PersonReference(listOf(PersonIdentifier("NOMS", prisonNumber))),
      ),
    )
  }

  private fun prisonUpdateEventAndResponseSetup(apiResponseSetup: ApiResponseSetup) {
    stubPrisonResponse(apiResponseSetup)

    publishPrisonPersonUpdatedEvent(apiResponseSetup.prisonNumber!!)
  }
}
