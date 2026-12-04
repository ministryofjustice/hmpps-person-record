package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PERSON_RECORD_SYSCON_SYNC_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.handler.prison.PrisonAliasesHandler

@Tag(name = "Prison")
@RestController
@PreAuthorize("hasRole('$PERSON_RECORD_SYSCON_SYNC_WRITE')")
class PrisonAPIDeleteController(
  private val prisonAliasesHandler: PrisonAliasesHandler,
) {

  @ApiResponses(
    ApiResponse(
      responseCode = "200",
      description = "OK",
    ),
  )
  @DeleteMapping("/person/prison/{prisonNumber}")
  fun deleteByPrisonNumber(@PathVariable(name = "prisonNumber") @Parameter(example = "A1234AA") prisonNumber: String): ResponseEntity<Unit> {
    prisonAliasesHandler.deleteByPrisonNumber(prisonNumber)
    return ResponseEntity.ok().build()
  }
}
