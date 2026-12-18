package app.ethnet

import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        val tracker = (application as Ethnet).tracker
        val lock = FingerprintLock(this, tracker)
        setContent {
            val state by tracker.state.collectAsStateWithLifecycle()
            EthnetTheme {
                if (lock.isLocked(state.data)) {
                    LockedPortfolio(lock)
                } else {
                    if (state.data != null) LaunchedEffect(tracker) {
                        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                            // STARTED can precede the first composition after returning to a locked app.
                            while (!lock.isLocked(tracker.state.value.data)) {
                                tracker.refresh(maxAge = 60_000L).join()
                                delay(5 * 60_000L)
                            }
                        }
                    }
                    Home(tracker, state, lock)
                }
            }
        }
    }
}

@Composable
private fun LockedPortfolio(lock: FingerprintLock) {
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(82.dp).background(Wash, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.fingerprint), null, Modifier.size(42.dp), tint = Gain)
                }
                Spacer(Modifier.height(24.dp))
                Text("${stringResource(R.string.app_name)} is locked", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(10.dp))
                Text(
                    lock.message ?: "Authenticate to see your portfolio.",
                    textAlign = TextAlign.Center, color = Muted, style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(32.dp))
                if (lock.needsEnrollment) {
                    ActionButton("Set up fingerprint", onClick = lock::enroll)
                } else {
                    ActionButton("Unlock") { lock.authenticate(LockAction.Unlock) }
                }
            }
        }
    }
}

@Composable
private fun Home(tracker: Tracker, state: ScreenState, lock: FingerprintLock) {
    val data = state.data
    var adding by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val refresh = { tracker.refresh(); Unit }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
            if (data == null) {
                Box(Modifier.align(Alignment.Center).padding(24.dp)) {
                    state.error?.let { Text(it, color = Loss) } ?: CircularProgressIndicator()
                }
            } else {
                Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                    Header(data.wallets.isNotEmpty(), state.refreshing, refresh) { settings = true }
                    state.error?.let { message ->
                        Row(
                            Modifier.padding(horizontal = pageInset, vertical = 6.dp).fillMaxWidth()
                                .background(Loss.copy(.07f), RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val stale = if (data.currentPrice == null) "" else " Showing saved values."
                            Text(message + stale, Modifier.weight(1f), color = Loss, style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = refresh) { Text("Retry") }
                        }
                    }
                    if (data.wallets.isEmpty()) {
                        Welcome(data.currency, add = { adding = true }, settings = { settings = true })
                    } else {
                        Dashboard(data, state.refreshing, tracker::toggleVisibility, { adding = true }, { selected = it })
                    }
                }
                if (adding) AddAddresses(data, tracker::add) { adding = false }
                if (settings) Settings(data, lock, tracker::configure) { settings = false }
                if (selected != null) data.wallets.find { it.address == selected }?.let {
                    AddressDetails(it, data, tracker) { selected = null }
                }
            }
        }
    }
}

@Composable
private fun Header(hasAddresses: Boolean, busy: Boolean, refresh: () -> Unit, settings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = pageInset, end = pageInset - 8.dp, top = 9.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.mark), null, Modifier.size(27.dp), tint = Ink)
        Spacer(Modifier.width(3.dp))
        Text(stringResource(R.string.app_name), fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.15).sp)
        Spacer(Modifier.weight(1f))
        if (hasAddresses) {
            if (busy) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp)
            } else IconButton(onClick = refresh) {
                Icon(Icons.Rounded.Refresh, "Refresh balances", Modifier.size(23.dp))
            }
        }
        IconButton(onClick = settings) {
            Box(Modifier.size(40.dp).background(Wash, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.tune), "Settings", Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun Welcome(currency: Fiat, add: () -> Unit, settings: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .padding(horizontal = pageInset, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            PortfolioArtwork()
            Column(Modifier.widthIn(max = 430.dp).fillMaxWidth()) {
                Spacer(Modifier.height(24.dp))
                Text("Your ETH,\nin one place.", style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(14.dp))
                Text("Track your Ethereum balances and their value in $currency using only public addresses.", color = Muted)
                Spacer(Modifier.height(34.dp))
                ActionButton("Add addresses", add = true, onClick = add)
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = settings, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(painterResource(R.drawable.shield), null, Modifier.size(18.dp), tint = Muted)
                    Spacer(Modifier.width(7.dp))
                    Text("Privacy & data sources", color = Muted, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
