package uk.gov.justice.digital.hmpps.personrecord.config

import com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.kotlin.await
import org.awaitility.kotlin.matches
import org.awaitility.kotlin.untilCallTo
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import software.amazon.awssdk.services.sns.model.MessageAttributeValue
import software.amazon.awssdk.services.sqs.model.Message
import software.amazon.awssdk.services.sqs.model.PurgeQueueRequest
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest
import tools.jackson.module.kotlin.readValue
import uk.gov.justice.digital.hmpps.personrecord.client.model.court.MessageType
import uk.gov.justice.digital.hmpps.personrecord.client.model.court.MessageType.COMMON_PLATFORM_HEARING
import uk.gov.justice.digital.hmpps.personrecord.client.model.court.MessageType.LIBRA_COURT_CASE
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationAddress
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationAddressStatus
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationAddressUsage
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.MessageAttribute
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.SQSMessage
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.DomainEvent
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_PERSON_DELETED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PROBATION_PERSON_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonIdentifier
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.PersonReference
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationAddressCreated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationAddressCreatedInfo
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonCreated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonDeleted
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonMerged
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonMergedInfo
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonUnmerged
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonUnmergedInfo
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.ProbationPersonUpdated
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressStatusCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressUsageCode
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource
import uk.gov.justice.digital.hmpps.personrecord.service.queue.LARGE_CASE_EVENT_TYPE
import uk.gov.justice.digital.hmpps.personrecord.service.queue.Queues
import uk.gov.justice.digital.hmpps.personrecord.test.randomAddressNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomBoolean
import uk.gov.justice.digital.hmpps.personrecord.test.randomDigit
import uk.gov.justice.digital.hmpps.personrecord.test.randomFullAddress
import uk.gov.justice.digital.hmpps.personrecord.test.randomLowerCaseString
import uk.gov.justice.digital.hmpps.personrecord.test.randomName
import uk.gov.justice.digital.hmpps.personrecord.test.randomPhoneNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomPostcode
import uk.gov.justice.digital.hmpps.personrecord.test.randomUprn
import uk.gov.justice.digital.hmpps.personrecord.test.randomZonedDateTime
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetup
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupAddress
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupAddressStatus
import uk.gov.justice.digital.hmpps.personrecord.test.responses.ApiResponseSetupAddressUsage
import uk.gov.justice.digital.hmpps.personrecord.test.responses.probationAddress
import uk.gov.justice.hmpps.sqs.HmppsQueue
import uk.gov.justice.hmpps.sqs.HmppsQueueService
import uk.gov.justice.hmpps.sqs.HmppsTopic
import uk.gov.justice.hmpps.sqs.countMessagesOnQueue
import uk.gov.justice.hmpps.sqs.publish
import java.util.UUID

abstract class MessagingTestBase : IntegrationTestBase() {

  @Autowired
  lateinit var hmppsQueueService: HmppsQueueService

  val domainEventsTopic by lazy {
    hmppsQueueService.findByTopicId("domainevents")
  }

  internal val courtEventsTopic by lazy {
    hmppsQueueService.findByTopicId("courtcasestopic")
  }

  val courtEventsQueue by lazy {
    hmppsQueueService.findByQueueId(Queues.COURT_CASES_QUEUE_ID)
  }

  val testOnlyCourtEventsQueue by lazy {
    hmppsQueueService.findByQueueId("testcourtcasesqueue")
  }

  val testOnlyCPRDomainEventsQueue by lazy {
    hmppsQueueService.findByQueueId("testcprdomaineventsqueue")
  }

  val probationEventsQueue by lazy {
    hmppsQueueService.findByQueueId(Queues.PROBATION_EVENT_QUEUE_ID)
  }

  val probationMergeEventsQueue by lazy {
    hmppsQueueService.findByQueueId(Queues.PROBATION_MERGE_EVENT_QUEUE_ID)
  }

  val probationDeleteEventsQueue by lazy {
    hmppsQueueService.findByQueueId(Queues.PROBATION_DELETION_EVENT_QUEUE_ID)
  }

  val prisonEventsQueue by lazy {
    hmppsQueueService.findByQueueId(Queues.PRISON_EVENT_QUEUE_ID)
  }

  val probationAddressEventsFromCPRQueue by lazy {
    hmppsQueueService.findByQueueId(Queues.PROBATION_ADDRESS_EVENT_FROM_CPR_QUEUE)
  }

