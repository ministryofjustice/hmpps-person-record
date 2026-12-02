package uk.gov.justice.digital.hmpps.personrecord.pacttest

import au.com.dius.pact.provider.junitsupport.State
import org.apache.hc.core5.http.HttpRequest
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.API_READ_ONLY
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.PROBATION_API_READ_WRITE
import uk.gov.justice.digital.hmpps.personrecord.model.person.Address
import uk.gov.justice.digital.hmpps.personrecord.model.person.AddressUsage
import uk.gov.justice.digital.hmpps.personrecord.model.person.Contact
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.COMMON_PLATFORM
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.DELIUS
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.LIBRA
import uk.gov.justice.digital.hmpps.personrecord.test.randomAddressStatusCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomAddressUsageCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomBoolean
import uk.gov.justice.digital.hmpps.personrecord.test.randomBuildingNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomCId
import uk.gov.justice.digital.hmpps.personrecord.test.randomContactType
import uk.gov.justice.digital.hmpps.personrecord.test.randomCrn
import uk.gov.justice.digital.hmpps.personrecord.test.randomDefendantId
import uk.gov.justice.digital.hmpps.personrecord.test.randomName
import uk.gov.justice.digital.hmpps.personrecord.test.randomPhoneNumber
import uk.gov.justice.digital.hmpps.personrecord.test.randomPostcode
import uk.gov.justice.digital.hmpps.personrecord.test.randomReligionCode
import uk.gov.justice.digital.hmpps.personrecord.test.randomUprn
import uk.gov.justice.digital.hmpps.personrecord.test.randomZonedDateTime

class ApiProviderPactTest : AbstractApiProviderPactTests() {
  override fun rolesFor(request: HttpRequest): List<String> = when (request.method.uppercase()) {
    "POST" -> listOf(PROBATION_API_READ_WRITE, API_READ_ONLY)
    else -> listOf(API_READ_ONLY)
  }

  @State("An address exists for the requested CRN and address ID", "A probation person exists for the requested CRN")
  fun anAddressExistsForCrnAndAddressId(): Map<String, String> {
    val person = createProbationPersonWithAddress()
    return mapOf(
      "crn" to person.crn!!,
      "cprAddressId" to person.addresses.first().updateId!!.toString(),
    )
  }

  @State("A probation address can be created for the requested CRN")
  fun aProbationAddressCanBeCreatedForCrn(): Map<String, String> {
    val person = createPersonWithNewKey(
      createRandomProbationPersonDetails(randomCrn()),
    )
    return mapOf("crn" to person.crn!!)
  }

  @State("A person exists for the requested common platform Id")
  fun aPersonExistsForTheRequestedCommonPlatformId(): Map<String, String> = createCourtDataIngestionPersonWithLinkedPrisoner()

  @State("A person exists for the requested prisoner number")
  fun aPersonExistsForTheRequestedPrisonerNumber(): Map<String, String> = createPrisonPersonWithLinkedCommonPlatformPerson()

  @State("A person exists as an exact match for the requested first name, last name, date of birth and PNC")
  fun aPersonExistsForExactMatch(): Map<String, String> {
    val person = createRandomPrisonPersonDetails()
    createPersonKey()
      .addPerson(person)
      .addPerson(person.copy(prisonNumber = null, crn = randomCrn(), sourceSystem = DELIUS))
      .addPerson(person.copy(prisonNumber = null, defendantId = randomDefendantId(), sourceSystem = COMMON_PLATFORM))
      .addPerson(person.copy(prisonNumber = null, cId = randomCId(), sourceSystem = LIBRA))

    return mapOf(
      "firstName" to person.firstName!!,
      "lastName" to person.lastName!!,
      "dateOfBirth" to person.dateOfBirth.toString(),
      "pnc" to person.getPnc().toString(),
    )
  }

  private fun createProbationPersonWithAddress() = createPersonWithNewKey(
    createRandomProbationPersonDetails(),
    configure = addAddressToRecord(buildProbationAddress()),
  )

  private fun createPrisonPersonWithLinkedCommonPlatformPerson(): Map<String, String> {
    val prisonPerson = createPersonWithNewKey(createRandomPrisonPersonDetails(), configure = {
      religion =
        randomReligionCode()
    })
    prisonPerson.personKey!!.addPerson(createRandomCommonPlatformPersonDetails())
    return mapOf(
      "prisonerNumber" to prisonPerson.prisonNumber!!,
    )
  }

  private fun createCourtDataIngestionPersonWithLinkedPrisoner(): Map<String, String> {
    val commonPlatformPerson = createPersonWithNewKey(createRandomCommonPlatformPersonDetails())
    commonPlatformPerson.personKey!!.addPerson(createRandomPrisonPersonDetails())
    return mapOf(
      "defendantId" to commonPlatformPerson.defendantId!!,
    )
  }

  private fun buildProbationAddress(): Address = Address(
    noFixedAbode = randomBoolean(),
    startDate = randomZonedDateTime(),
    endDate = randomZonedDateTime(),
    postcode = randomPostcode(),
    buildingName = randomName(),
    subBuildingName = randomName(),
    buildingNumber = randomBuildingNumber(),
    thoroughfareName = randomName(),
    dependentLocality = randomName(),
    postTown = randomName(),
    county = randomName(),
    uprn = randomUprn(),
    comment = randomName(),
    contacts = listOf(Contact(randomContactType(), randomPhoneNumber(), "+44")),
    isVerified = randomBoolean(),
    statusCode = randomAddressStatusCode(),
    usages = listOf(AddressUsage(randomAddressUsageCode(), randomBoolean())),
  )
}
