package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType.APPLICATION_JSON_VALUE
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PERSON_RECORD_SYSCON_SYNC_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon.PrisonMergeEventHandler
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.SyncPrisonMerge
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.response.SysconPersonMergeResponseBody

@Tag(name = "Syscon Sync")
@RestController
@PreAuthorize("hasRole('${PERSON_RECORD_SYSCON_SYNC_WRITE}')")
@RequestMapping(produces = [APPLICATION_JSON_VALUE])
class SysconSyncPrisonMergeAPIController(
  private val prisonMergeEventHandler: PrisonMergeEventHandler,
) {
  @Operation(
    description = """Processes a prisoner merge record by Prison Number. Role required is **${PERSON_RECORD_SYSCON_SYNC_WRITE}**.""",
    security = [SecurityRequirement(name = "api-role")],
  )
  @ResponseStatus(HttpStatus.CREATED)
  @PostMapping("/syscon-sync/person/{toPrisonNumber}/merge")
  fun processPrisonMerge(
    @PathVariable toPrisonNumber: String,
    @RequestBody prisonMergeRequest: SyncPrisonMerge,
  ): SysconPersonMergeResponseBody = prisonMergeEventHandler.handleMerge(
    toPrisonNumber = toPrisonNumber,
    prisonMerge = prisonMergeRequest,
  )
}
