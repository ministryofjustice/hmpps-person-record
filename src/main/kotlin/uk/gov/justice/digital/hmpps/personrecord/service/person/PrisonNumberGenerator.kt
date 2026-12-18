package uk.gov.justice.digital.hmpps.personrecord.service.person

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.model.identifiers.PrisonNumber

@Component
class PrisonNumberGenerator(
  private val personRepository: PersonRepository,
) {

  fun next(): String = PrisonNumber.fromIndex(personRepository.nextPrisonNumberIndex())
}
