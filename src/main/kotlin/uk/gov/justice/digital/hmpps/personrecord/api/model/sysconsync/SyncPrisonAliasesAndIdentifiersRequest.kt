package uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync

import jakarta.validation.Valid
import jakarta.validation.constraints.NotEmpty

data class SyncPrisonAliasesAndIdentifiersRequest(
  @NotEmpty
  val aliases: List<@Valid SyncPrisonAlias>,
)