  val sasEventsQueue by lazy {
    hmppsQueueService.findByQueueId(Queues.SAS_EVENT_QUEUE_ID)
  }

  internal fun publishLibraMessage(message: String) = publishCourtMessage(message, LIBRA_COURT_CASE, "libra.case.received", null)

  internal fun publishCommonPlatformMessage(message: String) = publishCourtMessage(message, COMMON_PLATFORM_HEARING, "commonplatform.case.received", "ConfirmedOrUpdated")

  internal fun publishLargeCommonPlatformMessage(message: String) = publishCourtMessage(message, COMMON_PLATFORM_HEARING, LARGE_CASE_EVENT_TYPE, "ConfirmedOrUpdated")

  private fun publishCourtMessage(
    message: String,
    messageType: MessageType,
    eventType: String,
    hearingEventType: String?,
  ) {
    val attributes = mutableMapOf(
      "messageType" to MessageAttributeValue.builder().dataType("String")
        .stringValue(messageType.name).build(),
      "eventType" to MessageAttributeValue.builder().dataType("String")
        .stringValue(eventType).build(),
      "messageId" to MessageAttributeValue.builder().dataType("String")
        .stringValue(UUID.randomUUID().toString()).build(),
    )
    hearingEventType?.let {
      val hearingEventTypeValue =
        MessageAttributeValue.builder()
          .dataType("String")
          .stringValue(hearingEventType)
          .build()
      attributes.put("hearingEventType", hearingEventTypeValue)
    }
    courtEventsTopic?.publish(
      eventType = messageType.name,
      event = message,
      attributes = attributes,
      messageGroupId = messageType.name,
    )

    expectNoMessagesOn(courtEventsQueue)
  }

  fun expectOneMessageOn(queue: HmppsQueue?) {
    expectMessageCountMessagesOn(queue, 1)
  }

  fun expectNoMessagesOn(queue: HmppsQueue?) {
    expectMessageCountMessagesOn(queue, 0)
  }

  fun expectMessageCountMessagesOn(queue: HmppsQueue?, count: Int) {
    await untilCallTo {
      queue?.sqsClient?.countMessagesOnQueue(queue.queueUrl)?.get()
    } matches { it == count }
  }

  fun expectNoMessagesOnQueueOrDlq(queue: HmppsQueue?) {
    expectNoMessagesOn(queue)
    await untilCallTo {
      queue?.sqsDlqClient?.countMessagesOnQueue(queue.dlqUrl!!)?.get()
    } matches { it == 0 }
  }

  fun expectOneMessageOnDlq(queue: HmppsQueue?) {
    expectNoMessagesOn(queue)
    await untilCallTo {
      queue?.sqsDlqClient?.countMessagesOnQueue(queue.dlqUrl!!)?.get()
    } matches { it == 1 }
  }

  fun publishDomainEvent(domainEvent: DomainEvent, eventSource: DomainEventSource? = null) {
    val messageAttributes = mutableMapOf(
      "eventType" to MessageAttributeValue.builder().dataType("String")
        .stringValue(domainEvent.eventType).build(),
    )
    if (eventSource != null) {
      messageAttributes["eventSource"] = MessageAttributeValue.builder().dataType("String")
        .stringValue(eventSource.identifier).build()
    }
    publishEvent(
      message = jsonMapper.writeValueAsString(domainEvent),
      topic = domainEventsTopic,
      messageAttributes = messageAttributes,
      eventType = domainEvent.eventType,
    )
    expectNoMessagesOn(probationEventsQueue)
    expectNoMessagesOn(probationMergeEventsQueue)
    expectNoMessagesOn(prisonEventsQueue)
  }

  private fun publishEvent(
    message: String,
    topic: HmppsTopic?,
    messageAttributes: Map<String, MessageAttributeValue>,
    eventType: String,
  ): String? = topic?.publish(event = message, eventType = eventType, attributes = messageAttributes)?.messageId()

  fun probationMergeEventAndResponseSetup(
    sourceCrn: String,
    targetCrn: String,
    scenario: String = BASE_SCENARIO,
    currentScenarioState: String? = null,
    nextScenarioState: String? = null,
    apiResponseSetup: ApiResponseSetup = ApiResponseSetup(crn = targetCrn),
  ) {
    stubSingleProbationResponse(apiResponseSetup, scenario, currentScenarioState, nextScenarioState)
    publishDomainEvent(
      ProbationPersonMerged(
        additionalInformation = ProbationPersonMergedInfo(
          sourceCrn = sourceCrn,
          targetCrn = targetCrn,
        ),
      ),
    )
  }

