package app.ethnet

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal
import java.net.URI
import java.net.URISyntaxException

internal const val DEFAULT_RPC = "https://ethereum-rpc.publicnode.com"
internal const val HOUR = 3_600_000L
internal const val DAY = 24 * HOUR

internal data class Wallet(val address: String, val label: String = "", val eth: BigDecimal? = null)
internal data class Price(val time: Long, @SerializedName(value = "amount", alternate = ["usd"]) val amount: BigDecimal)
internal data class ChartPoint(val time: Long, val amount: BigDecimal, val estimated: Boolean = false)

internal data class Sample(
    val time: Long,
    val eth: BigDecimal,
    // Older installations recorded only USD, under the key "price".
    @SerializedName(value = "usd", alternate = ["price"]) val usd: BigDecimal?,
    val eur: BigDecimal? = null,
) {
    fun rate(currency: Fiat): BigDecimal? = when (currency) {
        Fiat.USD -> usd
        Fiat.EUR -> eur
    }
}

internal enum class Period(val title: String, val days: Int) {
    Day("24H", 1), Week("7D", 7), Month("30D", 30), Recorded("All", 0)
}

internal data class Portfolio(
    val wallets: List<Wallet> = emptyList(),
    val rpc: String = DEFAULT_RPC,
    val hourly: Boolean = false,
    val hidden: Boolean = false,
    val fingerprintLock: Boolean = false,
    val currency: Fiat = Fiat.USD,
    val history: List<Sample> = emptyList(),
    val priorPrices: List<Price> = emptyList(),
) {
    val latest: Sample? get() = history.lastOrNull()
    val currentPrice: BigDecimal? get() = latest?.rate(currency)

    fun selectCurrency(selected: Fiat): Portfolio =
        if (selected == currency) this else copy(currency = selected, priorPrices = emptyList())

    val totalEth: BigDecimal?
        get() {
            var total = BigDecimal.ZERO
            for (wallet in wallets) total += wallet.eth ?: return null
            return total
        }

    fun remove(address: String): Portfolio {
        val remaining = wallets.filterNot { it.address == address }
        return if (remaining.isEmpty()) copy(wallets = emptyList(), history = emptyList(), priorPrices = emptyList())
        else copy(wallets = remaining)
    }

    fun record(balances: Map<String, BigDecimal>, price: BigDecimal, now: Long): Portfolio {
        val updated = wallets.map { it.copy(eth = balances.getValue(it.address)) }
        val total = updated.sumOf { it.eth!! }
        val sample = when (currency) {
            Fiat.USD -> Sample(now, total, usd = price)
            Fiat.EUR -> Sample(now, total, usd = null, eur = price)
        }
        // Retain the first observation and compact older data instead of rewriting years of ticks.
        val samples = buildList<Sample> {
            for (old in history) {
                if (old.time >= now) break
                val bucket = when {
                    old.time < now - 30 * DAY -> DAY
                    old.time < now - 7 * DAY -> HOUR
                    else -> 5 * 60_000L
                }
                if (size > 1 && last().time / bucket == old.time / bucket) removeAt(lastIndex)
                add(old)
            }
            add(sample)
        }
        return copy(wallets = updated, history = samples)
    }

    fun series(period: Period): List<ChartPoint> {
        val first = history.firstOrNull() ?: return emptyList()
        val start = if (period == Period.Recorded) first.time else history.last().time - period.days * DAY
        return buildList {
            // Before observation began the balance is unknown, not zero. Mark every estimate.
            if (start < first.time) {
                for (price in priorPrices) if (price.time in start until first.time) {
                    add(ChartPoint(price.time, first.eth * price.amount, estimated = true))
                }
            }
            for (sample in history) if (sample.time >= start) {
                val observed = sample.rate(currency)
                val rate = observed ?: historicalRate(sample.time) ?: continue
                add(ChartPoint(sample.time, sample.eth * rate, estimated = observed == null))
            }
        }
    }

    // Use the last candle open at or before an observation. Never borrow a future
    // price, a rate from the other market, or a stale rate across a data gap.
    private fun historicalRate(time: Long): BigDecimal? {
        val index = priorPrices.binarySearchBy(time) { it.time }
        val candle = priorPrices.getOrNull(if (index >= 0) index else -index - 2) ?: return null
        return candle.amount.takeIf { time - candle.time < DAY }
    }
}

private val ethereumAddress = Regex("0[xX][0-9a-fA-F]{40}")
private val separators = Regex("[\\s,;]+")

internal data class AddressInput(val additions: List<String> = emptyList(), val error: String? = null)

internal fun parseAddresses(input: String, wallets: List<Wallet>): AddressInput {
    val addresses = linkedSetOf<String>()
    for (part in input.splitToSequence(separators)) {
        if (part.isEmpty()) continue
        if (!ethereumAddress.matches(part)) return AddressInput(error = "Each address needs 0x followed by 40 hexadecimal characters.")
        addresses.add(part.lowercase())
    }
    if (addresses.isEmpty()) return AddressInput(error = "Enter at least one public address.")
    for (wallet in wallets) addresses.remove(wallet.address)
    if (addresses.isEmpty()) return AddressInput(error = "Already watching these addresses.")
    return AddressInput(addresses.toList())
}

internal fun validRpc(url: String): Boolean = try {
    val uri = URI(url)
    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrEmpty() &&
        uri.userInfo == null && uri.fragment == null && (uri.port == -1 || uri.port in 1..65535)
} catch (_: URISyntaxException) {
    false
}
