package uk.gov.justice.digital.hmpps.personrecord.service.person

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonKeyEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonKeyRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.UUIDStatusReasonType.OVERRIDE_CONFLICT
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.cluster.ClusterChanged
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.personkey.PersonKeyCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.personkey.PersonKeyFound
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.review.ReviewRaised
import uk.gov.justice.digital.hmpps.personrecord.service.recluster.ReclusterService
import uk.gov.justice.digital.hmpps.personrecord.service.search.PersonMatchService

@Component
class PersonKeyService(
  private val personKeyRepository: PersonKeyRepository,
  private val personMatchService: PersonMatchService,
  private val reclusterService: ReclusterService,
  private val publisher: ApplicationEventPublisher,
) {

  fun linkRecordToPersonKey(personEntity: PersonEntity) {
    val clusters = personMatchService.findClustersToJoin(personEntity)
    when {
      clusters.containsExcludeOverrides() -> personEntity.setAsOverrideConflict(clusters) // this is probably not working, check that it cannot lead to false positives
      else -> personEntity.selectClusterToAssignTo(clusters)
    }
  }

  private fun assignPersonToNewPersonKey(personEntity: PersonEntity) {
    val personKey = PersonKeyEntity.new()
    publisher.publishEvent(PersonKeyCreated(personEntity, personKey))
    personEntity.assignToPersonKey(personKey)
    personKeyRepository.save(personKey)
  }

  private fun assignToPersonKeyOfHighestConfidencePerson(personEntity: PersonEntity, personKey: PersonKeyEntity) {
    publisher.publishEvent(PersonKeyFound(personEntity, personKey))
    personEntity.assignToPersonKey(personKey)
  }

  private fun PersonEntity.selectClusterToAssignTo(matches: List<PersonKeyEntity>) {
    if (matches.isEmpty()) {
      assignPersonToNewPersonKey(this)
    } else {
      assignToPersonKeyOfHighestConfidencePerson(
        this,
        matches.first(),
      )
      if (matches.size > 1) {
        reclusterService.recluster(this)
      } else {
        publisher.publishEvent(ClusterChanged(this.personKey!!))
      }
    }
  }

  private fun PersonEntity.setAsOverrideConflict(matchingClusters: List<PersonKeyEntity>) {
    assignPersonToNewPersonKey(this)
    this.personKey?.let {
      it.setAsNeedsAttention(OVERRIDE_CONFLICT)
      publisher.publishEvent(ReviewRaised(it, matchingClusters))
    }
  }

  private fun List<PersonKeyEntity>.containsExcludeOverrides(): Boolean {
    this.forEach { cluster ->
      val thisClusterScopes = cluster.getExcludeScopes()
      val otherClusters = this.filter { it != cluster }
      otherClusters.forEach { otherCluster ->
        val otherClusterScopes = otherCluster.getExcludeScopes()
        // TODO: This probably doesn't work due to using object reference equality checks
        if (otherClusterScopes.any { thisClusterScopes.contains(it) }) {
          return true
        }
      }
    }
    return false
  }
}
