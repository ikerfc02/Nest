package com.cuentascasa.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Money helpers. The app only supports euros and always formats amounts with
 * Spanish conventions (`1.234,56 €`), regardless of the UI language.
 * Amounts are handled as `Long` cents to avoid floating point errors.
 */
object Money {
    private val SPAIN: Locale = Locale.forLanguageTag("es-ES")

    /** Formats [cents] as euros, e.g. `123456` -> `1.234,56 €`. Negative values keep their sign. */
    fun format(cents: Long): String {
        val formatter = NumberFormat.getCurrencyInstance(SPAIN)
        formatter.currency = Currency.getInstance("EUR")
        return formatter.format(BigDecimal.valueOf(cents, 2))
    }

    /**
     * Parses text typed by the user into cents. Accepts `,` or `.` as decimal separator.
     *
     * @return cents, or null if [text] is blank, not a number, or not strictly positive.
     */
    fun parseToCents(text: String): Long? {
        val normalized = text.trim().replace(',', '.')
        val value = normalized.toBigDecimalOrNull() ?: return null
        if (value.signum() <= 0) return null
        return value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    /** Converts [cents] to the plain text shown in an amount input, e.g. `1250` -> `12.50`. */
    fun toInputText(cents: Long): String = BigDecimal.valueOf(cents, 2).toPlainString()

    /**
     * Filters user text so only digits and at most one decimal separator (`.` or `,`, max 2 decimals)
     * are accepted in amount inputs.
     */
    fun filterNumericInput(raw: String, allowNegative: Boolean = false): String {
        val sb = StringBuilder()
        var hasDecimal = false
        var decimals = 0
        raw.forEachIndexed { idx, ch ->
            when {
                ch == '-' && allowNegative && idx == 0 && sb.isEmpty() -> sb.append(ch)
                ch.isDigit() -> {
                    if (!hasDecimal || decimals < 2) {
                        sb.append(ch)
                        if (hasDecimal) decimals++
                    }
                }
                (ch == '.' || ch == ',') && !hasDecimal -> {
                    hasDecimal = true
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }
}
