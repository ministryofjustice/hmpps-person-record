package uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.listeners

import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifierUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifiersCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.publishers.IdentifierEventPublisher

@Component
class IdentifierEventListener(identifierEventPublishers: List<IdentifierEventPublisher>) {
  private val publishersBySourceSystem = identifierEventPublishers.associateBy { it.sourceSystemType }

  @TransactionalEventListener
  fun onIdentifiersCreated(identifiersCreated: IdentifiersCreated) {
    publishersBySourceSystem[identifiersCreated.sourceSystemType]?.onCreate(identifiersCreated)
  }

  @TransactionalEventListener
  fun onIdentifierUpdated(identifierUpdated: IdentifierUpdated) {
    publishersBySourceSystem[identifierUpdated.sourceSystemType]?.onUpdate(identifierUpdated)
  }
}
