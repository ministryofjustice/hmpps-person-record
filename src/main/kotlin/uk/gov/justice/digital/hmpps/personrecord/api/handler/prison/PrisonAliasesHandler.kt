package uk.gov.justice.digital.hmpps.personrecord.api.handler.prison

import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.personrecord.api.controller.exceptions.ResourceNotFoundException
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalEthnicity
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalSex
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.CanonicalTitle
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasCreateRequest
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.prison.PrisonAliasUpdateRequest
import uk.gov.justice.digital.hmpps.personrecord.extensions.nullIfBlank
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PrisonPseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.entity.PseudonymEntity
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PersonRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PrisonPseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.PseudonymRepository
import uk.gov.justice.digital.hmpps.personrecord.jpa.repository.prison.PrisonReligionRepository
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType.ALIAS
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType.PRIMARY
import uk.gov.justice.digital.hmpps.personrecord.model.types.SourceSystemType
import uk.gov.justice.digital.hmpps.personrecord.service.DomainEventSource
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.alias.AliasCreated
import uk.gov.justice.digital.hmpps.personrecord.service.cprdomainevents.events.alias.AliasUpdated
import uk.gov.justice.digital.hmpps.personrecord.service.person.PersonDeletionService
import uk.gov.justice.digital.hmpps.personrecord.service.person.PersonService
import java.time.LocalDateTime
import java.util.UUID

