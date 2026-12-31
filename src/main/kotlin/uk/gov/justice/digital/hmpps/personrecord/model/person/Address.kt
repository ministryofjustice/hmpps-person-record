package uk.gov.justice.digital.hmpps.personrecord.model.person

import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonCreateAddressRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.probation.ProbationCreateAddress
import uk.gov.justice.digital.hmpps.personrecord.client.model.offender.ProbationAddress
import uk.gov.justice.digital.hmpps.personrecord.client.model.prisoner.PrisonerAddress
import uk.gov.justice.digital.hmpps.personrecord.client.model.sas.SasAddressData
import uk.gov.justice.digital.hmpps.personrecord.extensions.nullIfBlank
import uk.gov.justice.digital.hmpps.personrecord.extensions.toUkZonedDateTime
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressEntity
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressStatusCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressUsageCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.ContactType
import uk.gov.justice.digital.hmpps.personrecord.model.types.CountryCode
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.Boolean
import kotlin.collections.mapNotNull
import kotlin.reflect.full.memberProperties
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonAddress as SysconAddress
import uk.gov.justice.digital.hmpps.personrecord.client.model.court.commonplatform.Address as CommonPlatformAddress
import uk.gov.justice.digital.hmpps.personrecord.client.model.court.libra.Address as LibraAddress

