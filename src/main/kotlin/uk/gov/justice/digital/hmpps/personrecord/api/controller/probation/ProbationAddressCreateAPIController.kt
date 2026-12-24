package uk.gov.justice.digital.hmpps.personrecord.api.controller.probation

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus.CREATED
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PROBATION_API_READ_WRITE
import uk.gov.justice.digital.hmpps.personrecord.api.model.probation.ProbationCreateAddress
import uk.gov.justice.digital.hmpps.personrecord.api.model.probation.ProbationCreateAddressResponse
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.AddressEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.AddressRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.message.listeners.sas.MainAddressHandler
import uk.gov.justice.digital.hmpps.personrecord.model.person.Address
import uk.gov.justice.digital.hmpps.personrecord.model.types.AddressStatusCode
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource.CPR
import uk.gov.justice.digital.hmpps.personrecord.service.address.AddressService

@Tag(name = "Probation")
@RestController
class ProbationAddressCreateAPIController(
  private val addressService: AddressService,
  private val personRepository: PersonRepository,
  private val mainAddressHandler: MainAddressHandler,
  private val addressRepository: AddressRepository,
) {
  @Operation(
    description = """Create an address for the given CRN person record. Role required is **$PROBATION_API_READ_WRITE**.""",
    security = [SecurityRequirement(name = "api-role")],
  )
  @ApiResponses(
    ApiResponse(
      responseCode = "201",
      description = "Address created in CPR",
      content = [
        Content(
          mediaType = "application/json",
          schema = Schema(implementation = ProbationCreateAddressResponse::class),
        ),
      ],
    ),
  )
  @PreAuthorize("hasRole('$PROBATION_API_READ_WRITE')")
  @PostMapping("/person/probation/{crn}/address")
  @Transactional
  fun createProbationAddress(
    @PathVariable crn: String,
    @RequestBody probationCreateAddress: ProbationCreateAddress,
  ): ResponseEntity<ProbationCreateAddressResponse> {
    val address = Address.from(probationCreateAddress)
    val person = personRepository.findByCrn(crn)!!

    if (probationCreateAddress.statusCode == AddressStatusCode.M) {
      mainAddressHandler.setMainAddressToPrevious(person, address.startDate!!)
    }
    val createdAddress: AddressEntity = addressService.create(address, CPR) { person }
    val responseBody = ProbationCreateAddressResponse(crn, createdAddress.updateId!!.toString())
    return ResponseEntity.status(CREATED).body(responseBody)
  }

  @Operation(
    description = """Create a delius address for the given CRN person record. DeliusAddressId must be supplied. Role required is **$PROBATION_API_READ_WRITE**.""",
    security = [SecurityRequirement(name = "api-role")],
  )
  @ApiResponses(
    ApiResponse(
      responseCode = "201",
      description = "Address created in CPR",
      content = [
        Content(
          mediaType = "application/json",
          schema = Schema(implementation = ProbationCreateAddressResponse::class),
        ),
      ],
    ),
  )
  @PreAuthorize("hasRole('$PROBATION_API_READ_WRITE')")
  @PostMapping("/person/probation/{crn}/delius-address")
  @Transactional
  fun createDeliusAddress(
    @PathVariable crn: String,
    @RequestBody probationCreateAddress: ProbationCreateAddress,
  ): ResponseEntity<ProbationCreateAddressResponse> {
    val address = Address.from(probationCreateAddress)
    val person = personRepository.findByCrn(crn)!!
    val createdAddress: AddressEntity = addressService.upsert(address, { person }, { addressRepository.findByDeliusAddressId(address.deliusAddressId) }, CPR)
    val responseBody = ProbationCreateAddressResponse(crn, createdAddress.updateId!!.toString())
    return ResponseEntity.status(CREATED).body(responseBody)
  }
}
