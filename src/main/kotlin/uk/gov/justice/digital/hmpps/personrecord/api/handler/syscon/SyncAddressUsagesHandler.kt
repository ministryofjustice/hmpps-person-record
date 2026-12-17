package uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonAddressUsage
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.response.SysconAddressUsageMapping
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressUsageEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.AddressRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.AddressUsageRepository
import java.util.UUID

@Component
class SyncAddressUsagesHandler(
  private val addressUsageRepository: AddressUsageRepository,
  private val addressRepository: AddressRepository,
) {

  @Transactional
  fun handleInsert(prisonNumber: String, cprAddressId: String, prisonAddressUsage: SyncPrisonAddressUsage): SysconAddressUsageMapping {
    val addressEntity = addressRepository.findByUpdateId(UUID.fromString(cprAddressId))
      ?: throw ResourceNotFoundException("Address with $cprAddressId not found for person with $prisonNumber")
    val existingUsage = addressEntity.usages.firstOrNull { it.usageCode == prisonAddressUsage.addressUsageCode }
    val addressUsageEntity = when {
      existingUsage == null -> addressUsageRepository.saveAndFlush(prisonAddressUsage.toEntity(addressEntity)).also { addressEntity.usages.add(it) }
      existingUsage.matches(prisonAddressUsage) -> existingUsage
      else -> throw IllegalArgumentException("AddressUsage with code ${prisonAddressUsage.addressUsageCode} already exists for address with $cprAddressId for person with $prisonNumber")
    }
    return (prisonAddressUsage to addressUsageEntity).toMapping()
  }

  @Transactional
  fun handleUpdate(prisonNumber: String, cprAddressId: String, cprUsageId: String, prisonAddressUsage: SyncPrisonAddressUsage) {
    val addressUsageEntity = addressUsageRepository.findByUpdateId(UUID.fromString(cprUsageId))
      ?: throw ResourceNotFoundException("AddressUsage with $cprUsageId not found for address with $cprAddressId with person with $prisonNumber")
    val usageCodeAlreadyExists = addressUsageEntity.address?.usages
      ?.any { it.updateId != addressUsageEntity.updateId && it.usageCode == prisonAddressUsage.addressUsageCode } == true
    if (usageCodeAlreadyExists) {
      throw IllegalArgumentException("AddressUsage with code ${prisonAddressUsage.addressUsageCode} already exists for address with $cprAddressId for person with $prisonNumber")
    }
    addressUsageEntity.updateFrom(prisonAddressUsage)
  }

  @Transactional
  fun handleDelete(prisonNumber: String, cprAddressId: String, cprUsageId: String) {
    val addressEntity = addressRepository.findByUpdateId(UUID.fromString(cprAddressId))
      ?: throw ResourceNotFoundException("Address with $cprAddressId not found for person with $prisonNumber")
    addressEntity.usages.removeIf { it.updateId.toString() == cprUsageId }
  }

  companion object {

    fun Pair<SyncPrisonAddressUsage, AddressUsageEntity>.toMapping() = SysconAddressUsageMapping(
      nomisAddressUsageId = first.nomisAddressUsageId!!,
      nomisAddressUsageCode = first.addressUsageCode,
      cprAddressUsageId = second.updateId.toString(),
    )

    private fun AddressUsageEntity.matches(prisonAddressUsage: SyncPrisonAddressUsage) = usageCode == prisonAddressUsage.addressUsageCode &&
      active == prisonAddressUsage.isActive &&
      createDateTime == prisonAddressUsage.createDateTime &&
      createUserId == prisonAddressUsage.createUserId &&
      modifyDateTime == prisonAddressUsage.modifyDateTime &&
      modifyUserId == prisonAddressUsage.modifyUserId

    fun AddressUsageEntity.updateFrom(prisonAddressUsage: SyncPrisonAddressUsage) {
      usageCode = prisonAddressUsage.addressUsageCode
      active = prisonAddressUsage.isActive
      modifyDateTime = prisonAddressUsage.modifyDateTime
      modifyUserId = prisonAddressUsage.modifyUserId
      createDateTime = prisonAddressUsage.createDateTime
      createUserId = prisonAddressUsage.createUserId
    }

    fun SyncPrisonAddressUsage.toEntity(addressEntity: AddressEntity) = AddressUsageEntity(
      usageCode = addressUsageCode,
      active = isActive,
      address = addressEntity,
      modifyDateTime = modifyDateTime,
      modifyUserId = modifyUserId,
      createDateTime = createDateTime,
      createUserId = createUserId,
    )
  }
}
