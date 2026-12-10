package uk.gov.justice.digital.hmpps.personrecord.message.processors.prison

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.kotlin.eq
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ContactEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.service.person.FindPerson.ByPrisonNumber
import uk.gov.justice.digital.hmpps.personrecord.service.person.PersonService
import uk.gov.justice.digital.hmpps.personrecord.service.person.PrisonPersonServiceProxy
import uk.gov.justice.digital.hmpps.personrecord.service.person.PrisonPersonServiceProxyImpl
import uk.gov.justice.digital.hmpps.personrecord.service.person.PrisonPersonServiceProxyProd
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber

@Suppress("SpringJavaInjectionPointsAutowiringInspection")
@SpringJUnitConfig(PrisonPersonServiceProxyProd::class, PrisonPersonServiceProxyImpl::class)
class PrisonPersonServiceProxyTest {
  private val prisonNumber = randomPrisonNumber()
  private val person = Person(sourceSystem = NOMIS, prisonNumber = prisonNumber)
  private val personEntity = PersonEntity.new(NOMIS)
  private val findPerson = ByPrisonNumber(prisonNumber)

  @MockitoBean
  private lateinit var personService: PersonService

  @MockitoBean
  private lateinit var personRepository: PersonRepository

  @BeforeEach
  fun setUp() {
    whenever(personRepository.findByPrisonNumber(prisonNumber)).thenReturn(personEntity)
  }

  @Nested
  @ActiveProfiles("prod")
  inner class ProdProfileTest(@Autowired private val prisonPersonServiceProxy: PrisonPersonServiceProxy) {

    @Test
    fun `uses the correct prison person service proxy for the active profile`() {
      assertThat(prisonPersonServiceProxy).isInstanceOf(PrisonPersonServiceProxyProd::class.java)
    }

    @Test
    fun `delegates update to the personService`() {
      prisonPersonServiceProxy.processPersonUpdate(person, findPerson)

      verify(personService).processPerson(
        person = eq(person),
        childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class)),
        findPerson = eq(findPerson),
      )
    }

    @Test
    fun `delegates create to the personService`() {
      prisonPersonServiceProxy.processPersonCreate(person, findPerson)

      verify(personService).processPerson(
        person = eq(person),
        childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class)),
        findPerson = eq(findPerson),
      )
    }
  }

  @Nested
  @ActiveProfiles("preprod")
  inner class PreProdProfileTest(@Autowired private val prisonPersonServiceProxy: PrisonPersonServiceProxy) {

    @Test
    fun `uses the correct prison person service proxy for the active profile`() {
      assertThat(prisonPersonServiceProxy).isInstanceOf(PrisonPersonServiceProxyImpl::class.java)
    }

    @Test
    fun `delegates update to the personService`() {
      prisonPersonServiceProxy.processPersonUpdate(person, findPerson)

      verify(personService).processPerson(
        person = eq(person),
        childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class, PseudonymEntity::class, ReferenceEntity::class)),
        findPerson = eq(findPerson),
      )
    }

    @Test
    fun `delegates create to the personService`() {
      prisonPersonServiceProxy.processPersonCreate(person, findPerson)

      verify(personService).processPerson(
        person = eq(person),
        childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class, PseudonymEntity::class, ReferenceEntity::class)),
        findPerson = eq(findPerson),
      )
    }
  }

  @Nested
  @ActiveProfiles("dev")
  inner class DevProfileTest(@Autowired private val prisonPersonServiceProxy: PrisonPersonServiceProxy) {

    @Test
    fun `uses the correct prison person service proxy for the active profile`() {
      assertThat(prisonPersonServiceProxy).isInstanceOf(PrisonPersonServiceProxyImpl::class.java)
    }

    @Test
    fun `delegates update to the personService`() {
      prisonPersonServiceProxy.processPersonUpdate(person, findPerson)

      verify(personService).processPerson(
        person = eq(person),
        childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class, PseudonymEntity::class, ReferenceEntity::class)),
        findPerson = eq(findPerson),
      )
    }

    @Test
    fun `delegates create to the personService`() {
      prisonPersonServiceProxy.processPersonCreate(person, findPerson)

      verify(personService).processPerson(
        person = eq(person),
        childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class, PseudonymEntity::class, ReferenceEntity::class)),
        findPerson = eq(findPerson),
      )
    }
  }

  @Nested
  @ActiveProfiles("test")
  inner class NonProdProfileTest(@Autowired private val prisonPersonServiceProxy: PrisonPersonServiceProxy) {

    @Test
    fun `uses the correct prison person service proxy for the active profile`() {
      assertThat(prisonPersonServiceProxy).isInstanceOf(PrisonPersonServiceProxyImpl::class.java)
    }

    @Test
    fun `delegates update to the personService`() {
      prisonPersonServiceProxy.processPersonUpdate(person, findPerson)

      verify(personService).processPerson(
        person = eq(person),
        childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class, PseudonymEntity::class, ReferenceEntity::class)),
        findPerson = eq(findPerson),
      )
    }

    @Test
    fun `delegates create to the personService`() {
      prisonPersonServiceProxy.processPersonCreate(person, findPerson)

      verify(personService).processPerson(
        person = eq(person),
        childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class, PseudonymEntity::class, ReferenceEntity::class)),
        findPerson = eq(findPerson),
      )
    }
  }
}
