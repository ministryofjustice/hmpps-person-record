package uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.publishers

import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.address.AddressCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.address.AddressDeleted
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.address.AddressUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.alias.AliasCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.alias.AliasUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.contact.ContactCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.contact.ContactUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifierUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifiersCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.religion.ReligionCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.religion.ReligionUpdated

interface ReligionEventPublisher {
  val sourceSystemType: SourceSystemType
  fun onCreate(religionCreated: ReligionCreated)
  fun onUpdate(religionUpdated: ReligionUpdated)
}

interface AddressEventPublisher {
  val sourceSystemType: SourceSystemType
  fun onCreate(addressCreated: AddressCreated)
  fun onUpdate(addressUpdated: AddressUpdated)
  fun onDelete(addressDeleted: AddressDeleted)
}

interface ContactEventPublisher {
  val sourceSystemType: SourceSystemType
  fun onCreate(contactCreated: ContactCreated)
  fun onUpdate(contactUpdated: ContactUpdated)
}

interface IdentifierEventPublisher {
  val sourceSystemType: SourceSystemType
  fun onCreate(identifiersCreated: IdentifiersCreated)
  fun onUpdate(identifierUpdated: IdentifierUpdated)
}

interface AliasEventPublisher {
  val sourceSystemType: SourceSystemType
  fun onCreate(aliasCreated: AliasCreated)
  fun onUpdate(aliasUpdated: AliasUpdated)
}
