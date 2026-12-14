package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.API_READ_ONLY
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PRISON_API_READ_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.handler.prison.PrisonIdentifiersHandler
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierCreateRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierCreateResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonIdentifierUpdateRequest

@Tag(name = "Prison")
@RestController
@PreAuthorize("hasRole('$API_READ_ONLY')")
@RequestMapping("/person/prison")
class PrisonAPIIdentifiersController(
  private val prisonIdentifiersHandler: PrisonIdentifiersHandler,
) {

  @Operation(
    description = "Retrieve all identifiers for the prisoner by Prison Number, optionally including alias identifiers. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/{prisonNumber}/identifiers")
  fun getIdentifiersByPrisonNumber(
    @PathVariable(name = "prisonNumber") @Parameter(example = "A1234AA") prisonNumber: String,
    @RequestParam(name = "includeAliases", required = false, defaultValue = "false")
    @Parameter(description = "Whether to include identifiers held against the prisoner's aliases")
    includeAliases: Boolean,
  ): List<PrisonIdentifierResponse> = prisonIdentifiersHandler.getIdentifiers(prisonNumber, includeAliases)

  @Operation(
    description = "Retrieve a single identifier for the prisoner's alias by Prison Number, alias id and identifier id. Role required is **$API_READ_ONLY**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/{prisonNumber}/aliases/identifiers/{cprIdentifierId}")
  fun getAliasIdentifierByPrisonNumber(
    @PathVariable(name = "prisonNumber") @Parameter(example = "A1234AA") prisonNumber: String,
    @PathVariable(name = "cprIdentifierId") @Parameter(description = "The CPR identifier id") cprIdentifierId: String,
  ): PrisonIdentifierResponse = prisonIdentifiersHandler.getAliasIdentifier(prisonNumber, cprIdentifierId)

  @Operation(
    description = "Update an existing identifier for the prisoner's alias by Prison Number, alias id and identifier id. Role required is **$PRISON_API_READ_WRITE**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @PreAuthorize("hasRole('$PRISON_API_READ_WRITE')")
  @PutMapping("/{prisonNumber}/aliases/identifiers/{cprIdentifierId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun updateAliasIdentifierByPrisonNumber(
    @PathVariable(name = "prisonNumber") @Parameter(example = "A1234AA") prisonNumber: String,
    @PathVariable(name = "cprIdentifierId") @Parameter(description = "The CPR identifier id") cprIdentifierId: String,
    @Valid @RequestBody request: PrisonIdentifierUpdateRequest,
  ) = prisonIdentifiersHandler.updateAliasIdentifier(prisonNumber, cprIdentifierId, request)

  @Operation(
    description = "Add identifiers for the prisoner on the primary name by Prison Number. Role required is **$PRISON_API_READ_WRITE**. ",
    security = [SecurityRequirement(name = "api-role")],
  )
  @PreAuthorize("hasRole('$PRISON_API_READ_WRITE')")
  @PostMapping("/{prisonNumber}/identifiers")
  @ResponseStatus(HttpStatus.CREATED)
  fun createIdentifiersByPrisonNumber(
    @PathVariable(name = "prisonNumber") @Parameter(example = "A1234AA") prisonNumber: String,
    @RequestBody request: List<@Valid PrisonIdentifierCreateRequest>,
  ): List<PrisonIdentifierCreateResponse> = prisonIdentifiersHandler.create(prisonNumber, request)
}
