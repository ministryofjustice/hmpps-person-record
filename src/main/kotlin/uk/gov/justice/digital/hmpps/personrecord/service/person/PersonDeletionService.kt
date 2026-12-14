package uk.gov.justice.digital.hmpps.personrecord.service.person

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.cluster.ClusterChanged
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.person.PersonDeleted
import uk.gov.justice.digital.hmpps.personrecord.service.recluster.ReclusterService
import uk.gov.justice.digital.hmpps.personrecord.service.search.PersonMatchService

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
  fun processDelete(beforeDelete: (PersonEntity) -> Unit = {}, personCallback: () -> PersonEntity?) {
    personCallback()?.let { personEntity ->
      val cluster = personEntity.personKey
      val otherPersonsOnCluster = cluster?.personEntities?.filter { it.matchId != personEntity.matchId } ?: emptyList()

      personEntity.deleteClusterIfNoRecordsLeft()
      personEntity.delete(beforeDelete)
      personEntity.deleteFromPersonMatch()
      personEntity.deletePersonEntityThatWasMergedIntoThisOneRecursively(beforeDelete)

      reclusterRemainingPeopleInCluster(otherPersonsOnCluster)
      if (otherPersonsOnCluster.isNotEmpty()) {
        cluster?.let { publisher.publishEvent(ClusterChanged(it)) }
      }
    }
  }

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

  private fun reclusterRemainingPeopleInCluster(personsOnCluster: List<PersonEntity>) {
    personsOnCluster.forEach { reclusterService.recluster(it) }
  }
}
