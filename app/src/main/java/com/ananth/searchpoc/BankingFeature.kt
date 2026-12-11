package com.ananth.searchpoc

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private const val DEMO_IBAN = "FR00 0000 0000 0000 0000 0000 000"
private const val DEMO_BIC = "DEMOFR00XXX"
private const val REFERRAL_CODE = "BUDDY-DEMO"

@Composable
internal fun BankingFeature(feature: Feature, settings: FeatureSettings, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf<String?>(null) }

    fun copy(label: String, value: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, value))
        copied = "$label copied"
    }

    fun share(title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(intent, title))
    }

    when (feature.id) {
        "settings" -> features.filter { it.settingLabel != null }.forEach { setting ->
            FeatureShortcut(setting.title, setting.description) { onOpen(setting.id) }
        }
        "accounts" -> {
            Details {
                Text("Demo everyday account · •• 2048", style = MaterialTheme.typography.titleMedium)
                Text("Available balance")
                Text("€2,450.00", style = MaterialTheme.typography.headlineMedium)
                Text("Alex Martin · EUR")
            }
            FeatureShortcut("RIB", "View and copy your bank details.") { onOpen("rib") }
            FeatureShortcut("Block card", "Manage the demo card linked to this account.") { onOpen("block-card") }
        }
        "rib" -> {
            Text("Demo bank details · invalid for payments")
            Details {
                Text("Account holder · Alex Martin")
                HorizontalDivider()
                Text("IBAN", style = MaterialTheme.typography.labelLarge)
                Text(DEMO_IBAN)
                Text("BIC", style = MaterialTheme.typography.labelLarge)
                Text(DEMO_BIC)
            }
            Button(onClick = { copy("IBAN", DEMO_IBAN) }) { Text("Copy IBAN") }
            OutlinedButton(onClick = {
                share("Share demo RIB", "Demo bank details · invalid for payments\nAccount holder: Alex Martin\nIBAN: $DEMO_IBAN\nBIC: $DEMO_BIC")
            }) { Text("Share RIB") }
        }
        "bring-my-buddy" -> {
            Details {
                Text("Demo referral code", style = MaterialTheme.typography.labelLarge)
                Text(REFERRAL_CODE, style = MaterialTheme.typography.headlineSmall)
            }
            Button(onClick = {
                share("Share demo invite", "Try the Feature Search demo. Sample referral code: $REFERRAL_CODE")
            }) { Text("Share invite") }
            OutlinedButton(onClick = { copy("Referral code", REFERRAL_CODE) }) { Text("Copy code") }
        }
        "block-card" -> {
            val blocked = settings.enabled("block-card")
            var confirmBlock by rememberSaveable { mutableStateOf(false) }
            Details {
                Text("Demo debit card · •• 7342", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (blocked) "Status · Blocked" else "Status · Active",
                    color = if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
            Text("Changes only affect the demo card on this device.")
            Button(onClick = {
                if (blocked) settings.setEnabled("block-card", false) else confirmBlock = true
            }) { Text(if (blocked) "Unblock demo card" else "Block demo card") }
            if (confirmBlock) {
                AlertDialog(
                    onDismissRequest = { confirmBlock = false },
                    title = { Text("Block demo card?") },
                    text = { Text("You can unblock it from this screen.") },
                    confirmButton = {
                        TextButton(onClick = {
                            settings.setEnabled("block-card", true)
                            confirmBlock = false
                        }) { Text("Block card") }
                    },
                    dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text("Cancel") } }
                )
            }
        }
    }
    copied?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
}

@Composable
private fun Details(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun FeatureShortcut(title: String, description: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

