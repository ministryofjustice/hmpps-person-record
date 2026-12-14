package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.API_READ_ONLY
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.ReferenceDataResponse
import uk.gov.justice.digital.hmpps.personrecord.model.types.CountryCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.EthnicityCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonAliasNameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonPseudonymSuffix
import uk.gov.justice.digital.hmpps.personrecord.model.types.TitleCode

@Tag(name = "Prison")
@RestController
@PreAuthorize("hasRole('$API_READ_ONLY')")
@RequestMapping("/person/reference-data/prison")
class PrisonReferenceDataController {
  @Operation(
    description = "Retrieve list of country codes represented in prison (NOMIS). Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/country-codes")
  fun getPrisonCountryCodes(): List<ReferenceDataResponse> = CountryCode.prisonCountryCodes().map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of title codes represented in prison (NOMIS). Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/title-codes")
  fun getPrisonTitleCodes(): List<ReferenceDataResponse> = TitleCode.prisonTitleCodes().map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of ethnicity codes represented in prison (NOMIS). Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/ethnicity-codes")
  fun getPrisonEthnicityCodes(): List<ReferenceDataResponse> = EthnicityCode.prisonEthnicityCodes().map { ReferenceDataResponse(it.name, it.description) }

  @Operation(
    description = "Retrieve list of prison alias suffixes. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/alias-suffixes")
  fun getPrisonAliasSuffixes(): List<ReferenceDataResponse> = PrisonPseudonymSuffix.entries.map { ReferenceDataResponse(it.name, it.name) }

  @Operation(
    description = "Retrieve list of prison alias name types. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/alias-name-types")
  fun getPrisonAliasNameTypes(): List<ReferenceDataResponse> = PrisonAliasNameType.entries.map { ReferenceDataResponse(it.name, it.name) }

  @Operation(
    description = "Retrieve list of identifier types represented in prison (NOMIS). Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/identifier-types")
  fun getPrisonIdentifierTypes(): List<ReferenceDataResponse> = IdentifierType.prisonIdentifiers().map { ReferenceDataResponse(it.name, it.description) }
}
