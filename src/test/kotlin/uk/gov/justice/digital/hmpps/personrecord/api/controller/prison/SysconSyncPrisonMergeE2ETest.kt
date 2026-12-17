package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus.CREATED
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PERSON_RECORD_SYSCON_SYNC_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonAliasesAndIdentifiersRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonMerge
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.response.SysconPersonMergeResponseBody
import uk.gov.justice.digital.hmpps.personrecord.config.E2ETestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.prison.PrisonReligionRepository
import uk.gov.justice.digital.hmpps.personrecord.model.person.Alias
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonRecordType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonRecordType.CURRENT
import uk.gov.justice.digital.hmpps.personrecord.model.types.ReligionCode.ADV
import uk.gov.justice.digital.hmpps.personrecord.model.types.ReligionCode.BAHA
import uk.gov.justice.digital.hmpps.personrecord.model.types.ReligionCode.CALV
import uk.gov.justice.digital.hmpps.personrecord.model.types.ReligionCode.DRU
import uk.gov.justice.digital.hmpps.personrecord.model.types.ReligionCode.EODX
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.test.randomLowerCaseString
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetup
import java.time.LocalDate
import java.time.LocalDateTime

class SysconSyncPrisonMergeE2ETest(
  @Autowired private val prisonReligionRepository: PrisonReligionRepository,
) : E2ETestBase() {

  @Nested
  inner class MergeAddressesAndContacts {
    @Test
    fun `Should return mappings for the merge`() {
      val toPrisonNumber = randomPrisonNumber()
      val fromPrisonNumber = randomPrisonNumber()
      createPersonKey()
        .addPerson(Person(prisonNumber = toPrisonNumber, sourceSystem = NOMIS))
        .addPerson(Person(prisonNumber = fromPrisonNumber, sourceSystem = NOMIS))
      stubPrisonResponse(ApiResponseSetup(prisonNumber = toPrisonNumber))
      val response = merge(toPrisonNumber, validPrisonMerge(fromPrisonNumber))
      assertThat(response.toPrisonNumber).isEqualTo(toPrisonNumber)
    }
  }

  @Nested
  inner class MergeAliasesAndIdentifiers {
    @Test
    fun `Should replace the aliases and identifiers of the to person with those in the request`() {
      val toPrisonNumber = randomPrisonNumber()
      val fromPrisonNumber = randomPrisonNumber()
      createPersonKey()
        .addPerson(createRandomPrisonPersonDetails(toPrisonNumber))
        .addPerson(createRandomPrisonPersonDetails(fromPrisonNumber).copy(aliases = listOf(Alias(firstName = randomLowerCaseString()))))
      val toPseudonymIdsBeforeMerge = personRepository.findByPrisonNumber(toPrisonNumber)!!.pseudonyms.map { it.updateId }
      val fromAliasToDonate = personRepository.findByPrisonNumber(fromPrisonNumber)!!.getAliases().single()
      stubPrisonResponse(ApiResponseSetup(prisonNumber = toPrisonNumber))

      val request = SysconSyncPrisonAliasesIdentifiersAPIControllerIntTest.validPrisonPseudoymnAndReferencesRequest
      val donatedAliasRequest = request.aliases.first { !it.isPrimary }.copy(cprAliasId = fromAliasToDonate.updateId.toString())
      val primaryAliasRequest = request.aliases.first { it.isPrimary }
      val prisonMerge = validPrisonMerge(fromPrisonNumber).copy(
        toPrisonAliasesAndIdentifiersRequest = SyncPrisonAliasesAndIdentifiersRequest(aliases = listOf(primaryAliasRequest, donatedAliasRequest)),
      )

      val response = merge(toPrisonNumber, prisonMerge)

      val aliasMappings = response.sysconAliasesAndIdentifiersResponseBody!!.aliasesMappings
      assertThat(response.sysconAliasesAndIdentifiersResponseBody.prisonNumber).isEqualTo(toPrisonNumber)
      assertThat(aliasMappings.map { it.nomisOffenderId }).containsExactly(primaryAliasRequest.nomisOffenderId, donatedAliasRequest.nomisOffenderId)
      assertThat(aliasMappings[1].cprAliasId).isEqualTo(fromAliasToDonate.updateId.toString())
      assertThat(aliasMappings[0].identifierMappings).hasSize(primaryAliasRequest.identifiers.size)
      assertThat(aliasMappings[1].identifierMappings).hasSize(donatedAliasRequest.identifiers.size)

      val toPersonAfterMerge = personRepository.findByPrisonNumber(toPrisonNumber)!!
      assertThat(toPersonAfterMerge.pseudonyms.map { it.updateId.toString() }).containsExactlyInAnyOrderElementsOf(aliasMappings.map { it.cprAliasId })
      assertThat(toPersonAfterMerge.pseudonyms.map { it.updateId }).doesNotContainAnyElementsOf(toPseudonymIdsBeforeMerge)
      assertThat(toPersonAfterMerge.getPrimaryName().firstName).isEqualTo(primaryAliasRequest.firstName)
      assertThat(toPersonAfterMerge.getAliases().single().firstName).isEqualTo(donatedAliasRequest.firstName)
      assertThat(toPersonAfterMerge.references.map { it.updateId.toString() })
        .containsExactlyInAnyOrderElementsOf(aliasMappings.flatMap { it.identifierMappings }.map { it.cprIdentifierId })
    }
  }

  @Nested
  inner class MergeReligion {

    @Test
    fun `should merge religion history`() {
      val fromPrisonNumber = randomPrisonNumber()
      val toPrisonNumber = randomPrisonNumber()
      createPersonKey()
        .addPerson(createRandomPrisonPersonDetails(fromPrisonNumber))
        .addPerson(createRandomPrisonPersonDetails(toPrisonNumber))

      val prisonerFromReligionHistory = listOf(
        prisonReligionEntity(
          prisonNumber = fromPrisonNumber,
          startDate = LocalDate.of(2021, 1, 25),
          endDate = LocalDate.of(2021, 4, 12),
          code = ADV,
        ),
        prisonReligionEntity(
          prisonNumber = fromPrisonNumber,
          startDate = LocalDate.of(2021, 4, 12),
          code = BAHA,
        ),
      )
      val prisonerToReligionHistory = listOf(
        prisonReligionEntity(
          toPrisonNumber,
          startDate = LocalDate.of(2021, 1, 1),
          endDate = LocalDate.of(2021, 4, 24),
          CALV,
        ),
        prisonReligionEntity(
          toPrisonNumber,
          startDate = LocalDate.of(2021, 4, 10),
          code = DRU,
        ),
      )
      prisonReligionRepository.saveAll(prisonerFromReligionHistory + prisonerToReligionHistory)

      stubPrisonResponse(ApiResponseSetup(prisonNumber = toPrisonNumber))
      merge(toPrisonNumber, validPrisonMerge(fromPrisonNumber))

      assertThat(prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(fromPrisonNumber)).isEmpty()
      val prisonerFromReligionHistoryMerged =
        prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(toPrisonNumber)
      assertThat(prisonerFromReligionHistoryMerged).hasSize((prisonerFromReligionHistory + prisonerToReligionHistory).size)
      // Only one current religion and it was the one that had the latest start date
      val currentReligions = prisonerFromReligionHistoryMerged.filter { it.prisonRecordType == CURRENT }
      assertThat(currentReligions).hasSize(1)
      val currentReligion = currentReligions.single()
      assertThat(currentReligion.code).isEqualTo(BAHA)
      // The religion that is no longer current should have an end date set to now
      assertThat(prisonerFromReligionHistoryMerged.first { it.code == DRU }.endDate).isEqualTo(LocalDate.now())
      // Check that the to person has the correct religion
      assertThat(personRepository.findByPrisonNumber(toPrisonNumber)?.religion).isEqualTo(currentReligion.code)
    }

    @Test
    fun `should use create date time when current religions have the same start date`() {
      val fromPrisonNumber = randomPrisonNumber()
      val toPrisonNumber = randomPrisonNumber()
      createPersonKey()
        .addPerson(createRandomPrisonPersonDetails(fromPrisonNumber))
        .addPerson(createRandomPrisonPersonDetails(toPrisonNumber))

      val olderReligion = prisonReligionEntity(
        prisonNumber = fromPrisonNumber,
        startDate = LocalDate.of(2021, 4, 12),
        code = ADV,
        createDateTime = LocalDateTime.of(2021, 4, 12, 10, 0),
      )
      val newerReligion = prisonReligionEntity(
        prisonNumber = toPrisonNumber,
        startDate = LocalDate.of(2021, 4, 12),
        code = BAHA,
        createDateTime = LocalDateTime.of(2021, 4, 12, 11, 0),
      )
      prisonReligionRepository.saveAll(listOf(olderReligion, newerReligion))

      stubPrisonResponse(ApiResponseSetup(prisonNumber = toPrisonNumber))
      merge(toPrisonNumber, validPrisonMerge(fromPrisonNumber))

      val currentReligion =
        prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(toPrisonNumber)
          .single { it.prisonRecordType == CURRENT }
      assertThat(currentReligion.code).isEqualTo(BAHA)
      assertThat(personRepository.findByPrisonNumber(toPrisonNumber)?.religion).isEqualTo(BAHA)
    }

    @Test
    fun `should leave only one null end date when multiple religions are current before merge`() {
      val fromPrisonNumber = randomPrisonNumber()
      val toPrisonNumber = randomPrisonNumber()
      createPersonKey()
        .addPerson(createRandomPrisonPersonDetails(fromPrisonNumber))
        .addPerson(createRandomPrisonPersonDetails(toPrisonNumber))

      val fromPrisonerReligionHistory = listOf(
        prisonReligionEntity(
          prisonNumber = fromPrisonNumber,
          startDate = LocalDate.of(2021, 4, 12),
          code = BAHA,
          prisonRecordType = PrisonRecordType.HISTORIC,
        ),
        prisonReligionEntity(
          prisonNumber = fromPrisonNumber,
          startDate = LocalDate.of(2021, 4, 11),
          code = DRU,
        ),
      )
      val toPrisonerReligionHistory = listOf(
        prisonReligionEntity(
          prisonNumber = toPrisonNumber,
          startDate = LocalDate.of(2021, 4, 10),
          code = ADV,
        ),
      )

      prisonReligionRepository.saveAll(fromPrisonerReligionHistory + toPrisonerReligionHistory)

      stubPrisonResponse(ApiResponseSetup(prisonNumber = toPrisonNumber))
      merge(toPrisonNumber, validPrisonMerge(fromPrisonNumber))

      val mergedHistory = prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(toPrisonNumber)
      assertThat(mergedHistory.filter { it.endDate == null && it.prisonRecordType == CURRENT }).hasSize(1)
      assertThat(mergedHistory.filter { it.endDate == LocalDate.now() }).hasSize(2)
    }

    @Test
    fun `should set modify date time when merge updates an existing religion`() {
      val fromPrisonNumber = randomPrisonNumber()
      val toPrisonNumber = randomPrisonNumber()
      createPersonKey()
        .addPerson(createRandomPrisonPersonDetails(fromPrisonNumber))
        .addPerson(createRandomPrisonPersonDetails(toPrisonNumber))

      val fromReligion = prisonReligionEntity(
        prisonNumber = fromPrisonNumber,
        startDate = LocalDate.of(2021, 4, 12),
        code = BAHA,
      )
      val toReligion = prisonReligionEntity(
        prisonNumber = toPrisonNumber,
        startDate = LocalDate.of(2021, 4, 10),
        code = DRU,
      )
      prisonReligionRepository.saveAll(listOf(fromReligion, toReligion))

      stubPrisonResponse(ApiResponseSetup(prisonNumber = toPrisonNumber))
      merge(toPrisonNumber, validPrisonMerge(fromPrisonNumber))

      val updatedReligion =
        prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(toPrisonNumber)
          .single { it.code == DRU }

      assertThat(updatedReligion.endDate).isEqualTo(LocalDate.now())
      assertThat(updatedReligion.modifyDateTime).isNotNull()
      assertThat(updatedReligion.modifyUserId).isNotNull()
    }

    @Test
    fun `should merge religion history when only one prisoner has a history`() {
      val fromPrisonNumber = randomPrisonNumber()
      val toPrisonNumber = randomPrisonNumber()
      createPersonKey()
        .addPerson(createRandomPrisonPersonDetails(fromPrisonNumber))
        .addPerson(createRandomPrisonPersonDetails(toPrisonNumber))
      val prisonerFromReligionHistory =
        prisonReligionEntity(
          prisonNumber = fromPrisonNumber,
          startDate = LocalDate.of(2021, 1, 25),
          code = EODX,
        )
      prisonReligionRepository.save(prisonerFromReligionHistory)

      stubPrisonResponse(ApiResponseSetup(prisonNumber = toPrisonNumber))
      merge(toPrisonNumber, validPrisonMerge(fromPrisonNumber))

      // The religion should have been moved to the to person
      assertThat(prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(fromPrisonNumber)).isEmpty()
      val prisonerFromReligionHistoryMerged =
        prisonReligionRepository.findByPrisonNumberOrderByStartDateDescCreateDateTimeDesc(toPrisonNumber)
      assertThat(prisonerFromReligionHistoryMerged).hasSize(1)
      assertThat(prisonerFromReligionHistoryMerged.single().code).isEqualTo(EODX)
      assertThat(prisonerFromReligionHistoryMerged.single().prisonRecordType).isEqualTo(CURRENT)
      assertThat(personRepository.findByPrisonNumber(toPrisonNumber)?.religion).isEqualTo(EODX)
    }
  }

  private fun merge(toPrisonNumber: String, prisonMerge: SyncPrisonMerge): SysconPersonMergeResponseBody = sendPostRequestAsserted<SysconPersonMergeResponseBody>(
    url = "/syscon-sync/person/$toPrisonNumber/merge",
    body = prisonMerge,
    roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
    expectedStatus = CREATED,
  ).returnResult().responseBody!!

  private fun validPrisonMerge(fromPrisonNumber: String) = SyncPrisonMerge(
    fromPrisonNumber = fromPrisonNumber,
    toPrisonAddressesAndContactsRequest = SysconSyncPrisonAddressesContactsMigrationAPIControllerIntTest.validPrisonAddressesAndContactsRequest,
    toPrisonAliasesAndIdentifiersRequest = SysconSyncPrisonAliasesIdentifiersAPIControllerIntTest.validPrisonPseudoymnAndReferencesRequest,
  )
}
