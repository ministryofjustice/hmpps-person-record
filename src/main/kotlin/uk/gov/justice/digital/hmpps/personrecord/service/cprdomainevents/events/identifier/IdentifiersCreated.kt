package uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier

import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource

data class IdentifiersCreated(
  val domainEventSource: DomainEventSource,
  val prisonNumber: String,
  val referenceEntities: List<ReferenceEntity>,
  val sourceSystemType: SourceSystemType,
)
