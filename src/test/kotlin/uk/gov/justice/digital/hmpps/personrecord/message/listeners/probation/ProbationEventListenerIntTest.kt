package uk.gov.justice.digital.hmpps.personrecord.message.listeners.probation

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.personrecord.client.model.match.PersonMatchScore
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationAddress
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationAddressStatus
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationAddressUsage
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationCase
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_ALIAS_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_ALIAS_DELETED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_ALIAS_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_EQUALITY_MONITORING_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_PERSON_RECOVERED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_REFERENCE_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_REFERENCE_DELETED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_REFERENCE_RECOVERED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_SENTENCE_AMENDED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_SENTENCE_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_SENTENCE_DELETED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_SENTENCE_MOVED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonIdentifier
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonReference
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonUpdated
import uk.gov.justice.digital.hmpps.personrecord.extensions.getEmail
import uk.gov.justice.digital.hmpps.personrecord.extensions.getHome
import uk.gov.justice.digital.hmpps.personrecord.extensions.getMobile
import uk.gov.justice.digital.hmpps.personrecord.extensions.getPNCs
import uk.gov.justice.digital.hmpps.personrecord.extensions.getType
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.NationalityEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.model.person.Address
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.model.person.Reference
import uk.gov.justice.digital.hmpps.personrecord.model.types.ContactType
import uk.gov.justice.digital.hmpps.personrecord.model.types.EthnicityCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.GenderIdentityCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.AI02
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.CRO
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.DL
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.DRIVER_LICENSE_NUMBER
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.DRL
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.NATIONAL_INSURANCE_NUMBER
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.NINO
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.NOMS
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PASS
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PNC
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PST
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.UNKNOWN
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.ReligionCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.SexCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.SexualOrientation
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.DELIUS
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.model.types.TitleCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.UUIDStatusType
import uk.gov.justice.digital.hmpps.personrecord.model.types.nationality.NationalityCode
import uk.gov.justice.digital.hmpps.personrecord.service.eventlog.CPRLogEvents
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_CANDIDATE_RECORD_FOUND_UUID
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_CANDIDATE_RECORD_SEARCH
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_CREATED
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_UUID_CREATED
import uk.gov.justice.digital.hmpps.personrecord.test.randomAddressStatusCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomAddressUsageCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomBoolean
import uk.gov.justice.digital.hmpps.personrecord.test.randomCrn
import uk.gov.justice.digital.hmpps.personrecord.test.randomCro
import uk.gov.justice.digital.hmpps.personrecord.test.randomDate
import uk.gov.justice.digital.hmpps.personrecord.test.randomDigit
import uk.gov.justice.digital.hmpps.personrecord.test.randomDriverLicenseNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomEmail
import uk.gov.justice.digital.hmpps.personrecord.test.randomLongPnc
import uk.gov.justice.digital.hmpps.personrecord.test.randomLowerCaseString
import uk.gov.justice.digital.hmpps.personrecord.test.randomName
import uk.gov.justice.digital.hmpps.personrecord.test.randomNationalInsuranceNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomPhoneNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomPostcode
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomProbationAdditionalIdentifierCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomProbationEthnicity
import uk.gov.justice.digital.hmpps.personrecord.test.randomProbationGenderIdentity
import uk.gov.justice.digital.hmpps.personrecord.test.randomProbationNationalityCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomProbationSexCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomProbationSexualOrientation
import uk.gov.justice.digital.hmpps.personrecord.test.randomTitleCode
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetup
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupAdditionalIdentifier
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupAddress
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupAlias
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupContact
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupSentences
import uk.gov.justice.digital.hmpps.personrecord.test.responses.probationCaseResponse
import java.util.UUID

class ProbationEventListenerIntTest : ProbationEventListenerTestBase() {

