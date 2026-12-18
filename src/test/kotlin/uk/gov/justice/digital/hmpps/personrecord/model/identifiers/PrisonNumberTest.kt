package uk.gov.justice.digital.hmpps.personrecord.model.identifiers

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class PrisonNumberTest {

  @Test
  fun `should map boundary indexes to prison numbers`() {
    assertThat(PrisonNumber.fromIndex(0)).isEqualTo("A0001AA")
    assertThat(PrisonNumber.fromIndex(9998)).isEqualTo("A9999AA")
    assertThat(PrisonNumber.fromIndex(9999)).isEqualTo("A0001AC")
    assertThat(PrisonNumber.fromIndex(4409558)).isEqualTo("A9999ZZ")
    assertThat(PrisonNumber.fromIndex(4409559)).isEqualTo("C0001AA")
    assertThat(PrisonNumber.fromIndex(8819118)).isEqualTo("D0001AA")
    assertThat(PrisonNumber.fromIndex(PrisonNumber.MAX_INDEX)).isEqualTo("Z9999ZZ")
  }

  @Test
  fun `should round trip between index and prison number`() {
    listOf(0L, 1L, 9999L, 123456L, 4409559L, 8819118L, PrisonNumber.MAX_INDEX).forEach {
      assertThat(PrisonNumber.toIndex(PrisonNumber.fromIndex(it))).isEqualTo(it)
    }
    assertThat(PrisonNumber.fromIndex(PrisonNumber.toIndex("A8352FM"))).isEqualTo("A8352FM")
  }

  @Test
  fun `should reject out of range indexes and invalid prison numbers`() {
    assertThatThrownBy { PrisonNumber.fromIndex(-1) }.isInstanceOf(IllegalArgumentException::class.java)
    assertThatThrownBy { PrisonNumber.fromIndex(PrisonNumber.MAX_INDEX + 1) }.isInstanceOf(IllegalArgumentException::class.java)
    listOf("B0001AA", "A0001AB", "A0000AA", "A001AA", "a0001aa").forEach {
      assertThatThrownBy { PrisonNumber.toIndex(it) }.isInstanceOf(IllegalArgumentException::class.java)
    }
  }

  @Test
  fun `should follow the same ordering as the NOMIS sequence across suffix and prefix rollovers`() {
    var nomis = NomisSequence(nomsId = 0, prefixAlphaSeq = 1, suffixAlphaSeq = 27, currentPrefix = "A", currentSuffix = "AA")
    for (index in 0L until 4409559L + 20000L) {
      assertThat(PrisonNumber.fromIndex(index)).isEqualTo(nomis.prisonerIdentifier())
      nomis = nomis.next()
    }
  }

  /** Port of prison-api NomsIdSequence, used to verify ordering matches NOMIS */
  private data class NomisSequence(val nomsId: Int, val prefixAlphaSeq: Int, val suffixAlphaSeq: Int, val currentPrefix: String, val currentSuffix: String) {
    fun prisonerIdentifier() = alphabetic(prefixAlphaSeq) + (nomsId + 1).toString().padStart(4, '0') + alphabetic(suffixAlphaSeq)

    fun next(): NomisSequence {
      if (prisonerIdentifier() != currentPrefix + "9999" + currentSuffix) {
        return copy(nomsId = nomsId + 1)
      }
      if (suffixAlphaSeq == 702) {
        var prefixSeq = prefixAlphaSeq + 1
        if (alphabetic(prefixSeq).matches(Regex("[BIOSU]"))) prefixSeq++
        return NomisSequence(0, prefixSeq, 27, alphabetic(prefixSeq), "AA")
      }
      var suffixSeq = suffixAlphaSeq + 1
      val suffix = alphabetic(suffixSeq)
      if (suffix[0] !in "BIOSU" && suffix[1] in "BIOSU") {
        suffixSeq++
      } else if (suffix in listOf("BA", "IA", "OA", "SA", "UA")) {
        suffixSeq += 26
      }
      return copy(nomsId = 0, suffixAlphaSeq = suffixSeq, currentSuffix = alphabetic(suffixSeq))
    }

    private fun alphabetic(value: Int): String {
      if (value <= 26) return (value + 64).toChar().toString()
      val remainder = Math.floorMod(value, 26).let { if (it == 0) 26 else it }
      return alphabetic((value - remainder) / 26) + (remainder + 64).toChar()
    }
  }
}
