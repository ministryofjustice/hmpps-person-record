package uk.gov.justice.digital.hmpps.personrecord.api.model.prison

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "A created prisoner identifier")
data class PrisonIdentifierCreateResponse(
  @Schema(description = "The identifier id", example = "3e2b1d8a-9f3c-4a1f-8b2d-112233445566")
  val cprIdentifierId: String,
)