  @Nested
  inner class SuccessfulProcessing {
    @BeforeEach
    fun beforeEach() {
      stubPersonMatchUpsert()
      stubPersonMatchScores()
    }

    @Test
    fun `creates person when new offender created event is published`() {
      val crn = randomCrn()
      val title = randomTitleCode()
      val prisonNumber = randomPrisonNumber()
      val firstName = randomName()
      val middleName = randomName() + " " + randomName()
      val lastName = randomName()
      val pnc = randomLongPnc()
      val cro = randomCro()
      val ethnicity = randomProbationEthnicity()
      val nationality = randomProbationNationalityCode()
      val secondNationality = randomProbationNationalityCode()
      val sentenceDate = randomDate()
      val aliasFirstName = randomName()
      val aliasMiddleName = randomName()
      val aliasLastName = randomName()
      val aliasDateOfBirth = randomDate()
      val aliasGender = randomProbationSexCode()
      val gender = randomProbationSexCode()
      val sexualOrientation = randomProbationSexualOrientation()
      val religion = ReligionCode.entries.random()

      val homePhoneNumber = randomPhoneNumber()
      val mobilePhoneNumber = randomPhoneNumber()
      val email = randomEmail()

      val genderIdentity = randomProbationGenderIdentity()
      val selfDescribedGenderIdentity = randomName()

      val additionalIdentifierValueOne = randomName()
      val additionalIdentifierCodeOne = getRandomAdditionalIdentifierNotPncOrCroOrUnknown()

      val identifierNinoValue = randomNationalInsuranceNumber()
      val additionalIdentifierNinoValue = randomNationalInsuranceNumber()

      val dateOfBirth = randomDate()
      val dateOfDeath = randomDate()
      val apiResponse = ApiResponseSetup(
        dateOfBirth = dateOfBirth,
        dateOfDeath = dateOfDeath,
        crn = crn,
        pnc = pnc,
        nationalInsuranceNumber = identifierNinoValue,
        title = title.key,
        firstName = firstName,
        middleName = middleName,
        lastName = lastName,
        prisonNumber = prisonNumber,
        cro = cro,
        genderIdentity = genderIdentity.key,
        selfDescribedGenderIdentity = selfDescribedGenderIdentity,
        additionalIdentifiers = listOf(
          ApiResponseSetupAdditionalIdentifier(
            additionalIdentifierCodeOne,
            additionalIdentifierValueOne,
          ),
          ApiResponseSetupAdditionalIdentifier(
            "UNKOWN_IDENTIFIER",
            "2222",
          ),
          ApiResponseSetupAdditionalIdentifier(
            "NINO",
            additionalIdentifierNinoValue,
          ),

        ),
        addresses = listOf(ApiResponseSetupAddress(postcode = "M21 9LX")),
        aliases = listOf(
          ApiResponseSetupAlias(
            firstName = aliasFirstName,
            middleName = aliasMiddleName,
            lastName = aliasLastName,
            dateOfBirth = aliasDateOfBirth,
            gender = aliasGender.key,
          ),
        ),
        contacts = listOf(
          ApiResponseSetupContact(ContactType.HOME, homePhoneNumber),
          ApiResponseSetupContact(ContactType.MOBILE, mobilePhoneNumber),
          ApiResponseSetupContact(ContactType.EMAIL, email),
        ),
        ethnicity = ethnicity,
        nationality = nationality,
        secondNationality = secondNationality,
        sentences = listOf(ApiResponseSetupSentences(sentenceDate)),
        gender = gender.key,
        sexualOrientation = sexualOrientation.key,
        religion = religion.name,
      )
      probationCreateEventAndResponseSetup(apiResponse)

      val personEntity = awaitNotNull { personRepository.findByCrn(crn) }

      assertThat(personEntity.personKey).isNotNull()
      assertThat(personEntity.personKey?.status).isEqualTo(UUIDStatusType.ACTIVE)
      assertThat(personEntity.crn).isEqualTo(crn)
      assertThat(personEntity.dateOfDeath).isEqualTo(dateOfDeath)
      assertThat(personEntity.getPrimaryName().ethnicityCode).isEqualTo(EthnicityCode.fromProbation(ethnicity))

      val populatedReferencesUpdateIdCount = personEntity.references.count { it.updateId != null }
      assertThat(populatedReferencesUpdateIdCount).isEqualTo(6)
      assertThat(personEntity.getPnc()).isEqualTo(pnc)
      assertThat(personEntity.getCro()).isEqualTo(cro)
      assertThat(personEntity.references.getType(IdentifierType.fromProbation(additionalIdentifierCodeOne)).first()).isEqualTo(additionalIdentifierValueOne)
      assertThat(personEntity.references.getType(UNKNOWN).first()).isEqualTo("2222")
      assertThat(personEntity.references.getType(NINO)).containsExactlyInAnyOrder(identifierNinoValue, additionalIdentifierNinoValue)

      assertThat(personEntity.sentenceInfo[0].sentenceDate).isEqualTo(sentenceDate)
      assertThat(personEntity.getAliases().size).isEqualTo(1)
      assertThat(personEntity.getAliases()[0].firstName).isEqualTo(aliasFirstName)
      assertThat(personEntity.getAliases()[0].middleNames).isEqualTo(aliasMiddleName)
      assertThat(personEntity.getAliases()[0].lastName).isEqualTo(aliasLastName)
      assertThat(personEntity.getAliases()[0].dateOfBirth).isEqualTo(aliasDateOfBirth)
      assertThat(personEntity.getAliases()[0].nameType).isEqualTo(NameType.ALIAS)
      assertThat(personEntity.getAliases()[0].sexCode).isEqualTo(aliasGender.value)
      assertThat(personEntity.getAliases()[0].ethnicityCode).isNull()
      assertThat(personEntity.pseudonyms.size).isEqualTo(2)
      val populatedPseudonymsUpdateIdCount = personEntity.pseudonyms.count { it.updateId != null }
      assertThat(populatedPseudonymsUpdateIdCount).isEqualTo(2)

      assertThat(personEntity.getPrimaryName().firstName).isEqualTo(firstName)
      assertThat(personEntity.getPrimaryName().middleNames).isEqualTo(middleName)
      assertThat(personEntity.getPrimaryName().lastName).isEqualTo(lastName)
      assertThat(personEntity.getPrimaryName().nameType).isEqualTo(NameType.PRIMARY)
      assertThat(personEntity.getPrimaryName().sexCode).isEqualTo(gender.value)
      assertThat(personEntity.getPrimaryName().titleCode).isEqualTo(title.value)
      assertThat(personEntity.getPrimaryName().dateOfBirth).isEqualTo(dateOfBirth)
      assertThat(personEntity.getPrimaryName().ethnicityCode).isEqualTo(EthnicityCode.fromProbation(ethnicity))

      assertThat(personEntity.addresses.size).isEqualTo(0)

      assertThat(personEntity.contacts.size).isEqualTo(3)
      val populatedContactUpdateIdCount = personEntity.contacts.count { it.updateId != null }
      assertThat(populatedContactUpdateIdCount).isEqualTo(3)
      assertThat(personEntity.contacts.getHome()?.contactValue).isEqualTo(homePhoneNumber)
      assertThat(personEntity.contacts.getMobile()?.contactValue).isEqualTo(mobilePhoneNumber)
      assertThat(personEntity.contacts.getEmail()?.contactValue).isEqualTo(email)

      assertThat(personEntity.matchId).isNotNull()
      assertThat(personEntity.lastModified).isNotNull()
      assertThat(personEntity.sexualOrientation).isEqualTo(sexualOrientation.value)
      assertThat(personEntity.genderIdentity).isEqualTo(genderIdentity.value)
      assertThat(personEntity.selfDescribedGenderIdentity).isEqualTo(selfDescribedGenderIdentity)
      assertThat(personEntity.religion).isEqualTo(religion)
      checkNationalities(personEntity.nationalities, listOf(nationality, secondNationality))

      checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))
      checkEventLogExist(crn, CPRLogEvents.CPR_RECORD_CREATED)
      checkTelemetry(CPR_UUID_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))
    }

    private fun getRandomAdditionalIdentifierNotPncOrCroOrUnknown(): String = randomProbationAdditionalIdentifierCode().takeUnless { it in listOf("PNC", "CRO", "UNKNOWN") } ?: getRandomAdditionalIdentifierNotPncOrCroOrUnknown()

    @Test
    fun `should not save addresses when saving person level data`() {
      val crn = randomCrn()
      val probationCase = createRandomProbationCase(crn).copy(
        addresses = listOf(randomProbationAddress(), randomProbationAddress(), randomProbationAddress()),
      )

      probationCreateEventAndResponseSetup(ApiResponseSetup.from(probationCase))

      checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))
      val actualPersonEntity = personRepository.findByCrn(crn)!!
      assertThat(actualPersonEntity.addresses.size).isEqualTo(0)
    }

    @Test
    fun `should not update addresses when updating person level data`() {
      val personEntity = createPersonWithNewKey(
        createRandomProbationPersonDetails(),
        configure = addAddressToRecord(Address(postcode = randomPostcode())),
      )
      val addressEntityBeforePersonUpdatedEvent = personEntity.addresses.first()

      val probationCase = createRandomProbationCase(personEntity.crn).copy(
        addresses = listOf(randomProbationAddress(), randomProbationAddress(), randomProbationAddress()),
      )

      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(probationCase))

      checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to personEntity.crn))
      val actualPersonEntity = personRepository.findByCrn(personEntity.crn!!)!!
      assertThat(actualPersonEntity.addresses.size).isEqualTo(1)
      val addressEntityAfterPersonUpdatedEvent = actualPersonEntity.addresses.first()
      assertThat(addressEntityAfterPersonUpdatedEvent.id).isEqualTo(addressEntityBeforePersonUpdatedEvent.id)
      assertThat(addressEntityAfterPersonUpdatedEvent.updateId).isEqualTo(addressEntityBeforePersonUpdatedEvent.updateId)
    }

    @Test
    fun `should deduplicate additional identifier national insurance numbers giving precedence to identifier nationalInsuranceNumber value`() {
      val crn = randomCrn()
      val nino = randomNationalInsuranceNumber()

      val apiResponse = ApiResponseSetup(
        crn = crn,
        nationalInsuranceNumber = nino,
        additionalIdentifiers = listOf(
          ApiResponseSetupAdditionalIdentifier(
            "NINO",
            nino,
          ),
        ),
      )
      probationCreateEventAndResponseSetup(apiResponse)

      val personEntity = awaitNotNull { personRepository.findByCrn(crn) }

      assertThat(personEntity.references.getType(NINO).first()).isEqualTo(nino)
      assertThat(personEntity.references.size).isEqualTo(1)
    }

    @Test
    fun `should process personal details updated events successfully`() {
      val crn = randomCrn()
      val originalDetails = createRandomProbationCase(crn)
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(originalDetails.copy(religion = null, genderIdentity = null, selfDescribedGenderIdentity = null)))
      val personEntity = awaitNotNull { personRepository.findByCrn(crn) }
      assertThat(personEntity.getPnc()).isEqualTo(originalDetails.identifiers.pnc)
      assertThat(personEntity.getPrimaryName().sexCode).isEqualTo(SexCode.from(originalDetails))
      assertThat(personEntity.dateOfDeath).isNull()
      assertThat(personEntity.religion).isNull()
      assertThat(personEntity.getPrimaryName().ethnicityCode).isEqualTo(EthnicityCode.fromProbation(originalDetails.ethnicity?.value))
      assertThat(personEntity.genderIdentity).isNull()
      assertThat(personEntity.selfDescribedGenderIdentity).isNull()
      assertThat(personEntity.getPrimaryName().titleCode).isEqualTo(TitleCode.from(originalDetails.title?.value))

      checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))

      val createdLastModified = personEntity.lastModified
      val dateOfDeath = randomDate()
      val changedPersonDetails = createRandomProbationCase(crn)
      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(changedPersonDetails).copy(dateOfDeath = dateOfDeath))
      checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))

      val updatedPersonEntity = awaitNotNull { personRepository.findByCrn(crn) }
      assertThat(updatedPersonEntity.getPnc()).isEqualTo(changedPersonDetails.identifiers.pnc)
      assertThat(updatedPersonEntity.dateOfDeath).isEqualTo(dateOfDeath)
      assertThat(updatedPersonEntity.getPrimaryName().sexCode).isEqualTo(SexCode.from(changedPersonDetails))
      assertThat(updatedPersonEntity.getPrimaryName().ethnicityCode).isEqualTo(EthnicityCode.fromProbation(changedPersonDetails.ethnicity?.value))

      val updatedLastModified = updatedPersonEntity.lastModified

      assertThat(updatedLastModified).isAfter(createdLastModified)
      assertThat(updatedPersonEntity.getPrimaryName().dateOfBirth).isEqualTo(changedPersonDetails.dateOfBirth)

      checkNationalities(updatedPersonEntity.nationalities, listOfNotNull(changedPersonDetails.nationality?.value, changedPersonDetails.secondNationality?.value))

      assertThat(updatedPersonEntity.getPrimaryName().titleCode).isEqualTo(TitleCode.from(changedPersonDetails.title?.value))
      assertThat(updatedPersonEntity.getPrimaryName().ethnicityCode).isEqualTo(EthnicityCode.fromProbation(changedPersonDetails.ethnicity?.value))
      assertThat(updatedPersonEntity.sexualOrientation).isEqualTo(SexualOrientation.fromProbation(changedPersonDetails))
      assertThat(updatedPersonEntity.religion!!.name).isEqualTo(changedPersonDetails.religion?.value)
      assertThat(updatedPersonEntity.genderIdentity).isEqualTo(GenderIdentityCode.from(changedPersonDetails))
      assertThat(updatedPersonEntity.selfDescribedGenderIdentity).isEqualTo(changedPersonDetails.selfDescribedGenderIdentity)
      assertThat(updatedPersonEntity.getAliases()[0].sexCode).isEqualTo(SexCode.from(changedPersonDetails.aliases?.first()))
      assertThat(updatedPersonEntity.getAliases()[0].ethnicityCode).isNull()
    }

    @Test
    fun `when receiving a probation persons event - it should not re-create address records`() {
      val crn = randomCrn()
      val originalProbationCase = createRandomProbationCase(crn)
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(originalProbationCase))

      val probationAddress = ProbationAddress(
        postcode = randomPostcode(),
        deliusAddressId = randomDigit().toLong(),
        isVerified = randomBoolean(),
        usage = ProbationAddressUsage(
          randomAddressUsageCode().toString(),
          randomLowerCaseString(),
        ),
        status = ProbationAddressStatus(
          randomAddressStatusCode().toString(),
          randomLowerCaseString(),
        ),
      )

      val newlyCreatedPerson = awaitNotNull { personRepository.findByCrn(crn) }
      val newAddressEntity = AddressEntity.from(Address.from(probationAddress)!!)
      newAddressEntity.person = newlyCreatedPerson
      newlyCreatedPerson.addresses = mutableListOf(newAddressEntity)
      personRepository.save(newlyCreatedPerson)
      val originalPersonEntity = awaitNotNull { personRepository.findByCrn(crn) }

      val updatedProbationCase = originalProbationCase.copy(dateOfBirth = randomDate())
      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(updatedProbationCase))

      checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))

      val updatedPersonEntity = personRepository.findByCrn(crn)!!
      assertThat(updatedPersonEntity.addresses.size).isEqualTo(1)
      assertThat(updatedPersonEntity.addresses.first().id).isEqualTo(originalPersonEntity.addresses.first().id)
      assertThat(updatedPersonEntity.addresses.first().deliusAddressId).isEqualTo(originalPersonEntity.addresses.first().deliusAddressId)
      assertThat(updatedPersonEntity.addresses.first().updateId).isEqualTo(originalPersonEntity.addresses.first().updateId)
    }

    @Test
    fun `when receiving a probation address update through a person event - it should not update address`() {
      val crn = randomCrn()
      val originalProbationCase = createRandomProbationCase(crn)
      probationCreateEventAndResponseSetup(ApiResponseSetup.from(originalProbationCase))

      val originalProbationAddress = ProbationAddress(
        postcode = randomPostcode(),
        deliusAddressId = randomDigit().toLong(),
        isVerified = randomBoolean(),
        usage = ProbationAddressUsage(
          randomAddressUsageCode().toString(),
          randomLowerCaseString(),
        ),
        status = ProbationAddressStatus(
          randomAddressStatusCode().toString(),
          randomLowerCaseString(),
        ),
      )
      val newlyCreatedPerson = awaitNotNull { personRepository.findByCrn(crn) }
      val newAddressEntity = AddressEntity.from(Address.from(originalProbationAddress)!!)
      newAddressEntity.person = newlyCreatedPerson
      newlyCreatedPerson.addresses = mutableListOf(newAddressEntity)
      personRepository.save(newlyCreatedPerson)
      val originalPersonEntity = awaitNotNull { personRepository.findByCrn(crn) }

      val updatedProbationAddress = originalProbationAddress.copy(
        deliusAddressId = originalProbationAddress.deliusAddressId,
        postcode = randomPostcode(),
      )
      val updatedProbationCase = createRandomProbationCase(crn).copy(addresses = listOf(updatedProbationAddress))
      probationUpdateEventAndResponseSetup(ApiResponseSetup.from(updatedProbationCase))

      expectNoMessagesOnQueueOrDlq(probationEventsQueue)
      val updatedPersonEntity = personRepository.findByCrn(crn)!!
      assertThat(updatedPersonEntity.addresses.size).isEqualTo(1)
      val actualAddressEntity = updatedPersonEntity.addresses.first()
      assertThat(actualAddressEntity.id).isEqualTo(originalPersonEntity.addresses.first().id)
      assertThat(actualAddressEntity.updateId).isEqualTo(originalPersonEntity.addresses.first().updateId)
      assertThat(actualAddressEntity.deliusAddressId).isEqualTo(updatedProbationAddress.deliusAddressId)
      assertThat(actualAddressEntity.postcode).isEqualTo(originalProbationAddress.postcode)
    }

    @Test
    fun `should link new probation record to an existing prison record`() {
      val crn = randomCrn()
      val prisonNumber = randomPrisonNumber()
      val firstName = randomName()
      val pnc = randomLongPnc()
      val cro = randomCro()
      val postcode = randomPostcode()
      val existingPrisoner = Person(
        prisonNumber = prisonNumber,
        references = listOf(
          Reference(identifierType = PNC, identifierValue = pnc),
          Reference(identifierType = CRO, identifierValue = cro),
        ),
        addresses = listOf(Address(postcode = postcode)),
        sourceSystem = NOMIS,
      )

      val existingPerson = createPersonWithNewKey(existingPrisoner)

      stubOnePersonMatchAboveJoinThreshold(matchedRecord = existingPerson.matchId)

      val apiResponse = ApiResponseSetup(
        crn = crn,
        pnc = pnc,
        firstName = firstName,
        prisonNumber = prisonNumber,
        cro = cro,
        addresses = listOf(
          ApiResponseSetupAddress(postcode = postcode, fullAddress = "abc street"),
          ApiResponseSetupAddress(postcode = randomPostcode(), fullAddress = "abc street"),
        ),
      )
      probationCreateEventAndResponseSetup(apiResponse)

      checkTelemetry(
        CPR_CANDIDATE_RECORD_SEARCH,
        mapOf(
          "SOURCE_SYSTEM" to DELIUS.name,
          "RECORD_COUNT" to "1",
          "UUID_COUNT" to "1",
          "CRN" to crn,
          "ABOVE_JOIN_THRESHOLD_COUNT" to "1",
          "ABOVE_FRACTURE_THRESHOLD_COUNT" to "0",
          "BELOW_FRACTURE_THRESHOLD_COUNT" to "0",
        ),
      )
      checkTelemetry(
        CPR_CANDIDATE_RECORD_FOUND_UUID,
        mapOf(
          "SOURCE_SYSTEM" to DELIUS.name,
          "CLUSTER_SIZE" to "1",
          "UUID" to existingPerson.personKey!!.personUUID.toString(),
        ),
      )
      checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))
      checkEventLogExist(crn, CPRLogEvents.CPR_RECORD_CREATED)

      existingPerson.personKey!!.assertClusterIsOfSize(2)
    }

    @Test
    fun `should handle missing data correctly`() {
      val crn = randomCrn()
      val addresses = listOf(
        ApiResponseSetupAddress(postcode = null, noFixedAbode = null, startDateTime = null, endDateTime = null, fullAddress = null),
      )
      probationCreateEventAndResponseSetup(ApiResponseSetup(crn = crn, pnc = null, addresses = addresses))
      val personEntity = awaitNotNull { personRepository.findByCrn(crn) }

      assertThat(personEntity.references.getPNCs()).isEmpty()
      assertThat(personEntity.addresses).hasSize(0)
    }

    @Test
    fun `should handle new offender details with an empty pnc`() {
      val crn = randomCrn()
      probationCreateEventAndResponseSetup(ApiResponseSetup(crn = crn, pnc = ""))

      val personEntity = awaitNotNull { personRepository.findByCrn(crn) }

      assertThat(personEntity.references.getPNCs()).isEmpty()

      checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))
      checkEventLogExist(crn, CPRLogEvents.CPR_RECORD_CREATED)
    }

    @Test
    fun `should retry on 500 error`() {
      val crn = randomCrn()
      stub5xxResponse(probationUrl(crn), "next request will succeed", "retry")
      probationCreateEventAndResponseSetup(
        ApiResponseSetup(crn = crn),
        scenario = "retry",
        currentScenarioState = "next request will succeed",
      )
      expectNoMessagesOnQueueOrDlq(probationEventsQueue)

      checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))
      checkEventLogExist(crn, CPRLogEvents.CPR_RECORD_CREATED)
    }

    @Test
    fun `multiple updates to single probation record are processed successfully, producing only 1 record and 1 create event`() {
      val crn = randomCrn()
      blitz(30, 15) {
        probationUpdateEventAndResponseSetup(ApiResponseSetup(crn = crn))
      }

      expectNoMessagesOnQueueOrDlq(probationEventsQueue)
      checkTelemetry(
        CPR_RECORD_CREATED,
        mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn),
      )
      checkTelemetry(
        CPR_RECORD_UPDATED,
        mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn),
        29,
      )
    }

    @Test
    fun `should deduplicate sentence dates`() {
      val crn = randomCrn()
      val sentenceDate = randomDate()

      val apiResponse = ApiResponseSetup(
        crn = crn,
        sentences = listOf(
          ApiResponseSetupSentences(sentenceDate),
          ApiResponseSetupSentences(sentenceDate),
          ApiResponseSetupSentences(sentenceDate),
        ),
      )

      probationCreateEventAndResponseSetup(apiResponse)

      val personEntity = awaitNotNull { personRepository.findByCrn(crn) }

      assertThat(personEntity.sentenceInfo).hasSize(1)
    }

    @Test
    fun `should update + persist + delete reference entities when updating`() {
      val crn = randomCrn()
      val pnc = randomLongPnc()
      val cro = randomCro()
      val niNumber = randomNationalInsuranceNumber()
      val passportNumber = randomDigit(10)
      val prevNomsNumber = randomPrisonNumber()
      val drivingLicenceNumber = randomDigit(10)

      probationCreateEventAndResponseSetup(ApiResponseSetup(crn = crn, pnc = pnc, cro = cro, nationalInsuranceNumber = niNumber))

      checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))

      val person = personRepository.findByCrn(crn)
      val pncEntity = person?.references?.getPncsFromReferences()?.first()
      val croEntity = person?.references?.getCrosFromReferences()?.first()

      val updatedCro = randomCro()
      probationUpdateEventAndResponseSetup(
        ApiResponseSetup(
          crn = crn,
          pnc = pnc,
          cro = updatedCro,
          nationalInsuranceNumber = null,
          additionalIdentifiers = listOf(
            ApiResponseSetupAdditionalIdentifier("PST", passportNumber),
            ApiResponseSetupAdditionalIdentifier("AI02", prevNomsNumber),
            ApiResponseSetupAdditionalIdentifier("DRL", drivingLicenceNumber),
          ),
        ),
      )

      checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))

      val updatedPerson = awaitNotNull { personRepository.findByCrn(crn) }

      assertThat(updatedPerson.references).hasSize(5)

      val updatedPncEntity = updatedPerson.references.getPncsFromReferences().first()
      assertThat(updatedPncEntity.identifierValue).isEqualTo(pnc)
      assertThat(updatedPncEntity.id).isEqualTo(pncEntity?.id)
      assertThat(updatedPncEntity.version).isEqualTo(pncEntity?.version)

      val updatedCroEntity = updatedPerson.references.getCrosFromReferences().first()
      assertThat(updatedCroEntity.identifierValue).isEqualTo(updatedCro)
      assertThat(updatedCroEntity.id).isNotEqualTo(croEntity?.id)

      assertThat(updatedPerson.references.getType(PASS).first()).isEqualTo(passportNumber)
      assertThat(updatedPerson.references.getType(NOMS).first()).isEqualTo(prevNomsNumber)
      assertThat(updatedPerson.references.getType(DL).first()).isEqualTo(drivingLicenceNumber)
    }

    @Test
    fun `should update + persist + delete sentence entities when updating`() {
      val crn = randomCrn()

      val sentenceDateOne = randomDate()
      val sentenceDateTwo = randomDate()

      val sentenceDates = listOf(ApiResponseSetupSentences(sentenceDateOne), ApiResponseSetupSentences(sentenceDateTwo))
      probationCreateEventAndResponseSetup(ApiResponseSetup(crn = crn, sentences = sentenceDates))

      checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))

      val person = personRepository.findByCrn(crn)
      val sentenceDateOneEntity = person?.sentenceInfo?.find { it.sentenceDate == sentenceDateOne }
      val sentenceDateTwoEntity = person?.sentenceInfo?.find { it.sentenceDate == sentenceDateTwo }

      val sentenceDateFour = randomDate()
      val updateSentenceDates =
        listOf(ApiResponseSetupSentences(sentenceDateOne), ApiResponseSetupSentences(sentenceDateFour))
      probationUpdateEventAndResponseSetup(ApiResponseSetup(crn = crn, sentences = updateSentenceDates))

      checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))

      val updatedPerson = awaitNotNull { personRepository.findByCrn(crn) }

      assertThat(updatedPerson.sentenceInfo).hasSize(2)

      val updatedSentenceDateOneEntity = updatedPerson.sentenceInfo.find { it.sentenceDate == sentenceDateOne }
      assertThat(updatedSentenceDateOneEntity?.id).isEqualTo(sentenceDateOneEntity?.id)
      assertThat(updatedSentenceDateOneEntity?.version).isEqualTo(sentenceDateOneEntity?.version)

      val updatedSentenceDateFourEntity = updatedPerson.sentenceInfo.find { it.sentenceDate == sentenceDateFour }
      assertThat(updatedSentenceDateFourEntity?.id).isNotEqualTo(sentenceDateTwoEntity?.id)
    }

    @Test
    fun `should update + persist + delete contact entities when updating`() {
      val crn = randomCrn()

      val homePhoneNumber = randomPhoneNumber()
      val mobilePhoneNumber = randomPhoneNumber()

      val contacts = listOf(ApiResponseSetupContact(ContactType.HOME, homePhoneNumber), ApiResponseSetupContact(ContactType.MOBILE, mobilePhoneNumber))
      probationCreateEventAndResponseSetup(ApiResponseSetup(crn = crn, contacts = contacts))

      checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))

      val person = personRepository.findByCrn(crn)
      val homePhoneNumberEntity = person?.contacts?.getHome()
      val mobilePhoneNumberEntity = person?.contacts?.getMobile()

      val email = randomEmail()
      val updateContacts = listOf(ApiResponseSetupContact(ContactType.HOME, homePhoneNumber), ApiResponseSetupContact(ContactType.EMAIL, email))
      probationUpdateEventAndResponseSetup(ApiResponseSetup(crn = crn, contacts = updateContacts))

      checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))

      val updatedPerson = awaitNotNull { personRepository.findByCrn(crn) }

      assertThat(updatedPerson.contacts).hasSize(2)

      val updatedHomePhoneNumberEntity = updatedPerson.contacts.getHome()
      assertThat(updatedHomePhoneNumberEntity?.id).isEqualTo(homePhoneNumberEntity?.id)
      assertThat(updatedHomePhoneNumberEntity?.version).isEqualTo(homePhoneNumberEntity?.version)

      val updatedEmailEntity = updatedPerson.contacts.getEmail()
      assertThat(updatedEmailEntity?.id).isNotEqualTo(mobilePhoneNumberEntity?.id)
    }

    @Test
    fun `should update references and not introduce duplicates when deprecated types already exist`() {
      val nino = randomNationalInsuranceNumber()
      val drivingLicenceNumberOne = randomDriverLicenseNumber()
      val drivingLicenceNumberTwo = randomDriverLicenseNumber()
      val passportNumber = randomDigit(10)
      val nomsNumber = randomDigit(10)

      val personDetails = createRandomProbationPersonDetails()
        .copy(
          references = listOf(
            Reference(identifierType = NATIONAL_INSURANCE_NUMBER, identifierValue = nino),
            Reference(identifierType = DRIVER_LICENSE_NUMBER, identifierValue = drivingLicenceNumberOne),
            Reference(identifierType = DRL, identifierValue = drivingLicenceNumberTwo),
            Reference(identifierType = PST, identifierValue = passportNumber),
            Reference(identifierType = AI02, identifierValue = nomsNumber),
          ),
        )
      createPersonWithNewKey(personDetails)

      probationUpdateEventAndResponseSetup(
        ApiResponseSetup(
          crn = personDetails.crn,
          nationalInsuranceNumber = nino,
          additionalIdentifiers = listOf(
            ApiResponseSetupAdditionalIdentifier("DRL", drivingLicenceNumberOne),
            ApiResponseSetupAdditionalIdentifier("DRL", drivingLicenceNumberTwo),
            ApiResponseSetupAdditionalIdentifier("PST", passportNumber),
            ApiResponseSetupAdditionalIdentifier("AI02", nomsNumber),
          ),
        ),
      )

      checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to personDetails.crn))

      val updatedPerson = awaitNotNull { personRepository.findByCrn(personDetails.crn!!) }

      assertThat(updatedPerson.references).hasSize(5)
      val updatedNinos = updatedPerson.references.getType(NINO)
      assertThat(updatedNinos.first()).isEqualTo(nino)

      val updatedDrivingLicenceNumbers = updatedPerson.references.getType(DL)
      assertThat(updatedDrivingLicenceNumbers).containsExactlyInAnyOrder(drivingLicenceNumberOne, drivingLicenceNumberTwo)

      val updatedPassportNumbers = updatedPerson.references.getType(PASS)
      assertThat(updatedPassportNumbers).containsExactlyInAnyOrder(passportNumber)

      val updatedNomsNumbers = updatedPerson.references.getType(NOMS)
      assertThat(updatedNomsNumbers).containsExactlyInAnyOrder(nomsNumber)
    }

    @Test
    fun `should update person for other update event types`() {
      listOf(
        PROBATION_PERSON_RECOVERED,
        PROBATION_ALIAS_CREATED,
        PROBATION_ALIAS_UPDATED,
        PROBATION_ALIAS_DELETED,
        PROBATION_REFERENCE_CREATED,
        PROBATION_REFERENCE_DELETED,
        PROBATION_REFERENCE_RECOVERED,
        PROBATION_SENTENCE_AMENDED,
        PROBATION_SENTENCE_CREATED,
        PROBATION_SENTENCE_DELETED,
        PROBATION_SENTENCE_MOVED,
        PROBATION_EQUALITY_MONITORING_UPDATED,
      ).forEach { eventType ->
        val entity = createPersonWithNewKey(createRandomProbationPersonDetails())
        val case = createRandomProbationCase(entity.crn)
        publishProbationPersonUpdateEventAndAssert(eventType, case, entity)
      }
    }
  }

  @Test
  fun `person match returns a match ID which does not exist in hmpps-person-record and a new UUID is created`() {
    val crn = randomCrn()
    stubPersonMatchUpsert()
    val matchIdWhichExistsInPersonMatchButNotInCPR = UUID.randomUUID().toString()
    val highConfidenceMatchWhichDoesNotExistInCPR = PersonMatchScore(matchIdWhichExistsInPersonMatchButNotInCPR, 0.99999F, 24F, candidateShouldJoin = true, candidateShouldFracture = false)
    stubPersonMatchScores(personMatchResponse = listOf(highConfidenceMatchWhichDoesNotExistInCPR))
    probationCreateEventAndResponseSetup(ApiResponseSetup(crn = crn))
    checkTelemetry(CPR_UUID_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))
  }

  @Test
  fun `should retry 404 from delius API until a successful response is returned`() {
    val crn = randomCrn()
    stubPersonMatchUpsert()
    stubPersonMatchScores()
    stubGetRequest(
      scenarioName = "retry-404",
      currentScenarioState = "Started",
      nextScenarioState = "second-404",
      url = probationUrl(crn),
      body = "",
      status = 404,
    )
    stubGetRequest(
      scenarioName = "retry-404",
      currentScenarioState = "second-404",
      nextScenarioState = "request-succeeded",
      url = probationUrl(crn),
      body = "",
      status = 404,
    )
    stubGetRequest(
      scenarioName = "retry-404",
      currentScenarioState = "request-succeeded",
      nextScenarioState = "request-succeeded",
      url = probationUrl(crn),
      body = probationCaseResponse(ApiResponseSetup(crn = crn)),
      status = 200,
    )

    publishProbationPersonCreatedEvent(crn)

    expectNoMessagesOnQueueOrDlq(probationEventsQueue)
    checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to crn))
    checkEventLogExist(crn, CPRLogEvents.CPR_RECORD_CREATED)
  }

  @Test
  fun `should put message on dlq when message processing fails`() {
    val crn = randomCrn()
    stub5xxResponse(probationUrl(crn), nextScenarioState = "request will fail", "failure")
    stub5xxResponse(probationUrl(crn), currentScenarioState = "request will fail", nextScenarioState = "request will fail", scenarioName = "failure")
    stub5xxResponse(probationUrl(crn), currentScenarioState = "request will fail", nextScenarioState = "request will fail", scenarioName = "failure")
    publishProbationPersonCreatedEvent(crn)
    expectOneMessageOnDlq(probationEventsQueue)
  }

  @Nested
  inner class EventLog {

    @Test
    fun `should save record details to event log on create`() {
      stubPersonMatchUpsert()
      stubPersonMatchScores()

      val crn = randomCrn()
      val firstName = randomName()
      val middleName = randomName()
      val lastName = randomName()
      val pnc = randomLongPnc()
      val cro = randomCro()
      val postcode = randomPostcode()
      val sentenceDate = randomDate()
      val aliasFirstName = randomName()
      val aliasLastName = randomName()
      val aliasDateOfBirth = randomDate()

      val apiResponse = ApiResponseSetup(
        crn = crn,
        pnc = pnc,
        firstName = firstName,
        middleName = middleName,
        lastName = lastName,
        cro = cro,
        addresses = listOf(
          ApiResponseSetupAddress(postcode = postcode, fullAddress = ""),
        ),
        aliases = listOf(ApiResponseSetupAlias(firstName = aliasFirstName, middleName = "", lastName = aliasLastName, dateOfBirth = aliasDateOfBirth)),
        sentences = listOf(ApiResponseSetupSentences(sentenceDate)),
      )
      probationCreateEventAndResponseSetup(apiResponse)
      val personEntity = personRepository.findByCrn(crn)!!
      checkEventLog(crn, CPRLogEvents.CPR_RECORD_CREATED) { eventLogs ->
        assertThat(eventLogs.size).isEqualTo(1)
        val createdLog = eventLogs.first()
        assertThat(createdLog.pncs).isEqualTo(listOf(pnc))
        assertThat(createdLog.cros).isEqualTo(listOf(cro))
        assertThat(createdLog.firstName).isEqualTo(firstName)
        assertThat(createdLog.middleNames).isEqualTo(middleName)
        assertThat(createdLog.lastName).isEqualTo(lastName)
        assertThat(createdLog.sourceSystem).isEqualTo(DELIUS)
        assertThat(createdLog.postcodes).isEqualTo(emptyList<String>())
        assertThat(createdLog.sentenceDates).isEqualTo(listOf(sentenceDate))
        assertThat(createdLog.firstNameAliases).isEqualTo(listOf(aliasFirstName))
        assertThat(createdLog.lastNameAliases).isEqualTo(listOf(aliasLastName))
        assertThat(createdLog.dateOfBirthAliases).isEqualTo(listOf(aliasDateOfBirth))
        assertThat(createdLog.uuidStatusType).isEqualTo(UUIDStatusType.ACTIVE)

        assertThat(createdLog.sourceSystemId).isEqualTo(crn)
        assertThat(createdLog.matchId).isEqualTo(personEntity.matchId)
        assertThat(createdLog.personUUID).isEqualTo(personEntity.personKey?.personUUID)
        assertThat(createdLog.dateOfBirth).isEqualTo(personEntity.getPrimaryName().dateOfBirth)

        assertThat(createdLog.postcodes.size).isEqualTo(0)
        assertThat(createdLog.recordMergedTo).isNull()
        assertThat(createdLog.eventTimestamp).isNotNull()
        assertThat(createdLog.overrideMarker).isNull()
        assertThat(createdLog.overrideScopes).isEmpty()
        assertThat(createdLog.statusReason).isNull()
      }
      checkEventLogExist(crn, CPRLogEvents.CPR_UUID_CREATED)
    }
  }

  private fun checkNationalities(
    nationalityEntities: List<NationalityEntity>,
    nationalities: List<String>,
  ) {
    assertThat(nationalityEntities.size).isEqualTo(nationalities.size)
    val actual = nationalityEntities.map { it.nationalityCode }
    val expected = nationalities.map { NationalityCode.fromProbationMapping(it) }
    assertThat(actual).containsAll(expected)
  }

  private fun publishProbationPersonUpdateEventAndAssert(
    eventType: String,
    probationCase: ProbationCase,
    personEntity: PersonEntity,
  ) {
    stubSingleProbationResponse(ApiResponseSetup.from(probationCase))
    publishDomainEvent(
      ProbationPersonUpdated(
        eventType = eventType,
        personReference = PersonReference(listOf(PersonIdentifier("CRN", personEntity.crn!!))),
      ),
    )

    checkTelemetry(CPR_RECORD_UPDATED, mapOf("SOURCE_SYSTEM" to "DELIUS", "CRN" to personEntity.crn))
    val actualPersonEntity = personRepository.findByCrn(personEntity.crn!!)!!
    assertThat(actualPersonEntity.getPrimaryName().firstName).isEqualTo(probationCase.name.firstName)
    assertThat(actualPersonEntity.getPrimaryName().middleNames).isEqualTo(probationCase.name.middleNames)
    assertThat(actualPersonEntity.getPrimaryName().lastName).isEqualTo(probationCase.name.lastName)
    assertThat(actualPersonEntity.religion!!.name).isEqualTo(probationCase.religion!!.value)
  }

  private fun List<ReferenceEntity>.getCrosFromReferences(): List<ReferenceEntity> = this.filter { it.identifierType == CRO }
  private fun List<ReferenceEntity>.getPncsFromReferences(): List<ReferenceEntity> = this.filter { it.identifierType == PNC }
}
