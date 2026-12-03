package uk.gov.justice.digital.hmpps.personrecord.jobs

import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import uk.gov.justice.digital.hmpps.personrecord.jpa.DatabaseRetryable
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.ReferenceRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType

@Component
class RetryableIdentifierTypeMigrator(
  private val referenceRepository: ReferenceRepository,
  private val transactionTemplate: TransactionTemplate,
) {

  @DatabaseRetryable
  fun migrateBatch(from: IdentifierType, to: IdentifierType, batchSize: Int): Int = transactionTemplate.execute {
    val references = referenceRepository.findAllByIdentifierTypeOrderById(from, PageRequest.of(0, batchSize))
    references.content.forEach { it.identifierType = to }
    referenceRepository.saveAll(references.content)
    references.numberOfElements
  }
}
