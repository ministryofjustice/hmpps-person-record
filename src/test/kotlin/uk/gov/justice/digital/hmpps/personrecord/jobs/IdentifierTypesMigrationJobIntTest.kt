package uk.gov.justice.digital.hmpps.personrecord.jobs

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import uk.gov.justice.digital.hmpps.personrecord.config.IntegrationTestBase
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.ReferenceRepository
import uk.gov.justice.digital.hmpps.personrecord.model.person.Reference
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.AI02
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.DL
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.DRIVER_LICENSE_NUMBER
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.DRL
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.NATIONAL_INSURANCE_NUMBER
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.NINO
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.NOMS
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PASS
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType.PST
import uk.gov.justice.digital.hmpps.personrecord.test.randomName

class IdentifierTypesMigrationJobIntTest(
  @Autowired private val referenceRepository: ReferenceRepository,
  @Autowired private val transactionTemplate: TransactionTemplate,
) : IntegrationTestBase() {

  @ParameterizedTest(name = "should migrate {0} references to {1}")
  @MethodSource("identifierTypeMigrations")
  fun `should migrate deprecated identifier types`(from: IdentifierType, to: IdentifierType) {
    val people = List(20) {
      createPersonWithNewKey(
        createRandomProbationPersonDetails().copy(references = listOf(Reference(from, randomName()))),
      )
    }

    IdentifierTypesMigrationJob(RetryableIdentifierTypeMigrator(referenceRepository, transactionTemplate)).run()

    people.forEach { person ->
      val references = personRepository.findById(person.id!!).get().references
      assertThat(references.map { it.identifierType }).containsExactly(to)
    }
  }

  companion object {
    @JvmStatic
    fun identifierTypeMigrations(): List<Arguments> = listOf(
      Arguments.of(NATIONAL_INSURANCE_NUMBER, NINO),
      Arguments.of(DRIVER_LICENSE_NUMBER, DL),
      Arguments.of(DRL, DL),
      Arguments.of(PST, PASS),
      Arguments.of(AI02, NOMS),
    )
  }
}
