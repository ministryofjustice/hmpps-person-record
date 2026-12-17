package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus.BAD_REQUEST
import org.springframework.http.HttpStatus.CREATED
import org.springframework.http.HttpStatus.FORBIDDEN
import org.springframework.http.HttpStatus.NOT_FOUND
import org.springframework.http.HttpStatus.NO_CONTENT
import org.springframework.http.HttpStatus.OK
import org.springframework.http.HttpStatus.UNAUTHORIZED
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.API_READ_ONLY
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PRISON_API_READ_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierCreateRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierCreateResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierUpdateRequest
import uk.gov.justice.digital.hmpps.personrecord.config.WebTestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.ReferenceRepository
import uk.gov.justice.digital.hmpps.personrecord.model.identifiers.CROIdentifier
import uk.gov.justice.digital.hmpps.personrecord.model.identifiers.PNCIdentifier
import uk.gov.justice.digital.hmpps.personrecord.model.person.Alias
import uk.gov.justice.digital.hmpps.personrecord.model.person.Reference
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.CRO
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.OTHR
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PNC
import uk.gov.justice.digital.hmpps.personrecord.test.randomCro
import uk.gov.justice.digital.hmpps.personrecord.test.randomDate
import uk.gov.justice.digital.hmpps.personrecord.test.randomLongPnc
import uk.gov.justice.digital.hmpps.personrecord.test.randomLowerCaseString
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomShortPnc
import java.time.LocalDateTime
import java.util.UUID

