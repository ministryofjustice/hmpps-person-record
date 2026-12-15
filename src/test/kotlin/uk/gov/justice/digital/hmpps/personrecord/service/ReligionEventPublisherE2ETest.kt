package uk.gov.justice.digital.hmpps.personrecord.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod.PUT
import org.springframework.http.HttpStatus.CREATED
import org.springframework.http.HttpStatus.NO_CONTENT
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PERSON_RECORD_SYSCON_SYNC_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PRISON_API_READ_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonReligionInsertRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonReligionSaveResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.SyncPrisonReligionUpdateRequest
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_RELIGION_CREATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CPR_PRISON_RELIGION_UPDATED
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprReligionCreated
import uk.gov.justice.digital.hmpps.personrecord.client.model.sqs.messages.domainevent.CprReligionUpdated
import uk.gov.justice.digital.hmpps.personrecord.config.E2ETestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.prison.PrisonReligionEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.prison.PrisonReligionRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.ReligionCode
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource.CPR
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import java.time.LocalDateTime

class ReligionEventPublisherE2ETest(
  @Autowired private val prisonReligionRepository: PrisonReligionRepository,
) : E2ETestBase() {

  @Test
  fun `should publish a CPR religion created domain event when a religion is created in nomis`() {
    val prisonNumber = randomPrisonNumber()
    createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))

    val cprReligionId = sendPostRequestAsserted<PrisonReligionSaveResponse>(
      url = "/syscon-sync/person/$prisonNumber/religion",
      body = createPrisonReligionHistory(),
      roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
      expectedStatus = CREATED,
    ).returnResult().responseBody!!.religionMappings.cprReligionId

    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val domainEvent = receiveDomainEventMessage(CPR_PRISON_RELIGION_CREATED, NOMIS) as CprReligionCreated
    assertThat(domainEvent.description).isEqualTo("A prison religion has been created for a person")
    assertThat(domainEvent.detailUrl).isEqualTo("http://localhost:8080/person/prison/$prisonNumber/religion/$cprReligionId")
    assertThat(domainEvent.additionalInformation.cprReligionId.toString()).isEqualTo(cprReligionId)
    assertThat(domainEvent.occurredAt).isNotNull()
    assertThat(domainEvent.personReference.identifiers?.size).isEqualTo(1)
    assertThat(domainEvent.personReference.identifiers?.get(0)?.type).isEqualTo("prisonNumber")
    assertThat(domainEvent.personReference.identifiers?.get(0)?.value).isEqualTo(prisonNumber)
  }

  @Test
  fun `should publish a CPR religion created domain event when a religion is created through CPR`() {
    val prisonNumber = randomPrisonNumber()
    createPersonWithNewKey(createRandomPrisonPersonDetails(prisonNumber))
    val request = PrisonReligionInsertRequest(
      religionCode = ReligionCode.AGNO,
      comment = "Requested update",
      userId = "A user",
    )

    sendRequestAsserted<Unit>(
      url = "/person/prison/$prisonNumber/religion",
      body = request,
      roles = listOf(PRISON_API_READ_WRITE),
      expectedStatus = NO_CONTENT,
      methodType = PUT,
    )
    val cprReligionId = prisonReligionRepository.findByPrisonNumberAndCurrentPrisonRecordType(prisonNumber)!!.updateId.toString()

    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val domainEvent = receiveDomainEventMessage(CPR_PRISON_RELIGION_CREATED, CPR) as CprReligionCreated
    assertThat(domainEvent.description).isEqualTo("A prison religion has been created for a person")
    assertThat(domainEvent.detailUrl).isEqualTo("http://localhost:8080/person/prison/$prisonNumber/religion/$cprReligionId")
    assertThat(domainEvent.additionalInformation.cprReligionId.toString()).isEqualTo(cprReligionId)
    assertThat(domainEvent.occurredAt).isNotNull()
    assertThat(domainEvent.personReference.identifiers?.size).isEqualTo(1)
    assertThat(domainEvent.personReference.identifiers?.get(0)?.type).isEqualTo("prisonNumber")
    assertThat(domainEvent.personReference.identifiers?.get(0)?.value).isEqualTo(prisonNumber)
  }

  @Test
  fun `should publish a CPR religion updated domain event when a religion is updated in nomis`() {
    val prisonNumber = randomPrisonNumber()
    val cprReligionId = prisonReligionRepository.saveAndFlush(PrisonReligionEntity.from(prisonNumber, createPrisonReligionHistory())).updateId.toString()

    sendRequestAsserted<Unit>(
      url = "/syscon-sync/person/$prisonNumber/religion/$cprReligionId",
      body = SyncPrisonReligionUpdateRequest(
        modifyUserId = "A user",
        modifyDateTime = LocalDateTime.now(),
        comments = "Comments",
      ),
      roles = listOf(PERSON_RECORD_SYSCON_SYNC_WRITE),
      expectedStatus = NO_CONTENT,
      methodType = PUT,
    )

    expectOneMessageOn(testOnlyCPRDomainEventsQueue)
    val domainEvent = receiveDomainEventMessage(CPR_PRISON_RELIGION_UPDATED, NOMIS) as CprReligionUpdated
    assertThat(domainEvent.description).isEqualTo("A prison religion has been updated for a person")
    assertThat(domainEvent.detailUrl).isEqualTo("http://localhost:8080/person/prison/$prisonNumber/religion/$cprReligionId")
    assertThat(domainEvent.additionalInformation.cprReligionId.toString()).isEqualTo(cprReligionId)
    assertThat(domainEvent.occurredAt).isNotNull()
    assertThat(domainEvent.personReference.identifiers?.size).isEqualTo(1)
    assertThat(domainEvent.personReference.identifiers?.get(0)?.type).isEqualTo("prisonNumber")
    assertThat(domainEvent.personReference.identifiers?.get(0)?.value).isEqualTo(prisonNumber)
  }
}
