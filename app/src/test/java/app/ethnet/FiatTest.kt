package app.ethnet

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class FiatTest {
    private val gson = Gson()

    @Test fun oldUsdHistorySurvivesSwitchingAndRestartingWithoutRelabelingPrices() {
        val legacy = gson.fromJson("""{
            "wallets":[{"address":"0x0000000000000000000000000000000000000001","label":"Savings","eth":2}],
            "history":[{"time":7200000,"price":1500,"eth":2}],
            "priorPrices":[{"time":3600000,"usd":1400}]
        }""", Portfolio::class.java)
        assertEquals(listOf(BigDecimal("2800"), BigDecimal("3000")), legacy.series(Period.Day).map { it.amount })
        val switched = legacy.selectCurrency(Fiat.EUR)
        assertNull(switched.currentPrice)
        assertEquals(emptyList<ChartPoint>(), switched.series(Period.Day))

        val balances = mapOf(legacy.wallets.single().address to BigDecimal.ONE)
        val updated = switched.record(balances, BigDecimal("1300"), 3 * HOUR).copy(
            priorPrices = listOf(Price(HOUR, BigDecimal("1150")), Price(2 * HOUR, BigDecimal("1200"))),
        )
        val saved = gson.fromJson(gson.toJson(updated), Portfolio::class.java)
        assertEquals("Savings", saved.wallets.single().label)
        assertEquals("€1,300.00", saved.currency.format(saved.currentPrice))
        assertEquals(listOf(
            ChartPoint(HOUR, BigDecimal("2300"), true),
            ChartPoint(2 * HOUR, BigDecimal("2400"), true),
            ChartPoint(3 * HOUR, BigDecimal("1300")),
        ), saved.series(Period.Day))
        val usd = saved.selectCurrency(Fiat.USD)
        assertNull(usd.currentPrice)
        assertEquals(listOf(ChartPoint(2 * HOUR, BigDecimal("3000"))), usd.series(Period.Recorded))
    }

    @Test fun historicalConversionNeverUsesAFutureOrStaleRate() {
        val history = listOf(Sample(2 * DAY, BigDecimal.ONE, BigDecimal.TEN))
        val euro = Portfolio(currency = Fiat.EUR, history = history, priorPrices = listOf(
            Price(DAY, BigDecimal("1300")), Price(2 * DAY + HOUR, BigDecimal("1400")),
        ))
        assertEquals(emptyList<ChartPoint>(), euro.series(Period.Recorded))
    }

    @Test fun bothCurrenciesRoundAtTheCentAndPreserveTinyAmounts() {
        assertEquals("$1,234.57", Fiat.USD.format(BigDecimal("1234.565")))
        assertEquals("€1,234.57", Fiat.EUR.format(BigDecimal("1234.565")))
        assertEquals("<€0.01", Fiat.EUR.format(BigDecimal("0.000004")))
        assertEquals("€0.00", Fiat.EUR.format(BigDecimal.ZERO))
    }

    @Test fun recentConversionUsesTheMinuteOfTheReadingNotTheHourOpen() {
        val market = Market { url, _ ->
            val candles = if (url.endsWith("=60")) {
                "[[1860,1,5,1330,2],[1800,1,5,1350,2],[1740,1,5,1360,2]]"
            } else "[[0,1,5,1380,2]]"
            JsonParser.parseString(candles)
        }
        val first = 1_858_000L
        val now = 1_888_000L
        val portfolio = Portfolio(
            currency = Fiat.EUR,
            history = listOf(Sample(first, BigDecimal.ONE, BigDecimal("1450")), Sample(now, BigDecimal.ONE, null, BigDecimal("1331"))),
            priorPrices = market.pricesBefore(Fiat.EUR, now, first),
        )
        assertEquals(ChartPoint(first, BigDecimal("1350"), estimated = true), portfolio.series(Period.Recorded).first())
    }

    @Test fun euroTickerAndOlderHistoricalCandlesUseTheSameMarket() {
        val market = Market { url, _ ->
            val payload = when {
                url.contains("/ETH-EUR/ticker") -> """{"price":"1300.50"}"""
                url.contains("/ETH-EUR/candles?granularity=86400") -> "[[86400,1,5,1100,2]]"
                url.contains("/ETH-EUR/candles?") -> "[[3456000,1,5,1290,2]]"
                else -> error("Unexpected market")
            }
            JsonParser.parseString(payload)
        }
        assertEquals(BigDecimal("1300.50"), market.spot(Fiat.EUR))
        assertEquals(listOf(Price(DAY, BigDecimal("1100")), Price(40 * DAY, BigDecimal("1290"))),
            market.pricesBefore(Fiat.EUR, 41 * DAY, DAY))
    }
}
