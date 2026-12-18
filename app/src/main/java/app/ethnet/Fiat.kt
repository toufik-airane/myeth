package app.ethnet

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

internal enum class Fiat(val symbol: String) {
    USD("$"), EUR("€");

    // Keep the app's English number conventions for both display currencies.
    private val formatter = NumberFormat.getCurrencyInstance(Locale.US).apply {
        currency = Currency.getInstance(this@Fiat.name)
        roundingMode = RoundingMode.HALF_UP
    }

    fun format(value: BigDecimal?): String = when {
        value == null -> "—"
        value.signum() > 0 && value < cent -> "<${symbol}0.01"
        else -> formatter.format(value)
    }
}

private val cent = BigDecimal("0.01")
