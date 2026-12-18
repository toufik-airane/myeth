package app.ethnet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
internal fun Dashboard(data: Portfolio, busy: Boolean, toggle: () -> Unit, add: () -> Unit, select: (String) -> Unit) {
    val total = data.totalEth
    val latest = data.latest
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(horizontal = pageInset)) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Total balance", style = MaterialTheme.typography.labelLarge, color = Muted, fontWeight = FontWeight.Medium)
                    IconButton(onClick = toggle, modifier = Modifier.size(40.dp)) {
                        Icon(
                            painterResource(if (data.hidden) R.drawable.eye_off else R.drawable.eye),
                            if (data.hidden) "Show balances" else "Hide balances", tint = Muted, modifier = Modifier.size(18.dp),
                        )
                    }
                }
                when {
                    data.hidden -> Text(MASK, style = MaterialTheme.typography.headlineLarge, letterSpacing = 4.sp)
                    data.currentPrice == null || total == null -> {
                        Text("—", style = MaterialTheme.typography.headlineLarge)
                        Text(if (busy) "Updating portfolio…" else "Waiting for a complete update", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                    else -> ValueChart(data, total)
                }
                Spacer(Modifier.height(22.dp))
                EthereumSummary(data, total)
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Wallets", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.width(8.dp))
                    Text("${data.wallets.size}", color = Muted, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    Button(onClick = add, contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add", fontSize = 14.sp)
                    }
                }
            }
        }
        itemsIndexed(data.wallets, key = { _, wallet -> wallet.address }) { index, wallet ->
            if (index != 0) HorizontalDivider(Modifier.padding(start = pageInset + 56.dp, end = pageInset), thickness = .7.dp)
            WalletRow(wallet, total, data) { select(wallet.address) }
        }
        if (latest != null) item {
            val pattern = if (System.currentTimeMillis() - latest.time < DAY) "HH:mm" else "MMM d, HH:mm"
            Row(Modifier.fillMaxWidth().padding(horizontal = pageInset, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.shield), null, Modifier.size(16.dp), tint = Muted)
                Spacer(Modifier.width(5.dp))
                Text("Watch only", color = Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text("Updated ${timestamp(latest.time, pattern)}", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun EthereumSummary(data: Portfolio, total: BigDecimal?) {
    val compact = compactWidth
    val size = if (compact) 14.sp else 16.sp
    Row(
        Modifier.fillMaxWidth().background(Wash, RoundedCornerShape(19.dp)).padding(if (compact) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (compact) 34.dp else 42.dp).background(Paper, CircleShape), contentAlignment = Alignment.Center) {
            EtherMark(if (compact) 20.dp else 25.dp)
        }
        Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
        Column(Modifier.weight(1f)) {
            Text("Ethereum", style = MaterialTheme.typography.titleMedium, fontSize = size)
            Text("Mainnet", color = Muted, style = MaterialTheme.typography.labelMedium)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (data.hidden) MASK else eth(total), style = MaterialTheme.typography.titleMedium, fontSize = size)
            Text("${data.currency.format(data.currentPrice)} / ETH", color = Muted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun WalletRow(wallet: Wallet, total: BigDecimal?, data: Portfolio, open: () -> Unit) {
    val balance = wallet.eth
    val size = if (compactWidth) 14.sp else 16.sp
    Row(
        Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = pageInset, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Identicon(wallet.address)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(wallet.label.ifEmpty { wallet.address.shortAddress() }, style = MaterialTheme.typography.titleMedium,
                fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val subtitle = when {
                wallet.label.isNotEmpty() -> wallet.address.shortAddress()
                data.hidden || total == null || total.signum() == 0 || balance == null -> null
                else -> {
                    val percent = balance.movePointRight(2).divide(total, 1, RoundingMode.HALF_UP)
                    val share = if (balance.signum() > 0 && percent.signum() == 0) "<0.1" else percent.stripTrailingZeros().toPlainString()
                    "$share% of total"
                }
            }
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Muted)
        }
        Spacer(Modifier.width(8.dp))
        if (data.hidden) Text(MASK) else Column(horizontalAlignment = Alignment.End) {
            Text(data.currency.format(balance?.let { data.currentPrice?.times(it) }), style = MaterialTheme.typography.titleMedium, fontSize = size)
            Text(eth(balance), style = MaterialTheme.typography.labelMedium, color = Muted)
        }
    }
}
