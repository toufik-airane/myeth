package app.ethnet

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigDecimal

class MarketTest {
    private val a = Wallet("0x" + "0".repeat(40))
    private val b = Wallet("0x" + "1".repeat(40))

    private fun result(hex: String) = JsonObject().apply {
        addProperty("jsonrpc", "2.0")
        addProperty("id", 1)
        addProperty("result", hex)
    }

    @Test fun wrongNetworkStopsBeforeDisclosingAddresses() {
        val market = Market { _, body ->
            assertEquals("eth_chainId", body!!["method"].asString)
            assertEquals(0, body["params"].asJsonArray.size())
            result("0xaa36a7")
        }
        assertThrows(FeedError::class.java) { runBlocking { market.balances(DEFAULT_RPC, listOf(a)) } }
    }

    @Test fun balancesUseOneBlockAndRetainWeiBeyondFloatingPointPrecision() {
        val market = Market { _, body ->
            when (body!!["method"].asString) {
                "eth_chainId" -> result("0x1")
                "eth_blockNumber" -> result("0x4567")
                "eth_getBalance" -> {
                    val params = body["params"].asJsonArray
                    assertEquals("0x4567", params[1].asString)
                    if (params[0].asString == a.address) result("0xde0b6b3a7640001") else result("0x1")
                }
                else -> error("Unexpected RPC method")
            }
        }
        val balances = runBlocking { market.balances(DEFAULT_RPC, listOf(a, b)) }
        assertEquals(BigDecimal("1.000000000000000001"), balances[a.address])
        assertEquals(BigDecimal("0.000000000000000001"), balances[b.address])
    }

    @Test fun rpcErrorDoesNotTurnAPartialPortfolioIntoAReading() {
        val market = Market { _, body ->
            if (body!!["method"].asString == "eth_getBalance" && body["params"].asJsonArray[0].asString == b.address) {
                JsonParser.parseString("""{"id":1,"error":{"code":-32000,"message":"unavailable"}}""")
            } else result("0x1")
        }
        assertThrows(FeedError::class.java) { runBlocking { market.balances(DEFAULT_RPC, listOf(a, b)) } }
    }

    @Test fun candleOpensAreChronologicalDeduplicatedAndNeverReplaceActuals() {
        val market = Market { url, _ ->
            if (url.endsWith("=3600")) JsonParser.parseString("[[7200,1,5,4,2],[3600,1,5,3,2]]")
            else JsonParser.parseString("[[3600,1,5,4,3],[0,1,5,2,3]]")
        }
        assertEquals(listOf(Price(0, BigDecimal("2")), Price(HOUR, BigDecimal("3"))), market.pricesBefore(Fiat.USD, 2 * HOUR, 2 * HOUR))
    }

    @Test fun priceOutageIsNotAZeroDollarQuote() {
        for (json in listOf("{}", "{\"price\":0}", "{\"price\":\"NaN\"}")) {
            assertThrows(FeedError::class.java) { Market { _, _ -> JsonParser.parseString(json) }.spot(Fiat.USD) }
        }
    }
}
