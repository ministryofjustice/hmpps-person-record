package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.personrecord.api.constants.Roles.API_READ_ONLY
import uk.gov.justice.digital.hmpps.personrecord.api.model.canonical.ReferenceDataResponse
import uk.gov.justice.digital.hmpps.personrecord.config.WebTestBase
import uk.gov.justice.digital.hmpps.personrecord.model.types.CountryCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.EthnicityCode
import uk.gov.justice.digital.hmpps.personrecord.model.types.IdentifierType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonAliasNameType
import uk.gov.justice.digital.hmpps.personrecord.model.types.PrisonPseudonymSuffix
import uk.gov.justice.digital.hmpps.personrecord.model.types.TitleCode

class PrisonReferenceDataControllerIntTest : WebTestBase() {

  @Nested
  @DisplayName("GET /person/reference-data/prison/alias-suffixes")
  inner class GetPrisonAliasSuffixes {
    @Nested
    inner class SuccessfulProcessing {
      @Test
      fun `should return all prison alias suffixes`() {
        val responseBody = webTestClient.get()
          .uri(prisonAliasSuffixesApiUrl())
          .authorised(listOf(API_READ_ONLY))
          .exchange()
          .expectStatus()
          .isOk
          .expectBody<List<ReferenceDataResponse>>()
          .returnResult()
          .responseBody!!

        val expectedPrisonAliasSuffixes = PrisonPseudonymSuffix.entries
          .map { ReferenceDataResponse(it.name, it.name) }
        assertThat(responseBody).isEqualTo(expectedPrisonAliasSuffixes)
      }
    }

    @Nested
    inner class ErrorScenarios {
      @Test
      fun `should return Access Denied 403 when role is wrong`() {
        webTestClient.get()
          .uri(prisonAliasSuffixesApiUrl())
          .authorised(listOf("UNSUPPORTED-ROLE"))
          .exchange()
          .expectStatus()
          .isForbidden
      }

      @Test
      fun `should return UNAUTHORIZED 401 when role is not set`() {
        webTestClient.get()
          .uri(prisonAliasSuffixesApiUrl())
          .exchange()
          .expectStatus()
          .isUnauthorized
      }
    }

    private fun prisonAliasSuffixesApiUrl() = "/person/reference-data/prison/alias-suffixes"
  }

  @Nested
  @DisplayName("GET /person/reference-data/prison/alias-name-types")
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

    private fun prisonAliasNameTypesApiUrl() = "/person/reference-data/prison/alias-name-types"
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
