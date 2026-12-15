package uk.gov.justice.digital.hmpps.personrecord.service.person

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonKeyEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.cluster.ClusterChanged
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.person.PersonDeleted
import uk.gov.justice.digital.hmpps.personrecord.service.recluster.ReclusterService
import uk.gov.justice.digital.hmpps.personrecord.service.search.PersonMatchService
import java.util.UUID

@Component
class PersonDeletionService(
  private val personRepository: PersonRepository,
  private val personMatchService: PersonMatchService,
  private val publisher: ApplicationEventPublisher,
  private val reclusterService: ReclusterService,
  private val personKeyDeletionService: PersonKeyDeletionService,
) {

  // beforeDelete is invoked for the person and every record merged into it, for source specific clean up
  @Transactional
  fun processDelete(beforeDelete: (PersonEntity) -> Unit = {}, personCallback: () -> PersonEntity?) = personCallback()?.let { personEntity ->
    val cluster = personEntity.personKey
    personEntity.deleteClusterIfNoRecordsLeft()
    personEntity.delete(beforeDelete)
    personEntity.deleteFromPersonMatch()
    personEntity.deletePersonEntityThatWasMergedIntoThisOneRecursively(beforeDelete)

    val personsOnCluster = cluster.getRecordsLeftOnCluster(personEntity.matchId)
    if (hasRecordsLeftOnCluster(personsOnCluster)) {
      personsOnCluster!!.forEach { reclusterService.recluster(it) }
      publisher.publishEvent(ClusterChanged(cluster!!))
    }
  }

  private fun PersonKeyEntity?.getRecordsLeftOnCluster(matchId: UUID) = this?.personEntities?.filter { it.matchId != matchId }

  private fun hasRecordsLeftOnCluster(personsOnCluster: List<PersonEntity>?): Boolean = personsOnCluster?.isNotEmpty() == true

  private fun PersonEntity.deleteClusterIfNoRecordsLeft() {
    if (this.personKey?.hasOneRecord() == true) {
      personKeyDeletionService.deletePersonKey(this.personKey!!, this)
    }
  }

  private fun PersonEntity.delete(beforeDelete: (PersonEntity) -> Unit) {
    val cluster = this.personKey
    this.removePersonKeyLink()
    beforeDelete(this)
    personRepository.delete(this)
    publisher.publishEvent(PersonDeleted(this, cluster))
  }

  private fun PersonEntity.deleteFromPersonMatch() = personMatchService.deleteFromPersonMatch(this)

  private fun PersonEntity.deletePersonEntityThatWasMergedIntoThisOneRecursively(beforeDelete: (PersonEntity) -> Unit) {
    personRepository.findByMergedTo(this.id!!).filterNotNull().forEach { personEntity ->
      personEntity.delete(beforeDelete)
      personEntity.deletePersonEntityThatWasMergedIntoThisOneRecursively(beforeDelete)
    }
  }
}