class PrisonAPIIdentifiersControllerIntTest(
  @Autowired private val referenceRepository: ReferenceRepository,
) : WebTestBase() {

  @Nested
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  @DisplayName("GET /person/prison/{prisonNumber}/identifiers")
  inner class GetIdentifiersByPrisonNumber {

    private val prisonNumber = randomPrisonNumber()
    private lateinit var primaryName: PseudonymEntity
    private lateinit var alias: PseudonymEntity
    private lateinit var primaryIdentifier: ReferenceEntity
    private lateinit var aliasIdentifier: ReferenceEntity

    @BeforeAll
    fun beforeAll() {
      val person = createPersonWithNewKey(
        createRandomPrisonPersonDetails(prisonNumber),
        configure = addAliasToRecord(Alias(firstName = randomLowerCaseString(), lastName = randomLowerCaseString(), dateOfBirth = randomDate())),
      )
      primaryName = person.getPrimaryName()
      alias = person.getAliases().first()
      primaryIdentifier = referenceRepository.saveAndFlush(
        ReferenceEntity(
          person = person,
          pseudonym = primaryName,
          identifierType = PNC,
          identifierValue = "2000/1234567A",
          comment = "Primary comment",
          isVerified = true,
          createDateTime = LocalDateTime.of(2022, 3, 3, 14, 0),
          createUserId = "primaryCreateUser",
          modifyDateTime = LocalDateTime.of(2023, 4, 4, 15, 0),
          modifyUserId = "primaryModifyUser",
        ),
      )
      aliasIdentifier = referenceRepository.saveAndFlush(
        ReferenceEntity(
          person = person,
          pseudonym = alias,
          identifierType = OTHR,
          identifierValue = "ALIAS-123",
          isVerified = false,
          createDateTime = LocalDateTime.of(2022, 5, 5, 10, 0),
          createUserId = "aliasCreateUser",
        ),
      )
    }

    private val expectedPrimary by lazy {
      PrisonIdentifierResponse(
        cprAliasId = primaryName.updateId.toString(),
        cprIdentifierId = primaryIdentifier.updateId.toString(),
        type = PNC,
        value = "2000/1234567A",
        prisonNumber = prisonNumber,
        comment = "Primary comment",
        verified = true,
        createDateTime = LocalDateTime.of(2022, 3, 3, 14, 0),
        createUserId = "primaryCreateUser",
        modifyDateTime = LocalDateTime.of(2023, 4, 4, 15, 0),
        modifyUserId = "primaryModifyUser",
      )
    }

    private val expectedAlias by lazy {
      PrisonIdentifierResponse(
        cprAliasId = alias.updateId.toString(),
        cprIdentifierId = aliasIdentifier.updateId.toString(),
        type = OTHR,
        value = "ALIAS-123",
        prisonNumber = prisonNumber,
        verified = false,
        createDateTime = LocalDateTime.of(2022, 5, 5, 10, 0),
        createUserId = "aliasCreateUser",
      )
    }

    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return only primary name identifiers by default`() {
        val response = sendGetRequestAsserted<List<PrisonIdentifierResponse>>(
          url = identifiersUrl(prisonNumber),
          roles = listOf(API_READ_ONLY),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response).containsExactly(expectedPrimary)
      }

      @Test
      fun `should return only primary name identifiers when includeAliases is false`() {
        val response = sendGetRequestAsserted<List<PrisonIdentifierResponse>>(
          url = "${identifiersUrl(prisonNumber)}?includeAliases=false",
          roles = listOf(API_READ_ONLY),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response).containsExactly(expectedPrimary)
      }

      @Test
      fun `should return primary name and alias identifiers when includeAliases is true`() {
        val response = sendGetRequestAsserted<List<PrisonIdentifierResponse>>(
          url = "${identifiersUrl(prisonNumber)}?includeAliases=true",
          roles = listOf(API_READ_ONLY),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response).containsExactly(expectedPrimary, expectedAlias)
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return not found when the prison number does not exist`() {
        val unknownPrisonNumber = randomPrisonNumber()
        val response = sendGetRequestAsserted<String>(
          url = identifiersUrl(unknownPrisonNumber),
          roles = listOf(API_READ_ONLY),
          expectedStatus = NOT_FOUND,
        ).returnResult().responseBody!!
        assertThat(response).contains("Person with $unknownPrisonNumber not found")
      }
    }

    @Nested
    inner class Auth {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        sendGetRequestAsserted<String>(
          url = identifiersUrl(randomPrisonNumber()),
          roles = listOf("UNSUPPORTED-ROLE"),
          expectedStatus = FORBIDDEN,
        )
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        sendGetRequestAsserted<Unit>(
          url = identifiersUrl(randomPrisonNumber()),
          roles = emptyList(),
          expectedStatus = UNAUTHORIZED,
          sendAuthorised = false,
        )
      }
    }
  }

  @Nested
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  @DisplayName("GET /person/prison/{prisonNumber}/aliases/identifiers/{cprIdentifierId}")
  inner class GetAliasIdentifierByPrisonNumber {

    private val prisonNumber = randomPrisonNumber()
    private lateinit var alias: PseudonymEntity
    private lateinit var identifier: ReferenceEntity
    private lateinit var personLevelIdentifier: ReferenceEntity

    @BeforeAll
    fun beforeAll() {
      val person = createPersonWithNewKey(
        createRandomPrisonPersonDetails(prisonNumber),
        configure = addAliasToRecord(Alias(firstName = randomLowerCaseString(), lastName = randomLowerCaseString(), dateOfBirth = randomDate())),
      )
      alias = person.getAliases().first()
      identifier = referenceRepository.saveAndFlush(
        ReferenceEntity(
          person = person,
          pseudonym = alias,
          identifierType = PNC,
          identifierValue = "2000/1234567A",
          comment = "Some comment",
          isVerified = true,
          createDateTime = LocalDateTime.of(2022, 3, 3, 14, 0),
          createUserId = "identifierCreateUser",
          modifyDateTime = LocalDateTime.of(2023, 4, 4, 15, 0),
          modifyUserId = "identifierModifyUser",
        ),
      )
      personLevelIdentifier = referenceRepository.saveAndFlush(
        ReferenceEntity(
          person = person,
          identifierType = PNC,
          identifierValue = "2001/7654321B",
          createDateTime = LocalDateTime.of(2022, 3, 3, 14, 0),
          createUserId = "identifierCreateUser",
        ),
      )
    }

    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return the alias identifier with all fields`() {
        val response = sendGetRequestAsserted<PrisonIdentifierResponse>(
          url = aliasIdentifierUrl(prisonNumber, identifier.updateId.toString()),
          roles = listOf(API_READ_ONLY),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response).isEqualTo(
          PrisonIdentifierResponse(
            cprAliasId = alias.updateId.toString(),
            cprIdentifierId = identifier.updateId.toString(),
            type = PNC,
            value = "2000/1234567A",
            prisonNumber = prisonNumber,
            comment = "Some comment",
            verified = true,
            createDateTime = LocalDateTime.of(2022, 3, 3, 14, 0),
            createUserId = "identifierCreateUser",
            modifyDateTime = LocalDateTime.of(2023, 4, 4, 15, 0),
            modifyUserId = "identifierModifyUser",
          ),
        )
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return not found when the identifier does not exist`() {
        val cprIdentifierId = UUID.randomUUID().toString()
        val response = sendGetRequestAsserted<String>(
          url = aliasIdentifierUrl(prisonNumber, cprIdentifierId),
          roles = listOf(API_READ_ONLY),
          expectedStatus = NOT_FOUND,
        ).returnResult().responseBody!!
        assertThat(response).contains("Identifier with $cprIdentifierId not found for person with $prisonNumber")
      }

      @Test
      fun `should return not found when the identifier is not linked to an alias`() {
        sendGetRequestAsserted<String>(
          url = aliasIdentifierUrl(prisonNumber, personLevelIdentifier.updateId.toString()),
          roles = listOf(API_READ_ONLY),
          expectedStatus = NOT_FOUND,
        )
      }
    }

    @Nested
    inner class Auth {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        sendGetRequestAsserted<String>(
          url = aliasIdentifierUrl(randomPrisonNumber()),
          roles = listOf("UNSUPPORTED-ROLE"),
          expectedStatus = FORBIDDEN,
        )
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        sendGetRequestAsserted<Unit>(
          url = aliasIdentifierUrl(randomPrisonNumber()),
          roles = emptyList(),
          expectedStatus = UNAUTHORIZED,
          sendAuthorised = false,
        )
      }
    }
  }

  @Nested
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  @DisplayName("PUT /person/prison/{prisonNumber}/aliases/identifiers/{cprIdentifierId}")
  inner class UpdateAliasIdentifierByPrisonNumber {

    private val prisonNumber = randomPrisonNumber()
    private lateinit var person: PersonEntity
    private lateinit var alias: PseudonymEntity

    @BeforeAll
    fun beforeAll() {
      person = createPersonWithNewKey(
        createRandomPrisonPersonDetails(prisonNumber),
        configure = addAliasToRecord(Alias(firstName = randomLowerCaseString(), lastName = randomLowerCaseString(), dateOfBirth = randomDate())),
      )
      alias = person.getAliases().first()
    }

    private fun createAliasIdentifier(type: IdentifierType = PNC, value: String = PNCIdentifier.from(randomLongPnc()).pncId) = referenceRepository.saveAndFlush(
      ReferenceEntity(
        person = person,
        pseudonym = alias,
        identifierType = type,
        identifierValue = value,
        comment = "Old comment",
        isVerified = false,
        createDateTime = LocalDateTime.of(2022, 3, 3, 14, 0),
        createUserId = "identifierCreateUser",
      ),
    )

    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should update the alias identifier`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val identifier = createAliasIdentifier()
        val newPnc = randomLongPnc()

        sendPutRequestAsserted<Unit>(
          url = aliasIdentifierUrl(prisonNumber, identifier.updateId.toString()),
          body = PrisonIdentifierUpdateRequest(identifier = newPnc, comment = "New comment", verified = true, userId = "updateUser"),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NO_CONTENT,
        )

        val updated = referenceRepository.findByUpdateId(identifier.updateId!!)!!
        assertThat(updated.identifierValue).isEqualTo(PNCIdentifier.from(newPnc).pncId)
        assertThat(updated.comment).isEqualTo("New comment")
        assertThat(updated.isVerified).isTrue()
        assertThat(updated.modifyUserId).isEqualTo("updateUser")
        assertThat(updated.modifyDateTime).isNotNull()
        assertThat(updated.createUserId).isEqualTo("identifierCreateUser")
        assertThat(updated.createDateTime).isEqualTo(LocalDateTime.of(2022, 3, 3, 14, 0))
      }

      @Test
      fun `should update a CRO alias identifier`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val identifier = createAliasIdentifier(type = CRO, value = CROIdentifier.from(randomCro()).croId)
        val newCro = randomCro()

        sendPutRequestAsserted<Unit>(
          url = aliasIdentifierUrl(prisonNumber, identifier.updateId.toString()),
          body = PrisonIdentifierUpdateRequest(identifier = newCro, userId = "updateUser"),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NO_CONTENT,
        )

        val updated = referenceRepository.findByUpdateId(identifier.updateId!!)!!
        assertThat(updated.identifierValue).isEqualTo(CROIdentifier.from(newCro).croId)
        assertThat(updated.comment).isNull()
        assertThat(updated.isVerified).isFalse()
      }

      @Test
      fun `should accept a short form PNC`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val identifier = createAliasIdentifier()
        val newPnc = randomShortPnc()

        sendPutRequestAsserted<Unit>(
          url = aliasIdentifierUrl(prisonNumber, identifier.updateId.toString()),
          body = validUpdateRequest().copy(identifier = newPnc),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NO_CONTENT,
        )

        assertThat(referenceRepository.findByUpdateId(identifier.updateId!!)!!.identifierValue).isEqualTo(PNCIdentifier.from(newPnc).pncId)
      }

      @Test
      fun `should trim whitespace from request strings`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val identifier = createAliasIdentifier()
        val newPnc = randomLongPnc()

        sendPutRequestAsserted<Unit>(
          url = aliasIdentifierUrl(prisonNumber, identifier.updateId.toString()),
          body = PrisonIdentifierUpdateRequest(identifier = "  $newPnc ", comment = " New comment\t", userId = " updateUser "),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NO_CONTENT,
        )

        val updated = referenceRepository.findByUpdateId(identifier.updateId!!)!!
        assertThat(updated.identifierValue).isEqualTo(PNCIdentifier.from(newPnc).pncId)
        assertThat(updated.comment).isEqualTo("New comment")
        assertThat(updated.modifyUserId).isEqualTo("updateUser")
      }
    }

    @Nested
    inner class NotFound {
      @Test
      fun `should return not found when the identifier does not exist`() {
        val cprIdentifierId = UUID.randomUUID().toString()
        val response = sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(prisonNumber, cprIdentifierId),
          body = validUpdateRequest(),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NOT_FOUND,
        ).returnResult().responseBody!!
        assertThat(response).contains("Identifier with $cprIdentifierId not found for person with $prisonNumber")
      }

      @Test
      fun `should return not found when the identifier is not linked to an alias`() {
        val personLevelIdentifier = referenceRepository.saveAndFlush(
          ReferenceEntity(person = person, identifierType = PNC, identifierValue = PNCIdentifier.from(randomLongPnc()).pncId),
        )
        sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(prisonNumber, personLevelIdentifier.updateId.toString()),
          body = validUpdateRequest(),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NOT_FOUND,
        )
      }

      @Test
      fun `should return not found when the identifier belongs to a different prisoner`() {
        val identifier = createAliasIdentifier()
        sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(randomPrisonNumber(), identifier.updateId.toString()),
          body = validUpdateRequest(),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NOT_FOUND,
        )
      }
    }

    @Nested
    inner class BusinessValidation {
      @Test
      fun `should return bad request when PNC is invalid`() {
        val identifier = createAliasIdentifier()
        val response = sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(prisonNumber, identifier.updateId.toString()),
          body = validUpdateRequest().copy(identifier = "1231/XX/121"),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        ).returnResult().responseBody!!
        assertThat(response).contains("Invalid PNC supplied")
      }

      @Test
      fun `should return bad request when CRO is invalid`() {
        val identifier = createAliasIdentifier(type = CRO, value = CROIdentifier.from(randomCro()).croId)
        sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(prisonNumber, identifier.updateId.toString()),
          body = validUpdateRequest().copy(identifier = "not a cro"),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }

      @Test
      fun `should return bad request when the prisoner already has the identifier`() {
        val existingPnc = randomLongPnc()
        createAliasIdentifier(value = PNCIdentifier.from(existingPnc).pncId)
        val identifier = createAliasIdentifier()
        val response = sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(prisonNumber, identifier.updateId.toString()),
          body = validUpdateRequest().copy(identifier = existingPnc),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        ).returnResult().responseBody!!
        assertThat(response).contains("Identifier PNC ${PNCIdentifier.from(existingPnc).pncId} already exists for prisoner $prisonNumber")
      }

      @Test
      fun `should allow updating an identifier to its existing value`() {
        val identifier = createAliasIdentifier()
        sendPutRequestAsserted<Unit>(
          url = aliasIdentifierUrl(prisonNumber, identifier.updateId.toString()),
          body = validUpdateRequest().copy(identifier = identifier.identifierValue!!),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NO_CONTENT,
        )
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return bad request when identifier is blank`() {
        sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(randomPrisonNumber()),
          body = validUpdateRequest().copy(identifier = ""),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }

      @Test
      fun `should return bad request when identifier is only whitespace`() {
        sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(randomPrisonNumber()),
          body = validUpdateRequest().copy(identifier = "   "),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }

      @Test
      fun `should return bad request when userId is missing`() {
        sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(randomPrisonNumber()),
          body = mapOf("identifier" to "1231/XX/121"),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }
    }

    @Nested
    inner class Auth {
      @Test
      fun `should return Access Denied 403 when role is read only`() {
        sendPutRequestAsserted<String>(
          url = aliasIdentifierUrl(randomPrisonNumber()),
          body = validUpdateRequest(),
          roles = listOf(API_READ_ONLY),
          expectedStatus = FORBIDDEN,
        )
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        sendPutRequestAsserted<Unit>(
          url = aliasIdentifierUrl(randomPrisonNumber()),
          body = validUpdateRequest(),
          roles = emptyList(),
          expectedStatus = UNAUTHORIZED,
          sendAuthorised = false,
        )
      }
    }
  }

  @Nested
  @DisplayName("POST /person/prison/{prisonNumber}/identifiers")
  inner class CreateIdentifiersByPrisonNumber {

    @Nested
    inner class SuccessfulProcessing {

      @BeforeEach
      fun beforeEach() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
      }

      @Test
      fun `should create the identifiers on the primary name and return their ids`() {
        val prisonNumber = randomPrisonNumber()
        createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
        val shortPnc = randomShortPnc()
        val cro = randomCro()
        val requests = listOf(
          validCreateRequest().copy(identifier = shortPnc),
          validCreateRequest().copy(identifierType = CRO, identifier = cro, comment = null, verified = null, userId = "OTHER"),
          validCreateRequest().copy(identifierType = OTHR, identifier = "not validated"),
        )
        val expectedValues = listOf(PNCIdentifier.from(shortPnc).pncId, cro, "not validated")

        val response = sendPostRequestAsserted<List<PrisonIdentifierCreateResponse>>(
          url = identifiersUrl(prisonNumber),
          body = requests,
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = CREATED,
        ).returnResult().responseBody!!

        assertThat(response).hasSize(3)
        val referenceEntities = response.map { referenceRepository.findByUpdateId(UUID.fromString(it.cprIdentifierId))!! }
        val primaryNameId = personRepository.findByPrisonNumber(prisonNumber)!!.getPrimaryName().id
        assertThat(referenceEntities).allSatisfy {
          assertThat(it.person?.prisonNumber).isEqualTo(prisonNumber)
          assertThat(it.pseudonym?.id).isEqualTo(primaryNameId)
          assertThat(it.createDateTime).isNotNull()
        }
        assertThat(expectedValues[0]).isNotEqualTo(shortPnc)
        assertThat(referenceEntities.map { it.identifierValue }).containsExactlyElementsOf(expectedValues)
        requests.zip(referenceEntities).forEach { (request, entity) ->
          assertThat(entity.identifierType).isEqualTo(request.identifierType)
          assertThat(entity.comment).isEqualTo(request.comment)
          assertThat(entity.isVerified).isEqualTo(request.verified)
          assertThat(entity.createUserId).isEqualTo(request.userId)
        }
      }

      @Test
      fun `should trim whitespace from request strings`() {
        val prisonNumber = randomPrisonNumber()
        createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
        val pnc = randomLongPnc()
        val requests = listOf(
          validCreateRequest().copy(identifier = " $pnc  ", comment = " padded comment ", userId = " USER "),
          validCreateRequest().copy(identifierType = OTHR, identifier = "\tpadded other\n"),
        )

        val response = sendPostRequestAsserted<List<PrisonIdentifierCreateResponse>>(
          url = identifiersUrl(prisonNumber),
          body = requests,
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = CREATED,
        ).returnResult().responseBody!!

        val referenceEntities = response.map { referenceRepository.findByUpdateId(UUID.fromString(it.cprIdentifierId))!! }
        assertThat(referenceEntities.map { it.identifierValue }).containsExactly(PNCIdentifier.from(pnc).pncId, "padded other")
        assertThat(referenceEntities[0].comment).isEqualTo("padded comment")
        assertThat(referenceEntities[0].createUserId).isEqualTo("USER")
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return not found when the prison number does not exist`() {
        val prisonNumber = randomPrisonNumber()
        val response = sendPostRequestAsserted<String>(
          url = identifiersUrl(prisonNumber),
          body = listOf(validCreateRequest()),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NOT_FOUND,
        ).returnResult().responseBody!!
        assertThat(response).contains("Person with $prisonNumber not found")
      }

      @Test
      fun `should return bad request when PNC is invalid`() {
        val response = sendPostRequestAsserted<String>(
          url = identifiersUrl(randomPrisonNumber()),
          body = listOf(validCreateRequest(), validCreateRequest().copy(identifier = "1231/XX/121")),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        ).returnResult().responseBody!!
        assertThat(response).contains("Invalid PNC supplied")
      }

      @Test
      fun `should return bad request when CRO is invalid`() {
        val response = sendPostRequestAsserted<String>(
          url = identifiersUrl(randomPrisonNumber()),
          body = listOf(validCreateRequest().copy(identifierType = CRO, identifier = "123456/08X")),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        ).returnResult().responseBody!!
        assertThat(response).contains("Invalid CRO supplied")
      }

      @Test
      fun `should return bad request when the PNC already exists for the prisoner`() {
        val prisonNumber = randomPrisonNumber()
        val existingPnc = createPersonWithNewKey(
          createRandomPrisonPersonDetails(prisonNumber).copy(
            references = listOf(
              Reference(PNC, randomLongPnc()),
            ),
          ),
        ).getPnc()!!

        val response = sendPostRequestAsserted<String>(
          url = identifiersUrl(prisonNumber),
          body = listOf(validCreateRequest().copy(identifier = existingPnc)),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        ).returnResult().responseBody!!
        assertThat(response).contains("Identifier PNC $existingPnc already exists for prisoner $prisonNumber")
      }

      @Test
      fun `should return bad request when another identifier type already exists for the prisoner`() {
        val prisonNumber = randomPrisonNumber()
        val existingCro = createPersonWithNewKey(
          createRandomPrisonPersonDetails(prisonNumber).copy(
            references = listOf(
              Reference(CRO, randomCro()),
            ),
          ),
        ).getCro()!!

        val response = sendPostRequestAsserted<String>(
          url = identifiersUrl(prisonNumber),
          body = listOf(validCreateRequest().copy(identifierType = CRO, identifier = existingCro)),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        ).returnResult().responseBody!!
        assertThat(response).contains("Identifier CRO $existingCro already exists for prisoner $prisonNumber")
      }

      @Test
      fun `should return bad request when the same identifier is duplicated in the request`() {
        val prisonNumber = randomPrisonNumber()
        createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
        val shortPnc = randomShortPnc()
        val canonicalPnc = PNCIdentifier.from(shortPnc).pncId

        val response = sendPostRequestAsserted<String>(
          url = identifiersUrl(prisonNumber),
          body = listOf(
            validCreateRequest().copy(identifier = shortPnc),
            validCreateRequest().copy(identifier = canonicalPnc),
          ),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        ).returnResult().responseBody!!
        assertThat(response).contains("Identifier PNC $canonicalPnc is duplicated in the request")
        assertThat(personRepository.findByPrisonNumber(prisonNumber)!!.references.map { it.identifierValue }).doesNotContain(canonicalPnc)
      }

      @Test
      fun `should return bad request when an identifier is blank`() {
        val response = sendPostRequestAsserted<String>(
          url = identifiersUrl(randomPrisonNumber()),
          body = listOf(validCreateRequest(), validCreateRequest().copy(identifierType = OTHR, identifier = "")),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        ).returnResult().responseBody!!
        assertThat(response).contains("Validation failure: identifier: must not be blank")
      }

      @Test
      fun `should return bad request when identifier type is invalid`() {
        sendPostRequestAsserted<String>(
          url = identifiersUrl(randomPrisonNumber()),
          body = listOf(mapOf("identifierType" to "NOT_A_TYPE", "identifier" to "1231/XX/121", "userId" to "TEST")),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }
    }

    @Nested
    inner class Auth {
      @Test
      fun `should return Access Denied 403 when role is read only`() {
        sendPostRequestAsserted<String>(
          url = identifiersUrl(randomPrisonNumber()),
          body = listOf(validCreateRequest()),
          roles = listOf(API_READ_ONLY),
          expectedStatus = FORBIDDEN,
        )
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        sendPostRequestAsserted<Unit>(
          url = identifiersUrl(randomPrisonNumber()),
          body = listOf(validCreateRequest()),
          roles = emptyList(),
          expectedStatus = UNAUTHORIZED,
          sendAuthorised = false,
        )
      }
    }
  }

  private fun identifiersUrl(prisonNumber: String) = "/person/prison/$prisonNumber/identifiers"

  private fun aliasIdentifierUrl(prisonNumber: String, cprIdentifierId: String = UUID.randomUUID().toString()) = "/person/prison/$prisonNumber/aliases/identifiers/$cprIdentifierId"

  private fun validCreateRequest() = PrisonIdentifierCreateRequest(
    identifierType = PNC,
    identifier = randomLongPnc(),
    comment = "Important info",
    verified = true,
    userId = "TEST",
  )

  private fun validUpdateRequest() = PrisonIdentifierUpdateRequest(
    identifier = "1231/XX/121",
    comment = "Important info",
    verified = true,
    userId = "TEST",
  )
}