@Component
class PrisonAliasesHandler(
  private val personRepository: PersonRepository,
  private val pseudonymRepository: PseudonymRepository,
  private val prisonPseudonymRepository: PrisonPseudonymRepository,
  private val personDeletionService: PersonDeletionService,
  private val prisonReligionRepository: PrisonReligionRepository,
  private val personService: PersonService,
  private val publisher: ApplicationEventPublisher,
) {

  @Transactional(readOnly = true)
  fun getAll(prisonNumber: String): List<PrisonAliasResponse> {
    val person = personRepository.findByPrisonNumber(prisonNumber)
      ?: throw ResourceNotFoundException("Person with $prisonNumber not found")
    return person.pseudonyms
      // same sort order as Prison API
      .sortedByDescending { it.createDateTime }
      .map { it.toPrisonAliasResponse(prisonNumber) }
  }

  @Transactional(readOnly = true)
  fun get(prisonNumber: String, cprAliasId: String): PrisonAliasResponse = pseudonymRepository.findByUpdateId(UUID.fromString(cprAliasId))
    ?.toPrisonAliasResponse(prisonNumber)
    ?: throw ResourceNotFoundException("Alias with $cprAliasId not found for person with $prisonNumber")

  @Transactional
  fun create(prisonNumber: String, request: PrisonAliasCreateRequest): PrisonAliasResponse {
    val person = personRepository.findByPrisonNumber(prisonNumber)
      ?: throw ResourceNotFoundException("Person with $prisonNumber not found")

    val pseudonymEntity = personService.processUpdateAndPublish(person) { personEntity ->
      val pseudonymEntity = pseudonymRepository.saveAndFlush(
        PseudonymEntity(
          person = personEntity,
          titleCode = request.title,
          firstName = request.firstName,
          middleNames = request.middleNames,
          lastName = request.lastName,
          dateOfBirth = request.dateOfBirth,
          sexCode = request.sex,
          ethnicityCode = request.ethnicity,
          birthplace = request.birthPlace.nullIfBlank(),
          birthCountryCode = request.birthCountry,
          nameType = request.nameType,
          createDateTime = LocalDateTime.now(),
          createUserId = request.userId,
        ),
      )
      personEntity.pseudonyms.add(pseudonymEntity)
      prisonPseudonymRepository.save(
        PrisonPseudonymEntity(pseudonym = pseudonymEntity, suffix = request.suffix, nameType = request.aliasNameType),
      )

      if (request.nameType == PRIMARY) {
        personEntity.pseudonyms
          .filter { it.nameType == PRIMARY && it.id != pseudonymEntity.id }
          .forEach { oldPrimary ->
            oldPrimary.nameType = ALIAS
            moveReferences(from = oldPrimary, to = pseudonymEntity)
          }
      }

      publisher.publishEvent(AliasCreated(DomainEventSource.CPR, prisonNumber, pseudonymEntity, SourceSystemType.NOMIS))
      pseudonymEntity
    }
    return pseudonymEntity.toPrisonAliasResponse(prisonNumber)
  }

  @Transactional
  fun update(prisonNumber: String, cprAliasId: String, request: PrisonAliasUpdateRequest): PrisonAliasResponse {
    val pseudonymEntity = pseudonymRepository.findByUpdateId(UUID.fromString(cprAliasId))
      ?.takeIf { it.person?.prisonNumber == prisonNumber }
      ?: throw ResourceNotFoundException("Alias with $cprAliasId not found for person with $prisonNumber")
    if (pseudonymEntity.nameType == PRIMARY && request.nameType == ALIAS) {
      throw IllegalArgumentException("Cannot change primary alias $cprAliasId to an alias for person with $prisonNumber, set another alias as primary instead")
    }

    personService.processUpdateAndPublish(pseudonymEntity.person!!) { personEntity ->
      if (request.nameType == PRIMARY) {
        personEntity.pseudonyms
          .filter { it.nameType == PRIMARY && it.id != pseudonymEntity.id }
          .forEach { oldPrimary ->
            oldPrimary.nameType = ALIAS
            moveReferences(from = oldPrimary, to = pseudonymEntity)
          }
      }
      pseudonymEntity.titleCode = request.title
      pseudonymEntity.firstName = request.firstName
      pseudonymEntity.middleNames = request.middleNames
      pseudonymEntity.lastName = request.lastName
      pseudonymEntity.dateOfBirth = request.dateOfBirth
      pseudonymEntity.sexCode = request.sex
      pseudonymEntity.ethnicityCode = request.ethnicity
      pseudonymEntity.birthplace = request.birthPlace.nullIfBlank()
      pseudonymEntity.birthCountryCode = request.birthCountry
      pseudonymEntity.nameType = request.nameType
      pseudonymEntity.modifyDateTime = LocalDateTime.now()
      pseudonymEntity.modifyUserId = request.userId

      val prisonPseudonymEntity = prisonPseudonymRepository.findByIdOrNull(pseudonymEntity.id!!)
        ?: PrisonPseudonymEntity(pseudonym = pseudonymEntity)
      prisonPseudonymEntity.suffix = request.suffix
      prisonPseudonymEntity.nameType = request.aliasNameType
      prisonPseudonymRepository.save(prisonPseudonymEntity)

      publisher.publishEvent(AliasUpdated(DomainEventSource.CPR, prisonNumber, pseudonymEntity, SourceSystemType.NOMIS))
    }
    return pseudonymEntity.toPrisonAliasResponse(prisonNumber)
  }

  private fun moveReferences(from: PseudonymEntity, to: PseudonymEntity) {
    from.references.forEach { it.pseudonym = to }
  }

  fun deleteByPrisonNumber(prisonNumber: String) {
    personDeletionService.processDelete(
      beforeDelete = { person -> person.prisonNumber?.let { prisonReligionRepository.deleteAllByPrisonNumber(it) } },
    ) {
      personRepository.findByPrisonNumber(prisonNumber)
        ?: throw ResourceNotFoundException("Person '$prisonNumber' does not exist")
    }
  }

  private fun PseudonymEntity.toPrisonAliasResponse(prisonNumber: String): PrisonAliasResponse {
    val prisonPseudonym = prisonPseudonymRepository.findByIdOrNull(id!!)
    return PrisonAliasResponse(
      prisonNumber = prisonNumber,
      cprAliasId = updateId.toString(),
      nameType = nameType,
      firstName = firstName!!,
      middleNames = middleNames,
      lastName = lastName!!,
      dateOfBirth = dateOfBirth!!,
      aliasNameType = prisonPseudonym?.nameType,
      title = titleCode?.let { CanonicalTitle.from(it) },
      sex = sexCode?.let { CanonicalSex.from(it) },
      ethnicity = ethnicityCode?.let { CanonicalEthnicity.from(it) },
      birthPlace = birthplace,
      birthCountry = birthCountryCode,
      suffix = prisonPseudonym?.suffix,
      createDateTime = createDateTime,
      createUserId = createUserId,
      modifyDateTime = modifyDateTime,
      modifyUserId = modifyUserId,
    )
  }
}
