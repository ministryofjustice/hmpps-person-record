package uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.PrisonAlias
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PrisonPseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PrisonPseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType.PRIMARY
import java.util.UUID

@Component
class SyncAliasGetHandler(
  private val pseudonymRepository: PseudonymRepository,
  private val prisonPseudonymRepository: PrisonPseudonymRepository,
) {

  @Transactional(readOnly = true)
  fun handleGet(prisonNumber: String, cprAliasId: String): PrisonAlias {
    val pseudonymEntity = pseudonymRepository.findByUpdateId(UUID.fromString(cprAliasId))
      ?: throw ResourceNotFoundException("Alias with $cprAliasId not found for person with $prisonNumber")
    val prisonPseudonymEntity = prisonPseudonymRepository.findByIdOrNull(pseudonymEntity.id!!)
    return pseudonymEntity.toPrisonAlias(prisonPseudonymEntity)
  }

  private fun PseudonymEntity.toPrisonAlias(prisonPseudonymEntity: PrisonPseudonymEntity?) = PrisonAlias(
    nomisOffenderId = null,
    cprAliasId = updateId.toString(),
    titleCode = titleCode,
    firstName = firstName,
    middleNames = middleNames,
    lastName = lastName,
    dateOfBirth = dateOfBirth,
    sexCode = sexCode,
    isPrimary = nameType == PRIMARY,
    birthPlace = birthplace,
    birthCountry = birthCountryCode,
    ethnicity = ethnicityCode,
    suffix = prisonPseudonymEntity?.suffix,
    nameType = prisonPseudonymEntity?.nameType,
    createDateTime = createDateTime!!,
    createUserId = createUserId!!,
    modifyDateTime = modifyDateTime,
    modifyUserId = modifyUserId,
  )
}
