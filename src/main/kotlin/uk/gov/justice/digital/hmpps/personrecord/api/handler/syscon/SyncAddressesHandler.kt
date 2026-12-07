package uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon.SyncContactsHandler.Companion.toDto
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonAddress
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonAddressUsage
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.response.SysconAddressMapping
import uk.gov.justice.digital.hmpps.personrecord.extensions.toUkLocalDate
import uk.gov.justice.digital.hmpps.personrecord.extensions.toUkZonedDateTime
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressUsageEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.ContactEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.AddressRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.model.person.Address
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressStatusCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressStatusCode.Companion.MAIL_TYPES
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressStatusCode.Companion.PRIMARY_TYPES
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource
import uk.gov.justice.digital.hmpps.personrecord.service.address.AddressService
import java.util.UUID

@Component
class SyncAddressesHandler(
  private val addressService: AddressService,
  private val addressRepository: AddressRepository,
  private val personRepository: PersonRepository,
) {
  @Transactional
  fun handleInsert(prisonNumber: String, prisonAddress: SyncPrisonAddress): SysconAddressMapping {
    val personEntity = personRepository.findByPrisonNumber(prisonNumber) ?: throw ResourceNotFoundException("Person with $prisonNumber not found")
    val addressEntity = addressService.create(
      address = prisonAddress.toAddress(),
      findPerson = { personEntity },
      eventSource = DomainEventSource.NOMIS,
    )
    return SysconAddressMapping(
      nomisAddressId = prisonAddress.nomisAddressId!!,
      cprAddressId = addressEntity.updateId.toString(),
    )
  }

  @Transactional
  fun handleUpdate(cprAddressId: String, prisonAddress: SyncPrisonAddress) {
    addressService.update(
      address = prisonAddress.toAddress(),
      findAddress = { addressRepository.findByUpdateId(UUID.fromString(cprAddressId)) },
      eventSource = DomainEventSource.NOMIS,
      childrenToIgnore = setOf(ContactEntity::class, AddressUsageEntity::class),
    )
  }

  @Transactional
  fun handleDelete(cprAddressId: String) {
    addressService.deleteAddress(
      findAddress = { addressRepository.findByUpdateId(UUID.fromString(cprAddressId)) },
      eventSource = DomainEventSource.NOMIS,
    )
  }

  @Transactional(readOnly = true)
  fun handleGet(prisonNumber: String, cprAddressId: String): SyncPrisonAddress {
    val addressEntity = addressRepository.findByUpdateId(UUID.fromString(cprAddressId))
      ?: throw ResourceNotFoundException("Address with $cprAddressId not found for person with $prisonNumber")
    return addressEntity.toPrisonAddress()
  }

  companion object {
    fun AddressEntity.toPrisonAddress() = SyncPrisonAddress(
      startDate = startDate?.toUkLocalDate(),
      endDate = endDate?.toUkLocalDate(),
      noFixedAbode = noFixedAbode,
      fullAddress = fullAddress,
      postcode = postcode,
      subBuildingName = subBuildingName,
      buildingName = buildingName,
      buildingNumber = buildingNumber,
      thoroughfareName = thoroughfareName,
      dependentLocality = dependentLocality,
      postTown = postTown,
      county = county,
      countryCode = countryCode,
      comment = comment,
      isPrimary = PRIMARY_TYPES.contains(statusCode),
      isMail = MAIL_TYPES.contains(statusCode),
      addressUsage = usages.map { it.toPrisonAddressUsage() },
      contacts = contacts.map { it.toDto() },
      modifyDateTime = modifyDateTime,
      modifyUserId = modifyUserId,
      createDateTime = createDateTime,
      createUserId = createUserId,
      cprAddressId = updateId.toString(),
    )

    fun AddressUsageEntity.toPrisonAddressUsage() = SyncPrisonAddressUsage(
      cprAddressUsageId = updateId.toString(),
      addressUsageCode = usageCode,
      isActive = active,
      modifyDateTime = modifyDateTime,
      modifyUserId = modifyUserId,
      createDateTime = createDateTime,
      createUserId = createUserId,
    )

    fun SyncPrisonAddress.toAddress() = Address(
      startDate = startDate?.toUkZonedDateTime(),
      endDate = endDate?.toUkZonedDateTime(),
      noFixedAbode = noFixedAbode,
      fullAddress = fullAddress,
      postcode = postcode,
      subBuildingName = subBuildingName,
      buildingName = buildingName,
      buildingNumber = buildingNumber,
      thoroughfareName = thoroughfareName,
      dependentLocality = dependentLocality,
      postTown = postTown,
      county = county,
      countryCode = countryCode,
      comment = comment,
      statusCode = AddressStatusCode.fromPrison(isPrimary, isMail ?: false),
      modifyDateTime = modifyDateTime,
      modifyUserId = modifyUserId,
      createDateTime = createDateTime,
      createUserId = createUserId,
    )
  }
}
