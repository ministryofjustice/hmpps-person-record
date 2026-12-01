package uk.gov.justice.digital.hmpps.personrecord.config

import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.test.web.reactive.server.expectBody
import software.amazon.awssdk.services.sns.SnsAsyncClient
import software.amazon.awssdk.services.sns.model.PublishRequest
import software.amazon.awssdk.services.sns.model.PublishResponse
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.QUEUE_ADMIN
import uk.gov.justice.hmpps.sqs.HmppsQueueService
import uk.gov.justice.hmpps.sqs.HmppsTopic
import uk.gov.justice.hmpps.test.kotlin.auth.JwtAuthorisationHelper
import java.util.UUID
import java.util.concurrent.CompletableFuture

@TestPropertySource(properties = ["spring.autoconfigure.exclude=uk.gov.justice.hmpps.sqs.HmppsSqsConfiguration"])
@Import(WebTestBase.WebTestConfigWithNoQueues::class)
@AutoConfigureWebTestClient
abstract class WebTestBase : IntegrationTestBase() {

  @Autowired
  lateinit var webTestClient: WebTestClient

  @Autowired
  internal lateinit var jwtAuthorisationHelper: JwtAuthorisationHelper

  fun WebTestClient.RequestHeadersSpec<*>.authorised(roles: List<String> = listOf(QUEUE_ADMIN)): WebTestClient.RequestBodySpec = headers(jwtAuthorisationHelper.setAuthorisationHeader(roles = roles)) as WebTestClient.RequestBodySpec

  final inline fun <reified T : Any> sendPostRequestAsserted(
    url: String,
    body: Any,
    roles: List<String>,
    expectedStatus: HttpStatus,
    sendAuthorised: Boolean = true,
  ): WebTestClient.BodySpec<T, *> = sendRequestAsserted(url, body, roles, expectedStatus, sendAuthorised, HttpMethod.POST)

  final inline fun <reified T : Any> sendPutRequestAsserted(
    url: String,
    body: Any,
    roles: List<String>,
    expectedStatus: HttpStatus,
    sendAuthorised: Boolean = true,
  ): WebTestClient.BodySpec<T, *> = sendRequestAsserted(url, body, roles, expectedStatus, sendAuthorised, HttpMethod.PUT)

  final inline fun <reified T : Any> sendGetRequestAsserted(
    url: String,
    roles: List<String>,
    expectedStatus: HttpStatus,
    sendAuthorised: Boolean = true,
  ): WebTestClient.BodySpec<T, *> = sendRequestAsserted(url, null, roles, expectedStatus, sendAuthorised, HttpMethod.GET)

  final inline fun <reified T : Any> sendDeleteRequestAsserted(
    url: String,
    roles: List<String>,
    expectedStatus: HttpStatus,
    sendAuthorised: Boolean = true,
  ): WebTestClient.BodySpec<T, *> = sendRequestAsserted(url, null, roles, expectedStatus, sendAuthorised, HttpMethod.DELETE)

  final inline fun <reified T : Any> sendRequestAsserted(
    url: String,
    body: Any?,
    roles: List<String>,
    expectedStatus: HttpStatus,
    sendAuthorised: Boolean = true,
    methodType: HttpMethod,
  ): WebTestClient.BodySpec<T, *> {
    val requestSpec = webTestClient
      .method(methodType)
      .uri(url)
      .contentType(MediaType.APPLICATION_JSON)

    val requestSpecReady = when (methodType) {
      HttpMethod.GET, HttpMethod.DELETE -> requestSpec
      else -> requestSpec.bodyValue(body!!)
    }

    val responseSpec = when (sendAuthorised) {
      true -> requestSpecReady.authorised(roles).exchange()
      false -> requestSpecReady.exchange()
    }.expectStatus().isEqualTo(expectedStatus.value())
    return responseSpec.expectBody<T>()
  }

  @TestConfiguration
  class WebTestConfigWithNoQueues {
    @Bean
    fun hmppsQueueService(): HmppsQueueService {
      val hmppsQueueService = Mockito.mock(HmppsQueueService::class.java)
      val mockClient = Mockito.mock(SnsAsyncClient::class.java)
      val response = PublishResponse.builder().messageId(UUID.randomUUID().toString()).build()

      whenever(mockClient.publish(any<PublishRequest>()))
        .thenReturn(CompletableFuture.completedFuture(response))

      whenever(hmppsQueueService.findByTopicId("cprcourtcasestopic")).thenReturn(
        HmppsTopic(
          id = "mock",
          arn = "mock",
          mockClient,
        ),
      )

      whenever(hmppsQueueService.findByTopicId("domainevents")).thenReturn(
        HmppsTopic(
          id = "mock",
          arn = "mock",
          mockClient,
        ),
      )

      return hmppsQueueService
    }
  }
}
