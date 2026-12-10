package uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon

import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon.SysconSyncPseudonymHandler.Companion.nameType
import uk.gov.justice.digital.hmpps.personrecord.api.handler.syscon.SysconSyncPseudonymHandler.Companion.update
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.PrisonAlias
import uk.gov.justice.digital.hmpps.personrecord.api.model.sysconsync.response.SysconAliasMapping
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PersonEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PrisonPseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PrisonPseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType.NOMIS
import uk.gov.justice.digital.hmpps.personrecord.service.person.GetPerson.ByPrisonNumber
import uk.gov.justice.digital.hmpps.personrecord.service.person.PersonService

interface SysconSyncPseudonymHandler {
  fun handleInsert(prisonNumber: String, prisonAlias: PrisonAlias): SysconAliasMapping

  companion object {
    fun PrisonAlias.nameType() = if (isPrimary) NameType.PRIMARY else NameType.ALIAS

    fun PseudonymEntity.update(prisonAlias: PrisonAlias, personEntity: PersonEntity): PseudonymEntity {
      nameType = prisonAlias.nameType()
      titleCode = prisonAlias.titleCode
      firstName = prisonAlias.firstName
      middleNames = prisonAlias.middleNames
      lastName = prisonAlias.lastName
      dateOfBirth = prisonAlias.dateOfBirth
      sexCode = prisonAlias.sexCode
      ethnicityCode = prisonAlias.ethnicity
      birthplace = prisonAlias.birthPlace
      birthCountryCode = prisonAlias.birthCountry
      createDateTime = prisonAlias.createDateTime
      createUserId = prisonAlias.createUserId
      modifyDateTime = prisonAlias.modifyDateTime
      modifyUserId = prisonAlias.modifyUserId
      person = personEntity
      return this
    }

    fun PrisonPseudonymEntity.update(prisonAlias: PrisonAlias): PrisonPseudonymEntity {
      suffix = prisonAlias.suffix
      nameType = prisonAlias.nameType
      return this
    }
  }
}

@Component
@Transactional
@Profile("prod")
class SysconSyncPseudonymHandlerProd(
  private val personRepository: PersonRepository,
  private val pseudonymRepository: PseudonymRepository,
  private val prisonPseudonymRepository: PrisonPseudonymRepository,
  private val personService: PersonService,
) : SysconSyncPseudonymHandler {

  override fun handleInsert(prisonNumber: String, prisonAlias: PrisonAlias): SysconAliasMapping {
    val person = personRepository.findByPrisonNumber(prisonNumber)
    return when (person) {
      null -> createPerson(prisonNumber, prisonAlias)
      // TODO Once person creation has been implemented work on normal alias insertion.
      // TODO For now just return an empty mapping which the sync will ignore.
      else -> SysconAliasMapping()
    }
  }

  private fun validateCreateRequest(prisonNumber: String, prisonAlias: PrisonAlias) {
    if (!prisonAlias.isPrimary) {
      throw IllegalArgumentException("Cannot create a person record with a non-primary alias for $prisonNumber, ${prisonAlias.nomisOffenderId}")
    }
    if (prisonAlias.identifiers.isNotEmpty()) {
      val identifierIds = prisonAlias.identifiers.map { it.nomisIdentifierId }
      throw IllegalArgumentException("Identifiers must not be provided when creating a person record for $prisonNumber, ${prisonAlias.nomisOffenderId}: ${identifierIds.joinToString { "${it?.nomisOffenderId}-${it?.nomisSequence}" }}")
    }
  }

  private fun createPerson(prisonNumber: String, prisonAlias: PrisonAlias): SysconAliasMapping {
    validateCreateRequest(prisonNumber, prisonAlias)
    val personEntity = personService.processCreate(NOMIS) { personEntity ->
      personEntity.prisonNumber = prisonNumber

      val pseudonymEntity = pseudonymRepository.saveAndFlush(PseudonymEntity(nameType = NameType.PRIMARY).update(prisonAlias, personEntity))
      personEntity.pseudonyms.add(pseudonymEntity)

      prisonPseudonymRepository.save(PrisonPseudonymEntity(pseudonym = pseudonymEntity).update(prisonAlias))
      personEntity
    }

    return SysconAliasMapping(
      nomisOffenderId = prisonAlias.nomisOffenderId,
      cprAliasId = personEntity.getPrimaryName().updateId.toString(),
    )
  }
}

