package app.ethnet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import java.net.URI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Form(
    title: String, close: () -> Unit, securePolicy: SecureFlagPolicy = SecureFlagPolicy.Inherit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = securePolicy),
        containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = Ink, scrimColor = Color.Black.copy(.64f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(vertical = 12.dp).size(38.dp, 4.dp).background(Hairline, CircleShape)) },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                IconButton(onClick = close) {
                    Box(Modifier.size(34.dp).background(Wash, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, "Close", Modifier.size(19.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Note(message: String, error: Boolean = false) {
    Text(message, style = MaterialTheme.typography.bodyMedium, color = if (error) Loss else Muted)
}

@Composable
private fun Field(
    value: String, placeholder: String, keyboard: KeyboardType = KeyboardType.Text,
    minLines: Int = 1, maxLines: Int = 1, error: String? = null, change: (String) -> Unit,
) {
    OutlinedTextField(
        value = value, onValueChange = change, isError = error != null, modifier = Modifier.fillMaxWidth(),
        minLines = minLines, maxLines = maxLines, singleLine = maxLines == 1,
        textStyle = MaterialTheme.typography.bodyLarge,
        placeholder = { Text(placeholder, color = Muted) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Wash, unfocusedContainerColor = Wash,
            unfocusedBorderColor = Color.Transparent, focusedBorderColor = Ink,
        ),
    )
    if (error != null) {
        Spacer(Modifier.height(8.dp))
        Note(error, error = true)
    }
}

@Composable
internal fun AddAddresses(data: Portfolio, add: (List<String>) -> Unit, close: () -> Unit) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current
    Form("Add addresses", close) {
        Note("Use public Ethereum addresses only. Never enter a private key or recovery phrase.")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mainnet addresses", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = {
                val text = clipboard.getText()?.text.orEmpty().trim()
                if (text.isEmpty()) error = "No text on the clipboard."
                else {
                    input = if (input.isBlank()) text else "$input\n$text"
                    error = null
                }
            }) { Text("Paste", color = Gain) }
        }
        Field(input, "0x…", KeyboardType.Ascii, minLines = 3, maxLines = 6, error = error) {
            input = it
            error = null
        }
        Spacer(Modifier.height(8.dp))
        Note("Separate addresses with commas or new lines.")
        Spacer(Modifier.height(22.dp))
        Row {
            Icon(painterResource(R.drawable.shield), null, Modifier.size(20.dp), tint = Muted)
            Spacer(Modifier.width(10.dp))
            Note("${URI(data.rpc).host} can see your IP and the addresses you check. Change the RPC in settings.")
        }
        Spacer(Modifier.height(24.dp))
        ActionButton("Add to portfolio", add = true) {
            val parsed = parseAddresses(input, data.wallets)
            error = parsed.error
            if (parsed.error == null) {
                add(parsed.additions)
                close()
            }
        }
    }
}

@Composable
internal fun AddressDetails(wallet: Wallet, data: Portfolio, tracker: Tracker, close: () -> Unit) {
    var label by remember { mutableStateOf(wallet.label) }
    var confirming by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Form(if (confirming) "Remove wallet?" else "Wallet details", close) {
        Row(Modifier.fillMaxWidth().background(Wash, RoundedCornerShape(16.dp)).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Identicon(wallet.address)
            Spacer(Modifier.width(14.dp))
            Text(wallet.address, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
        }
        if (confirming) {
            Spacer(Modifier.height(20.dp))
            Note(if (data.wallets.size == 1) "Removing the last address also deletes the portfolio history on this device."
                else "This address will no longer be checked. Earlier portfolio totals stay in your chart.")
            Spacer(Modifier.height(24.dp))
            ActionButton("Remove wallet", destructive = true) { tracker.remove(wallet.address); close() }
            TextButton(onClick = { confirming = false }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Cancel") }
        } else {
            TextButton(onClick = { clipboard.setText(AnnotatedString(wallet.address)) }) { Text("Copy address", color = Gain) }
            if (!data.hidden && wallet.eth != null) {
                Spacer(Modifier.height(6.dp))
                Text(data.currency.format(data.currentPrice?.times(wallet.eth)), style = MaterialTheme.typography.headlineMedium)
                Note("${wallet.eth.stripTrailingZeros().toPlainString()} ETH")
            }
            Spacer(Modifier.height(22.dp))
            Text("Wallet label", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(9.dp))
            Field(label, "e.g. Savings") { label = it }
            Spacer(Modifier.height(24.dp))
            ActionButton("Save label") { tracker.rename(wallet.address, label); close() }
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = { confirming = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Remove from portfolio", color = Loss)
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, enabled: Boolean = true, toggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = toggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked = checked, enabled = enabled, onCheckedChange = null)
    }
}

@Composable
internal fun Settings(data: Portfolio, lock: FingerprintLock, save: (String, Boolean, Fiat) -> Unit, close: () -> Unit) {
    var currency by remember { mutableStateOf(data.currency) }
    var rpc by remember { mutableStateOf(data.rpc) }
    var hourly by remember { mutableStateOf(data.hourly) }
    var error by remember { mutableStateOf<String?>(null) }
    // This sheet can stay open while the parent window's protection changes.
    val policy = if (data.fingerprintLock) SecureFlagPolicy.SecureOn else SecureFlagPolicy.SecureOff
    Form("Settings", close, policy) {
        Text("Display currency", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().selectableGroup().background(Wash, CircleShape).padding(4.dp)) {
            for (option in Fiat.entries) {
                val selected = option == currency
                Box(
                    Modifier.weight(1f).height(44.dp).clip(CircleShape)
                        .background(if (selected) Ink else Color.Transparent)
                        .selectable(selected, role = Role.RadioButton, onClick = { currency = option }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${option.symbol}  $option", color = if (selected) Paper else Ink, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Note("Coinbase Exchange supplies ETH/$currency prices. It sees your IP but never receives your addresses.")
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(6.dp))
        ToggleRow("Fingerprint lock", data.fingerprintLock, enabled = lock.available) { enable ->
            lock.authenticate(if (enable) LockAction.Enable else LockAction.Disable)
        }
        Note("Require a fingerprint or other strong biometric each time you open or return to the app.")
        lock.message?.let {
            Spacer(Modifier.height(6.dp))
            Note(it, error = lock.available)
        }
        if (lock.needsEnrollment) {
            TextButton(onClick = lock::enroll) { Text("Set up fingerprint", color = Gain) }
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text("Ethereum mainnet RPC", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Note("The RPC can link your addresses to each other and your IP. Use your own HTTPS node for more privacy.")
        Spacer(Modifier.height(12.dp))
        Field(rpc, "HTTPS node URL", KeyboardType.Uri, maxLines = 4, error = error) { rpc = it; error = null }
        TextButton(onClick = { rpc = DEFAULT_RPC; error = null }) { Text("Use PublicNode default", color = Gain) }
        HorizontalDivider()
        Spacer(Modifier.height(10.dp))
        ToggleRow("Hourly background updates", hourly) { hourly = it }
        Note("Updates every 5 minutes while open. Background checks contact both services roughly hourly when Android allows.")
        Spacer(Modifier.height(16.dp))
        Note("Your watchlist and history stay on this device. No cloud backups, analytics or wallet connection.")
        Spacer(Modifier.height(20.dp))
        ActionButton("Save settings") {
            if (validRpc(rpc.trim())) { save(rpc.trim(), hourly, currency); close() }
            else error = "Enter an HTTPS URL without user info or a fragment."
        }
    }
}
