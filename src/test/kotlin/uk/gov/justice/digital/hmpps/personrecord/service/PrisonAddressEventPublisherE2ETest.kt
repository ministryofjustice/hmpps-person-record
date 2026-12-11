package uk.gov.justice.digital.hmpps.personrecord.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus.CREATED
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PRISON_API_READ_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalAddress
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonCreateAddressRequest
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_ADDRESS_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprAddressCreated
import uk.gov.justice.digital.hmpps.personrecord.config.E2ETestBase
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressStatusCode.M
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressUsageCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.CountryCode
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource.CPR
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import java.time.LocalDate

class PrisonAddressEventPublisherE2ETest : E2ETestBase() {

  @Test
  fun `should publish a CPR prison address created domain event when an address is created through CPR`() {
    val prisonNumber = randomPrisonNumber()
    createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber).copy(addresses = emptyList()))

    val cprAddressId = sendPostRequestAsserted<CanonicalAddress>(
      url = "/person/prison/$prisonNumber/addresses",
      body = addressRequest(),
      roles = listOf(PRISON_API_READ_WRITE),
      expectedStatus = CREATED,
    ).returnResult().responseBody!!.cprAddressId

    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val domainEvent = receiveDomainEventMessage(CPR_PRISON_ADDRESS_CREATED, CPR) as CprAddressCreated
    assertThat(domainEvent.description).isEqualTo("A prison address has been created for a person")
    assertThat(domainEvent.detailUrl).isEqualTo("http://localhost:8080/person/prison/$prisonNumber/addresses/$cprAddressId")
    assertThat(domainEvent.additionalInformation.cprAddressId.toString()).isEqualTo(cprAddressId)
    assertThat(domainEvent.additionalInformation.deliusAddressId).isNull()
    assertThat(domainEvent.occurredAt).isNotNull()
    assertThat(domainEvent.personReference.identifiers?.size).isEqualTo(1)
    assertThat(domainEvent.personReference.identifiers?.get(0)?.type).isEqualTo("prisonNumber")
    assertThat(domainEvent.personReference.identifiers?.get(0)?.value).isEqualTo(prisonNumber)
  }

  private fun addressRequest() = PrisonCreateAddressRequest(
    buildingName = "102",
    thoroughfareName = "Slinn Street",
    postTown = "Liverpool",
    countryCode = CountryCode.ENG,
    postcode = "LI1 5TH",
    statusCode = M,
    noFixedAbode = false,
    startDate = LocalDate.of(2020, 1, 1),
    usages = listOf(AddressUsageCode.CURFEW),
    userId = "A user",
  )
}
