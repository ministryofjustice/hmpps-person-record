package uk.gov.justice.digital.hmpps.personrecord.service.person

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import uk.gov.justice.digital.hmpps.personrecord.config.IntegrationTestBase
import uk.gov.justice.digital.hmpps.personrecord.model.identifiers.PrisonNumber

class PrisonNumberGeneratorIntTest(
  @Autowired private val prisonNumberGenerator: PrisonNumberGenerator,
) : IntegrationTestBase() {

  @Test
  fun `should generate sequential prison numbers starting from the C prefix`() {
    val first = prisonNumberGenerator.next()
    val second = prisonNumberGenerator.next()

    assertThat(PrisonNumber.toIndex(first)).isGreaterThanOrEqualTo(PrisonNumber.toIndex("C0001AA"))
    assertThat(PrisonNumber.toIndex(second)).isEqualTo(PrisonNumber.toIndex(first) + 1)
  }
}
