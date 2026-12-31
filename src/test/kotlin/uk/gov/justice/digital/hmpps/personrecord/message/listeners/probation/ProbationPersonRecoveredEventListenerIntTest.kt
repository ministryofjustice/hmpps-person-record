package uk.gov.justice.digital.hmpps.personrecord.message.listeners.probation

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationAddress
import uk.gov.justice.digital.hmpps.personrecord.model.person.Address
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource.DELIUS
import uk.gov.justice.digital.hmpps.personrecord.service.eventlog.CPRLogEvents.CPR_RECORD_CREATED
import uk.gov.justice.digital.hmpps.personrecord.service.eventlog.CPRLogEvents.CPR_RECORD_DELETED
import uk.gov.justice.digital.hmpps.personrecord.service.eventlog.CPRLogEvents.CPR_RECORD_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.test.randomCrn
import uk.gov.justice.digital.hmpps.personrecord.test.randomPostcode
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetup

@ExtendWith(OutputCaptureExtension::class)
class ProbationPersonRecoveredEventListenerIntTest : ProbationEventListenerTestBase() {

  @Test
  fun `should recreate the deleted person record with the same address IDs`() {
    stubPersonMatchUpsert()
    stubPersonMatchScores()

    val crn = randomCrn()
    val probationCase = createRandomProbationCase(crn)
      .copy(addresses = listOf())
    probationCreateEventAndResponseSetup(ApiResponseSetup.from(probationCase))
    checkEventLogExist(crn, CPR_RECORD_CREATED)
    val probationAddress = randomProbationAddress()
    stubGetProbationAddress(probationAddress)
    publishProbationAddressCreatedEvent(crn, null, probationAddress.deliusAddressId, DELIUS)
    checkEventLogExist(crn, CPR_RECORD_UPDATED)
    val cprAddress = personRepository.findByCrn(crn)!!.addresses.first()
    val cprAddressId = cprAddress.updateId
    println("address ID to keep is $cprAddressId")
    publishProbationPersonDeletedEvent(crn = crn)
    checkEventLogExist(crn, CPR_RECORD_DELETED)

    stubSingleProbationResponse(ApiResponseSetup.from(probationCase.copy(addresses = listOf(ProbationAddress(deliusAddressId = cprAddress.deliusAddressId, postcode = cprAddress.postcode, cprAddressId = cprAddressId.toString())))))
    publishProbationPersonRecoveredEvent(crn)

    checkEventLogExist(crn, CPR_RECORD_CREATED, 2)

    awaitAssert {
      val personEntity = personRepository.findByCrn(crn)
      assertThat(personEntity?.addresses?.size).isEqualTo(1)
      assertThat(personEntity?.addresses?.first()?.deliusAddressId).isEqualTo(probationAddress.deliusAddressId)
      assertThat(personEntity?.addresses?.first()?.updateId).isEqualTo(cprAddressId)
    }
  }

  @Test
  fun `should recreate the person record and all of its addresses`() {
    stubPersonMatchUpsert()
    stubPersonMatchScores()

    val crn = randomCrn()
    val probationCase = createRandomProbationCase(crn)
      .copy(addresses = List(3) { randomProbationAddress() })

    stubSingleProbationResponse(ApiResponseSetup.from(probationCase))
    publishProbationPersonRecoveredEvent(crn)

    checkEventLogExist(crn, CPR_RECORD_CREATED)
    checkEventLogExist(crn, CPR_RECORD_UPDATED, 3)

    awaitAssert {
      val personEntity = personRepository.findByCrn(crn)
      assertThat(personEntity).isNotNull()
      assertThat(personEntity?.addresses?.size).isEqualTo(3)
    }
  }

  @Test
  fun `should update person and addresses if they already exist in cpr`() {
    stubPersonMatchUpsert()
    stubPersonMatchScores()

    val crn = randomCrn()
    val probationCase = createRandomProbationCase(crn)

    val existingProbationAddress = randomProbationAddress()
    val existingPersonEntity = createPersonWithNewKey(
      Person.from(probationCase).withAddresses(Address.from(existingProbationAddress)!!),
    )

    assertThat(existingPersonEntity.addresses.size).isEqualTo(1)

    stubSingleProbationResponse(
      ApiResponseSetup.from(
        probationCase.copy(
          selfDescribedGenderIdentity = "RandomSelfDescribedGenderIdentity",
          addresses = listOf(existingProbationAddress.copy(postcode = randomPostcode()), randomProbationAddress()),
        ),
      ),
    )
    publishProbationPersonRecoveredEvent(crn)

    checkEventLogExist(crn, CPR_RECORD_CREATED, 0)
    checkEventLogExist(crn, CPR_RECORD_UPDATED, 2) // address updates only, no matching fields changed on person

    awaitAssert {
      val personEntity = personRepository.findByCrn(crn)
      assertThat(personEntity).isNotNull()
      assertThat(personEntity?.selfDescribedGenderIdentity).isEqualTo("RandomSelfDescribedGenderIdentity")
      assertThat(personEntity?.addresses?.size).isEqualTo(2)
    }
  }

  @Test
  fun `should not recreate person if person does not exist in delius`(output: CapturedOutput) {
    val crn = randomCrn()

    stub404Response(probationUrl(crn))
    publishProbationPersonRecoveredEvent(crn)

    checkEventLogExist(crn, CPR_RECORD_CREATED, 0)
    checkEventLogExist(crn, CPR_RECORD_UPDATED, 0)

    awaitAssert {
      val personEntity = personRepository.findByCrn(crn)
      assertThat(personEntity).isNull()
    }
    expectNoMessagesOnQueueOrDlq(probationEventsQueue)
    awaitAssert { assertThat(output.all).contains("Discarding message of type probation-case.engagement.recovered due to discardable not found exception") }
  }
}
