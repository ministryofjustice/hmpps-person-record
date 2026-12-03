package uk.gov.justice.digital.hmpps.personrecord.jpa.repository

import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ReferenceEntity
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import java.util.UUID

@Repository
interface ReferenceRepository : JpaRepository<ReferenceEntity, Long> {
  fun findByUpdateId(updateId: UUID): ReferenceEntity?

  fun findAllByIdentifierTypeOrderById(identifierType: IdentifierType, pageable: Pageable): Slice<ReferenceEntity>
}