data class Address(
  val noFixedAbode: Boolean? = null,
  val startDate: ZonedDateTime? = null,
  val endDate: ZonedDateTime? = null,
  val postcode: String? = null,
  val fullAddress: String? = null,
  val subBuildingName: String? = null,
  val buildingName: String? = null,
  val buildingNumber: String? = null,
  val thoroughfareName: String? = null,
  val dependentLocality: String? = null,
  val postTown: String? = null,
  val county: String? = null,
  val countryCode: CountryCode? = null,
  val uprn: String? = null,
  val comment: String? = null,
  val contacts: List<Contact> = emptyList(),
  var statusCode: AddressStatusCode? = null,
  var usages: List<AddressUsage> = emptyList(),
  var deliusAddressId: Long? = null,
  var isVerified: Boolean? = null,
  val createDateTime: LocalDateTime? = null,
  val createUserId: String? = null,
  val modifyDateTime: LocalDateTime? = null,
  val modifyUserId: String? = null,
  val updateId: UUID? = null,
) {
  fun allPropertiesOrNull(): Address? = this.takeIf { it.hasAnyMeaningfulProperty() }

  private fun hasAnyMeaningfulProperty(): Boolean = this::class.memberProperties.any { prop ->
    when (val value = prop.call(this)) {
      null -> false
      is Collection<*> -> value.isNotEmpty()
      is Enum<*> -> false
      else -> true
    }
  }

  companion object {
    fun from(address: PrisonerAddress): Address? = Address(
      postcode = address.postcode.nullIfBlank(),
      fullAddress = address.fullAddress.nullIfBlank(),
      startDate = address.startDate?.toUkZonedDateTime(),
      noFixedAbode = address.noFixedAbode,
    ).allPropertiesOrNull()

    fun from(address: ProbationAddress): Address? = Address(
      noFixedAbode = address.noFixedAbode,
      startDate = address.startDateTime,
      endDate = address.endDateTime,
      postcode = address.postcode.nullIfBlank(),
      fullAddress = address.fullAddress.nullIfBlank(),
      buildingName = address.buildingName.nullIfBlank(),
      buildingNumber = address.addressNumber.nullIfBlank(),
      thoroughfareName = address.streetName.nullIfBlank(),
      dependentLocality = address.district.nullIfBlank(),
      postTown = address.townCity.nullIfBlank(),
      county = address.county.nullIfBlank(),
      uprn = address.uprn.nullIfBlank(),
      comment = address.notes.nullIfBlank(),
      contacts = address.telephoneNumber?.let { listOf(Contact(ContactType.HOME, it)) } ?: emptyList(),
      deliusAddressId = address.deliusAddressId,
      updateId = address.cprAddressId?.let { UUID.fromString(it) },
      isVerified = address.isVerified,
      statusCode = address.status?.let { AddressStatusCode.fromProbation(address.status.code) },
      usages = address.usage?.let { listOf(AddressUsage(AddressUsageCode.from(address.usage.code), true)) } ?: emptyList(),
    ).allPropertiesOrNull()

    fun from(address: CommonPlatformAddress?): Address? = Address(
      postcode = address?.postcode.nullIfBlank(),
      buildingName = address?.address1.nullIfBlank(),
      buildingNumber = address?.address2.nullIfBlank(),
      thoroughfareName = address?.address3.nullIfBlank(),
      dependentLocality = address?.address4.nullIfBlank(),
      postTown = address?.address5.nullIfBlank(),
      statusCode = AddressStatusCode.M,
    ).allPropertiesOrNull()

    fun from(address: LibraAddress?): Address? = Address(
      postcode = address?.postcode.nullIfBlank(),
      buildingName = address?.buildingName.nullIfBlank(),
      buildingNumber = address?.buildingNumber.nullIfBlank(),
      thoroughfareName = address?.thoroughfareName.nullIfBlank(),
      dependentLocality = address?.dependentLocality.nullIfBlank(),
      postTown = address?.postTown.nullIfBlank(),
    ).allPropertiesOrNull()

    fun from(address: SysconAddress): Address = Address(
      noFixedAbode = address.noFixedAbode,
      startDate = address.startDate?.toUkZonedDateTime(),
      endDate = address.endDate?.toUkZonedDateTime(),
      postcode = address.postcode,
      fullAddress = address.fullAddress,
      subBuildingName = address.subBuildingName,
      buildingName = address.buildingName,
      buildingNumber = address.buildingNumber,
      thoroughfareName = address.thoroughfareName,
      dependentLocality = address.dependentLocality,
      postTown = address.postTown,
      county = address.county,
      countryCode = address.countryCode,
      comment = address.comment,
      createDateTime = address.createDateTime,
      createUserId = address.createUserId,
      modifyDateTime = address.modifyDateTime,
      modifyUserId = address.modifyUserId,
      statusCode = AddressStatusCode.fromPrison(address.isPrimary, address.isMail ?: false),
      usages = address.addressUsage.map { AddressUsage.from(it) },
      contacts = address.contacts.mapNotNull { Contact.from(it) },
    )

    fun from(address: ProbationCreateAddress): Address = Address(
      noFixedAbode = address.noFixedAbode,
      startDate = address.startDate,
      endDate = address.endDate,
      postcode = address.postcode,
      uprn = address.uprn,
      subBuildingName = address.subBuildingName,
      buildingName = address.buildingName,
      buildingNumber = address.buildingNumber,
      thoroughfareName = address.thoroughfareName,
      dependentLocality = address.dependentLocality,
      postTown = address.postTown,
      county = address.county,
      comment = address.comment,
      statusCode = address.statusCode,
      isVerified = address.typeVerified,
      usages = address.usage?.let { listOf(AddressUsage.from(it)) } ?: emptyList(),
      contacts = address.contacts.mapNotNull { Contact.from(it) },
      deliusAddressId = address.deliusAddressId,
    )

    fun from(address: PrisonCreateAddressRequest): Address = Address(
      noFixedAbode = address.noFixedAbode,
      startDate = address.startDate.toUkZonedDateTime(),
      endDate = address.endDate?.toUkZonedDateTime(),
      postcode = address.postcode,
      uprn = address.uprn,
      subBuildingName = address.subBuildingName,
      buildingNumber = address.buildingNumber,
      buildingName = address.buildingName,
      thoroughfareName = address.thoroughfareName,
      dependentLocality = address.dependentLocality,
      postTown = address.postTown,
      county = address.county,
      countryCode = address.countryCode,
      statusCode = address.statusCode,
      usages = address.usages.map { AddressUsage(it, true, createDateTime = LocalDateTime.now(), createUserId = address.userId) },
      createDateTime = LocalDateTime.now(),
      createUserId = address.userId,
    )

    fun from(address: SasAddressData): Address = Address(
      noFixedAbode = address.noFixedAbode,
      postcode = address.address.postcode,
      subBuildingName = address.address.subBuildingName,
      buildingName = address.address.buildingName,
      buildingNumber = address.address.buildingNumber,
      thoroughfareName = address.address.thoroughfareName,
      dependentLocality = address.address.dependentLocality,
      postTown = address.address.postTown,
      county = address.address.county,
      uprn = address.address.uprn,
      startDate = address.startDate?.toUkZonedDateTime(),
      endDate = address.endDate?.toUkZonedDateTime(),
      isVerified = address.typeVerified,
      statusCode = address.statusCode?.code?.let { AddressStatusCode.valueOf(it) },
      usages = address.usage?.code?.let { listOf(AddressUsage(AddressUsageCode.from(it), true)) } ?: emptyList(),
    )

    fun fromPrisonerAddressList(addresses: List<PrisonerAddress>): List<Address> = addresses.mapNotNull { from(it) }

    fun from(addressEntity: AddressEntity): Address = Address(
      postcode = addressEntity.postcode,
      fullAddress = addressEntity.fullAddress,
      startDate = addressEntity.startDate,
      endDate = addressEntity.endDate,
      noFixedAbode = addressEntity.noFixedAbode,
      subBuildingName = addressEntity.subBuildingName,
      buildingName = addressEntity.buildingName,
      buildingNumber = addressEntity.buildingNumber,
      thoroughfareName = addressEntity.thoroughfareName,
      dependentLocality = addressEntity.dependentLocality,
      postTown = addressEntity.postTown,
      county = addressEntity.county,
      countryCode = addressEntity.countryCode,
      uprn = addressEntity.uprn,
      comment = addressEntity.comment,
      statusCode = addressEntity.statusCode,
      deliusAddressId = addressEntity.deliusAddressId,
      isVerified = addressEntity.isVerified,
      createDateTime = addressEntity.createDateTime,
      createUserId = addressEntity.createUserId,
      modifyDateTime = addressEntity.modifyDateTime,
      modifyUserId = addressEntity.modifyUserId,
      usages = addressEntity.usages.map { AddressUsage.from(it) },
      contacts = addressEntity.contacts.map { Contact.from(it) },
    )
  }
}
