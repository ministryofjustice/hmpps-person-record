package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PERSON_RECORD_SYSCON_SYNC_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonReligionMapping
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonReligionSaveResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.historic.SyncPrisonReligionHistory
import uk.gov.justice.digital.hmpps.personrecord.config.WebTestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressUsageEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.prison.PrisonReligionEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.AddressUsageRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.prison.PrisonReligionRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressUsageCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonRecordType
import uk.gov.justice.digital.hmpps.personrecord.test.randomPostcode
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import java.time.LocalDate
import java.time.LocalDateTime

class SysconSyncPrisonReligionPostAPIControllerIntTest(
  @Autowired private val addressUsageRepository: AddressUsageRepository,
) : WebTestBase() {

  @Autowired
  private lateinit var prisonReligionRepository: PrisonReligionRepository

  @Nested
  inner class SuccessfulProcessing {

    @Test
    fun `person has no prison religions - saves prison religion - updates current religion`() {
      val prisonNumber = randomPrisonNumber()
      createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))

      val requestBody = createPrisonReligionHistory()
      sendPostRequestAsserted<PrisonReligionSaveResponse>(
        url = prisonReligionPostEndpoint(prisonNumber),
        body = requestBody,
        roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
        expectedStatus = HttpStatus.CREATED,
      )

      awaitAssert {
        val personEntity = personRepository.findByPrisonNumber(prisonNumber) ?: fail("No person found with id $prisonNumber")
        assertThat(personEntity.religion).isEqualTo(requestBody.religionCode)

        val actualPrisonReligionEntities = prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(prisonNumber)
        assertThat(actualPrisonReligionEntities).hasSize(1)
        assertPrisonReligionEntityColumns(prisonNumber, actualPrisonReligionEntities.first(), requestBody)
      }
    }

    @Test
    fun `person has existing current prison religion - saves new prison religion - updates current religion`() {
      val prisonNumber = randomPrisonNumber()
      val existingReligionEntity = PrisonReligionEntity.from(prisonNumber, createPrisonReligionHistory())
      val personEntityWithCurrentReligion = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber), configure = { religion = existingReligionEntity.code })
      prisonReligionRepository.save(existingReligionEntity)
      personRepository.saveAndFlush(personEntityWithCurrentReligion)

      val requestBody = createPrisonReligionHistory().copy(startDate = existingReligionEntity.startDate.plusDays(1))
      sendPostRequestAsserted<Unit>(
        url = prisonReligionPostEndpoint(prisonNumber),
        body = requestBody,
        roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
        expectedStatus = HttpStatus.CREATED,
      )

      val actualPersonEntity = personRepository.findByPrisonNumber(prisonNumber) ?: fail("No person found with id $prisonNumber")
      assertThat(actualPersonEntity.religion).isEqualTo(actualPersonEntity.religion)

      val actualPrisonReligionEntities = prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(prisonNumber)
      assertThat(actualPrisonReligionEntities).hasSize(2)
      val actualPrisonReligion = actualPrisonReligionEntities.first()
      assertThat(actualPrisonReligion.prisonRecordType).isEqualTo(PrisonRecordType.CURRENT)
      assertPrisonReligionEntityColumns(prisonNumber, actualPrisonReligion, requestBody)

      val actualPreviousPrisonReligion = actualPrisonReligionEntities[1]
      assertThat(actualPreviousPrisonReligion.prisonRecordType).isEqualTo(PrisonRecordType.HISTORIC)
      assertThat(actualPreviousPrisonReligion.endDate).isEqualTo(LocalDate.now())
      assertThat(actualPreviousPrisonReligion.modifyUserId).isEqualTo(requestBody.createUserId)
      assertThat(actualPreviousPrisonReligion.modifyDateTime).isEqualTo(requestBody.createDateTime)
    }

    @Test
    fun `person has an address with a usage - saves prison religion - address and usage keep their ids`() {
      val prisonNumber = randomPrisonNumber()
      val personEntity = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
      val addressEntity = addressRepository.saveAndFlush(AddressEntity(person = personEntity, postcode = randomPostcode()))
      val addressUsageEntity = addressUsageRepository.saveAndFlush(
        AddressUsageEntity(
          address = addressEntity,
          usageCode = AddressUsageCode.CURFEW,
          active = true,
          createDateTime = LocalDateTime.parse("2020-01-01T12:00:00"),
          createUserId = "createUserId",
        ),
      )

      sendPostRequestAsserted<PrisonReligionSaveResponse>(
        url = prisonReligionPostEndpoint(prisonNumber),
        body = createPrisonReligionHistory(),
        roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
        expectedStatus = HttpStatus.CREATED,
      )

      awaitAssert {
        val addressEntityAfterReligionInsert = addressRepository.findByUpdateId(addressEntity.updateId!!) ?: fail("Address ${addressEntity.updateId} no longer exists")
        assertThat(addressEntityAfterReligionInsert.usages.map { it.updateId }).containsExactly(addressUsageEntity.updateId)
        assertThat(addressUsageRepository.findByUpdateId(addressUsageEntity.updateId!!)).isNotNull
      }
    }

    @Test
    fun `saves prison religion - returns correct response body`() {
      val prisonNumber = randomPrisonNumber()
      createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))

      val requestBody = createPrisonReligionHistory()
      val responseBody = sendPostRequestAsserted<PrisonReligionSaveResponse>(
        url = prisonReligionPostEndpoint(prisonNumber),
        body = requestBody,
        roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
        expectedStatus = HttpStatus.CREATED,
      )

      awaitAssert {
        val actualPrisonReligionEntity = prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(prisonNumber).first()
        val expectedResponseBody = PrisonReligionSaveResponse(prisonNumber, PrisonReligionMapping(requestBody.nomisReligionId, actualPrisonReligionEntity.updateId.toString()))
        responseBody.isEqualTo(expectedResponseBody)
      }
    }
  }

  @Nested
  inner class Validation {

    @Test
    fun `person does not exist - returns 404 not found`() {
      val prisonNumber = randomPrisonNumber()
      createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))

      val requestBody = createPrisonReligionHistory()
      sendPostRequestAsserted<Unit>(
        url = prisonReligionPostEndpoint(randomPrisonNumber()),
        body = requestBody,
        roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
        expectedStatus = HttpStatus.NOT_FOUND,
      )

      awaitAssert {
        val personEntity = personRepository.findByPrisonNumber(prisonNumber) ?: fail("No person found with id $prisonNumber")
        assertThat(personEntity.religion).isEqualTo(null)

        val actualPrisonReligionEntities = prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(prisonNumber)
        assertThat(actualPrisonReligionEntities).hasSize(0)
      }
    }
  }

  @Nested
  inner class Auth {

    @Test
    fun `should return UNAUTHORIZED 401 when role is not set`() {
      sendPostRequestAsserted<Unit>(
        url = prisonReligionPostEndpoint(randomPrisonNumber()),
        body = createPrisonReligionHistory(),
        roles = listOf(),
        expectedStatus = HttpStatus.UNAUTHORIZED,
        sendAuthorised = false,
      )
    }

    @Test
    fun `should return Access Denied 403 when role is wrong`() {
      sendPostRequestAsserted<Unit>(
        url = prisonReligionPostEndpoint(randomPrisonNumber()),
        body = createPrisonReligionHistory(),
        roles = listOf("UNSUPPORTED_ROLE"),
        expectedStatus = HttpStatus.FORBIDDEN,
      )
    }
  }

  private fun assertPrisonReligionEntityColumns(
    prisonNumber: String,
    actual: PrisonReligionEntity,
    expected: SyncPrisonReligionHistory,
  ) {
    assertThat(actual.updateId.toString()).isNotEmpty()
    assertThat(actual.prisonNumber).isEqualTo(prisonNumber)
    assertThat(actual.changeReasonKnown).isEqualTo(expected.changeReasonKnown)
    assertThat(actual.comments).isEqualTo(expected.comments)
    assertThat(actual.startDate).isEqualTo(expected.startDate)
    assertThat(actual.endDate).isEqualTo(expected.endDate)
    assertThat(actual.modifyDateTime).isEqualTo(expected.modifyDateTime)
    assertThat(actual.prisonRecordType).isEqualTo(PrisonRecordType.from(expected.current))
    assertThat(actual.createDateTime).isEqualTo(expected.createDateTime)
    assertThat(actual.createUserId).isEqualTo(expected.createUserId)
    assertThat(actual.modifyUserId).isEqualTo(expected.modifyUserId)
  }

  private fun prisonReligionPostEndpoint(prisonNumber: String) = "/syscon-sync/person/$prisonNumber/religion"
}
