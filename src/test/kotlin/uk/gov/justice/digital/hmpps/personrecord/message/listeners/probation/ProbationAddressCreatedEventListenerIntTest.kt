package uk.gov.justice.digital.hmpps.personrecord.message.listeners.probation

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import uk.gov.justice.digital.hmpps.personrecord.model.person.Address
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource.DELIUS
import uk.gov.justice.digital.hmpps.personrecord.test.randomCrn
@ExtendWith(OutputCaptureExtension::class)
class ProbationAddressCreatedEventListenerIntTest : ProbationEventListenerTestBase() {

  @Test
  fun `consuming address created event - saves address`() {
    val probationAddress = randomProbationAddress()
    val cprPerson = createPersonWithNewKey(createRandomProbationPersonDetails().copy(addresses = emptyList()))

    stubPersonMatchUpsert()
    stubPersonMatchScores()
    stubGetProbationAddress(probationAddress)

    publishProbationAddressCreatedEvent(cprPerson.crn, null, probationAddress.deliusAddressId, DELIUS)

    val actualAddress = assertAddress(cprPerson.crn!!, probationAddress)
    assertCprAddressCreatedEventPublished(cprPerson.crn!!, actualAddress.updateId!!)
  }

  @Test
  fun `consuming address created event - address with delius address id already exists - updates address`() {
    val originalProbationAddress = randomProbationAddress()
    val personEntity = createPersonWithNewKey(
      createRandomProbationPersonDetails().withAddresses(Address.from(originalProbationAddress)!!),
    )
    val addressEntityBeforeCreateEvent = personEntity.addresses.first()

    stubPersonMatchUpsert()
    stubPersonMatchScores()
    val updatedProbationAddress = randomProbationAddress(originalProbationAddress.deliusAddressId)
    stubGetProbationAddress(updatedProbationAddress)

    publishProbationAddressCreatedEvent(personEntity.crn, null, originalProbationAddress.deliusAddressId, DELIUS)

    val actualPersonEntity = awaitNotNull { personRepository.findByCrn(personEntity.crn!!) }
    assertThat(actualPersonEntity.addresses.size).isEqualTo(1)
    val addressEntityAfterCreateEvent = actualPersonEntity.addresses.first()
    assertThat(addressEntityAfterCreateEvent.id).isEqualTo(addressEntityBeforeCreateEvent.id)
    assertThat(addressEntityAfterCreateEvent.updateId).isEqualTo(addressEntityBeforeCreateEvent.updateId)

    val actualAddress = assertAddress(personEntity.crn!!, updatedProbationAddress)
    assertCprAddressUpdatedEventPublished(personEntity.crn!!, actualAddress.updateId!!, null, DELIUS)
  }

  @Test // TODO no longer required when address created via HTTP call
  fun `consuming address created event - address not retrieved from probation - does not save address`(output: CapturedOutput) {
    val probationAddress = randomProbationAddress()
    val cprPerson = createPersonWithNewKey(createRandomProbationPersonDetails().withAddresses())

    stubGetProbationAddress(probationAddress, status = 404)
    publishProbationAddressCreatedEvent(cprPerson.crn, null, probationAddress.deliusAddressId, DELIUS)

    expectNoMessagesOnQueueOrDlq(probationEventsQueue)
    expectNoMessagesOn(testOnlyCPRDomainEventsQueue)
    assertThat(personRepository.findByCrn(cprPerson.crn!!)!!.addresses.size).isEqualTo(0)
    awaitAssert { assertThat(output.all).contains("Discarding message of type probation-case.address.created due to discardable not found exception") }
  }

  @Test // TODO no longer required when address created via HTTP call
  fun `consuming address created event - initial 404 from probation but retry succeeds - saves the address`() {
    val probationAddress = randomProbationAddress()
    val cprPerson = createPersonWithNewKey(createRandomProbationPersonDetails().withAddresses())

    stubPersonMatchUpsert()
    stubPersonMatchScores()
    stubGetProbationAddress(probationAddress, status = 404, scenarioName = "retry-address", nextScenarioState = "retry-success")
    stubGetProbationAddress(probationAddress, status = 200, scenarioName = "retry-address", currentScenarioState = "retry-success")
    publishProbationAddressCreatedEvent(cprPerson.crn, null, probationAddress.deliusAddressId, DELIUS)

    expectNoMessagesOnQueueOrDlq(probationEventsQueue)
    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val personEntity = personRepository.findByCrn(cprPerson.crn!!)!!
    assertThat(personEntity.addresses.size).isEqualTo(1)
    assertCprAddressCreatedEventPublished(cprPerson.crn!!, personEntity.addresses.first().updateId!!)
  }

  @Test
  fun `consuming address created event - cpr person does not exist - does not save address`() {
    val probationAddress = randomProbationAddress()
    val cprPerson = createPersonWithNewKey(createRandomProbationPersonDetails().copy(addresses = emptyList()))

    stubGetProbationAddress(probationAddress)
    publishProbationAddressCreatedEvent(randomCrn(), null, probationAddress.deliusAddressId, DELIUS)

    expectNoMessagesOn(probationEventsQueue)
    expectOneMessageOnDlq(probationEventsQueue)
    expectNoMessagesOn(testOnlyCPRDomainEventsQueue)
    assertThat(personRepository.findByCrn(cprPerson.crn!!)!!.addresses.size).isEqualTo(0)
  }
}
