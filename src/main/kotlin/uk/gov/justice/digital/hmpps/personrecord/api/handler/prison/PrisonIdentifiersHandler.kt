package uk.gov.justice.digital.hmpps.personrecord.api.handler.prison

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierUpdateRequest
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.ReferenceRepository
import uk.gov.justice.digital.hmpps.personrecord.model.identifiers.CROIdentifier
import uk.gov.justice.digital.hmpps.personrecord.model.identifiers.PNCIdentifier
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.CRO
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PNC
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifierUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.person.PersonService
import java.time.LocalDateTime
import java.util.UUID

@Component
class PrisonIdentifiersHandler(
  private val referenceRepository: ReferenceRepository,
  private val personService: PersonService,
  private val publisher: ApplicationEventPublisher,
) {

  @Transactional(readOnly = true)
  fun getAliasIdentifier(prisonNumber: String, cprIdentifierId: String): PrisonIdentifierResponse = referenceRepository.findByUpdateId(UUID.fromString(cprIdentifierId))
    ?.takeIf { it.pseudonym != null }
    ?.toPrisonIdentifierResponse(prisonNumber)
    ?: throw ResourceNotFoundException("Identifier with $cprIdentifierId not found for person with $prisonNumber")

  @Transactional
  fun updateAliasIdentifier(prisonNumber: String, cprIdentifierId: String, request: PrisonIdentifierUpdateRequest) {
    val referenceEntity = referenceRepository.findByUpdateId(UUID.fromString(cprIdentifierId))
      ?.takeIf { it.pseudonym?.person?.prisonNumber == prisonNumber }
      ?: throw ResourceNotFoundException("Identifier with $cprIdentifierId not found for person with $prisonNumber")
    val personEntity = referenceEntity.pseudonym!!.person!!
    val identifierType = referenceEntity.identifierType
    val canonicalValue = request.identifier.canonicalFor(identifierType)

    // validation mirrors Prison API PUT /aliases/{offenderId}/offender-identifiers/{offenderIdSeq}
    if (canonicalValue.isEmpty()) {
      throw IllegalArgumentException("Identifier ${request.identifier} is not valid")
    }
    if (personEntity.references.any { it.id != referenceEntity.id && it.identifierType == identifierType && it.identifierValue == canonicalValue }) {
      throw IllegalArgumentException("${if (identifierType == PNC) "PNC number" else "Identifier"} ${request.identifier} already exists for prisoner $prisonNumber")
    }

    personService.processUpdateAndPublish(personEntity) {
      referenceEntity.identifierValue = canonicalValue
      referenceEntity.comment = request.comment?.ifBlank { null }
      request.verified?.let { referenceEntity.isVerified = it }
      referenceEntity.modifyDateTime = LocalDateTime.now()
      referenceEntity.modifyUserId = request.userId
      publisher.publishEvent(IdentifierUpdated(DomainEventSource.CPR, prisonNumber, referenceEntity, SourceSystemType.NOMIS))
    }
  }

  // stored in the same canonical form as identifiers synced from NOMIS; empty if invalid
  private fun String.canonicalFor(type: IdentifierType): String = when (type) {
    PNC -> PNCIdentifier.from(this).pncId
    CRO -> CROIdentifier.from(this).croId
    else -> this
  }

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
