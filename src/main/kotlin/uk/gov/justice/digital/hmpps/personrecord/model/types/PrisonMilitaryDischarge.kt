package uk.gov.justice.digital.hmpps.personrecord.model.types

enum class PrisonMilitaryDischarge(val description: String) {
  DIS("Dishonourable"),
  HON("Honourable"),
  MED("Medical"),
  SNL("Services No Longer Required"),
  TEX("Time Expired"),
}
