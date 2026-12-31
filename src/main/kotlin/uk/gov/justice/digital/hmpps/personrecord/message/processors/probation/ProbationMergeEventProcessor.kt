package uk.gov.justice.digital.hmpps.personrecord.message.processors.probation

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.client.CorePersonRecordAndDeliusClient
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonMerged
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.AddressRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.model.person.PersonChangeChecker
import uk.gov.justice.digital.hmpps.personrecord.service.person.MergeService
import uk.gov.justice.digital.hmpps.personrecord.service.person.updatePersonEntity

@Component
class ProbationMergeEventProcessor(
  private val personRepository: PersonRepository,
  private val mergeService: MergeService,
  private val corePersonRecordAndDeliusClient: CorePersonRecordAndDeliusClient,
  private val addressRepository: AddressRepository,
) {

  @Transactional
  fun processEvent(mergeDomainEvent: ProbationPersonMerged) {
    val toCrn = mergeDomainEvent.additionalInformation.targetCrn
    val fromCrn = mergeDomainEvent.additionalInformation.sourceCrn

    corePersonRecordAndDeliusClient.getProbationCase(toCrn).let { toCase ->
      val from: PersonEntity = personRepository.findByCrn(fromCrn)!!
      val to: PersonEntity = personRepository.findByCrn(toCrn)!!
      val person = Person.from(toCase)
      val personChangeChecker = PersonChangeChecker(to)
      to.updatePersonEntity(person)
      from.addresses.filter { address -> address.updateId.toString() in toCase.addresses.map { it.cprAddressId } }
        .forEach {
          it.person = to
          to.addresses.add(it)
        }
      personRepository.save(to)
      from.addresses.clear()
      personRepository.save(from)

      mergeService.processMerge(from, to, person, personChangeChecker)
    }
  }
}
