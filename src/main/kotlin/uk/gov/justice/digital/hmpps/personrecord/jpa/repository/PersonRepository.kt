package uk.gov.justice.digital.hmpps.personrecord.jpa.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import java.time.LocalDateTime
import java.util.UUID

@Repository
interface PersonRepository : JpaRepository<PersonEntity, Long> {

  fun findByDefendantId(defendantId: String): PersonEntity?

  fun findByCId(cId: String): PersonEntity?

  fun findByCrn(crn: String): PersonEntity?

  fun findByPrisonNumber(prisonNumber: String): PersonEntity? = findByPrisonNumberAndSourceSystem(prisonNumber, NOMIS)

  fun findByPrisonNumberAndSourceSystem(prisonNumber: String, sourceSystem: SourceSystemType): PersonEntity?

  fun findByMergedTo(mergedTo: Long): List<PersonEntity?>

  fun findByMatchId(matchId: UUID): PersonEntity?

  fun countBySourceSystemAndMergedToIsNullAndPassiveStateFalse(sourceSystem: SourceSystemType): Long

  fun findByLastModifiedAfter(
    lastModifiedAfter: LocalDateTime,
  ): MutableList<PersonEntity>

  fun findAllByMergedToNullAndPassiveState(passiveState: Boolean, pageable: Pageable): Page<PersonEntity>

  @Query(value = "SELECT nextval('prison_number_sequence')", nativeQuery = true)
  fun nextPrisonNumberIndex(): Long
}
