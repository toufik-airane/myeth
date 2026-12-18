package app.ethnet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class PortfolioTest {
    private val first = "0x" + "a".repeat(40)
    private val second = "0x" + "b".repeat(40)
    private val both = Portfolio(wallets = listOf(Wallet(first), Wallet(second)))

    @Test fun pastedListDeduplicatesAcrossCasingAndExistingAddresses() {
        val parsed = parseAddresses(" $first, ${second.uppercase()}\n$second ; $first", listOf(Wallet(first)))
        assertNull(parsed.error)
        assertEquals(listOf(second), parsed.additions)
        assertNotNull(parseAddresses(first.uppercase(), both.wallets).error)
    }

    @Test fun malformedListOrPrivateKeyIsRejectedAsAWhole() {
        for (input in listOf(" , ", first.dropLast(1), "${first}0", "0x" + "0".repeat(64), "${first.dropLast(1)}z", "$first,invalid")) {
            val parsed = parseAddresses(input, emptyList())
            assertNotNull(parsed.error)
            assertTrue(parsed.additions.isEmpty())
        }
    }

    @Test fun rpcRequiresAnHttpsHostWithoutCredentialsOrFragments() {
        assertTrue(validRpc("https://node.example:8545/eth?key=value"))
        for (invalid in listOf("http://node.example", "https:///abc", "https://a@node.example", "bad URL", "https://node.example#secret")) {
            assertFalse(validRpc(invalid))
        }
    }

    @Test fun aMissingBalanceIsNotCountedAsZero() {
        val partial = Portfolio(wallets = listOf(Wallet(first, eth = BigDecimal.ONE), Wallet(second)))
        assertNull(partial.totalEth)
        val ready = partial.record(mapOf(first to BigDecimal.ONE, second to BigDecimal.ZERO), BigDecimal.TEN, DAY)
        assertEquals(BigDecimal.ONE, ready.totalEth)
        assertEquals(BigDecimal.TEN, ready.series(Period.Day).single().amount)
    }

    @Test fun graphSeparatesBackcastFromRecordedHoldingsAndRespectsRange() {
        val initial = both.copy(priorPrices = listOf(Price(6 * DAY, BigDecimal.TEN), Price(8 * DAY, BigDecimal.ONE)))
            .record(mapOf(first to BigDecimal.ONE, second to BigDecimal.ONE), BigDecimal("1500"), 9 * DAY)
        val later = initial.record(mapOf(first to BigDecimal.ZERO, second to BigDecimal.ONE), BigDecimal("1600"), 10 * DAY)
        assertEquals(BigDecimal.ONE, later.totalEth)
        val observed = listOf(ChartPoint(9 * DAY, BigDecimal("3000")), ChartPoint(10 * DAY, BigDecimal("1600")))
        assertEquals(observed, later.series(Period.Day))
        assertEquals(observed, later.series(Period.Recorded))
        assertEquals(listOf(ChartPoint(6 * DAY, BigDecimal("20"), true), ChartPoint(8 * DAY, BigDecimal("2"), true)) + observed, later.series(Period.Week))
        assertEquals(observed, later.remove(second).series(Period.Recorded))
        val removed = later.remove(second).remove(first)
        assertTrue(removed.history.isEmpty())
        assertTrue(removed.priorPrices.isEmpty())
    }

    @Test fun frequentRefreshPreservesFirstObservationAndNewestValue() {
        val balances = mapOf(first to BigDecimal.ONE, second to BigDecimal.ZERO)
        var data = both
        for (i in 1L..20L) data = data.record(balances, i.toBigDecimal(), DAY + i * 1000L)
        val points = data.series(Period.Recorded)
        assertEquals(BigDecimal.ONE, points.first().amount)
        assertEquals(BigDecimal("20"), points.last().amount)
        assertTrue(points.zipWithNext().all { (a, b) -> a.time < b.time })
    }
}
