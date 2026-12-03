package uk.gov.justice.digital.hmpps.personrecord.api.handler.prison

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalEthnicity
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalSex
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalTitle
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasResponse
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PrisonPseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.prison.PrisonReligionRepository
import uk.gov.justice.digital.hmpps.personrecord.service.person.PersonDeletionService
import java.util.UUID

@Component
class PrisonAliasesHandler(
  private val personRepository: PersonRepository,
  private val pseudonymRepository: PseudonymRepository,
  private val prisonPseudonymRepository: PrisonPseudonymRepository,
  private val personDeletionService: PersonDeletionService,
  private val prisonReligionRepository: PrisonReligionRepository,
) {

  @Transactional(readOnly = true)
  fun getAll(prisonNumber: String): List<PrisonAliasResponse> {
    val person = personRepository.findByPrisonNumber(prisonNumber)
      ?: throw ResourceNotFoundException("Person with $prisonNumber not found")
    return person.pseudonyms
      // same sort order as Prison API
      .sortedByDescending { it.createDateTime }
      .map { it.toPrisonAliasResponse(prisonNumber) }
  }

  @Transactional(readOnly = true)
  fun get(prisonNumber: String, cprAliasId: String): PrisonAliasResponse = pseudonymRepository.findByUpdateId(UUID.fromString(cprAliasId))
    ?.toPrisonAliasResponse(prisonNumber)
    ?: throw ResourceNotFoundException("Alias with $cprAliasId not found for person with $prisonNumber")

  fun deleteByPrisonNumber(prisonNumber: String) {
    personDeletionService.processDelete(
      beforeDelete = { person -> person.prisonNumber?.let { prisonReligionRepository.deleteAllByPrisonNumber(it) } },
    ) {
      personRepository.findByPrisonNumber(prisonNumber)
        ?: throw ResourceNotFoundException("Person '$prisonNumber' does not exist")
    }
  }

  private fun PseudonymEntity.toPrisonAliasResponse(prisonNumber: String): PrisonAliasResponse {
    val prisonPseudonym = prisonPseudonymRepository.findByIdOrNull(id!!)
    return PrisonAliasResponse(
      prisonNumber = prisonNumber,
      cprAliasId = updateId.toString(),
      nameType = nameType,
      firstName = firstName!!,
      middleNames = middleNames,
      lastName = lastName!!,
      dateOfBirth = dateOfBirth!!,
      aliasNameType = prisonPseudonym?.nameType,
      title = titleCode?.let { CanonicalTitle.from(it) },
      sex = sexCode?.let { CanonicalSex.from(it) },
      ethnicity = ethnicityCode?.let { CanonicalEthnicity.from(it) },
      birthPlace = birthplace,
      birthCountry = birthCountryCode,
      suffix = prisonPseudonym?.suffix,
      createDateTime = createDateTime,
      createUserId = createUserId,
      modifyDateTime = modifyDateTime,
      modifyUserId = modifyUserId,
    )
  }
}
