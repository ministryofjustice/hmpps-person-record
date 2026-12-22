package uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.publishers

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_ALIAS_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_ALIAS_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprAliasCreated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprAliasCreatedInfo
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprAliasUpdated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprAliasUpdatedInfo
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonIdentifier
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonReference
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.alias.AliasCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.alias.AliasUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.queue.DomainEventPublisher

@Component
class PrisonAliasEventPublisher(
  private val domainEventPublisher: DomainEventPublisher,
  @Value($$"${core-person-record.base-url}") private val baseUrl: String,
) : AliasEventPublisher {
  override val sourceSystemType = SourceSystemType.NOMIS

  override fun onCreate(aliasCreated: AliasCreated) = with(aliasCreated) {
    val cprAliasId = pseudonymEntity.updateId!!
    domainEventPublisher.publish(
      CprAliasCreated(
        eventType = CPR_PRISON_ALIAS_CREATED,
        description = "A prison alias has been created for a person",
        detailUrl = "$baseUrl/person/prison/$prisonNumber/aliases/$cprAliasId",
        additionalInformation = CprAliasCreatedInfo(cprAliasId = cprAliasId),
        personReference = PersonReference(identifiers = listOf(PersonIdentifier("prisonNumber", prisonNumber))),
      ),
      attributes = mapOf("eventSource" to domainEventSource.identifier),
    )
  }

  override fun onUpdate(aliasUpdated: AliasUpdated) = with(aliasUpdated) {
    val cprAliasId = pseudonymEntity.updateId!!
    domainEventPublisher.publish(
      CprAliasUpdated(
        eventType = CPR_PRISON_ALIAS_UPDATED,
        description = "A prison alias has been updated for a person",
        detailUrl = "$baseUrl/person/prison/$prisonNumber/aliases/$cprAliasId",
        additionalInformation = CprAliasUpdatedInfo(cprAliasId = cprAliasId),
        personReference = PersonReference(identifiers = listOf(PersonIdentifier("prisonNumber", prisonNumber))),
      ),
      attributes = mapOf("eventSource" to domainEventSource.identifier),
    )
  }
}
