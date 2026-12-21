package uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.alias

import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource

data class AliasCreated(
  val domainEventSource: DomainEventSource,
  val prisonNumber: String,
  val pseudonymEntity: PseudonymEntity,
  val sourceSystemType: SourceSystemType,
)
