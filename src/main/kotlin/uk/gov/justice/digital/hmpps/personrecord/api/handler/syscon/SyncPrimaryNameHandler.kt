package uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType.ALIAS
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType.PRIMARY
import uk.gov.justice.digital.hmpps.personrecord.service.person.GetPerson.ByPrisonNumber
import uk.gov.justice.digital.hmpps.personrecord.service.person.PersonService
import java.util.UUID

@Component
class SyncPrimaryNameHandler(
  private val personService: PersonService,
) {

  @Transactional
  fun handleSetPrimaryName(prisonNumber: String, cprAliasId: String) {
    personService.processUpdateAndPublish(ByPrisonNumber(prisonNumber)) { personEntity ->
      val newPrimaryName = personEntity.pseudonyms.find { it.updateId == UUID.fromString(cprAliasId) }
        ?: throw ResourceNotFoundException("Alias with $cprAliasId not found for person with $prisonNumber")
      // no-op if the primary name is already set to this alias record
      if (newPrimaryName.nameType == PRIMARY) return@processUpdateAndPublish
      personEntity.getPrimaryName().nameType = ALIAS
      newPrimaryName.nameType = PRIMARY
    }
  }
}