@Component
@Transactional
@Profile("!prod")
class SysconSyncPseudonymHandlerImpl(
  private val personRepository: PersonRepository,
  private val pseudonymRepository: PseudonymRepository,
  private val prisonPseudonymRepository: PrisonPseudonymRepository,
  private val personService: PersonService,
) : SysconSyncPseudonymHandler {

  override fun handleInsert(prisonNumber: String, prisonAlias: PrisonAlias): SysconAliasMapping = when (val person = personRepository.findByPrisonNumber(prisonNumber)) {
    null -> createPerson(prisonNumber, prisonAlias)
    else -> createPseudonym(person.prisonNumber!!, prisonAlias)
  }

  private fun validateCreateRequest(prisonNumber: String, prisonPseudonym: PrisonAlias) {
    if (!prisonPseudonym.isPrimary) {
      throw IllegalArgumentException("Cannot create a person record with a non-primary pseudonym for $prisonNumber, ${prisonPseudonym.nomisOffenderId}")
    }
    if (prisonPseudonym.identifiers.isNotEmpty()) {
      val referenceIds = prisonPseudonym.identifiers.map { it.nomisIdentifierId }
      throw IllegalArgumentException("References must not be provided when creating a person record for $prisonNumber, ${prisonPseudonym.nomisOffenderId}: ${referenceIds.joinToString { "${it?.nomisOffenderId}-${it?.nomisSequence}" }}")
    }
  }

  private fun createPerson(prisonNumber: String, prisonPseudonym: PrisonAlias): SysconAliasMapping {
    val personEntity = personService.processCreate(NOMIS) { personEntity ->
      validateCreateRequest(prisonNumber, prisonPseudonym)
      personEntity.prisonNumber = prisonNumber

      val pseudonymEntity =
        pseudonymRepository.saveAndFlush(PseudonymEntity(nameType = NameType.PRIMARY).update(prisonPseudonym, personEntity))
      personEntity.pseudonyms.add(pseudonymEntity)

      prisonPseudonymRepository.save(PrisonPseudonymEntity(pseudonym = pseudonymEntity).update(prisonPseudonym))
      personEntity
    }

    return SysconAliasMapping(
      nomisOffenderId = prisonPseudonym.nomisOffenderId,
      cprAliasId = personEntity.getPrimaryName().updateId.toString(),
    )
  }

  private fun validateCreatePseudonymRequest(prisonNumber: String, prisonPseudonym: PrisonAlias) {
    if (prisonPseudonym.identifiers.isNotEmpty()) {
      val referenceIds = prisonPseudonym.identifiers.map { it.nomisIdentifierId }
      throw IllegalArgumentException("References must not be provided when creating an pseudonym record for $prisonNumber, ${prisonPseudonym.nomisOffenderId}: ${referenceIds.joinToString { "${it?.nomisOffenderId}-${it?.nomisSequence}" }}")
    }
  }

  private fun createPseudonym(prisonNumber: String, prisonPseudonym: PrisonAlias): SysconAliasMapping = personService.processUpdateAndPublish(ByPrisonNumber(prisonNumber)) { personEntity ->
    validateCreatePseudonymRequest(personEntity.prisonNumber!!, prisonPseudonym)
    if (prisonPseudonym.isPrimary) {
      personEntity.pseudonyms
        .filter { it.nameType == NameType.PRIMARY }
        .forEach { it.nameType = NameType.ALIAS }
    }
    val pseudonymEntity = savePseudonym(personEntity, prisonPseudonym)
    SysconAliasMapping(
      nomisOffenderId = prisonPseudonym.nomisOffenderId,
      cprAliasId = pseudonymEntity.updateId.toString(),
    )
  }

  private fun savePseudonym(personEntity: PersonEntity, prisonPseudonym: PrisonAlias): PseudonymEntity {
    val pseudonymEntity = pseudonymRepository.saveAndFlush(PseudonymEntity(nameType = prisonPseudonym.nameType()).update(prisonPseudonym, personEntity))
    personEntity.pseudonyms.add(pseudonymEntity)
    prisonPseudonymRepository.save(PrisonPseudonymEntity(pseudonym = pseudonymEntity).update(prisonPseudonym))
    return pseudonymEntity
  }
}
