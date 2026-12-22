package uk.gov.justice.digital.hmpps.personrecord.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod.POST
import org.springframework.http.HttpMethod.PUT
import org.springframework.http.HttpStatus.CREATED
import org.springframework.http.HttpStatus.OK
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PRISON_API_READ_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasCreateRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasUpdateRequest
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_ALIAS_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_ALIAS_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprAliasCreated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprAliasUpdated
import uk.gov.justice.digital.hmpps.personrecord.config.E2ETestBase
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType.ALIAS
import uk.gov.justice.digital.hmpps.personrecord.model.types.SexCode.M
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource.CPR
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import java.time.LocalDate

class AliasEventPublisherE2ETest : E2ETestBase() {

  @Test
  fun `should publish a CPR alias created domain event when an alias is created through CPR`() {
    val prisonNumber = randomPrisonNumber()
    createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))

    val response = sendRequestAsserted<PrisonAliasResponse>(
      url = "/person/prison/$prisonNumber/aliases",
      body = PrisonAliasCreateRequest(
        firstName = "John",
        lastName = "Smith",
        dateOfBirth = LocalDate.of(1970, 1, 1),
        sex = M,
        nameType = ALIAS,
        userId = "A user",
      ),
      roles = listOf(PRISON_API_READ_WRITE),
      expectedStatus = CREATED,
      methodType = POST,
    ).returnResult().responseBody!!
    val cprAliasId = response.cprAliasId

    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val domainEvent = receiveDomainEventMessage(CPR_PRISON_ALIAS_CREATED, CPR) as CprAliasCreated
    assertThat(domainEvent.description).isEqualTo("A prison alias has been created for a person")
    assertThat(domainEvent.detailUrl).isEqualTo("http://localhost:8080/person/prison/$prisonNumber/aliases/$cprAliasId")
    assertThat(domainEvent.additionalInformation.cprAliasId.toString()).isEqualTo(cprAliasId)
    assertThat(domainEvent.occurredAt).isNotNull()
    assertThat(domainEvent.personReference.identifiers?.single()?.type).isEqualTo("prisonNumber")
    assertThat(domainEvent.personReference.identifiers?.single()?.value).isEqualTo(prisonNumber)
  }

  @Test
  fun `should publish a CPR alias updated domain event when an alias is updated through CPR`() {
    val prisonNumber = randomPrisonNumber()
    val personEntity = createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
    val cprAliasId = personEntity.getAliases().first().updateId!!

    sendRequestAsserted<PrisonAliasResponse>(
      url = "/person/prison/$prisonNumber/aliases/$cprAliasId",
      body = PrisonAliasUpdateRequest(
        firstName = "John",
        lastName = "Smith",
        dateOfBirth = LocalDate.of(1970, 1, 1),
        sex = M,
        nameType = ALIAS,
        userId = "A user",
      ),
      roles = listOf(PRISON_API_READ_WRITE),
      expectedStatus = OK,
      methodType = PUT,
    )

    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val domainEvent = receiveDomainEventMessage(CPR_PRISON_ALIAS_UPDATED, CPR) as CprAliasUpdated
    assertThat(domainEvent.description).isEqualTo("A prison alias has been updated for a person")
    assertThat(domainEvent.detailUrl).isEqualTo("http://localhost:8080/person/prison/$prisonNumber/aliases/$cprAliasId")
    assertThat(domainEvent.additionalInformation.cprAliasId).isEqualTo(cprAliasId)
    assertThat(domainEvent.occurredAt).isNotNull()
    assertThat(domainEvent.personReference.identifiers?.single()?.type).isEqualTo("prisonNumber")
    assertThat(domainEvent.personReference.identifiers?.single()?.value).isEqualTo(prisonNumber)
  }
}
