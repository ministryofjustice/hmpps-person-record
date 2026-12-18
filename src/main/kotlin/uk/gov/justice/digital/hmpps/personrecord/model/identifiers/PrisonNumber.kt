package uk.gov.justice.digital.hmpps.personrecord.model.identifiers

/**
 * Maps a sequence index to a prison number in the NOMIS format, e.g. A0001AA.
 *
 * Mirrors the ordering of NOMIS' NomsIdSequence: the number runs 0001-9999, then the two-letter suffix
 * advances (AA, AC, ... ZZ), then the prefix letter advances. B, I, O, S and U are never used in any letter position.
 */
object PrisonNumber {
  private const val LETTERS = "ACDEFGHJKLMNPQRTVWXYZ"
  private const val NUMBERS_PER_SUFFIX = 9999L
  private const val SUFFIXES_PER_PREFIX = 21L * 21L
  private const val NUMBERS_PER_PREFIX = NUMBERS_PER_SUFFIX * SUFFIXES_PER_PREFIX
  const val MAX_INDEX = NUMBERS_PER_PREFIX * 21L - 1

  fun fromIndex(index: Long): String {
    require(index in 0..MAX_INDEX) { "Prison number index $index is out of range 0..$MAX_INDEX" }
    val prefix = LETTERS[(index / NUMBERS_PER_PREFIX).toInt()]
    val suffixIndex = ((index % NUMBERS_PER_PREFIX) / NUMBERS_PER_SUFFIX).toInt()
    val number = index % NUMBERS_PER_SUFFIX + 1
    return "$prefix${number.toString().padStart(4, '0')}${LETTERS[suffixIndex / 21]}${LETTERS[suffixIndex % 21]}"
  }

  fun toIndex(prisonNumber: String): Long {
    require(prisonNumber.matches(Regex("^[$LETTERS]\\d{4}[$LETTERS]{2}$")) && prisonNumber.substring(1, 5) != "0000") {
      "Invalid prison number $prisonNumber"
    }
    val prefixIndex = LETTERS.indexOf(prisonNumber[0]).toLong()
    val suffixIndex = LETTERS.indexOf(prisonNumber[5]) * 21L + LETTERS.indexOf(prisonNumber[6])
    val number = prisonNumber.substring(1, 5).toLong()
    return prefixIndex * NUMBERS_PER_PREFIX + suffixIndex * NUMBERS_PER_SUFFIX + number - 1
  }
}
