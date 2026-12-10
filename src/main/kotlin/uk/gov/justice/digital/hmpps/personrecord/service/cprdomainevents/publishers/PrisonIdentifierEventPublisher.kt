package uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.publishers

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_IDENTIFIERS_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprIdentifierCreatedInfo
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprIdentifiersCreated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprIdentifiersCreatedInfo
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonIdentifier
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonReference
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifiersCreated
import uk.gov.justice.digital.hmpps.personrecord.service.queue.DomainEventPublisher

@Component
class PrisonIdentifierEventPublisher(
  private val domainEventPublisher: DomainEventPublisher,
  @Value($$"${core-person-record.base-url}") private val baseUrl: String,
) : IdentifierEventPublisher {
  override val sourceSystemType = SourceSystemType.NOMIS

  override fun onCreate(identifiersCreated: IdentifiersCreated) = with(identifiersCreated) {
    val identifiers = referenceEntities.map {
      val cprIdentifierId = it.updateId!!
      val cprAliasId = requireNotNull(it.pseudonym?.updateId) { "Identifier $cprIdentifierId is not linked to an alias" }
      CprIdentifierCreatedInfo(cprIdentifierId = cprIdentifierId, cprAliasId = cprAliasId)
    }
    domainEventPublisher.publish(
      CprIdentifiersCreated(
        eventType = CPR_PRISON_IDENTIFIERS_CREATED,
        description = "Prison identifiers have been created for a person",
        detailUrl = "$baseUrl/person/prison/$prisonNumber/identifiers",
        additionalInformation = CprIdentifiersCreatedInfo(identifiers = identifiers),
        personReference = PersonReference(identifiers = listOf(PersonIdentifier("prisonNumber", prisonNumber))),
      ),
      attributes = mapOf("eventSource" to domainEventSource.identifier),
    )
  }
}
