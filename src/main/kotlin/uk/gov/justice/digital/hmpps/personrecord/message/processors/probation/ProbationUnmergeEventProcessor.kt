package uk.gov.justice.digital.hmpps.personrecord.message.processors.probation

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.client.CorePersonRecordAndDeliusClient
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonUnmerged
import uk.gov.justice.digital.hmpps.personrecord.model.person.Address
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.service.person.UnmergeService

@Component
class ProbationUnmergeEventProcessor(
  private val unmergeService: UnmergeService,
  private val corePersonRecordAndDeliusClient: CorePersonRecordAndDeliusClient,
) {

  @Transactional
  fun processEvent(domainEvent: ProbationPersonUnmerged) {
    val unmergedCrn = domainEvent.additionalInformation.unmergedCrn
    val reactivatedCrn = domainEvent.additionalInformation.reactivatedCrn
    val existingProbationCase = corePersonRecordAndDeliusClient.getProbationCase(unmergedCrn)
    val existingPerson = Person.from(existingProbationCase)
    val reactivatedProbationCase = corePersonRecordAndDeliusClient.getProbationCase(reactivatedCrn)
    val reactivatedPerson = Person.from(reactivatedProbationCase).copy(
      addresses = reactivatedProbationCase.addresses.mapNotNull {
        Address.from(it)
      },
    )

    unmergeService.processUnmerge(reactivatedPerson, existingPerson)
  }
}
