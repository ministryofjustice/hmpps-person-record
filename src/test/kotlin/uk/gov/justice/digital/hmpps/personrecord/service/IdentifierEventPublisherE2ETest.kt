package uk.gov.justice.digital.hmpps.personrecord.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod.PUT
import org.springframework.http.HttpStatus.CREATED
import org.springframework.http.HttpStatus.NO_CONTENT
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PRISON_API_READ_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierCreateRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierCreateResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierUpdateRequest
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_IDENTIFIERS_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_IDENTIFIER_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprIdentifierUpdated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprIdentifiersCreated
import uk.gov.justice.digital.hmpps.personrecord.config.E2ETestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.ReferenceRepository
import uk.gov.justice.digital.hmpps.personrecord.model.identifiers.PNCIdentifier
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.CRO
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PNC
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource.CPR
import uk.gov.justice.digital.hmpps.personrecord.test.randomCro
import uk.gov.justice.digital.hmpps.personrecord.test.randomLongPnc
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber

class IdentifierEventPublisherE2ETest(
  @Autowired private val referenceRepository: ReferenceRepository,
) : E2ETestBase() {

  @Test
  fun `should publish a single CPR identifiers created domain event when identifiers are created through CPR`() {
    val prisonNumber = randomPrisonNumber()
    val primaryNameId = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber)).getPrimaryName().updateId
    val newIdentifiers = listOf(
      PrisonIdentifierCreateRequest(identifierType = PNC, identifier = randomLongPnc(), userId = "A user"),
      PrisonIdentifierCreateRequest(identifierType = CRO, identifier = randomCro(), userId = "A user"),
    )

    val responseBody = sendPostRequestAsserted<List<PrisonIdentifierCreateResponse>>(
      url = "/person/prison/$prisonNumber/identifiers",
      body = newIdentifiers,
      roles = listOf(PRISON_API_READ_WRITE),
      expectedStatus = CREATED,
    ).returnResult().responseBody!!

    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val domainEvent = receiveDomainEventMessage(CPR_PRISON_IDENTIFIERS_CREATED, CPR) as CprIdentifiersCreated
    assertThat(domainEvent.detailUrl).isEqualTo("http://localhost:8080/person/prison/$prisonNumber/identifiers")
    assertThat(domainEvent.description).isEqualTo("Prison identifiers have been created for a person")
    assertThat(domainEvent.occurredAt).isNotNull()
    assertThat(domainEvent.personReference.identifiers?.size).isEqualTo(1)
    assertThat(domainEvent.personReference.identifiers?.get(0)?.type).isEqualTo("prisonNumber")
    assertThat(domainEvent.personReference.identifiers?.get(0)?.value).isEqualTo(prisonNumber)
    assertThat(domainEvent.additionalInformation.identifiers.map { it.cprIdentifierId.toString() })
      .containsExactlyElementsOf(responseBody.map { it.cprIdentifierId })
    assertThat(domainEvent.additionalInformation.identifiers).allSatisfy { assertThat(it.cprAliasId).isEqualTo(primaryNameId) }
  }

  @Test
  fun `should publish a CPR identifier updated domain event when an identifier is updated through CPR`() {
    val prisonNumber = randomPrisonNumber()
    val personEntity = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
    val referenceEntity = referenceRepository.saveAndFlush(
      ReferenceEntity(person = personEntity, pseudonym = personEntity.getPrimaryName(), identifierType = PNC, identifierValue = PNCIdentifier.from(randomLongPnc()).pncId),
    )
    val cprIdentifierId = referenceEntity.updateId!!
    val cprAliasId = referenceEntity.pseudonym!!.updateId!!

    sendRequestAsserted<Unit>(
      url = "/person/prison/$prisonNumber/aliases/identifiers/$cprIdentifierId",
      body = PrisonIdentifierUpdateRequest(identifier = randomLongPnc(), userId = "A user"),
      roles = listOf(PRISON_API_READ_WRITE),
      expectedStatus = NO_CONTENT,
      methodType = PUT,
    )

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
