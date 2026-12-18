package app.ethnet

import android.app.Application
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.util.AtomicFile
import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class Ethnet : Application() {
    internal val tracker by lazy { Tracker(this) }
}

internal data class ScreenState(
    val data: Portfolio? = null,
    val refreshing: Boolean = false,
    val error: String? = null,
)

private class Store(app: Application) {
    private val file = AtomicFile(File(app.noBackupFilesDir, "portfolio.json"))
    private val gson = Gson()

    fun read(): Portfolio = try {
        file.openRead().bufferedReader().use { gson.fromJson(it, Portfolio::class.java) ?: throw IOException() }
    } catch (_: FileNotFoundException) {
        Portfolio()
    } catch (e: JsonParseException) {
        throw IOException(e)
    }

    fun write(data: Portfolio) {
        val stream = file.startWrite()
        try {
            val writer = stream.bufferedWriter()
            gson.toJson(data, writer)
            writer.flush()
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
            throw e
        } catch (e: com.google.gson.JsonIOException) {
            file.failWrite(stream)
            throw IOException(e)
        }
    }
}

private const val UPDATE_ID = 1

internal class Tracker(private val app: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = Store(app)
    private val market = Market()
    private val writes = Mutex()
    private val screen = MutableStateFlow(ScreenState())
    val state = screen.asStateFlow()
    private var network: Job? = null
    private val ready = scope.launch {
        try {
            val saved = withContext(Dispatchers.IO) { store.read() }
            screen.value = ScreenState(saved)
            schedule(saved)
        } catch (_: IOException) {
            screen.value = ScreenState(error = "Could not open the local watchlist. Restart the app to try again.")
        }
    }

    private fun schedule(data: Portfolio) {
        val scheduler = app.getSystemService(JobScheduler::class.java) ?: return
        val scheduled = scheduler.getPendingJob(UPDATE_ID) != null
        val enabled = data.hourly && data.wallets.isNotEmpty()
        if (enabled == scheduled) return
        if (!enabled) {
            scheduler.cancel(UPDATE_ID)
            return
        }
        val job = JobInfo.Builder(UPDATE_ID, ComponentName(app, HourlyUpdateService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(HOUR)
            .setPersisted(true)
            .build()
        if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) {
            screen.update { it.copy(error = "Android could not schedule hourly updates.") }
        }
    }

    // Serialize disk commits, not network requests. A provider, currency or membership change invalidates
    // the in-flight quote; edits to labels, visibility or scheduling must survive that quote.
    private suspend fun commit(reload: Boolean = false, edit: (Portfolio) -> Portfolio): Boolean = writes.withLock {
        val current = screen.value.data ?: return false
        val changed = edit(current)
        try {
            withContext(Dispatchers.IO) { store.write(changed) }
        } catch (_: IOException) {
            screen.update { it.copy(error = "Could not save to this device. Check available storage.") }
            return false
        }
        if (reload) network?.cancel()
        screen.update {
            if (reload) ScreenState(changed) else it.copy(data = changed)
        }
        if (changed.hourly != current.hourly || changed.wallets.isEmpty() != current.wallets.isEmpty()) schedule(changed)
        true
    }

    private fun edit(reload: Boolean = false, change: (Portfolio) -> Portfolio) {
        scope.launch {
            if (commit(reload, change) && reload) refresh()
        }
    }

    fun add(addresses: List<String>) = edit(reload = true) { data ->
        val watched = data.wallets.mapTo(hashSetOf()) { it.address }
        data.copy(wallets = data.wallets + addresses.filterNot(watched::contains).map { Wallet(it) })
    }

    fun rename(address: String, label: String) = edit { data ->
        data.copy(wallets = data.wallets.map { if (it.address == address) it.copy(label = label.trim()) else it })
    }

    fun remove(address: String) = edit(reload = true) { it.remove(address) }
    fun toggleVisibility() = edit { it.copy(hidden = !it.hidden) }
    fun setFingerprintLock(enabled: Boolean) = edit { it.copy(fingerprintLock = enabled) }
    fun configure(rpc: String, hourly: Boolean, currency: Fiat) {
        val data = screen.value.data ?: return
        edit(reload = rpc != data.rpc || currency != data.currency) {
            it.selectCurrency(currency).copy(rpc = rpc, hourly = hourly)
        }
    }

    fun refresh(maxAge: Long = 0, background: CoroutineScope? = null): Job = (background ?: scope).launch {
        ready.join()
        val before = screen.value.data ?: return@launch
        if (before.wallets.isEmpty() || (background != null && !before.hourly)) return@launch
        val active = network
        if (active != null && active.isActive) {
            active.join()
            return@launch
        }
        if (maxAge > 0 && before.currentPrice != null && before.totalEth != null && before.latest?.let {
                System.currentTimeMillis() - it.time in 0 until maxAge
            } == true) return@launch

        network = coroutineContext.job
        screen.update { it.copy(refreshing = true, error = null) }
        try {
            val balances = withContext(Dispatchers.IO) { market.balances(before.rpc, before.wallets) }
            val price = try {
                withContext(Dispatchers.IO) { market.spot(before.currency) }
            } catch (e: IOException) {
                // With no complete valuation yet, native balances are still useful on their own.
                if (before.currentPrice == null) commit { data ->
                    data.copy(wallets = data.wallets.map { it.copy(eth = balances.getValue(it.address)) })
                }
                throw FeedError("ETH/${before.currency} price unavailable. Try again later.")
            }
            val now = System.currentTimeMillis()
            if (before.latest?.let { it.time > now } == true) throw FeedError("Check the date and time on this device.")
            if (!commit { it.record(balances, price, now) }) return@launch

            val first = before.history.firstOrNull()?.time ?: now
            if (before.priorPrices.isEmpty() &&
                (now - first < 30 * DAY || before.history.any { it.rate(before.currency) == null })
            ) {
                val prices = try {
                    withContext(Dispatchers.IO) { market.pricesBefore(before.currency, now, first) }
                } catch (_: IOException) {
                    // Historical prices are optional; never discard an observed balance for them.
                    return@launch
                }
                if (prices.isNotEmpty()) commit { it.copy(priorPrices = prices) }
            }
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            val message = if (e is FeedError) e.message else "Could not reach the Ethereum RPC. Check your network or settings."
            screen.update { it.copy(error = message) }
        } finally {
            if (network === coroutineContext.job) screen.update { it.copy(refreshing = false) }
        }
    }
}

class HourlyUpdateService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var update: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        update = scope.launch {
            (application as Ethnet).tracker.refresh(maxAge = 5 * 60_000L, background = this).join()
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        update?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
