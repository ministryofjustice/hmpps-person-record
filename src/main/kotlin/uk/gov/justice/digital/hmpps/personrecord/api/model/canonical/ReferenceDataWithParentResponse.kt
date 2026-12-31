package uk.gov.justice.digital.hmpps.personrecord.api.model.canonical

data class ReferenceDataWithParentResponse(
  val code: String,
  val description: String,
  val parentCode: String,
)
