package com.ananth.searchpoc

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    private var featureStack by mutableStateOf(emptyList<String>())
    private val index by lazy { FeatureIndex(applicationContext) }
    private val settings by lazy { FeatureSettings(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        featureStack = if (savedInstanceState == null) listOfNotNull(intent.featureId())
            else savedInstanceState.getStringArrayList("featureStack").orEmpty()
        setContent {
            val dark = settings.enabled("dark-theme")
            val density = LocalDensity.current
            val scaledDensity = if (settings.enabled("text-size")) {
                Density(density.density, density.fontScale * 1.3f)
            } else density
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
            CompositionLocalProvider(LocalDensity provides scaledDensity) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFFA3D8C6)) else lightColorScheme(
                    primary = Color(0xFF245D50),
                    background = Color(0xFFF7F8F2),
                    surface = Color(0xFFF7F8F2),
                    surfaceContainer = Color(0xFFE9EFE6)
                )) {
                    FeatureSearch(
                        index, settings, featureStack.lastOrNull(),
                        onOpen = { uri -> uri.featureId()?.let { featureStack = featureStack + it } },
                        onBack = { featureStack = featureStack.dropLast(1) },
                        backLabel = if (featureStack.size > 1) "Back" else "Back to search"
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.featureId()?.let { featureStack = listOf(it) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putStringArrayList("featureStack", ArrayList(featureStack))
        super.onSaveInstanceState(outState)
    }
}

internal class FeatureSettings(context: Context) {
    private val preferences = context.getSharedPreferences("feature-settings", Context.MODE_PRIVATE)
    private val values = mutableStateMapOf<String, Boolean>().apply {
        features.forEach { feature ->
            put(feature.id, preferences.getBoolean(feature.id, feature.enabledByDefault))
        }
    }

    fun enabled(id: String): Boolean = values.getValue(id)

    fun setEnabled(id: String, enabled: Boolean) {
        values[id] = enabled
        preferences.edit().putBoolean(id, enabled).apply()
    }
}

private fun Intent.featureId(): String? = data?.takeIf { action == Intent.ACTION_VIEW }?.featureId()

private fun Uri.featureId(): String? {
    if (scheme != "featuresearch" || encodedAuthority != "feature") return null
    return pathSegments.singleOrNull()?.takeIf(String::isNotBlank) ?: ""
}


private suspend fun <T> attempt(block: suspend () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

private fun featureLink(feature: Feature): Uri = Uri.Builder()
    .scheme("featuresearch").authority("feature").appendPath(feature.id).build()

@Composable
private fun FeatureSearch(index: FeatureIndex, settings: FeatureSettings, featureId: String?, onOpen: (Uri) -> Unit, onBack: () -> Unit, backLabel: String) {
    val nano = remember { NanoSearch() }
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var conversational by rememberSaveable { mutableStateOf(false) }
    var searchRun by rememberSaveable { mutableIntStateOf(0) }
    var modelRun by remember { mutableIntStateOf(0) }
    var modelStatus by remember { mutableStateOf<NanoStatus?>(null) }
    var modelMessage by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<Feature>?>(null) }
    var resultMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val context = LocalContext.current

    LaunchedEffect(conversational, modelRun) {
        if (conversational) {
            modelStatus = withTimeoutOrNull(5_000) { attempt { nano.status() } } ?: NanoStatus.Unavailable
        }
    }

    LaunchedEffect(searchRun, conversational) {
        results = null
        resultMessage = "Searching…"
        val cardSafetyQuery = isCardSafetyQuery(submitted)
        val useNano = conversational && submitted.isNotBlank() && !cardSafetyQuery
        val ai = if (useNano && !downloading) withTimeoutOrNull(15_000) {
            attempt { if (nano.status() == NanoStatus.Available) nano.search(submitted, features) else null }
        } else null
        results = ai ?: attempt {
            if (cardSafetyQuery) {
                index.search("block card", conversational = false).sortedBy { it.id != "block-card" }
            } else {
                index.search(submitted, conversational)
            }
        }
        resultMessage = when {
            results == null -> "Search failed. Run the search again to retry."
            cardSafetyQuery -> "AppSearch · card safety match"
            ai != null -> "Ranked by Gemini Nano"
            useNano -> "AppSearch · keyword fallback"
            submitted.isBlank() -> "Browse all features"
            else -> "AppSearch · keyword matches"
        }
    }

    fun submit(value: String) {
        query = value
        submitted = value.trim()
        searchRun++
        focus.clearFocus()
    }

    BackHandler(enabled = featureId != null, onBack = onBack)
    Scaffold { padding ->
        if (featureId != null) {
            val feature = features.firstOrNull { it.id == featureId }
            key(featureId) {
                Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    TextButton(onClick = onBack) { Text(backLabel) }
                    if (feature == null) {
                        Text("Feature unavailable", style = MaterialTheme.typography.headlineMedium)
                        Text("This link does not match a feature in the sample.")
                    } else {
                        Text(feature.category, color = MaterialTheme.colorScheme.primary)
                        Text(feature.title, style = MaterialTheme.typography.headlineLarge)
                        Text(feature.description, style = MaterialTheme.typography.bodyLarge)
                        val label = feature.settingLabel
                        if (label != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, Modifier.weight(1f).padding(end = 16.dp))
                                Switch(
                                    checked = settings.enabled(feature.id),
                                    onCheckedChange = { settings.setEnabled(feature.id, it) },
                                    modifier = Modifier.semantics { contentDescription = label }
                                )
                            }
                        } else {
                            BankingFeature(feature, settings) { id ->
                                features.firstOrNull { it.id == id }?.let { onOpen(featureLink(it)) }
                            }
                        }
                        OutlinedButton(onClick = {
                            val share = Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, featureLink(feature).toString())
                            context.startActivity(Intent.createChooser(share, "Share feature link"))
                        }) { Text("Share deep link") }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
                contentPadding = PaddingValues(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("Feature Search", style = MaterialTheme.typography.displaySmall)
                    Text("Find a demo banking feature or app setting.", style = MaterialTheme.typography.bodyLarge)
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !conversational, onClick = { conversational = false },
                            label = { Text("Keywords") })
                        FilterChip(selected = conversational, onClick = { conversational = true },
                            label = { Text("Natural language") })
                    }
                }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(240) },
                        label = { Text(if (conversational) "Ask in your own words" else "Search features") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit(query) }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Button(onClick = { submit(query) }) { Text("Search") }
                    val example = if (conversational) "Someone took my card" else "RIB"
                    if (settings.enabled("search-examples")) {
                        TextButton(onClick = { submit(example) }) { Text("Try “$example”") }
                    }
                }
                if (conversational) {
                    item {
                        Text(
                            if (downloading) NanoStatus.Downloading.label else modelStatus?.label ?: "Checking Gemini Nano…",
                            style = MaterialTheme.typography.bodySmall
                        )
                        modelMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        if (!downloading && modelStatus == NanoStatus.Downloadable) {
                            OutlinedButton(onClick = {
                                downloading = true
                                modelMessage = null
                                scope.launch {
                                    try {
                                        if (attempt { nano.download() } == null) modelMessage = "Model download failed. Try again."
                                    } finally {
                                        downloading = false
                                        modelRun++
                                    }
                                }
                            }) { Text("Download model") }
                        } else if (!downloading && modelStatus != NanoStatus.Available) {
                            TextButton(onClick = { modelRun++ }) { Text("Check again") }
                        }
                    }
                }
                item {
                    Text(resultMessage, style = MaterialTheme.typography.titleSmall)
                    if (results?.isEmpty() == true) Text("No matching features.")
                    if (results == null && resultMessage == "Searching…") LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                items(results.orEmpty(), key = Feature::id) { feature ->
                    Card(onClick = { onOpen(featureLink(feature)) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(feature.category, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                            Text(feature.title, style = MaterialTheme.typography.titleLarge)
                            if (!settings.enabled("compact-results")) {
                                Text(feature.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
}
