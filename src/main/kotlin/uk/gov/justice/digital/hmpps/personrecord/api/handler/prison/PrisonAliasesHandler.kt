package uk.gov.justice.digital.hmpps.personrecord.api.handler.prison

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalEthnicity
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalSex
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalTitle
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.DpsPrisonIdentifier
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasResponse
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PrisonPseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType.PRIMARY
import java.util.UUID

@Component
class PrisonAliasesHandler(
  private val pseudonymRepository: PseudonymRepository,
  private val prisonPseudonymRepository: PrisonPseudonymRepository,
) {

  @Transactional(readOnly = true)
  fun get(prisonNumber: String, cprAliasId: String): PrisonAliasResponse = pseudonymRepository.findByUpdateId(UUID.fromString(cprAliasId))
    ?.toPrisonAliasResponse(prisonNumber)
    ?: throw ResourceNotFoundException("Alias with $cprAliasId not found for person with $prisonNumber")

  private fun PseudonymEntity.toPrisonAliasResponse(prisonNumber: String): PrisonAliasResponse {
    val prisonPseudonym = prisonPseudonymRepository.findByIdOrNull(id!!)
    return PrisonAliasResponse(
      prisonNumber = prisonNumber,
      cprAliasId = updateId.toString(),
      isPrimary = nameType == PRIMARY,
      firstName = firstName!!,
      middleNames = middleNames,
      lastName = lastName!!,
      dateOfBirth = dateOfBirth!!,
      nameType = prisonPseudonym?.nameType,
      title = titleCode?.let { CanonicalTitle.from(it) },
      sex = sexCode?.let { CanonicalSex.from(it) },
      ethnicity = ethnicityCode?.let { CanonicalEthnicity.from(it) },
      birthPlace = birthplace,
      birthCountry = birthCountryCode,
      suffix = prisonPseudonym?.suffix,
      identifiers = references.map { DpsPrisonIdentifier.from(it) },
      createDateTime = createDateTime,
      createUserId = createUserId,
      modifyDateTime = modifyDateTime,
      modifyUserId = modifyUserId,
    )
  }
}
