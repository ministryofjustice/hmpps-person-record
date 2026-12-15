package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PERSON_RECORD_SYSCON_SYNC_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.handler.prison.PrisonAliasesHandler
import uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon.SyncAliasesHandler
import uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon.SysconSyncPseudonymHandler
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonAlias

@Tag(name = "Syscon Sync")
@RestController
@PreAuthorize("hasRole('${PERSON_RECORD_SYSCON_SYNC_WRITE}')")
@RequestMapping(produces = [MediaType.APPLICATION_JSON_VALUE])
class SysconSyncPrisonAliasesAPIController(
  private val sysconSyncPseudonymHandler: SysconSyncPseudonymHandler,
  private val sysconSyncAliasesHandler: SyncAliasesHandler,
  private val prisonAliasesHandler: PrisonAliasesHandler,
) {

  @Operation(
    description = """Get a prisoner alias record by Prison Number and alias uuid. Role required is **${PERSON_RECORD_SYSCON_SYNC_WRITE}**.""",
    security = [SecurityRequirement(name = "api-role")],
  )
  @GetMapping("/syscon-sync/person/{prisonNumber}/alias/{cprAliasId}")
  fun getPrisonerAlias(
    @PathVariable prisonNumber: String,
    @PathVariable cprAliasId: String,
  ): SyncPrisonAlias = sysconSyncAliasesHandler.handleGet(prisonNumber, cprAliasId)

  @Operation(
    description = """Create prisoner alias record, by Prison Number. Role required is **${PERSON_RECORD_SYSCON_SYNC_WRITE}**.""",
    security = [SecurityRequirement(name = "api-role")],
  )
  @PostMapping("/syscon-sync/person/{prisonNumber}/alias")
  @ResponseStatus(HttpStatus.CREATED)
  fun createPrisonerAlias(
    @PathVariable prisonNumber: String,
    @Valid @RequestBody requestBody: SyncPrisonAlias,
  ) = sysconSyncPseudonymHandler.handleInsert(prisonNumber, requestBody)

  @Operation(
    description = """Update prisoner alias record by Prison Number and alias uuid. Role required is **${PERSON_RECORD_SYSCON_SYNC_WRITE}**.""",
    security = [SecurityRequirement(name = "api-role")],
  )
  @PutMapping("/syscon-sync/person/{prisonNumber}/alias/{cprAliasId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun updatePrisonerAlias(
    @PathVariable prisonNumber: String,
    @PathVariable cprAliasId: String,
    @Valid @RequestBody requestBody: SyncPrisonAlias,
  ) = sysconSyncAliasesHandler.handleUpdate(prisonNumber, cprAliasId, requestBody)

  @Operation(
    description = """Delete prisoner alias record by Prison Number and alias uuid. The primary alias and the last remaining alias cannot be deleted. Role required is **${PERSON_RECORD_SYSCON_SYNC_WRITE}**.""",
    security = [SecurityRequirement(name = "api-role")],
  )
  @DeleteMapping("/syscon-sync/person/{prisonNumber}/alias/{cprAliasId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun deletePrisonerAlias(
    @PathVariable prisonNumber: String,
    @PathVariable cprAliasId: String,
  ) = sysconSyncAliasesHandler.handleDelete(prisonNumber, cprAliasId)

  @Operation(
    description = """Delete prisoner record by Prison Number. Role required is **${PERSON_RECORD_SYSCON_SYNC_WRITE}**.""",
    security = [SecurityRequirement(name = "api-role")],
  )
  @DeleteMapping("/syscon-sync/person/{prisonNumber}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun deletePrisoner(
    @PathVariable prisonNumber: String,
  ) = prisonAliasesHandler.deleteByPrisonNumber(prisonNumber)
}
