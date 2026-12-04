package uk.gov.justice.digital.hmpps.personrecord.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import org.springframework.transaction.support.TransactionTemplate
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_IDENTIFIERS_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_IDENTIFIER_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprIdentifierCreatedInfo
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprIdentifierUpdated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprIdentifiersCreated
import uk.gov.justice.digital.hmpps.personrecord.config.MessagingTestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.ReferenceRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.CRO
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PNC
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource.CPR
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifierUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.identifier.IdentifiersCreated
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber

class IdentifierDomainEventPublisherIntTest(
  @Autowired private val publisher: ApplicationEventPublisher,
  @Autowired private val transactionTemplate: TransactionTemplate,
  @Autowired private val referenceRepository: ReferenceRepository,
) : MessagingTestBase() {

  @Test
  fun `should publish a single CPR identifiers created domain event when identifiers are created through CPR`() {
    val prisonNumber = randomPrisonNumber()
    createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))

    val referenceEntities = transactionTemplate.execute {
      val personEntity = personRepository.findByPrisonNumber(prisonNumber)!!
      referenceRepository.saveAllAndFlush(
        listOf(
          ReferenceEntity(person = personEntity, pseudonym = personEntity.getPrimaryName(), identifierType = PNC, identifierValue = "2008/0056560Z"),
          ReferenceEntity(person = personEntity, pseudonym = personEntity.getPrimaryName(), identifierType = CRO, identifierValue = "123456/08X"),
        ),
      ).also { publisher.publishEvent(IdentifiersCreated(CPR, prisonNumber, it, NOMIS)) }
    }

    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val domainEvent = receiveDomainEventMessage(CPR_PRISON_IDENTIFIERS_CREATED, CPR) as CprIdentifiersCreated
    assertThat(domainEvent.description).isEqualTo("Prison identifiers have been created for a person")
    assertThat(domainEvent.detailUrl).isEqualTo("http://localhost:8080/person/prison/$prisonNumber/identifiers")
    assertThat(domainEvent.additionalInformation.identifiers).containsExactlyElementsOf(
      referenceEntities.map { CprIdentifierCreatedInfo(cprIdentifierId = it.updateId!!, cprAliasId = it.pseudonym!!.updateId!!) },
    )
    assertThat(domainEvent.occurredAt).isNotNull()
    assertThat(domainEvent.personReference.identifiers?.size).isEqualTo(1)
    assertThat(domainEvent.personReference.identifiers?.get(0)?.type).isEqualTo("prisonNumber")
    assertThat(domainEvent.personReference.identifiers?.get(0)?.value).isEqualTo(prisonNumber)
  }

  @Test
  fun `should publish a CPR identifier updated domain event when an identifier is updated through CPR`() {
    val prisonNumber = randomPrisonNumber()
    createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))

    val referenceEntity = transactionTemplate.execute {
      val personEntity = personRepository.findByPrisonNumber(prisonNumber)!!
      referenceRepository.saveAndFlush(
        ReferenceEntity(person = personEntity, pseudonym = personEntity.getPrimaryName(), identifierType = PNC, identifierValue = "2008/0056560Z"),
      ).also { publisher.publishEvent(IdentifierUpdated(CPR, prisonNumber, it, NOMIS)) }
    }
    val cprIdentifierId = referenceEntity.updateId!!
    val cprAliasId = referenceEntity.pseudonym!!.updateId!!

    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val domainEvent = receiveDomainEventMessage(CPR_PRISON_IDENTIFIER_UPDATED, CPR) as CprIdentifierUpdated
    assertThat(domainEvent.description).isEqualTo("A prison identifier has been updated for a person")
    assertThat(domainEvent.detailUrl).isEqualTo("http://localhost:8080/person/prison/$prisonNumber/aliases/identifiers/$cprIdentifierId")
    assertThat(domainEvent.additionalInformation.cprIdentifierId).isEqualTo(cprIdentifierId)
    assertThat(domainEvent.additionalInformation.cprAliasId).isEqualTo(cprAliasId)
    assertThat(domainEvent.occurredAt).isNotNull()
    assertThat(domainEvent.personReference.identifiers?.single()?.value).isEqualTo(prisonNumber)
  }
}
