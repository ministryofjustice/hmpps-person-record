package uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.PrisonAlias
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.response.SysconAliasMapping
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PrisonPseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.service.person.GetPerson.ByPrisonNumber
import uk.gov.justice.digital.hmpps.personrecord.service.person.PersonService
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber
import java.time.LocalDateTime

@Suppress("SpringJavaInjectionPointsAutowiringInspection")
@SpringJUnitConfig(SysconSyncPseudonymHandlerProd::class, SysconSyncPseudonymHandlerImpl::class)
class SysconSyncPseudonymHandlerTest {
  private val prisonNumber = randomPrisonNumber()
  private val prisonAlias = PrisonAlias(
    nomisOffenderId = 10000L,
    isPrimary = true,
    createDateTime = LocalDateTime.of(2020, 1, 1, 12, 0),
    createUserId = "createUserId",
  )

  @MockitoBean
  private lateinit var personRepository: PersonRepository

  @MockitoBean
  private lateinit var pseudonymRepository: PseudonymRepository

  @MockitoBean
  private lateinit var prisonPseudonymRepository: PrisonPseudonymRepository

  @MockitoBean
  private lateinit var personService: PersonService

  @Nested
  @ActiveProfiles("prod")
  inner class ProdProfileTest(@Autowired private val sysconSyncPseudonymHandler: SysconSyncPseudonymHandler) {

    @Test
    fun `uses the correct pseudonym handler for the active profile`() {
      assertThat(sysconSyncPseudonymHandler).isInstanceOf(SysconSyncPseudonymHandlerProd::class.java)
    }

    @Test
    fun `insert creates a person when the person does not exist`() {
      whenever(personRepository.findByPrisonNumber(prisonNumber)).thenReturn(null)
      whenever(personService.processCreate(eq(NOMIS), any())).thenReturn(PersonEntity.new(NOMIS))

      sysconSyncPseudonymHandler.handleInsert(prisonNumber, prisonAlias)

      verify(personService).processCreate(eq(NOMIS), any())
    }

    @Test
    fun `does not insert a pseudonym when the person exists`() {
      whenever(personRepository.findByPrisonNumber(prisonNumber)).thenReturn(PersonEntity.new(NOMIS))

      val result = sysconSyncPseudonymHandler.handleInsert(prisonNumber, prisonAlias)

      assertThat(result).isEqualTo(SysconAliasMapping())
      verifyNoInteractions(personService, pseudonymRepository, prisonPseudonymRepository)
    }
  }

  @Nested
  @ActiveProfiles("preprod")
  inner class PreProdProfileTest(@Autowired private val sysconSyncPseudonymHandler: SysconSyncPseudonymHandler) {

    @Test
    fun `uses the correct pseudonym handler for the active profile`() {
      assertThat(sysconSyncPseudonymHandler).isInstanceOf(SysconSyncPseudonymHandlerImpl::class.java)
    }

    @Test
    fun `insert creates a person when the person does not exist`() {
      whenever(personRepository.findByPrisonNumber(prisonNumber)).thenReturn(null)
      whenever(personService.processCreate(eq(NOMIS), any())).thenReturn(PersonEntity.new(NOMIS))

      sysconSyncPseudonymHandler.handleInsert(prisonNumber, prisonAlias)

      verify(personService).processCreate(eq(NOMIS), any())
    }

    @Test
    fun `insert a pseudonym when the person exists`() {
      val personEntity = PersonEntity.new(NOMIS).also { it.prisonNumber = prisonNumber }
      whenever(personRepository.findByPrisonNumber(prisonNumber)).thenReturn(personEntity)

      sysconSyncPseudonymHandler.handleInsert(prisonNumber, prisonAlias)

      verify(personService).processUpdateAndPublish(eq(ByPrisonNumber(prisonNumber)), any<(PersonEntity) -> Any>())
    }
  }

  @Nested
  @ActiveProfiles("dev")
  inner class DevProfileTest(@Autowired private val sysconSyncPseudonymHandler: SysconSyncPseudonymHandler) {

    @Test
    fun `uses the correct pseudonym handler for the active profile`() {
      assertThat(sysconSyncPseudonymHandler).isInstanceOf(SysconSyncPseudonymHandlerImpl::class.java)
    }

    @Test
    fun `insert creates a person when the person does not exist`() {
      whenever(personRepository.findByPrisonNumber(prisonNumber)).thenReturn(null)
      whenever(personService.processCreate(eq(NOMIS), any())).thenReturn(PersonEntity.new(NOMIS))

      sysconSyncPseudonymHandler.handleInsert(prisonNumber, prisonAlias)

      verify(personService).processCreate(eq(NOMIS), any())
    }

    @Test
    fun `insert a pseudonym when the person exists`() {
      val personEntity = PersonEntity.new(NOMIS).also { it.prisonNumber = prisonNumber }
      whenever(personRepository.findByPrisonNumber(prisonNumber)).thenReturn(personEntity)

      sysconSyncPseudonymHandler.handleInsert(prisonNumber, prisonAlias)

      verify(personService).processUpdateAndPublish(eq(ByPrisonNumber(prisonNumber)), any<(PersonEntity) -> Any>())
    }
  }

  @Nested
  @ActiveProfiles("test")
  inner class NonProdProfileTest(@Autowired private val sysconSyncPseudonymHandler: SysconSyncPseudonymHandler) {

    @Test
    fun `uses the correct pseudonym handler for the active profile`() {
      assertThat(sysconSyncPseudonymHandler).isInstanceOf(SysconSyncPseudonymHandlerImpl::class.java)
    }

    @Test
    fun `insert creates a person when the person does not exist`() {
      whenever(personRepository.findByPrisonNumber(prisonNumber)).thenReturn(null)
      whenever(personService.processCreate(eq(NOMIS), any())).thenReturn(PersonEntity.new(NOMIS))

      sysconSyncPseudonymHandler.handleInsert(prisonNumber, prisonAlias)

      verify(personService).processCreate(eq(NOMIS), any())
    }

    @Test
    fun `insert a pseudonym when the person exists`() {
      val personEntity = PersonEntity.new(NOMIS).also { it.prisonNumber = prisonNumber }
      whenever(personRepository.findByPrisonNumber(prisonNumber)).thenReturn(personEntity)

      sysconSyncPseudonymHandler.handleInsert(prisonNumber, prisonAlias)

      verify(personService).processUpdateAndPublish(eq(ByPrisonNumber(prisonNumber)), any<(PersonEntity) -> Any>())
    }
  }
}
