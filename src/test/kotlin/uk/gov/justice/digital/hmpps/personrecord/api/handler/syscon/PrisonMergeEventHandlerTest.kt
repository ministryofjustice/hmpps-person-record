package uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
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
import uk.gov.justice.digital.hmpps.personrecord.api.handler.prison.PrisonReligionMergeHandler
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonAddressesAndContactsRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonAliasesAndIdentifiersRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonMerge
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.response.SysconAddressesAndContactsResponseBody
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.response.SysconAliasesAndIdentifiersResponseBody
import uk.gov.justice.digital.hmpps.personrecord.client.PrisonerSearchClient
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ContactEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.model.person.Person
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.service.person.MergeService
import uk.gov.justice.digital.hmpps.personrecord.test.randomPrisonNumber

@Suppress("SpringJavaInjectionPointsAutowiringInspection")
@SpringJUnitConfig(PrisonMergeEventHandlerProd::class, PrisonMergeEventHandlerNonProd::class)
class PrisonMergeEventHandlerTest {
  private val fromPrisonNumber = randomPrisonNumber()
  private val toPrisonNumber = randomPrisonNumber()
  private val person = Person(sourceSystem = NOMIS)
  private val fromPersonEntity = PersonEntity.new(NOMIS)
  private val toPersonEntity = PersonEntity.new(NOMIS)
  private val addressesAndContactsRequest = SyncPrisonAddressesAndContactsRequest(addresses = emptyList(), contacts = emptyList())
  private val aliasesAndIdentifiersRequest = SyncPrisonAliasesAndIdentifiersRequest(aliases = emptyList())
  private val prisonMerge = SyncPrisonMerge(
    fromPrisonNumber = fromPrisonNumber,
    toPrisonAddressesAndContactsRequest = addressesAndContactsRequest,
    toPrisonAliasesAndIdentifiersRequest = aliasesAndIdentifiersRequest,
  )
  private val addressesAndContactsResponse = SysconAddressesAndContactsResponseBody(toPrisonNumber, emptyList(), emptyList())
  private val aliasesAndIdentifiersResponse = SysconAliasesAndIdentifiersResponseBody(toPrisonNumber, emptyList())

  @MockitoBean
  private lateinit var personRepository: PersonRepository

  @MockitoBean
  private lateinit var mergeService: MergeService

  @MockitoBean
  private lateinit var prisonerSearchClient: PrisonerSearchClient

  @MockitoBean
  private lateinit var prisonReligionMergeHandler: PrisonReligionMergeHandler

  @MockitoBean
  private lateinit var syncPersonContactsAndAddressesInsertHandler: SyncPersonContactsAndAddressesInsertHandler

  @MockitoBean
  private lateinit var syncPersonPseudonymsAndReferencesInsertHandler: SyncPersonPseudonymsAndReferencesInsertHandler

  @BeforeEach
  fun setUp() {
    whenever(prisonerSearchClient.getPrisoner(toPrisonNumber)).thenReturn(person)
    whenever(personRepository.findByPrisonNumber(fromPrisonNumber)).thenReturn(fromPersonEntity)
    whenever(personRepository.findByPrisonNumber(toPrisonNumber)).thenReturn(toPersonEntity)
    whenever(syncPersonContactsAndAddressesInsertHandler.insertAddressesAndContacts(toPersonEntity, addressesAndContactsRequest))
      .thenReturn(addressesAndContactsResponse)
    whenever(syncPersonPseudonymsAndReferencesInsertHandler.insertPseudonymsAndReferences(toPersonEntity, aliasesAndIdentifiersRequest))
      .thenReturn(aliasesAndIdentifiersResponse)
  }

  private fun assertMergeIgnoresPseudonymsAndReferences(prisonMergeEventHandler: PrisonMergeEventHandler) {
    val result = prisonMergeEventHandler.handleMerge(toPrisonNumber, prisonMerge)

    assertThat(result.sysconAliasesAndIdentifiersResponseBody).isNull()
    // We do not call the handler to insert pseudonyms and references
    verifyNoInteractions(syncPersonPseudonymsAndReferencesInsertHandler)
    verify(mergeService).processMerge(
      from = eq(fromPersonEntity),
      to = eq(toPersonEntity),
      person = eq(person),
      personChangeChecker = any(),
      // We continue to use the search result to populate pseudonyms and references
      childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class)),
    )
  }

  private fun assertMergeSyncsPseudonymsAndReferences(prisonMergeEventHandler: PrisonMergeEventHandler) {
    val result = prisonMergeEventHandler.handleMerge(toPrisonNumber, prisonMerge)

    assertThat(result.sysconAliasesAndIdentifiersResponseBody).isEqualTo(aliasesAndIdentifiersResponse)
    // We call the handler to insert pseudonyms and references
    verify(syncPersonPseudonymsAndReferencesInsertHandler).insertPseudonymsAndReferences(toPersonEntity, aliasesAndIdentifiersRequest)
    verify(mergeService).processMerge(
      from = eq(fromPersonEntity),
      to = eq(toPersonEntity),
      person = eq(person),
      personChangeChecker = any(),
      // We no longer use the search result to populate pseudonyms and references
      childrenToIgnore = eq(setOf(AddressEntity::class, ContactEntity::class, PseudonymEntity::class, ReferenceEntity::class)),
    )
  }

  @Nested
  @ActiveProfiles("prod")
  inner class ProdProfileTest(@Autowired private val prisonMergeEventHandler: PrisonMergeEventHandler) {

    @Test
    fun `uses the correct prison merge event handler for the active profile`() {
      assertThat(prisonMergeEventHandler).isInstanceOf(PrisonMergeEventHandlerProd::class.java)
    }

    @Test
    fun `merge does not sync pseudonyms and references`() {
      assertMergeIgnoresPseudonymsAndReferences(prisonMergeEventHandler)
    }
  }

  @Nested
  @ActiveProfiles("preprod")
  inner class PreProdProfileTest(@Autowired private val prisonMergeEventHandler: PrisonMergeEventHandler) {

    @Test
    fun `uses the correct prison merge event handler for the active profile`() {
      assertThat(prisonMergeEventHandler).isInstanceOf(PrisonMergeEventHandlerProd::class.java)
    }

    @Test
    fun `merge does not sync pseudonyms and references`() {
      assertMergeIgnoresPseudonymsAndReferences(prisonMergeEventHandler)
    }
  }

  @Nested
  @ActiveProfiles("dev")
  inner class DevProfileTest(@Autowired private val prisonMergeEventHandler: PrisonMergeEventHandler) {

    @Test
    fun `uses the correct prison merge event handler for the active profile`() {
      assertThat(prisonMergeEventHandler).isInstanceOf(PrisonMergeEventHandlerNonProd::class.java)
    }

    @Test
    fun `merge syncs pseudonyms and references`() {
      assertMergeSyncsPseudonymsAndReferences(prisonMergeEventHandler)
    }
  }

  @Nested
  @ActiveProfiles("test")
  inner class NonProdProfileTest(@Autowired private val prisonMergeEventHandler: PrisonMergeEventHandler) {

    @Test
    fun `uses the correct prison merge event handler for the active profile`() {
      assertThat(prisonMergeEventHandler).isInstanceOf(PrisonMergeEventHandlerNonProd::class.java)
    }

    @Test
    fun `merge syncs pseudonyms and references`() {
      assertMergeSyncsPseudonymsAndReferences(prisonMergeEventHandler)
    }
  }
}
