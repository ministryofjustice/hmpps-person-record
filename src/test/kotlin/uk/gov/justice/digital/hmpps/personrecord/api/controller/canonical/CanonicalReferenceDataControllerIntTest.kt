package uk.gov.justice.digital.hmpps.personrecord.api.controller.canonical

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.API_READ_ONLY
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.ReferenceDataResponse
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.ReferenceDataWithActiveResponse
import uk.gov.justice.digital.hmpps.personrecord.config.WebTestBase
import uk.gov.justice.digital.hmpps.personrecord.model.types.CountryCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.EthnicityCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.NameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonAliasNameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonPseudonymSuffix
import uk.gov.justice.digital.hmpps.personrecord.model.types.ReligionCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.SexCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.TitleCode

class CanonicalReferenceDataControllerIntTest : WebTestBase() {

  @Nested
  @DisplayName("GET /person/reference-data/religion-codes")
  inner class GetReligionCodes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return only active religion codes by default`() {
        val responseBody = webTestClient.get()
          .uri(religionCodesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataWithActiveResponse>>()
          .returnResult()
          .responseBody!!

        val expectedReligionCodes = ReligionCode.entries
          .filter { it.current }
          .map { ReferenceDataWithActiveResponse(it.name, it.description, it.current) }
        assertThat(responseBody).isEqualTo(expectedReligionCodes)
      }

      @Test
      fun `should return all religion codes when active is false`() {
        val responseBody = webTestClient.get()
          .uri("${religionCodesApiUrl()}?active=false")
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataWithActiveResponse>>()
          .returnResult()
          .responseBody!!

        val expectedReligionCodes = ReligionCode.entries
          .map { ReferenceDataWithActiveResponse(it.name, it.description, it.current) }
        assertThat(responseBody).isEqualTo(expectedReligionCodes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(religionCodesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(religionCodesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun religionCodesApiUrl() = "/person/reference-data/religion-codes"
  }

  @Nested
  @DisplayName("GET /person/reference-data/country-codes")
  inner class GetCountryCodes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all country codes`() {
        val responseBody = webTestClient.get()
          .uri(countryCodesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedCountryCodes = CountryCode.entries
          .map { ReferenceDataResponse(it.name, it.description) }
        assertThat(responseBody).isEqualTo(expectedCountryCodes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(countryCodesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(countryCodesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun countryCodesApiUrl() = "/person/reference-data/country-codes"
  }

  @Nested
  @DisplayName("GET /person/reference-data/title-codes")
  inner class GetTitleCodes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all title codes`() {
        val responseBody = webTestClient.get()
          .uri(titleCodesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedTitleCodes = TitleCode.entries
          .map { ReferenceDataResponse(it.name, it.description) }
        assertThat(responseBody).isEqualTo(expectedTitleCodes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(titleCodesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(titleCodesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun titleCodesApiUrl() = "/person/reference-data/title-codes"
  }

  @Nested
  @DisplayName("GET /person/reference-data/sex-codes")
  inner class GetSexCodes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all sex codes`() {
        val responseBody = webTestClient.get()
          .uri(sexCodesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedSexCodes = SexCode.entries
          .map { ReferenceDataResponse(it.name, it.description) }
        assertThat(responseBody).isEqualTo(expectedSexCodes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(sexCodesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(sexCodesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun sexCodesApiUrl() = "/person/reference-data/sex-codes"
  }

  @Nested
  @DisplayName("GET /person/reference-data/ethnicity-codes")
  inner class GetEthnicityCodes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all ethnicity codes`() {
        val responseBody = webTestClient.get()
          .uri(ethnicityCodesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedEthnicityCodes = EthnicityCode.entries
          .map { ReferenceDataResponse(it.name, it.description) }
        assertThat(responseBody).isEqualTo(expectedEthnicityCodes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(ethnicityCodesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(ethnicityCodesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun ethnicityCodesApiUrl() = "/person/reference-data/ethnicity-codes"
  }

  @Nested
  @DisplayName("GET /person/reference-data/name-types")
  inner class GetNameTypes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all name types`() {
        val responseBody = webTestClient.get()
          .uri(nameTypesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedNameTypes = NameType.entries
          .map { ReferenceDataResponse(it.name, it.name) }
        assertThat(responseBody).isEqualTo(expectedNameTypes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(nameTypesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(nameTypesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun nameTypesApiUrl() = "/person/reference-data/name-types"
  }

  @Nested
  @DisplayName("GET /person/reference-data/prison-pseudonym-suffixes")
  inner class GetPrisonPseudonymSuffixes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all prison pseudonym suffixes`() {
        val responseBody = webTestClient.get()
          .uri(prisonPseudonymSuffixesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedPrisonPseudonymSuffixes = PrisonPseudonymSuffix.entries
          .map { ReferenceDataResponse(it.name, it.name) }
        assertThat(responseBody).isEqualTo(expectedPrisonPseudonymSuffixes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(prisonPseudonymSuffixesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(prisonPseudonymSuffixesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun prisonPseudonymSuffixesApiUrl() = "/person/reference-data/prison-pseudonym-suffixes"
  }

  @Nested
  @DisplayName("GET /person/reference-data/prison-alias-name-types")
  inner class GetPrisonAliasNameTypes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all prison alias name types`() {
        val responseBody = webTestClient.get()
          .uri(prisonAliasNameTypesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedPrisonAliasNameTypes = PrisonAliasNameType.entries
          .map { ReferenceDataResponse(it.name, it.name) }
        assertThat(responseBody).isEqualTo(expectedPrisonAliasNameTypes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(prisonAliasNameTypesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(prisonAliasNameTypesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun prisonAliasNameTypesApiUrl() = "/person/reference-data/prison-alias-name-types"
  }

  @Nested
  @DisplayName("GET /person/reference-data/identifier-types")
  inner class GetIdentifierTypes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all identifier types`() {
        val responseBody = webTestClient.get()
          .uri(identifierTypesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedIdentifierTypes = IdentifierType.entries
          .map { ReferenceDataResponse(it.name, it.description) }
        assertThat(responseBody).isEqualTo(expectedIdentifierTypes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(identifierTypesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(identifierTypesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun identifierTypesApiUrl() = "/person/reference-data/identifier-types"
  }

  @Nested
  @DisplayName("GET /person/reference-data/prison/title-codes")
  inner class GetPrisonTitleCodes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return only prison title codes`() {
        val responseBody = webTestClient.get()
          .uri(prisonTitleCodesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedPrisonTitleCodes = TitleCode.prisonTitleCodes()
          .map { ReferenceDataResponse(it.name, it.description) }
        assertThat(responseBody).isEqualTo(expectedPrisonTitleCodes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(prisonTitleCodesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(prisonTitleCodesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun prisonTitleCodesApiUrl() = "/person/reference-data/prison/title-codes"
  }

  @Nested
  @DisplayName("GET /person/reference-data/prison/ethnicity-codes")
  inner class GetPrisonEthnicityCodes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return only prison ethnicity codes`() {
        val responseBody = webTestClient.get()
          .uri(prisonEthnicityCodesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedPrisonEthnicityCodes = EthnicityCode.prisonEthnicityCodes()
          .map { ReferenceDataResponse(it.name, it.description) }
        assertThat(responseBody).isEqualTo(expectedPrisonEthnicityCodes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(prisonEthnicityCodesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(prisonEthnicityCodesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun prisonEthnicityCodesApiUrl() = "/person/reference-data/prison/ethnicity-codes"
  }

  @Nested
  @DisplayName("GET /person/reference-data/prison/identifier-types")
  inner class GetPrisonIdentifierTypes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return only prison identifier types`() {
        val responseBody = webTestClient.get()
          .uri(prisonIdentifierTypesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedPrisonIdentifierTypes = IdentifierType.prisonIdentifiers()
          .map { ReferenceDataResponse(it.name, it.description) }
        assertThat(responseBody).isEqualTo(expectedPrisonIdentifierTypes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(prisonIdentifierTypesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(prisonIdentifierTypesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun prisonIdentifierTypesApiUrl() = "/person/reference-data/prison/identifier-types"
  }

  @Nested
  @DisplayName("GET /person/reference-data/prison/country-codes")
  inner class GetPrisonCountryCodes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return only prison country codes`() {
        val responseBody = webTestClient.get()
          .uri(prisonCountryCodesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedPrisonCountryCodes = CountryCode.prisonCountryCodes()
          .map { ReferenceDataResponse(it.name, it.description) }
        assertThat(responseBody).isEqualTo(expectedPrisonCountryCodes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(prisonCountryCodesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(prisonCountryCodesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun prisonCountryCodesApiUrl() = "/person/reference-data/prison/country-codes"
  }
}
