package uk.gov.justice.digital.hmpps.personrecord.api.handler.prison

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierCreateRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierCreateResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierUpdateRequest
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.ReferenceRepository
import uk.gov.justice.digital.hmpps.personrecord.model.identifiers.CROIdentifier
import uk.gov.justice.digital.hmpps.personrecord.model.identifiers.PNCIdentifier
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.CRO
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PNC
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifierUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifiersCreated
import uk.gov.justice.digital.hmpps.personrecord.service.person.PersonService
import java.time.LocalDateTime
import java.util.UUID

@Component
class PrisonIdentifiersHandler(
  private val personRepository: PersonRepository,
  private val referenceRepository: ReferenceRepository,
  private val personService: PersonService,
  private val publisher: ApplicationEventPublisher,
) {

  @Transactional(readOnly = true)
  fun getIdentifiers(prisonNumber: String, includeAliases: Boolean): List<PrisonIdentifierResponse> {
    val personEntity = personRepository.findByPrisonNumber(prisonNumber)
      ?: throw ResourceNotFoundException("Person with $prisonNumber not found")
    return personEntity.references
      .filter { reference -> reference.pseudonym?.let { includeAliases || it.nameType == NameType.PRIMARY } ?: false }
      .sortedBy { it.id }
      .map { it.toPrisonIdentifierResponse(prisonNumber) }
  }

  @Transactional(readOnly = true)
  fun getAliasIdentifier(prisonNumber: String, cprIdentifierId: String): PrisonIdentifierResponse = referenceRepository.findByUpdateId(UUID.fromString(cprIdentifierId))
    ?.takeIf { it.pseudonym != null }
    ?.toPrisonIdentifierResponse(prisonNumber)
    ?: throw ResourceNotFoundException("Identifier with $cprIdentifierId not found for person with $prisonNumber")

  @Transactional
  fun create(prisonNumber: String, requests: List<PrisonIdentifierCreateRequest>): List<PrisonIdentifierCreateResponse> {
    val canonicalRequests = requests.map { it.copy(identifier = canonicalise(it.identifierType, it.identifier)) }
    val personEntity = personRepository.findByPrisonNumber(prisonNumber)
      ?: throw ResourceNotFoundException("Person with $prisonNumber not found")
    val primaryName = personEntity.getPrimaryName().takeIf { it.id != null }
      ?: throw ResourceNotFoundException("Primary name for person with $prisonNumber not found")
    checkForDuplicates(prisonNumber, canonicalRequests.map { it.identifierType to it.identifier }, personEntity.references)
    return personService.processUpdateAndPublish(personEntity) { personEntity ->
      val createDateTime = LocalDateTime.now()
      val referenceEntities = referenceRepository.saveAllAndFlush(
        canonicalRequests.map {
          ReferenceEntity(
            person = personEntity,
            pseudonym = primaryName,
            identifierType = it.identifierType,
            identifierValue = it.identifier,
            comment = it.comment,
            isVerified = it.verified,
            createDateTime = createDateTime,
            createUserId = it.userId,
          )
        },
      )
      personEntity.references.addAll(referenceEntities)
      primaryName.references.addAll(referenceEntities)
      publisher.publishEvent(IdentifiersCreated(DomainEventSource.CPR, prisonNumber, referenceEntities, SourceSystemType.NOMIS))
      referenceEntities.map { PrisonIdentifierCreateResponse(cprIdentifierId = it.updateId.toString()) }
    }
  }

  private fun checkForDuplicates(prisonNumber: String, requested: List<Pair<IdentifierType, String>>, existing: List<ReferenceEntity>) {
    requested.firstOrNull { (type, value) -> existing.any { it.identifierType == type && it.identifierValue == value } }?.let { (type, value) ->
      throw IllegalArgumentException("Identifier $type $value already exists for prisoner $prisonNumber")
    }
    requested.groupBy { it }.values.firstOrNull { it.size > 1 }?.first()?.let { (type, value) ->
      throw IllegalArgumentException("Identifier $type $value is duplicated in the request")
    }
  }

  private fun canonicalise(identifierType: IdentifierType, identifier: String): String {
    val canonical = when (identifierType) {
      PNC -> PNCIdentifier.from(identifier).pncId
      CRO -> CROIdentifier.from(identifier).croId
      else -> return identifier
    }
    if (canonical.isEmpty()) {
      throw IllegalArgumentException("Invalid $identifierType supplied")
    }
    return canonical
  }

  @Transactional
  fun updateAliasIdentifier(prisonNumber: String, cprIdentifierId: String, request: PrisonIdentifierUpdateRequest) {
    val referenceEntity = referenceRepository.findByUpdateId(UUID.fromString(cprIdentifierId))
      ?.takeIf { it.pseudonym?.person?.prisonNumber == prisonNumber }
      ?: throw ResourceNotFoundException("Identifier with $cprIdentifierId not found for person with $prisonNumber")
    val personEntity = referenceEntity.pseudonym!!.person!!
    val identifierType = referenceEntity.identifierType
    val canonicalValue = canonicalise(identifierType, request.identifier)
    checkForDuplicates(prisonNumber, listOf(identifierType to canonicalValue), personEntity.references.filter { it.id != referenceEntity.id })

    personService.processUpdateAndPublish(personEntity) {
      referenceEntity.identifierValue = canonicalValue
      referenceEntity.comment = request.comment?.ifBlank { null }
      request.verified?.let { referenceEntity.isVerified = it }
      referenceEntity.modifyDateTime = LocalDateTime.now()
      referenceEntity.modifyUserId = request.userId
      publisher.publishEvent(IdentifierUpdated(DomainEventSource.CPR, prisonNumber, referenceEntity, SourceSystemType.NOMIS))
    }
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
