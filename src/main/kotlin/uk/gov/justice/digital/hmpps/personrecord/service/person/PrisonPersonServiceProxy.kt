package uk.gov.justice.digital.hmpps.personrecord.service.person

import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ContactEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person

interface PrisonPersonServiceProxy {
  fun processPersonUpdate(
    person: Person,
    findPerson: FindPerson,
  ): PersonEntity

  fun processPersonCreate(
    person: Person,
    findPerson: FindPerson,
  )
}

@Profile("prod")
@Component
@Transactional(isolation = Isolation.REPEATABLE_READ)
class PrisonPersonServiceProxyProd(
  private val personService: PersonService,
  private val personRepository: PersonRepository,
) : PrisonPersonServiceProxy {

  override fun processPersonCreate(
    person: Person,
    findPerson: FindPerson,
  ) {
    processPersonUpdate(person, findPerson)
  }

  override fun processPersonUpdate(
    person: Person,
    findPerson: FindPerson,
  ): PersonEntity {
    if (findPerson.find(personRepository) == null) {
      throw ResourceNotFoundException("Person with ${person.prisonNumber} not found")
    }
    return personService.processPerson(
      person = person,
      childrenToIgnore = setOf(AddressEntity::class, ContactEntity::class),
      findPerson = findPerson,
    )
  }
}

@Profile("!prod")
@Component
@Transactional(isolation = Isolation.REPEATABLE_READ)
class PrisonPersonServiceProxyImpl(
  private val personService: PersonService,
  private val personRepository: PersonRepository,
) : PrisonPersonServiceProxy {

  override fun processPersonCreate(
    person: Person,
    findPerson: FindPerson,
  ) {
    processPersonUpdate(person, findPerson)
  }

  override fun processPersonUpdate(
    person: Person,
    findPerson: FindPerson,
  ): PersonEntity {
    if (findPerson.find(personRepository) == null) {
      throw ResourceNotFoundException("Person with ${person.prisonNumber} not found")
    }
    return personService.processPerson(
      person = person,
      childrenToIgnore = setOf(AddressEntity::class, ContactEntity::class, PseudonymEntity::class, ReferenceEntity::class),
      findPerson = findPerson,
    )
  }
}
