package uk.gov.justice.digital.hmpps.personrecord.api.handler.prison

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierResponse
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.ReferenceRepository
import java.util.UUID

@Component
class PrisonIdentifiersHandler(
  private val referenceRepository: ReferenceRepository,
) {

  @Transactional(readOnly = true)
  fun getAliasIdentifier(prisonNumber: String, cprIdentifierId: String): PrisonIdentifierResponse = referenceRepository.findByUpdateId(UUID.fromString(cprIdentifierId))
    ?.takeIf { it.pseudonym != null }
    ?.toPrisonIdentifierResponse(prisonNumber)
    ?: throw ResourceNotFoundException("Identifier with $cprIdentifierId not found for person with $prisonNumber")

  private fun ReferenceEntity.toPrisonIdentifierResponse(prisonNumber: String) = PrisonIdentifierResponse(
    cprAliasId = pseudonym!!.updateId.toString(),
    cprIdentifierId = updateId.toString(),
    type = identifierType,
    value = identifierValue!!,
    prisonNumber = prisonNumber,
    comment = comment,
    verified = isVerified,
    modifyDateTime = modifyDateTime,
    modifyUserId = modifyUserId,
    createDateTime = createDateTime!!,
    createUserId = createUserId!!,
  )
}
