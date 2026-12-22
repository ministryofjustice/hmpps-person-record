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
import org.springframework.http.HttpStatus.OK
import org.springframework.http.HttpStatus.UNAUTHORIZED
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.API_READ_ONLY
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PRISON_API_READ_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalEthnicity
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalSex
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalTitle
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasCreateRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasUpdateRequest
import uk.gov.justice.digital.hmpps.personrecord.config.WebTestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PrisonPseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PrisonPseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.ReferenceRepository
import uk.gov.justice.digital.hmpps.personrecord.model.person.Alias
import uk.gov.justice.digital.hmpps.personrecord.model.types.CountryCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.EthnicityCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonAliasNameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonPseudonymSuffix
import uk.gov.justice.digital.hmpps.personrecord.model.types.SexCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.TitleCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomDate
import uk.gov.justice.digital.hmpps.personrecord.test.randomLowerCaseString
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class PrisonAPIAliasesControllerIntTest(
  @Autowired private val pseudonymRepository: PseudonymRepository,
  @Autowired private val prisonPseudonymRepository: PrisonPseudonymRepository,
  @Autowired private val referenceRepository: ReferenceRepository,
) : WebTestBase() {

  @Nested
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  @DisplayName("GET /person/prison/{prisonNumber}/aliases")
  inner class GetAliasesByPrisonNumber {

    private val prisonNumber = randomPrisonNumber()
    private lateinit var primaryName: PseudonymEntity
    private lateinit var alias: PseudonymEntity

    @BeforeAll
    fun beforeAll() {
      val person = createPersonWithNewKey(
        createRandomPrisonPersonDetails(prisonNumber),
      )
      primaryName = person.getPrimaryName().apply { createDateTime = LocalDateTime.of(2020, 1, 1, 12, 0) }
      alias = person.getAliases().single().apply {
        dateOfBirth = LocalDate.of(1980, 2, 28)
        createDateTime = LocalDateTime.of(2024, 1, 1, 12, 0)
      }
      pseudonymRepository.saveAllAndFlush(listOf(primaryName, alias))
      prisonPseudonymRepository.saveAndFlush(
        PrisonPseudonymEntity(pseudonym = alias, nameType = PrisonAliasNameType.CN, suffix = PrisonPseudonymSuffix.II),
      )
    }

    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all names ordered by create date descending`() {
        val response = sendGetRequestAsserted<List<PrisonAliasResponse>>(
          url = aliasesUrl(prisonNumber),
          roles = listOf(API_READ_ONLY),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response.map { it.cprAliasId })
          .containsExactly(alias.updateId.toString(), primaryName.updateId.toString())
        assertThat(response).allMatch { it.prisonNumber == prisonNumber }

        val returnedAlias = response[0]
        assertThat(returnedAlias.nameType).isEqualTo(NameType.ALIAS)
        assertThat(returnedAlias.firstName).isEqualTo(alias.firstName)
        assertThat(returnedAlias.lastName).isEqualTo(alias.lastName)
        assertThat(returnedAlias.dateOfBirth).isEqualTo(LocalDate.of(1980, 2, 28))
        assertThat(returnedAlias.aliasNameType).isEqualTo(PrisonAliasNameType.CN)
        assertThat(returnedAlias.suffix).isEqualTo(PrisonPseudonymSuffix.II)

        val returnedPrimary = response[1]
        assertThat(returnedPrimary.nameType).isEqualTo(NameType.PRIMARY)
        assertThat(returnedPrimary.firstName).isEqualTo(primaryName.firstName)
        assertThat(returnedPrimary.lastName).isEqualTo(primaryName.lastName)
        assertThat(returnedPrimary.aliasNameType).isNull()
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return not found when the person does not exist`() {
        val unknownPrisonNumber = randomPrisonNumber()
        val response = sendGetRequestAsserted<String>(
          url = aliasesUrl(unknownPrisonNumber),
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
          url = aliasesUrl(randomPrisonNumber()),
          roles = listOf("UNSUPPORTED-ROLE"),
          expectedStatus = FORBIDDEN,
        )
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        sendGetRequestAsserted<Unit>(
          url = aliasesUrl(randomPrisonNumber()),
          roles = emptyList(),
          expectedStatus = UNAUTHORIZED,
          sendAuthorised = false,
        )
      }
    }
  }

  @Nested
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  @DisplayName("GET /person/prison/{prisonNumber}/aliases/{cprAliasId}")
  inner class GetAliasByPrisonNumber {

    private val prisonNumber = randomPrisonNumber()
    private lateinit var aliasId: String
    private lateinit var primaryNameId: String
    private lateinit var alias: PseudonymEntity
    private lateinit var primaryName: PseudonymEntity
    private lateinit var identifier: ReferenceEntity

    @BeforeAll
    fun beforeAll() {
      val person = createPersonWithNewKey(
        createRandomPrisonPersonDetails(prisonNumber)
          .withAliases(Alias(firstName = randomLowerCaseString(), lastName = randomLowerCaseString(), dateOfBirth = randomDate())),
      )
      alias = person.getAliases().first().apply {
        dateOfBirth = LocalDate.of(1980, 2, 28)
        titleCode = TitleCode.MR
        sexCode = SexCode.M
        ethnicityCode = EthnicityCode.W1
        birthplace = "London"
        birthCountryCode = CountryCode.GBR
        createDateTime = LocalDateTime.of(2020, 1, 1, 12, 0)
        createUserId = "aliasCreateUser"
        modifyDateTime = LocalDateTime.of(2021, 2, 2, 13, 0)
        modifyUserId = "aliasModifyUser"
      }
      pseudonymRepository.saveAndFlush(alias)
      prisonPseudonymRepository.saveAndFlush(
        PrisonPseudonymEntity(pseudonym = alias, nameType = PrisonAliasNameType.CN, suffix = PrisonPseudonymSuffix.II),
      )
      identifier = referenceRepository.saveAndFlush(
        ReferenceEntity(
          person = person,
          pseudonym = alias,
          identifierType = IdentifierType.PNC,
          identifierValue = "2000/1234567A",
          comment = "Some comment",
          isVerified = true,
          createDateTime = LocalDateTime.of(2022, 3, 3, 14, 0),
          createUserId = "identifierCreateUser",
          modifyDateTime = LocalDateTime.of(2023, 4, 4, 15, 0),
          modifyUserId = "identifierModifyUser",
        ),
      )
      aliasId = alias.updateId.toString()

      primaryName = person.getPrimaryName()
      primaryNameId = primaryName.updateId.toString()
    }

    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return the alias with all alias and identifier fields`() {
        val response = sendGetRequestAsserted<PrisonAliasResponse>(
          url = aliasUrl(prisonNumber, aliasId),
          roles = listOf(API_READ_ONLY),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response).isEqualTo(
          PrisonAliasResponse(
            prisonNumber = prisonNumber,
            cprAliasId = aliasId,
            nameType = NameType.ALIAS,
            firstName = alias.firstName!!,
            middleNames = alias.middleNames,
            lastName = alias.lastName!!,
            dateOfBirth = LocalDate.of(1980, 2, 28),
            aliasNameType = PrisonAliasNameType.CN,
            title = CanonicalTitle.from(TitleCode.MR),
            sex = CanonicalSex.from(SexCode.M),
            ethnicity = CanonicalEthnicity.from(EthnicityCode.W1),
            birthPlace = "London",
            birthCountry = CountryCode.GBR,
            suffix = PrisonPseudonymSuffix.II,
            createDateTime = LocalDateTime.of(2020, 1, 1, 12, 0),
            createUserId = "aliasCreateUser",
            modifyDateTime = LocalDateTime.of(2021, 2, 2, 13, 0),
            modifyUserId = "aliasModifyUser",
          ),
        )
      }

      @Test
      fun `should return the primary name with isPrimary true and no prison name type`() {
        val response = sendGetRequestAsserted<PrisonAliasResponse>(
          url = aliasUrl(prisonNumber, primaryNameId),
          roles = listOf(API_READ_ONLY),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response.cprAliasId).isEqualTo(primaryNameId)
        assertThat(response.nameType).isEqualTo(NameType.PRIMARY)
        assertThat(response.firstName).isEqualTo(primaryName.firstName)
        assertThat(response.lastName).isEqualTo(primaryName.lastName)
        assertThat(response.dateOfBirth).isEqualTo(primaryName.dateOfBirth)
        assertThat(response.aliasNameType).isNull()
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return not found when the alias does not exist`() {
        val cprAliasId = UUID.randomUUID().toString()
        val response = sendGetRequestAsserted<String>(
          url = aliasUrl(prisonNumber, cprAliasId),
          roles = listOf(API_READ_ONLY),
          expectedStatus = NOT_FOUND,
        ).returnResult().responseBody!!
        assertThat(response).contains("Alias with $cprAliasId not found for person with $prisonNumber")
      }
    }

    @Nested
    inner class Auth {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        sendGetRequestAsserted<String>(
          url = aliasUrl(randomPrisonNumber()),
          roles = listOf("UNSUPPORTED-ROLE"),
          expectedStatus = FORBIDDEN,
        )
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        sendGetRequestAsserted<Unit>(
          url = aliasUrl(randomPrisonNumber()),
          roles = emptyList(),
          expectedStatus = UNAUTHORIZED,
          sendAuthorised = false,
        )
      }
    }
  }

  @Nested
  @DisplayName("POST /person/prison/{prisonNumber}/aliases")
  inner class CreateAliasByPrisonNumber {

    private lateinit var prisonNumber: String
    private lateinit var primaryName: PseudonymEntity
    private lateinit var alias: PseudonymEntity

    @BeforeEach
    fun beforeEach() {
      prisonNumber = randomPrisonNumber()
      val person = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
      primaryName = person.getPrimaryName()
      alias = person.getAliases().first()
    }

    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should create the alias and return it`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()

        val response = sendPostRequestAsserted<PrisonAliasResponse>(
          url = aliasesUrl(prisonNumber),
          body = validCreateRequest().copy(nameType = NameType.ALIAS),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = CREATED,
        ).returnResult().responseBody!!

        assertThat(response).usingRecursiveComparison().ignoringFields("cprAliasId", "createDateTime").isEqualTo(
          PrisonAliasResponse(
            prisonNumber = prisonNumber,
            cprAliasId = "",
            nameType = NameType.ALIAS,
            firstName = "John",
            middleNames = "Middleone Middletwo",
            lastName = "Smith",
            dateOfBirth = LocalDate.of(1970, 1, 1),
            aliasNameType = PrisonAliasNameType.CN,
            title = CanonicalTitle.from(TitleCode.MR),
            sex = CanonicalSex.from(SexCode.M),
            ethnicity = CanonicalEthnicity.from(EthnicityCode.W1),
            birthPlace = "London",
            birthCountry = CountryCode.GBR,
            suffix = PrisonPseudonymSuffix.II,
            createUserId = "TEST",
          ),
        )
        assertThat(response.createDateTime).isNotNull()

        val created = pseudonymRepository.findByUpdateId(UUID.fromString(response.cprAliasId))!!
        assertThat(created.person!!.prisonNumber).isEqualTo(prisonNumber)
        assertThat(created.nameType).isEqualTo(NameType.ALIAS)
        val prisonPseudonym = prisonPseudonymRepository.findById(created.id!!).get()
        assertThat(prisonPseudonym.nameType).isEqualTo(PrisonAliasNameType.CN)
        assertThat(prisonPseudonym.suffix).isEqualTo(PrisonPseudonymSuffix.II)
        assertThat(pseudonymRepository.findByUpdateId(primaryName.updateId!!)!!.nameType).isEqualTo(NameType.PRIMARY)
        assertThat(pseudonymRepository.findByUpdateId(alias.updateId!!)!!.nameType).isEqualTo(NameType.ALIAS)
      }

      @Test
      fun `should make the new alias the primary name and set the existing primary name to alias`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()

        val response = sendPostRequestAsserted<PrisonAliasResponse>(
          url = aliasesUrl(prisonNumber),
          body = validCreateRequest().copy(nameType = NameType.PRIMARY),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = CREATED,
        ).returnResult().responseBody!!

        assertThat(response.nameType).isEqualTo(NameType.PRIMARY)
        assertThat(pseudonymRepository.findByUpdateId(UUID.fromString(response.cprAliasId))!!.nameType).isEqualTo(NameType.PRIMARY)
        assertThat(pseudonymRepository.findByUpdateId(primaryName.updateId!!)!!.nameType).isEqualTo(NameType.ALIAS)
      }

      @Test
      fun `should move identifiers from the existing primary name to the new primary name`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val person = primaryName.person!!
        val primaryIdentifier = referenceRepository.saveAndFlush(
          ReferenceEntity(person = person, pseudonym = primaryName, identifierType = IdentifierType.PNC, identifierValue = "2000/1234567A", createDateTime = LocalDateTime.now(), createUserId = "TEST"),
        )
        val aliasIdentifier = referenceRepository.saveAndFlush(
          ReferenceEntity(person = person, pseudonym = alias, identifierType = IdentifierType.CRO, identifierValue = "123456/00A", createDateTime = LocalDateTime.now(), createUserId = "TEST"),
        )

        val response = sendPostRequestAsserted<PrisonAliasResponse>(
          url = aliasesUrl(prisonNumber),
          body = validCreateRequest().copy(nameType = NameType.PRIMARY),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = CREATED,
        ).returnResult().responseBody!!

        val newPrimary = pseudonymRepository.findByUpdateId(UUID.fromString(response.cprAliasId))!!
        val movedIdentifier = referenceRepository.findByUpdateId(primaryIdentifier.updateId!!)!!
        assertThat(movedIdentifier.pseudonym!!.id).isEqualTo(newPrimary.id)
        assertThat(movedIdentifier.identifierValue).isEqualTo("2000/1234567A")
        val unmovedIdentifier = referenceRepository.findByUpdateId(aliasIdentifier.updateId!!)!!
        assertThat(unmovedIdentifier.pseudonym!!.id).isEqualTo(alias.id)
      }
    }

    @Nested
    inner class NotFound {
      @Test
      fun `should return not found when the person does not exist`() {
        sendPostRequestAsserted<String>(
          url = aliasesUrl(randomPrisonNumber()),
          body = validCreateRequest(),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NOT_FOUND,
        )
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return bad request when first name is blank`() {
        sendPostRequestAsserted<String>(
          url = aliasesUrl(randomPrisonNumber()),
          body = validCreateRequest().copy(firstName = ""),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }

      @Test
      fun `should return bad request when middle name contains invalid characters`() {
        sendPostRequestAsserted<String>(
          url = aliasesUrl(randomPrisonNumber()),
          body = validCreateRequest().copy(middleNames = "J0hn"),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }

      @Test
      fun `should return bad request when sex code is invalid`() {
        sendPostRequestAsserted<String>(
          url = aliasesUrl(randomPrisonNumber()),
          body = mapOf(
            "firstName" to "John",
            "lastName" to "Smith",
            "dateOfBirth" to "1970-01-01",
            "sex" to "NOT_A_SEX",
            "nameType" to "PRIMARY",
            "userId" to "TEST",
          ),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }

      @Test
      fun `should return bad request when nameType is missing`() {
        sendPostRequestAsserted<String>(
          url = aliasesUrl(randomPrisonNumber()),
          body = mapOf(
            "firstName" to "John",
            "lastName" to "Smith",
            "dateOfBirth" to "1970-01-01",
            "sex" to "M",
            "userId" to "TEST",
          ),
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
          url = aliasesUrl(randomPrisonNumber()),
          body = validCreateRequest(),
          roles = listOf(API_READ_ONLY),
          expectedStatus = FORBIDDEN,
        )
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        sendPostRequestAsserted<Unit>(
          url = aliasesUrl(randomPrisonNumber()),
          body = validCreateRequest(),
          roles = emptyList(),
          expectedStatus = UNAUTHORIZED,
          sendAuthorised = false,
        )
      }
    }
  }

  @Nested
  @DisplayName("PUT /person/prison/{prisonNumber}/aliases/{cprAliasId}")
  inner class UpdateAliasByPrisonNumber {

    private lateinit var prisonNumber: String
    private lateinit var primaryName: PseudonymEntity
    private lateinit var alias: PseudonymEntity

    @BeforeEach
    fun beforeEach() {
      prisonNumber = randomPrisonNumber()
      val person = createPersonWithNewKey(
        createRandomPrisonPersonDetails(prisonNumber),
      )
      primaryName = person.getPrimaryName()
      alias = person.getAliases().first().apply {
        createDateTime = LocalDateTime.of(2020, 1, 1, 12, 0)
        createUserId = "aliasCreateUser"
      }
      pseudonymRepository.saveAndFlush(alias)
    }

    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should update the alias and return it`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val aliasId = alias.updateId.toString()

        val response = sendPutRequestAsserted<PrisonAliasResponse>(
          url = aliasUrl(prisonNumber, aliasId),
          body = validUpdateRequest(),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response).usingRecursiveComparison().ignoringFields("modifyDateTime").isEqualTo(
          PrisonAliasResponse(
            prisonNumber = prisonNumber,
            cprAliasId = aliasId,
            nameType = NameType.ALIAS,
            firstName = "John",
            middleNames = "Middleone Middletwo",
            lastName = "Smith",
            dateOfBirth = LocalDate.of(1970, 1, 1),
            aliasNameType = PrisonAliasNameType.CN,
            title = CanonicalTitle.from(TitleCode.MR),
            sex = CanonicalSex.from(SexCode.M),
            ethnicity = CanonicalEthnicity.from(EthnicityCode.W1),
            birthPlace = "London",
            birthCountry = CountryCode.GBR,
            suffix = PrisonPseudonymSuffix.II,
            createDateTime = LocalDateTime.of(2020, 1, 1, 12, 0),
            createUserId = "aliasCreateUser",
            modifyUserId = "TEST",
          ),
        )
        assertThat(response.modifyDateTime).isNotNull()

        val updated = pseudonymRepository.findByUpdateId(alias.updateId!!)!!
        assertThat(updated.firstName).isEqualTo("John")
        assertThat(updated.lastName).isEqualTo("Smith")
        assertThat(updated.nameType).isEqualTo(NameType.ALIAS)
        assertThat(updated.modifyUserId).isEqualTo("TEST")
        val prisonPseudonym = prisonPseudonymRepository.findById(updated.id!!).get()
        assertThat(prisonPseudonym.nameType).isEqualTo(PrisonAliasNameType.CN)
        assertThat(prisonPseudonym.suffix).isEqualTo(PrisonPseudonymSuffix.II)
        assertThat(pseudonymRepository.findByUpdateId(primaryName.updateId!!)!!.nameType).isEqualTo(NameType.PRIMARY)
      }

      @Test
      fun `should store a blank birth place as null`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()

        val response = sendPutRequestAsserted<PrisonAliasResponse>(
          url = aliasUrl(prisonNumber, alias.updateId.toString()),
          body = validUpdateRequest().copy(birthPlace = "   "),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response.birthPlace).isNull()
        assertThat(pseudonymRepository.findByUpdateId(alias.updateId!!)!!.birthplace).isNull()
      }

      @Test
      fun `should make the alias the primary name and set the existing primary name to alias`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()

        val response = sendPutRequestAsserted<PrisonAliasResponse>(
          url = aliasUrl(prisonNumber, alias.updateId.toString()),
          body = validUpdateRequest().copy(nameType = NameType.PRIMARY),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = OK,
        ).returnResult().responseBody!!

        assertThat(response.nameType).isEqualTo(NameType.PRIMARY)
        assertThat(pseudonymRepository.findByUpdateId(alias.updateId!!)!!.nameType).isEqualTo(NameType.PRIMARY)
        assertThat(pseudonymRepository.findByUpdateId(primaryName.updateId!!)!!.nameType).isEqualTo(NameType.ALIAS)
      }

      @Test
      fun `should move identifiers from the existing primary name to the new primary name`() {
        stubPersonMatchUpsert()
        stubPersonMatchScores()
        val person = primaryName.person!!
        val primaryIdentifier = referenceRepository.saveAndFlush(
          ReferenceEntity(person = person, pseudonym = primaryName, identifierType = IdentifierType.PNC, identifierValue = "2000/1234567A", createDateTime = LocalDateTime.now(), createUserId = "TEST"),
        )
        val aliasIdentifier = referenceRepository.saveAndFlush(
          ReferenceEntity(person = person, pseudonym = alias, identifierType = IdentifierType.CRO, identifierValue = "123456/00A", createDateTime = LocalDateTime.now(), createUserId = "TEST"),
        )

        sendPutRequestAsserted<PrisonAliasResponse>(
          url = aliasUrl(prisonNumber, alias.updateId.toString()),
          body = validUpdateRequest().copy(nameType = NameType.PRIMARY),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = OK,
        )

        val movedIdentifier = referenceRepository.findByUpdateId(primaryIdentifier.updateId!!)!!
        assertThat(movedIdentifier.pseudonym!!.id).isEqualTo(alias.id)
        assertThat(movedIdentifier.identifierValue).isEqualTo("2000/1234567A")
        assertThat(referenceRepository.findByUpdateId(aliasIdentifier.updateId!!)!!.pseudonym!!.id).isEqualTo(alias.id)
      }
    }

    @Nested
    inner class NotFound {
      @Test
      fun `should return not found when the alias does not exist`() {
        val cprAliasId = UUID.randomUUID().toString()
        val response = sendPutRequestAsserted<String>(
          url = aliasUrl(prisonNumber, cprAliasId),
          body = validUpdateRequest(),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NOT_FOUND,
        ).returnResult().responseBody!!
        assertThat(response).contains("Alias with $cprAliasId not found for person with $prisonNumber")
      }

      @Test
      fun `should return not found when the alias belongs to a different prisoner`() {
        sendPutRequestAsserted<String>(
          url = aliasUrl(randomPrisonNumber(), alias.updateId.toString()),
          body = validUpdateRequest(),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = NOT_FOUND,
        )
      }
    }

    @Nested
    inner class BusinessValidation {
      @Test
      fun `should return bad request when changing the primary name to an alias`() {
        val response = sendPutRequestAsserted<String>(
          url = aliasUrl(prisonNumber, primaryName.updateId.toString()),
          body = validUpdateRequest().copy(nameType = NameType.ALIAS),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        ).returnResult().responseBody!!
        assertThat(response).contains("Cannot change primary alias")
        assertThat(pseudonymRepository.findByUpdateId(primaryName.updateId!!)!!.nameType).isEqualTo(NameType.PRIMARY)
      }
    }

    @Nested
    inner class Validation {
      @Test
      fun `should return bad request when last name is blank`() {
        sendPutRequestAsserted<String>(
          url = aliasUrl(randomPrisonNumber()),
          body = validUpdateRequest().copy(lastName = ""),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }

      @Test
      fun `should return bad request when userId is missing`() {
        sendPutRequestAsserted<String>(
          url = aliasUrl(randomPrisonNumber()),
          body = mapOf(
            "firstName" to "John",
            "lastName" to "Smith",
            "dateOfBirth" to "1970-01-01",
            "sex" to "M",
            "nameType" to "ALIAS",
          ),
          roles = listOf(PRISON_API_READ_WRITE),
          expectedStatus = BAD_REQUEST,
        )
      }

      @Test
      fun `should return bad request when nameType is missing`() {
        sendPutRequestAsserted<String>(
          url = aliasUrl(randomPrisonNumber()),
          body = mapOf(
            "firstName" to "John",
            "lastName" to "Smith",
            "dateOfBirth" to "1970-01-01",
            "sex" to "M",
            "userId" to "TEST",
          ),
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
          url = aliasUrl(randomPrisonNumber()),
          body = validUpdateRequest(),
          roles = listOf(API_READ_ONLY),
          expectedStatus = FORBIDDEN,
        )
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        sendPutRequestAsserted<Unit>(
          url = aliasUrl(randomPrisonNumber()),
          body = validUpdateRequest(),
          roles = emptyList(),
          expectedStatus = UNAUTHORIZED,
          sendAuthorised = false,
        )
      }
    }
  }

  private fun aliasesUrl(prisonNumber: String) = "/person/prison/$prisonNumber/aliases"

  private fun aliasUrl(prisonNumber: String, cprAliasId: String = UUID.randomUUID().toString()) = "/person/prison/$prisonNumber/aliases/$cprAliasId"

  private fun validCreateRequest() = PrisonAliasCreateRequest(
    firstName = "John",
    middleNames = "Middleone Middletwo",
    lastName = "Smith",
    dateOfBirth = LocalDate.of(1970, 1, 1),
    sex = SexCode.M,
    title = TitleCode.MR,
    ethnicity = EthnicityCode.W1,
    aliasNameType = PrisonAliasNameType.CN,
    nameType = NameType.PRIMARY,
    birthPlace = "London",
    birthCountry = CountryCode.GBR,
    suffix = PrisonPseudonymSuffix.II,
    userId = "TEST",
  )

  private fun validUpdateRequest() = PrisonAliasUpdateRequest(
    firstName = "John",
    middleNames = "Middleone Middletwo",
    lastName = "Smith",
    dateOfBirth = LocalDate.of(1970, 1, 1),
    sex = SexCode.M,
    title = TitleCode.MR,
    ethnicity = EthnicityCode.W1,
    aliasNameType = PrisonAliasNameType.CN,
    nameType = NameType.ALIAS,
    birthPlace = "London",
    birthCountry = CountryCode.GBR,
    suffix = PrisonPseudonymSuffix.II,
    userId = "TEST",
  )
}
