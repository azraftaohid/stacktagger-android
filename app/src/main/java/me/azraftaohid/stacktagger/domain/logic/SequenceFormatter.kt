package me.azraftaohid.stacktagger.domain.logic

import java.util.Locale
import kotlin.math.max
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy

object SequenceFormatter {
    private const val ALPHABET_SIZE = 26

    /** Lowest counter value a numeric strategy accepts. */
    const val NUMERIC_COUNTER_FLOOR = 0

    /** Lowest counter value an alphabetic strategy accepts, so `0` and `1` never both map to "A". */
    const val ALPHABETIC_COUNTER_FLOOR = 1

    fun format(value: Int, config: IncrementConfig): String {
        val core = formatCoreValue(value, config.strategy)
        return "${config.prefix}${core}${config.suffix}"
    }

    fun formatCoreValue(value: Int, strategy: IncrementStrategy): String {
        val safeVal = max(counterFloor(strategy), value)
        return when (strategy) {
            IncrementStrategy.NUMERIC_PADDED_2 -> String.format(Locale.ROOT, "%02d", safeVal)
            IncrementStrategy.NUMERIC_PADDED_3 -> String.format(Locale.ROOT, "%03d", safeVal)
            IncrementStrategy.NUMERIC_PLAIN -> safeVal.toString()
            IncrementStrategy.ALPHABETIC_UPPER -> toAlphabetic(safeVal, uppercase = true)
            IncrementStrategy.ALPHABETIC_LOWER -> toAlphabetic(safeVal, uppercase = false)
        }
    }

    fun previewSequence(config: IncrementConfig, startAt: Int, count: Int = 3): List<String> {
        val step = max(1, config.stepValue)
        return (0 until count).map { index ->
            format(startAt + index * step, config)
        }
    }

    /** The lowest counter value [strategy] allows: `1` for alphabetic strategies, else `0`. */
    fun counterFloor(strategy: IncrementStrategy): Int = when (strategy) {
        IncrementStrategy.ALPHABETIC_UPPER,
        IncrementStrategy.ALPHABETIC_LOWER -> ALPHABETIC_COUNTER_FLOOR

        IncrementStrategy.NUMERIC_PADDED_2,
        IncrementStrategy.NUMERIC_PADDED_3,
        IncrementStrategy.NUMERIC_PLAIN -> NUMERIC_COUNTER_FLOOR
    }

    /** Clamps [value] to the floor of [strategy]. */
    fun clampCounter(value: Int, strategy: IncrementStrategy): Int =
        max(counterFloor(strategy), value)

    private fun toAlphabetic(number: Int, uppercase: Boolean): String {
        var n = max(1, number)
        val sb = StringBuilder()
        val baseChar = if (uppercase) 'A' else 'a'
        while (n > 0) {
            val rem = (n - 1) % ALPHABET_SIZE
            sb.insert(0, (baseChar.code + rem).toChar())
            n = (n - 1) / ALPHABET_SIZE
        }
        return sb.toString()
    }
}
