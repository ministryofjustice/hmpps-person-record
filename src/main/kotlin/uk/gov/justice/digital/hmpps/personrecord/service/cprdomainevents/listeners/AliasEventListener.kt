package uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.listeners

import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionalEventListener
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.alias.AliasCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.alias.AliasUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.publishers.AliasEventPublisher

@Component
class AliasEventListener(aliasEventPublishers: List<AliasEventPublisher>) {
  private val publishersBySourceSystem = aliasEventPublishers.associateBy { it.sourceSystemType }

  @TransactionalEventListener
  fun onAliasCreated(aliasCreated: AliasCreated) {
    publishersBySourceSystem[aliasCreated.sourceSystemType]?.onCreate(aliasCreated)
  }

  @TransactionalEventListener
  fun onAliasUpdated(aliasUpdated: AliasUpdated) {
    publishersBySourceSystem[aliasUpdated.sourceSystemType]?.onUpdate(aliasUpdated)
  }
}
