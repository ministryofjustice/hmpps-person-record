package uk.gov.justice.digital.hmpps.personrecord.jobs

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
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
import kotlin.time.measureTime

@Component
@ConditionalOnProperty(name = ["batch.enabled"], havingValue = "true")
class IdentifierTypesMigrationJob(
  private val retryableIdentifierTypeMigrator: RetryableIdentifierTypeMigrator,
) : BatchJob {
  override val jobName = "IDENTIFIER_TYPES_MIGRATION"

  override fun run() {
    migrate(from = NATIONAL_INSURANCE_NUMBER, to = NINO)
    migrate(from = DRIVER_LICENSE_NUMBER, to = DL)
    migrate(from = DRL, to = DL)
    migrate(from = PST, to = PASS)
    migrate(from = AI02, to = NOMS)
  }

  private fun migrate(from: IdentifierType, to: IdentifierType) {
    var totalMigrated = 0L
    val elapsedTime = measureTime {
      do {
        val migrated = retryableIdentifierTypeMigrator.migrateBatch(from, to, BATCH_SIZE)
        totalMigrated += migrated
        log.info("$jobName migrated $totalMigrated $from references to $to")
      } while (migrated == BATCH_SIZE)
    }
    log.info("$jobName finished migrating $from to $to, total elements: $totalMigrated, elapsed time: $elapsedTime")
  }

  companion object {
    private const val BATCH_SIZE = 1000
    private val log = LoggerFactory.getLogger(this::class.java)
  }
}
