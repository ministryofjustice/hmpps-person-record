package uk.gov.justice.digital.hmpps.personrecord.service.recluster

import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonKeyEntity
import uk.gov.justice.digital.hmpps.personrecord.service.search.PersonMatchResult

class ClusterDetails(
  val cluster: PersonKeyEntity,
  val changedPerson: PersonEntity,
  matchesToChangeRecord: List<PersonMatchResult>,
) {
  fun getRecordsThatShouldBeOnSameCluster() = this.shouldJoinRecords
    .collectDistinctClusters()
    .removeUpdatedCluster(this.cluster)

  private fun List<PersonEntity>.collectDistinctClusters(): List<PersonKeyEntity> = this.groupBy { it.personKey!! }.map { it.key }.distinctBy { it.id }

  private fun List<PersonKeyEntity>.removeUpdatedCluster(cluster: PersonKeyEntity) = this.filterNot { it.id == cluster.id }

  val matchedRecords: List<PersonEntity> = matchesToChangeRecord.map { it.personEntity }
  val shouldJoinRecords: List<PersonEntity> = matchesToChangeRecord.filter { it.shouldJoin }.map { it.personEntity }

  private val existingRecordsInCluster: List<PersonEntity> = cluster.personEntities.filterNot { it.id == changedPerson.id }

  val relationship = ClusterRelationship(matchedRecords, existingRecordsInCluster)

  class ClusterRelationship(
    matchedRecords: List<PersonEntity>,
    existingRecordsInCluster: List<PersonEntity>,
  ) {
    private val matchedRecordsSet = matchedRecords.asIdSet()
    private val existingRecordsSet = existingRecordsInCluster.asIdSet()

    fun isDifferent(): Boolean = matchedRecordsSet != existingRecordsSet

    private fun List<PersonEntity>.asIdSet(): Set<Long?> = this.map { it.id }.toSet()
  }
}
