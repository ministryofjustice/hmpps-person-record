package uk.gov.justice.digital.hmpps.personrecord.api.model.prison

import io.swagger.v3.oas.annotations.media.Schema
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalEthnicity
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalSex
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalTitle
import uk.gov.justice.digital.hmpps.personrecord.model.types.CountryCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonAliasNameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonPseudonymSuffix
import java.time.LocalDate
import java.time.LocalDateTime

@Schema(description = "A prisoner alias")
data class PrisonAliasResponse(
  @Schema(description = "The prison number for this alias", example = "A1234AA")
  val prisonNumber: String,
  @Schema(description = "The alias id", example = "4f2b1d8a-9f3c-4a1f-8b2d-112233445566")
  val cprAliasId: String,
  @Schema(description = "Type of name, will be either the primary or an alias", example = "PRIMARY")
  val nameType: NameType,
  @Schema(description = "First name", example = "John")
  val firstName: String,
  @Schema(description = "Middle names", example = "Middleone Middletwo")
  val middleNames: String? = null,
  @Schema(description = "Last name", example = "Smith")
  val lastName: String,
  @Schema(description = "Date of birth", example = "1980-02-28")
  val dateOfBirth: LocalDate,
  @Schema(description = "Alias name type", example = "CN")
  val aliasNameType: PrisonAliasNameType? = null,
  @Schema(description = "Title")
  val title: CanonicalTitle? = null,
  @Schema(description = "Sex")
  val sex: CanonicalSex? = null,
  @Schema(description = "Ethnicity")
  val ethnicity: CanonicalEthnicity? = null,
  @Schema(description = "Birth place", example = "London")
  val birthPlace: String? = null,
  @Schema(description = "Birth country", example = "GBR")
  val birthCountry: CountryCode? = null,
  @Schema(description = "Suffix")
  val suffix: PrisonPseudonymSuffix? = null,
  @Schema(description = "List of identifiers associated with this alias")
  val identifiers: List<DpsPrisonIdentifier> = emptyList(),
  @Schema(description = "The alias create date and time", example = "2000-01-01T12:00:00")
  val createDateTime: LocalDateTime? = null,
  @Schema(description = "The alias create user id", example = "jdoe")
  val createUserId: String? = null,
  @Schema(description = "The alias modify date and time", example = "2000-01-01T12:00:00")
  val modifyDateTime: LocalDateTime? = null,
  @Schema(description = "The alias modify user id", example = "jdoe")
  val modifyUserId: String? = null,
)