  fun probationUnmergeEventAndResponseSetup(
    reactivatedCrn: String,
    unmergedCrn: String,
    scenario: String = BASE_SCENARIO,
    currentScenarioState: String = STARTED,
    nextScenarioState: String = STARTED,
    reactivatedSetup: ApiResponseSetup = ApiResponseSetup(crn = reactivatedCrn),
    unmergedSetup: ApiResponseSetup = ApiResponseSetup(crn = unmergedCrn),
  ) {
    stubSingleProbationResponse(reactivatedSetup, scenario, currentScenarioState, nextScenarioState)
    stubSingleProbationResponse(unmergedSetup, scenario, currentScenarioState, nextScenarioState)
    publishDomainEvent(
      ProbationPersonUnmerged(
        additionalInformation = ProbationPersonUnmergedInfo(
          reactivatedCrn = reactivatedCrn,
          unmergedCrn = unmergedCrn,
        ),
      ),
    )
  }

  fun probationCreateEventAndResponseSetup(
    apiResponseSetup: ApiResponseSetup,
    scenario: String = BASE_SCENARIO,
    currentScenarioState: String = STARTED,
    nextScenarioState: String = STARTED,
  ) {
    stubSingleProbationResponse(apiResponseSetup, scenario, currentScenarioState, nextScenarioState)
    publishDomainEvent(
      ProbationPersonCreated(
        personReference = PersonReference(listOf(PersonIdentifier("CRN", apiResponseSetup.crn!!))),
      ),
    )
  }

  fun probationUpdateEventAndResponseSetup(
    apiResponseSetup: ApiResponseSetup,
    scenario: String = BASE_SCENARIO,
    currentScenarioState: String = STARTED,
    nextScenarioState: String = STARTED,
  ) {
    stubSingleProbationResponse(apiResponseSetup, scenario, currentScenarioState, nextScenarioState)
    publishDomainEvent(
      ProbationPersonUpdated(
        eventType = PROBATION_PERSON_UPDATED,
        personReference = PersonReference(listOf(PersonIdentifier("CRN", apiResponseSetup.crn!!))),
      ),
    )
  }

  fun randomProbationAddress(deliusAddressId: Long? = null): ProbationAddress {
    val startDateTime = randomZonedDateTime()
    val endDateTime = startDateTime.plusYears(10)
    return ProbationAddress(
      noFixedAbode = true,
      startDateTime = startDateTime,
      endDateTime = endDateTime,
      postcode = randomPostcode(),
      fullAddress = randomFullAddress(),
      buildingName = randomName(),
      addressNumber = randomAddressNumber(),
      streetName = randomLowerCaseString(),
      district = randomName(),
      townCity = randomName(),
      county = randomName(),
      uprn = randomUprn(),
      deliusAddressId = deliusAddressId ?: randomDigit().toLong(),
      isVerified = randomBoolean(),
      notes = randomLowerCaseString(),
      status = ProbationAddressStatus(AddressStatusCode.entries.random().name, "description"),
      usage = ProbationAddressUsage(AddressUsageCode.entries.random().name, "description"),
      telephoneNumber = randomPhoneNumber(),
    )
  }

  fun stubGetProbationAddress(
    probationAddress: ProbationAddress,
    scenarioName: String = BASE_SCENARIO,
    currentScenarioState: String = STARTED,
    nextScenarioState: String = STARTED,
    status: Int = 200,
  ) {
    stubGetRequest(
      url = "/address/${probationAddress.deliusAddressId}",
      status = status,
      body = probationAddress(
        address = ApiResponseSetupAddress(
          noFixedAbode = probationAddress.noFixedAbode,
          startDateTime = probationAddress.startDateTime,
          endDateTime = probationAddress.endDateTime,
          postcode = probationAddress.postcode,
          fullAddress = probationAddress.fullAddress,
          buildingName = probationAddress.buildingName,
          addressNumber = probationAddress.addressNumber,
          streetName = probationAddress.streetName,
          district = probationAddress.district,
          townCity = probationAddress.townCity,
          county = probationAddress.county,
          deliusAddressId = probationAddress.deliusAddressId!!,
          isVerified = probationAddress.isVerified,
          status = ApiResponseSetupAddressStatus(probationAddress.status?.code, probationAddress.status?.description),
          usage = ApiResponseSetupAddressUsage(probationAddress.usage?.code, probationAddress.usage?.description),
          uprn = probationAddress.uprn,
          notes = probationAddress.notes,
          telephoneNumber = probationAddress.telephoneNumber,
        ),
      ),
      scenarioName = scenarioName,
      currentScenarioState = currentScenarioState,
      nextScenarioState = nextScenarioState,
    )
  }

