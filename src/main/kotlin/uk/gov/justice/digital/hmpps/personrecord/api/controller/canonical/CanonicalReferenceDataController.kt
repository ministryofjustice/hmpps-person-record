package uk.gov.justice.digital.hmpps.personrecord.api.controller.canonical

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.API_READ_ONLY
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.ReferenceDataResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.ReferenceDataWithActiveResponse
import uk.gov.justice.digital.hmpps.personrecord.model.types.CountryCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.EthnicityCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonAliasNameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonPseudonymSuffix
import uk.gov.justice.digital.hmpps.personrecord.model.types.ReligionCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.SexCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.TitleCode

@Tag(name = "Canonical")
@RestController
@PreAuthorize("hasRole('$API_READ_ONLY')")
@RequestMapping("/person/reference-data")
class CanonicalReferenceDataController {
  @Operation(
    description = "Retrieve list of religion codes. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/religion-codes")
  fun getReligionCodes(@RequestParam(name = "active", required = false) active: Boolean = true): List<ReferenceDataWithActiveResponse> = ReligionCode.entries.filter { !active || it.current }.map { ReferenceDataWithActiveResponse(it.name, it.description, it.current) }

  @Operation(
    description = "Retrieve list of country codes. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/country-codes")
  fun getCountryCodes(): List<ReferenceDataResponse> = CountryCode.entries.map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of country codes represented in prison (NOMIS). Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/prison/country-codes")
  fun getPrisonCountryCodes(): List<ReferenceDataResponse> = CountryCode.prisonCountryCodes().map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of title codes. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/title-codes")
  fun getTitleCodes(): List<ReferenceDataResponse> = TitleCode.entries.map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of title codes represented in prison (NOMIS). Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/prison/title-codes")
  fun getPrisonTitleCodes(): List<ReferenceDataResponse> = TitleCode.prisonTitleCodes().map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of sex codes. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/sex-codes")
  fun getSexCodes(): List<ReferenceDataResponse> = SexCode.entries.map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of ethnicity codes. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/ethnicity-codes")
  fun getEthnicityCodes(): List<ReferenceDataResponse> = EthnicityCode.entries.map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of ethnicity codes represented in prison (NOMIS). Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/prison/ethnicity-codes")
  fun getPrisonEthnicityCodes(): List<ReferenceDataResponse> = EthnicityCode.prisonEthnicityCodes().map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of name types. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/name-types")
  fun getNameTypes(): List<ReferenceDataResponse> = NameType.entries.map { ReferenceDataResponse(it.name, it.name) }

  @Operation(
    description = "Retrieve list of prison pseudonym suffixes. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/prison-pseudonym-suffixes")
  fun getPrisonPseudonymSuffixes(): List<ReferenceDataResponse> = PrisonPseudonymSuffix.entries.map { ReferenceDataResponse(it.name, it.name) }

  @Operation(
    description = "Retrieve list of prison alias name types. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/prison-alias-name-types")
  fun getPrisonAliasNameTypes(): List<ReferenceDataResponse> = PrisonAliasNameType.entries.map { ReferenceDataResponse(it.name, it.name) }

  @Operation(
    description = "Retrieve list of identifier types. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/identifier-types")
  fun getIdentifierTypes(): List<ReferenceDataResponse> = IdentifierType.entries.map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of identifier types represented in prison (NOMIS). Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/prison/identifier-types")
  fun getPrisonIdentifierTypes(): List<ReferenceDataResponse> = IdentifierType.prisonIdentifiers().map { ReferenceDataResponse(it.name, it.description) }
}
