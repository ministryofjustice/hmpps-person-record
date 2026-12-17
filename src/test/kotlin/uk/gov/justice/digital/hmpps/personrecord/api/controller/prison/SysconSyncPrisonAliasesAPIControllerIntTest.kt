package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PERSON_RECORD_SYSCON_SYNC_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.NomisIdentifierId
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.PrisonIdentifier
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonAlias
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonIdentifiersRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.response.SysconAliasMapping
import uk.gov.justice.digital.hmpps.personrecord.config.WebTestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PrisonPseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PrisonPseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.model.person.Alias
import uk.gov.justice.digital.hmpps.personrecord.model.types.CountryCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.EthnicityCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType.ALIAS
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType.PRIMARY
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonAliasNameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonPseudonymSuffix
import uk.gov.justice.digital.hmpps.personrecord.model.types.SexCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.model.types.TitleCode
import uk.gov.justice.digital.hmpps.personrecord.service.eventlog.CPRLogEvents
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_RECORD_CREATED
import uk.gov.justice.digital.hmpps.personrecord.service.type.TelemetryEventType.CPR_UUID_CREATED
import uk.gov.justice.digital.hmpps.personrecord.test.randomDate
import uk.gov.justice.digital.hmpps.personrecord.test.randomLowerCaseString
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class SysconSyncPrisonAliasesAPIControllerIntTest(
  @Autowired private val pseudonymRepository: PseudonymRepository,
  @Autowired private val prisonPseudonymRepository: PrisonPseudonymRepository,
) : WebTestBase() {

  @Nested
  inner class GetAlias {

    @Nested
    inner class SuccessfulProcessing {

      @Test
      fun `should return the alias with null nomis offender id and no identifiers`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val prisonNumber = randomPrisonNumber()
        val request = prisonPseudonym().copy(
          identifiers = emptyList(),
          modifyDateTime = LocalDateTime.of(2024, 2, 2, 2, 0),
          modifyUserId = "modifyUserId",
        )
        val cprAliasId = sendPostRequestAsserted<SysconAliasMapping>(
          url = aliasesUrl(prisonNumber),
          roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
          expectedStatus = HttpStatus.CREATED,
          body = request,
        ).returnResult().responseBody!!.cprAliasId!!

        val responseBody = sendGetRequestAsserted<SyncPrisonAlias>(
          url = aliasUrl(prisonNumber, cprAliasId),
          roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
          expectedStatus = HttpStatus.OK,
        ).returnResult().responseBody!!

        assertThat(responseBody).isEqualTo(request.copy(nomisOffenderId = null, cprAliasId = cprAliasId))
      }

      @Test
      fun `should return isPrimary false and null prison fields for a non prison alias`() {
        val prisonNumber = randomPrisonNumber()
        val alias = createPersonWithNewKey(
          createRandomPrisonPersonDetails(prisonNumber),
          configure = addAliasToRecord(Alias(firstName = randomLowerCaseString(), lastName = randomLowerCaseString(), dateOfBirth = randomDate())),
        ).getAliases().first()
        alias.createDateTime = LocalDateTime.of(2020, 1, 1, 12, 0)
        alias.createUserId = "createUserId"
        pseudonymRepository.saveAndFlush(alias)

        val responseBody = sendGetRequestAsserted<SyncPrisonAlias>(
          url = aliasUrl(prisonNumber, alias.updateId.toString()),
          roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
          expectedStatus = HttpStatus.OK,
        ).returnResult().responseBody!!

        assertThat(responseBody.cprAliasId).isEqualTo(alias.updateId.toString())
        assertThat(responseBody.isPrimary).isFalse()
        assertThat(responseBody.firstName).isEqualTo(alias.firstName)
        assertThat(responseBody.lastName).isEqualTo(alias.lastName)
        assertThat(responseBody.suffix).isNull()
        assertThat(responseBody.nameType).isNull()
      }
    }

    @Nested
    inner class Validation {

      @Test
      fun `should return not found when the alias does not exist`() {
        val prisonNumber = randomPrisonNumber()
        val cprAliasId = randomCprAliasId()

        webTestClient.get()
          .uri(aliasUrl(prisonNumber, cprAliasId))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isNotFound
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Not found: Alias with $cprAliasId not found for person with $prisonNumber")
      }
    }

    @Nested
    inner class Auth {

      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(aliasUrl(randomPrisonNumber(), randomCprAliasId()))
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Forbidden: Access Denied")
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(aliasUrl(randomPrisonNumber(), randomCprAliasId()))
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }
  }

  @Nested
  inner class CreatePerson {

    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should create the person when the person does not exist and the alias is primary`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val prisonNumber = randomPrisonNumber()
        val request = prisonPseudonym().copy(identifiers = emptyList())

        val responseBody = sendPostRequestAsserted<SysconAliasMapping>(
          url = aliasesUrl(prisonNumber),
          roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
          expectedStatus = HttpStatus.CREATED,
          body = request,
        ).returnResult().responseBody!!

        val personEntity = personRepository.findByPrisonNumber(prisonNumber)!!
        val primaryPseudonym = personEntity.getPrimaryName()
        assertThat(responseBody.nomisOffenderId).isEqualTo(request.nomisOffenderId)
        assertThat(responseBody.cprAliasId).isEqualTo(primaryPseudonym.updateId.toString())
        assertThat(responseBody.identifierMappings).isEmpty()
        assertThat(personEntity.pseudonyms).hasSize(1)
        assertThat(personEntity.references).isEmpty()
        assertPseudonymMatches(request, primaryPseudonym)
      }

      @Test
      fun `should raise record created and uuid created telemetry when the person is created`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val prisonNumber = randomPrisonNumber()

        sendPostRequestAsserted<SysconAliasMapping>(
          url = aliasesUrl(prisonNumber),
          roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
          expectedStatus = HttpStatus.CREATED,
          body = prisonPseudonym().copy(identifiers = emptyList()),
        )

        val personEntity = personRepository.findByPrisonNumber(prisonNumber)!!
        checkTelemetry(CPR_RECORD_CREATED, mapOf("SOURCE_SYSTEM" to NOMIS.name, "PRISON_NUMBER" to prisonNumber))
        checkTelemetry(
          CPR_UUID_CREATED,
          mapOf("SOURCE_SYSTEM" to NOMIS.name, "PRISON_NUMBER" to prisonNumber, "UUID" to personEntity.personKey?.personUUID.toString()),
        )
        checkEventLogExist(prisonNumber, CPRLogEvents.CPR_RECORD_CREATED)
      }
    }

    @Nested
    inner class Validation {

      @Test
      fun `should return bad request when identifiers are provided`() {
        val prisonNumber = randomPrisonNumber()
        webTestClient.post()
          .uri(aliasesUrl(prisonNumber))
          .bodyValue(prisonPseudonym())
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isBadRequest
        assertThat(personRepository.findByPrisonNumber(prisonNumber)).isNull()
      }

      @Test
      fun `should return bad request when the alias is not primary and the person does not exist`() {
        val prisonNumber = randomPrisonNumber()
        webTestClient.post()
          .uri(aliasesUrl(prisonNumber))
          .bodyValue(prisonPseudonym().copy(isPrimary = false, identifiers = emptyList()))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isBadRequest
        assertThat(personRepository.findByPrisonNumber(prisonNumber)).isNull()
      }
    }
  }

  @Nested
  inner class CreateAlias {

    @Nested
    inner class SuccessfulProcessing {

      @Test
      fun `should add a non primary pseudonym to an existing person, leaving the primary pseudonym untouched`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val prisonNumber = randomPrisonNumber()
        val personEntity = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
        val originalPrimaryPseudonym = personEntity.getPrimaryName()
        val request = prisonPseudonym().copy(isPrimary = false, identifiers = emptyList())

        val responseBody = sendPostRequestAsserted<SysconAliasMapping>(
          url = aliasesUrl(prisonNumber),
          roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
          expectedStatus = HttpStatus.CREATED,
          body = request,
        ).returnResult().responseBody!!

        val updatedPersonEntity = personRepository.findByPrisonNumber(prisonNumber)!!
        assertThat(updatedPersonEntity.getPrimaryName().updateId).isEqualTo(originalPrimaryPseudonym.updateId) // The primary has not changed.

        assertThat(responseBody.nomisOffenderId).isEqualTo(request.nomisOffenderId)
        val created = updatedPersonEntity.pseudonyms.single { it.updateId.toString() == responseBody.cprAliasId }
        assertPseudonymMatches(request, created)
        assertPrisonPseudonymMatches(request, prisonPseudonymRepository.findByPseudonym(created))
      }

      @Test
      fun `should add a primary alias to an existing person and make the existing primary name an alias`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val prisonNumber = randomPrisonNumber()
        val personEntity = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
        val originalPrimaryPseudonym = personEntity.getPrimaryName()
        val request = prisonPseudonym().copy(isPrimary = true, identifiers = emptyList())

        val responseBody = sendPostRequestAsserted<SysconAliasMapping>(
          url = aliasesUrl(prisonNumber),
          roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
          expectedStatus = HttpStatus.CREATED,
          body = request,
        ).returnResult().responseBody!!

        val updatedPersonEntity = personRepository.findByPrisonNumber(prisonNumber)!!
        assertThat(updatedPersonEntity.getPrimaryName().updateId.toString()).isEqualTo(responseBody.cprAliasId)
        assertThat(updatedPersonEntity.pseudonyms.filter { it.nameType == PRIMARY }).hasSize(1)
        assertPseudonymMatches(request, updatedPersonEntity.getPrimaryName())
        assertThat(updatedPersonEntity.pseudonyms.single { it.updateId == originalPrimaryPseudonym.updateId }.nameType).isEqualTo(ALIAS)
      }
    }

    @Nested
    inner class Validation {

      @Test
      fun `should return bad request when body is missing`() {
        webTestClient.post()
          .uri(aliasesUrl(randomPrisonNumber()))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isBadRequest
      }

      @Test
      fun `should return bad request when identifiers are provided for an existing person`() {
        val prisonNumber = randomPrisonNumber()
        val existingPerson = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
        webTestClient.post()
          .uri(aliasesUrl(prisonNumber))
          .bodyValue(prisonPseudonym().copy(isPrimary = false))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isBadRequest
        assertThat(personRepository.findByPrisonNumber(prisonNumber)!!.pseudonyms).hasSize(existingPerson.pseudonyms.size)
      }

      @Test
      fun `should return bad request when nomis offender id is missing`() {
        webTestClient.post()
          .uri(aliasesUrl(randomPrisonNumber()))
          .bodyValue(prisonPseudonym().copy(nomisOffenderId = null, identifiers = emptyList()))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isBadRequest
      }
    }

    @Nested
    inner class Auth {

      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.post()
          .uri(aliasesUrl(randomPrisonNumber()))
          .bodyValue(prisonPseudonym())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Forbidden: Access Denied")
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.post()
          .uri(aliasesUrl(randomPrisonNumber()))
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }
  }

  @Nested
  inner class UpdateAlias {

    @Nested
    inner class SuccessfulProcessing {

      @Test
      fun `should update the alias fields only, leaving name type, create fields and identifiers untouched`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val prisonNumber = randomPrisonNumber()
        val personEntity = createPersonWithNewKey(
          createRandomPrisonPersonDetails(prisonNumber),
          configure = addAliasToRecord(Alias(firstName = randomLowerCaseString(), lastName = randomLowerCaseString(), dateOfBirth = randomDate())),
        )
        val alias = personEntity.getAliases().single()
        val primaryName = personEntity.getPrimaryName()
        val request = prisonPseudonym().copy(
          isPrimary = true,
          createDateTime = LocalDateTime.of(2001, 1, 1, 1, 0),
          createUserId = "newCreateUserId",
          modifyDateTime = LocalDateTime.of(2024, 2, 2, 2, 0),
          modifyUserId = "modifyUserId",
        )

        webTestClient.put()
          .uri(aliasUrl(prisonNumber, alias.updateId.toString()))
          .bodyValue(request)
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isNoContent

        val updated = pseudonymRepository.findByUpdateId(alias.updateId!!)!!
        assertThat(updated.nameType).isEqualTo(ALIAS)
        assertThat(updated.titleCode).isEqualTo(request.titleCode)
        assertThat(updated.firstName).isEqualTo(request.firstName)
        assertThat(updated.middleNames).isEqualTo(request.middleNames)
        assertThat(updated.lastName).isEqualTo(request.lastName)
        assertThat(updated.dateOfBirth).isEqualTo(request.dateOfBirth)
        assertThat(updated.sexCode).isEqualTo(request.sexCode)
        assertThat(updated.ethnicityCode).isEqualTo(request.ethnicity)
        assertThat(updated.birthplace).isEqualTo(request.birthPlace)
        assertThat(updated.birthCountryCode).isEqualTo(request.birthCountry)
        assertThat(updated.modifyDateTime).isEqualTo(request.modifyDateTime)
        assertThat(updated.modifyUserId).isEqualTo(request.modifyUserId)
        assertThat(updated.createDateTime).isEqualTo(alias.createDateTime)
        assertThat(updated.createUserId).isEqualTo(alias.createUserId)

        val prisonPseudonym = prisonPseudonymRepository.findByPseudonym(updated)
        assertThat(prisonPseudonym.suffix).isEqualTo(request.suffix)
        assertThat(prisonPseudonym.nameType).isEqualTo(request.nameType)

        val updatedPerson = personRepository.findByPrisonNumber(prisonNumber)!!
        assertThat(updatedPerson.getPrimaryName().updateId).isEqualTo(primaryName.updateId)
        assertThat(updatedPerson.getPrimaryName().ethnicityCode).isEqualTo(personEntity.getPrimaryName().ethnicityCode)
        assertThat(updatedPerson.references.filter { it.pseudonym?.id == alias.id }).isEmpty()
      }

      @Test
      fun `should update the person ethnicity when updating the primary name`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val prisonNumber = randomPrisonNumber()
        val personEntity = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
        val primaryName = personEntity.getPrimaryName()
        val request = prisonPseudonym().copy(isPrimary = false, ethnicity = EthnicityCode.W9)

        webTestClient.put()
          .uri(aliasUrl(prisonNumber, primaryName.updateId.toString()))
          .bodyValue(request)
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isNoContent

        val updatedPerson = personRepository.findByPrisonNumber(prisonNumber)!!
        assertThat(updatedPerson.getPrimaryName().updateId).isEqualTo(primaryName.updateId)
        assertThat(updatedPerson.getPrimaryName().lastName).isEqualTo(request.lastName)
        assertThat(updatedPerson.getPrimaryName().ethnicityCode).isEqualTo(EthnicityCode.W9)
      }
    }

    @Nested
    inner class Validation {

      @Test
      fun `should return bad request when body is missing`() {
        webTestClient.put()
          .uri(aliasUrl(randomPrisonNumber(), randomCprAliasId()))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isBadRequest
      }

      @Test
      fun `should return not found when the alias does not exist`() {
        val prisonNumber = randomPrisonNumber()
        val cprAliasId = randomCprAliasId()

        webTestClient.put()
          .uri(aliasUrl(prisonNumber, cprAliasId))
          .bodyValue(prisonPseudonym())
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isNotFound
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Not found: Alias with $cprAliasId not found for person with $prisonNumber")
      }
    }

    @Nested
    inner class Auth {

      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.put()
          .uri(aliasUrl(randomPrisonNumber(), randomCprAliasId()))
          .bodyValue(prisonPseudonym())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Forbidden: Access Denied")
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.put()
          .uri(aliasUrl(randomPrisonNumber(), randomCprAliasId()))
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }
  }

  @Nested
  inner class DeleteAlias {

    @Nested
    inner class SuccessfulProcessing {

      @Test
      fun `should delete the alias along with its identifiers and prison fields, leaving the primary name untouched`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val prisonNumber = randomPrisonNumber()
        val personEntity = createPersonWithNewKey(
          createRandomPrisonPersonDetails(prisonNumber),
          configure = addAliasToRecord(Alias(firstName = randomLowerCaseString(), lastName = randomLowerCaseString(), dateOfBirth = randomDate())),
        )
        val alias = personEntity.getAliases().single()
        val primaryName = personEntity.getPrimaryName()
        prisonPseudonymRepository.saveAndFlush(PrisonPseudonymEntity(pseudonym = alias, nameType = PrisonAliasNameType.CN, suffix = PrisonPseudonymSuffix.I))
        webTestClient.put()
          .uri("${aliasUrl(prisonNumber, alias.updateId.toString())}/identifiers")
          .bodyValue(SyncPrisonIdentifiersRequest(identifiers = prisonPseudonym().identifiers))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .is2xxSuccessful
        assertThat(personRepository.findByPrisonNumber(prisonNumber)!!.references.filter { it.pseudonym?.id == alias.id }).isNotEmpty()

        webTestClient.delete()
          .uri(aliasUrl(prisonNumber, alias.updateId.toString()))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isNoContent

        assertThat(pseudonymRepository.findByUpdateId(alias.updateId!!)).isNull()
        assertThat(prisonPseudonymRepository.findById(alias.id!!)).isEmpty()
        val updatedPerson = personRepository.findByPrisonNumber(prisonNumber)!!
        assertThat(updatedPerson.pseudonyms).hasSize(1)
        assertThat(updatedPerson.getPrimaryName().updateId).isEqualTo(primaryName.updateId)
        assertThat(updatedPerson.references.filter { it.pseudonym?.id == alias.id }).isEmpty()
      }
    }

    @Nested
    inner class Validation {

      @Test
      fun `should return bad request when deleting the primary alias`() {
        val prisonNumber = randomPrisonNumber()
        val primaryName = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber)).getPrimaryName()

        webTestClient.delete()
          .uri(aliasUrl(prisonNumber, primaryName.updateId.toString()))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isBadRequest
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Bad request: Cannot delete primary alias ${primaryName.updateId} for person with $prisonNumber")

        assertThat(pseudonymRepository.findByUpdateId(primaryName.updateId!!)).isNotNull()
      }

      @Test
      fun `should return bad request when deleting the last alias`() {
        val prisonNumber = randomPrisonNumber()
        val onlyName = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber).copy(aliases = emptyList())).getPrimaryName()
        onlyName.nameType = ALIAS
        pseudonymRepository.saveAndFlush(onlyName)

        webTestClient.delete()
          .uri(aliasUrl(prisonNumber, onlyName.updateId.toString()))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isBadRequest
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Bad request: Cannot delete last alias ${onlyName.updateId} for person with $prisonNumber")

        assertThat(pseudonymRepository.findByUpdateId(onlyName.updateId!!)).isNotNull()
      }

      @Test
      fun `should return not found when the alias does not exist`() {
        val prisonNumber = randomPrisonNumber()
        val cprAliasId = randomCprAliasId()

        webTestClient.delete()
          .uri(aliasUrl(prisonNumber, cprAliasId))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isNotFound
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Not found: Alias with $cprAliasId not found for person with $prisonNumber")
      }
    }

    @Nested
    inner class Auth {

      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.delete()
          .uri(aliasUrl(randomPrisonNumber(), randomCprAliasId()))
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Forbidden: Access Denied")
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.delete()
          .uri(aliasUrl(randomPrisonNumber(), randomCprAliasId()))
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }
  }

  @Nested
  inner class Delete {

    @Nested
    inner class SuccessfulProcessing {

      @Test
      fun `should delete the person and recluster the remaining records`() {
        val personToBeDeleted = createRandomPrisonPersonDetails()
        val cluster = createPersonKey()
          .addPerson(personToBeDeleted)
          .addPerson(createRandomPrisonPersonDetails())
        stubDeletePersonMatch()
        stubPersonMatchScores()

        webTestClient.delete()
          .uri(deleteUrl(personToBeDeleted.prisonNumber!!))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isNoContent

        awaitAssert {
          assertThat(personRepository.findByPrisonNumber(personToBeDeleted.prisonNumber!!)).isNull()
          assertThat(personKeyRepository.findByPersonUUID(cluster.personUUID)!!.personEntities).hasSize(1)
        }
      }
    }

    @Nested
    inner class Validation {

      @Test
      fun `should return not found when the person does not exist`() {
        val prisonNumber = randomPrisonNumber()
        webTestClient.delete()
          .uri(deleteUrl(prisonNumber))
          .authorised(roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE))
          .exchange()
          .expectStatus()
          .isNotFound
          .expectBody()
          .jsonPath("userMessage")
          .value<String> { assertThat(it).contains("Person '$prisonNumber' does not exist") }

        wiremock.verify(0, deleteRequestedFor(urlEqualTo("/person")))
      }
    }

    @Nested
    inner class Auth {

      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.delete()
          .uri(deleteUrl(randomPrisonNumber()))
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
          .expectBody()
          .jsonPath("userMessage")
          .isEqualTo("Forbidden: Access Denied")
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.delete()
          .uri(deleteUrl(randomPrisonNumber()))
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }
  }

  private fun prisonPseudonym() = SyncPrisonAlias(
    nomisOffenderId = 10000L,
    titleCode = TitleCode.MR,
    firstName = "firstName",
    middleNames = "middleName",
    lastName = "lastName",
    dateOfBirth = LocalDate.of(1990, 1, 1),
    sexCode = SexCode.M,
    isPrimary = true,
    birthPlace = "London",
    birthCountry = CountryCode.UKR,
    ethnicity = EthnicityCode.A1,
    createUserId = "createUserId",
    suffix = PrisonPseudonymSuffix.I,
    nameType = PrisonAliasNameType.CN,
    createDateTime = LocalDateTime.of(2020, 1, 1, 12, 0),
    identifiers = listOf(
      PrisonIdentifier(
        nomisIdentifierId = NomisIdentifierId(nomisOffenderId = 10000L, nomisSequence = 1),
        type = IdentifierType.PNC,
        value = "2000/1234567A",
        comment = "comment",
        verified = true,
        createDateTime = LocalDateTime.of(2021, 1, 1, 12, 0),
        createUserId = "createUserId",
      ),
    ),
  )

  private fun randomCprAliasId() = UUID.randomUUID().toString()

  private fun aliasesUrl(prisonNumber: String) = "/syscon-sync/person/$prisonNumber/alias"

  private fun aliasUrl(prisonNumber: String, cprAliasId: String) = "/syscon-sync/person/$prisonNumber/alias/$cprAliasId"

  private fun deleteUrl(prisonNumber: String) = "/syscon-sync/person/$prisonNumber"

  companion object {

    fun assertPrisonPseudonymMatches(request: SyncPrisonAlias, entity: PrisonPseudonymEntity) {
      assertThat(entity.suffix).isEqualTo(request.suffix)
      assertThat(entity.nameType).isEqualTo(request.nameType)
    }

    fun assertPseudonymMatches(request: SyncPrisonAlias, entity: PseudonymEntity) {
      assertThat(entity.nameType).isEqualTo(if (request.isPrimary) PRIMARY else ALIAS)
      assertThat(entity.titleCode).isEqualTo(request.titleCode)
      assertThat(entity.firstName).isEqualTo(request.firstName)
      assertThat(entity.middleNames).isEqualTo(request.middleNames)
      assertThat(entity.lastName).isEqualTo(request.lastName)
      assertThat(entity.dateOfBirth).isEqualTo(request.dateOfBirth)
      assertThat(entity.sexCode).isEqualTo(request.sexCode)
      assertThat(entity.ethnicityCode).isEqualTo(request.ethnicity)
      assertThat(entity.birthplace).isEqualTo(request.birthPlace)
      assertThat(entity.birthCountryCode).isEqualTo(request.birthCountry)
      assertThat(entity.createDateTime).isEqualTo(request.createDateTime)
      assertThat(entity.createUserId).isEqualTo(request.createUserId)
      assertThat(entity.modifyDateTime).isEqualTo(request.modifyDateTime)
      assertThat(entity.modifyUserId).isEqualTo(request.modifyUserId)
    }
  }
}
