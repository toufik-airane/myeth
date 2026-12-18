package app.ethnet

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.math.BigDecimal
import java.math.BigInteger
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val PRODUCTS = "https://api.exchange.coinbase.com/products"
private val hexQuantity = Regex("0x[0-9a-fA-F]{1,64}")
private val decimalPrice = Regex("[0-9]{1,12}(\\.[0-9]{1,18})?")

internal class FeedError(message: String) : IOException(message)

private fun request(url: String, body: JsonObject?): JsonElement {
    val connection = URL(url).openConnection() as HttpsURLConnection
    val source = if (body == null) "Coinbase" else "Ethereum RPC"
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 12_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "myeth/1.0")
        if (body != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.bufferedWriter().use { it.write(body.toString()) }
        }
        val status = connection.responseCode
        if (status !in 200..299) throw FeedError("$source returned HTTP $status.")
        return connection.inputStream.bufferedReader().use { JsonParser.parseReader(it) }
    } catch (_: JsonParseException) {
        throw FeedError("$source returned invalid data.")
    } finally {
        connection.disconnect()
    }
}

private fun JsonElement.field(key: String): String? {
    if (!isJsonObject) return null
    return asJsonObject.get(key)?.takeIf { it.isJsonPrimitive }?.asString
}

private fun price(value: String?): BigDecimal {
    if (value != null && decimalPrice.matches(value)) {
        val price = value.toBigDecimal()
        if (price.signum() > 0) return price
    }
    throw FeedError("Coinbase returned an invalid ETH price.")
}

internal class Market(private val fetch: (String, JsonObject?) -> JsonElement = ::request) {
    private suspend fun quantity(url: String, method: String, vararg params: String): String {
        currentCoroutineContext().ensureActive()
        val body = JsonObject().apply {
            addProperty("jsonrpc", "2.0")
            addProperty("id", 1)
            addProperty("method", method)
            add("params", JsonArray().apply { for (param in params) add(param) })
        }
        val response = fetch(url, body)
        val result = response.field("result")
        if (response.field("id") != "1" || result == null || !hexQuantity.matches(result)) {
            throw FeedError("The Ethereum RPC could not complete $method.")
        }
        return result
    }

    suspend fun balances(rpc: String, wallets: List<Wallet>): Map<String, BigDecimal> {
        // Check the network before revealing any addresses, and pin every balance to one block.
        if (quantity(rpc, "eth_chainId").hexInteger() != BigInteger.ONE) {
            throw FeedError("This RPC is not on Ethereum mainnet. Change it in settings.")
        }
        val block = quantity(rpc, "eth_blockNumber")
        if (block == "0x0") throw FeedError("The Ethereum RPC has not synced yet.")
        return wallets.associate { wallet ->
            val wei = quantity(rpc, "eth_getBalance", wallet.address, block).hexInteger()
            wallet.address to BigDecimal(wei, 18)
        }
    }

    fun spot(currency: Fiat): BigDecimal = price(fetch("$PRODUCTS/ETH-$currency/ticker", null).field("price"))

    fun pricesBefore(currency: Fiat, now: Long, first: Long): List<Price> {
        val prices = sortedMapOf<Long, BigDecimal>()
        val oldest = minOf(first, now - 30 * DAY) / DAY * DAY
        fun load(query: String, since: Long = oldest) {
            val candles = fetch("$PRODUCTS/ETH-$currency/candles?granularity=$query", null)
            if (!candles.isJsonArray) throw FeedError("Coinbase history is unavailable.")
            for (item in candles.asJsonArray) {
                if (!item.isJsonArray || item.asJsonArray.size() < 5) continue
                val row = item.asJsonArray
                if (!row[0].isJsonPrimitive || !row[3].isJsonPrimitive) continue
                val time = (row[0].asString.toLongOrNull() ?: continue) * 1000L
                if (time in since until now) prices.putIfAbsent(time, price(row[3].asString))
            }
        }
        // Prefer finer candles for recent observations. Older holdings may need
        // repricing when changing markets; Coinbase allows 300 candles per request.
        if (first < now) load("60", first / 60_000L * 60_000L)
        load("3600")
        load("21600")
        var end = now - 30 * DAY
        while (end > first) {
            val start = maxOf(oldest, end - 299 * DAY)
            load("86400&start=${start / 1000}&end=${end / 1000}")
            end = start
        }
        return prices.map { Price(it.key, it.value) }
    }
}

private fun String.hexInteger() = BigInteger(substring(2), 16)
