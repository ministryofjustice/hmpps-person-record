package uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync

import io.swagger.v3.oas.annotations.media.Schema

data class SyncPrisonAddressesAndContactsRequest(
  @Schema(description = "List of addresses")
  val addresses: List<SyncPrisonAddress>,

  @Schema(description = "List of address contacts")
  val contacts: List<SyncPrisonContact>,
)