  fun publishProbationAddressCreatedEvent(crn: String?, cprAddressId: UUID?, deliusAddressId: Long?, eventSource: DomainEventSource) {
    publishDomainEvent(
      ProbationAddressCreated(
        personReference = PersonReference(listOf(PersonIdentifier("CRN", crn!!))),
        additionalInformation = ProbationAddressCreatedInfo(
          cprAddressId = cprAddressId.toString(),
          deliusAddressId = deliusAddressId!!,
        ),
      ),
      eventSource,
    )
  }

  fun publishProbationPersonDeletedEvent(eventType: String = PROBATION_PERSON_DELETED, crn: String) {
    publishDomainEvent(
      ProbationPersonDeleted(
        eventType = eventType,
        personReference = PersonReference(listOf(PersonIdentifier("CRN", crn))),
      ),
    )
  }

  @BeforeEach
  fun beforeEachMessagingTest() {
    purgeQueueAndDlq(courtEventsQueue)
    purgeQueueAndDlq(probationEventsQueue)
    purgeQueueAndDlq(probationMergeEventsQueue)
    purgeQueueAndDlq(probationDeleteEventsQueue)
    purgeQueueAndDlq(prisonEventsQueue)
    purgeQueueAndDlq(testOnlyCourtEventsQueue)
    purgeQueueAndDlq(testOnlyCPRDomainEventsQueue)
    purgeQueueAndDlq(sasEventsQueue)
    purgeQueueAndDlq(probationAddressEventsFromCPRQueue)
  }

  fun purgeQueueAndDlq(hmppsQueue: HmppsQueue?) {
    hmppsQueue!!.sqsClient.purgeQueue(
      PurgeQueueRequest.builder().queueUrl(hmppsQueue.queueUrl).build(),
    ).get()
    hmppsQueue.sqsDlqClient!!.purgeQueue(
      PurgeQueueRequest.builder().queueUrl(hmppsQueue.dlqUrl).build(),
    ).get()
  }

  fun receiveDomainEventMessage(eventType: String, eventSource: DomainEventSource? = null): DomainEvent {
    val rawDomainEventMessage = awaitNotNull { consumeMessages(listOf(eventType)).firstOrNull() }
    val sqsMessage = rawDomainEventMessage.let { jsonMapper.readValue<SQSMessage>(it.body()) }
    assertThat(sqsMessage.messageAttributes?.eventType).isEqualTo(MessageAttribute(eventType))
    eventSource?.let {
      assertThat(sqsMessage.messageAttributes?.eventSource).isEqualTo(MessageAttribute(eventSource.identifier))
    }
    val domainEvent = jsonMapper.readValue<DomainEvent>(sqsMessage.message)
    assertThat(domainEvent.eventType).isEqualTo(eventType)
    return domainEvent
  }

  fun receiveDomainEventMessages(eventTypes: List<String>, eventSource: DomainEventSource? = null): List<DomainEvent> {
    val rawDomainEventMessages = consumeMessages(eventTypes)

    return rawDomainEventMessages.map {
      val sqsMessage = jsonMapper.readValue<SQSMessage>(it.body())
      assertThat(sqsMessage.messageAttributes?.eventType?.value).isIn(eventTypes)
      eventSource?.let {
        assertThat(sqsMessage.messageAttributes?.eventSource).isEqualTo(MessageAttribute(eventSource.identifier))
      }
      val domainEvent = jsonMapper.readValue<DomainEvent>(sqsMessage.message)
      assertThat(domainEvent.eventType).isIn(eventTypes)
      domainEvent
    }
  }

  private fun consumeMessages(eventTypes: List<String>, messages: MutableList<Message> = mutableListOf()): MutableList<Message> {
    messages.addAll(
      testOnlyCPRDomainEventsQueue!!.sqsClient.receiveMessage(
        ReceiveMessageRequest.builder().queueUrl(testOnlyCPRDomainEventsQueue!!.queueUrl)
          .maxNumberOfMessages(eventTypes.size).build(),
      )!!.get()!!.messages(),
    )
    if (messages.size < eventTypes.size) {
      return consumeMessages(eventTypes, messages)
    }
    return messages
  }
}
