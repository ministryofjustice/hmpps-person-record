package uk.gov.justice.digital.hmpps.personrecord.client.model.prisoner

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.validation.constraints.NotBlank
import java.time.LocalDate

@JsonIgnoreProperties(ignoreUnknown = true)
data class Prisoner(
  @NotBlank
  @JsonProperty("prisonerNumber")
  val prisonNumber: String,
  val title: String? = null,
  val firstName: String?,
  val middleNames: String? = null,
  val lastName: String?,
  val nationality: String? = null,
  val ethnicity: String? = null,
  val dateOfBirth: LocalDate,
  val allConvictedOffences: List<AllConvictedOffences>? = emptyList(),
  val gender: String? = null,
)
