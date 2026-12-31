package nl.streamcore

import android.app.Activity
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import nl.streamcore.ipc.SigningIdentity
import java.util.UUID

/** Generic optional local knowledge capability, independent of all add-on package names.
 * Diagnostic operations only; bundle knowledge uses the separate BundleWire operations. */
internal object KnowledgeWire {
    const val SERVICE = "nl.streamcore.action.MESH_SERVICE"
    const val SETUP = "nl.streamcore.action.MESH_SETUP"
    const val VERSION = 1
    const val STATUS = 1
    const val SYNTHETIC_DELIVERY = 90
    const val RESPONSE = 100
    private val syntax = Regex("[0-9a-f]{64}:(en|nl|de|fr|es|it|pt|sv):fixture-001")
    fun syntheticRecords(values: List<String>): List<String> {
        require(values.size <= 16 && values.all { syntax.matches(it) })
        require(values.map { it.substringBefore(':') }.distinct().size == values.size)
        return values.toList()
    }
}
internal data class KnowledgeChoice(val component: ComponentName, val fingerprint: String, val label: String) {
    fun trusted(context: Context): Boolean = discoverKnowledgeCapabilities(context).any {
        it.component == component && it.fingerprint == fingerprint
    }
}
internal fun discoverKnowledgeCapabilities(context: Context): List<KnowledgeChoice> =
    context.packageManager.queryIntentServices(Intent(KnowledgeWire.SERVICE), 0).mapNotNull { info ->
        val service = info.serviceInfo ?: return@mapNotNull null
        if (!service.exported || !service.enabled || service.packageName == context.packageName) return@mapNotNull null
        val uid = SigningIdentity.uid(context, service.packageName) ?: return@mapNotNull null
        if (!SigningIdentity.ownsUid(context, service.packageName, uid)) return@mapNotNull null
        val pin = SigningIdentity.fingerprint(context, service.packageName) ?: return@mapNotNull null
        KnowledgeChoice(ComponentName(service.packageName, service.name), pin, info.loadLabel(context.packageManager).toString().take(100))
    }.distinctBy { it.component }.take(16)

internal class KnowledgeSelection(private val context: Context) {
    private val prefs = context.getSharedPreferences("knowledge_capability_v1", Context.MODE_PRIVATE)
    fun read(): KnowledgeChoice? = discoverKnowledgeCapabilities(context).firstOrNull {
        it.component.flattenToString() == prefs.getString("component", null) && it.fingerprint == prefs.getString("pin", null)
    }
    fun choose(choice: KnowledgeChoice): Boolean = choice.trusted(context) &&
        prefs.edit().putString("component", choice.component.flattenToString()).putString("pin", choice.fingerprint).commit()
    fun clear() { prefs.edit().clear().commit() }
}

/** One bounded RPC at a time; each explicit call rechecks the component and current signer. */
internal suspend fun knowledgeCall(context: Context, choice: KnowledgeChoice, operation: Int): Bundle =
    withContext(Dispatchers.Main.immediate) {
        require(operation in setOf(KnowledgeWire.STATUS, KnowledgeWire.SYNTHETIC_DELIVERY) && choice.trusted(context))
        val expected = requireNotNull(SigningIdentity.uid(context, choice.component.packageName))
        require(SigningIdentity.ownsUid(context, choice.component.packageName, expected))
        val id = UUID.randomUUID().toString()
        val ready = CompletableDeferred<Messenger>()
        val response = CompletableDeferred<Bundle>()
        val reply = Messenger(object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                if (msg.what != KnowledgeWire.RESPONSE || msg.sendingUid != expected ||
                    !choice.trusted(context) || !SigningIdentity.ownsUid(context, choice.component.packageName, expected)) return
                runCatching {
                    val data = msg.data
                    require(data.getString("id") == id && data.getInt("operation") == operation &&
                        data.getInt("version") == KnowledgeWire.VERSION && data.getString("status") == "OK")
                    if (operation == KnowledgeWire.STATUS) {
                        require(data.keySet() == setOf("id", "operation", "version", "status", "capabilities", "ready"))
                        require(data.getString("capabilities") == "status,synthetic-delivery" && !data.getBoolean("ready", true))
                    } else {
                        require(data.keySet() == setOf("id", "operation", "version", "status", "records"))
                        KnowledgeWire.syntheticRecords(requireNotNull(data.getStringArrayList("records")))
                    }
                    response.complete(data)
                }.onFailure { response.completeExceptionally(IllegalStateException("Invalid capability response")) }
            }
        })
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                if (name == choice.component && choice.trusted(context)) ready.complete(Messenger(binder))
                else ready.completeExceptionally(IllegalStateException("Capability changed"))
            }
            override fun onServiceDisconnected(name: ComponentName) { ready.cancel(); response.cancel() }
            override fun onBindingDied(name: ComponentName) { onServiceDisconnected(name) }
            override fun onNullBinding(name: ComponentName) { onServiceDisconnected(name) }
        }
        val app = context.applicationContext
        val bound = app.bindService(Intent(KnowledgeWire.SERVICE).setComponent(choice.component), connection, Context.BIND_AUTO_CREATE)
        require(bound)
        try {
            withTimeout(5_000) {
                val remote = ready.await()
                require(choice.trusted(context))
                remote.send(Message.obtain(null, operation).apply {
                    replyTo = reply
                    data = Bundle().apply { putInt("version", KnowledgeWire.VERSION); putString("id", id) }
                })
                response.await().also { require(choice.trusted(context)) }
            }
        } finally { ready.cancel(); response.cancel(); runCatching { app.unbindService(connection) } }
    }

/** Diagnostic fixture store is isolated: never MetadataCache, CatalogDb or personal history. */
internal class SyntheticKnowledgeReceipts(context: Context) {
    private val prefs = context.getSharedPreferences("knowledge_synthetic_receipts_v1", Context.MODE_PRIVATE)
    @Synchronized fun accept(values: List<String>): Int {
        val records = KnowledgeWire.syntheticRecords(values)
        val old = prefs.getStringSet("receipts", emptySet()).orEmpty().toSet()
        val merged = old + records
        require(merged.size <= 256)
        check(prefs.edit().putStringSet("receipts", merged).commit())
        return merged.size - old.size
    }
    fun clear() { prefs.edit().clear().commit() }
}

@Composable
internal fun KnowledgeCapabilityPanel() {
    val context = LocalContext.current
    val selection = remember(context) { KnowledgeSelection(context) }
    val scope = rememberCoroutineScope()
    var choices by remember { mutableStateOf(discoverKnowledgeCapabilities(context)) }
    var selected by remember { mutableStateOf(selection.read()) }
    var review by remember { mutableStateOf<KnowledgeChoice?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val setup = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        status = if (it.resultCode == Activity.RESULT_OK) tr("Klaar. Synchroniseer voortaan vanuit een film.")
            else tr("Toegang is nog niet bevestigd.")
    }
    fun confirmHost(choice: KnowledgeChoice) {
        val intent = knowledgeSetupIntent(context, choice)
        if (intent != null) {
            runCatching { setup.launch(intent) }
                .onFailure { status = tr("Instellen mislukt.") }
        } else status = tr("Setup niet beschikbaar.")
    }
    var diagnostics by remember { mutableStateOf(false) }
    fun request(op: Int) {
        val choice = selected ?: return
        busy = true
        scope.launch {
            try {
                val result = knowledgeCall(context, choice, op)
                status = if (op == KnowledgeWire.STATUS) tr("Verbinding gecontroleerd.")
                else {
                    val records = KnowledgeWire.syntheticRecords(requireNotNull(result.getStringArrayList("records")))
                    val added = withContext(Dispatchers.IO) { SyntheticKnowledgeReceipts(context).accept(records) }
                    tr("Synthetische overdracht: {0} ontvangen · {1} nieuwe testrecords. Geen cataloguswijziging.",records.size,added)
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) status = tr("Geen geverifieerde reactie. Controleer de hosttoegang.")
                else throw e
            } catch (_: Exception) { status = tr("Verbinding niet beschikbaar of incompatibel. Core werkt lokaal door.") }
            finally { busy = false }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Optionele lokale kennissynchronisatie met je eigen gekoppelde apparaten. Kies één keer de add-on en bevestig de toegang. Daarna synchroniseer je vanuit een film."))
        if (selected != null) {
            var automatic by remember { mutableStateOf(KnowledgeAutoSync.enabled(context)) }
            val left by remember { MetadataCacheDb.get(context).knowledge().watchChangeCount() }.collectAsState(0)
            Row(Modifier.fillMaxWidth().toggleable(automatic, role = androidx.compose.ui.semantics.Role.Switch) { automatic = it; KnowledgeAutoSync.set(context, it) }.testTag("knowledge-automatic"),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(trResource(R.string.knowledge_automatic), style = MaterialTheme.typography.titleSmall)
                    Text(if (automatic && left > 0) trResource(R.string.knowledge_automatic_left, left)
                        else trResource(R.string.knowledge_automatic_help), style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = automatic, onCheckedChange = null)
            }
            WatchOnSettings()
            val shelf by OfflineShelf.state.collectAsState()
            if (!shelf.linked) {
                var send by remember { mutableStateOf(OfflineAway.wanted(context)) }
                SettingsToggle(tr("Titels klaarzetten op een ander toestel"), send) { send = it; OfflineAway.setWanted(context, it) }
                SettingsNote(tr("Voor een telefoon die zelf niets bewaart. Op het andere toestel staat dan Offline Travel Cinema."))
            }
        }
        OutlinedButton(enabled = !busy, onClick = {
            choices = discoverKnowledgeCapabilities(context)
            selected = selection.read()
        }) { Text(tr("Zoek add-ons")) }
        choices.forEach { choice ->
            OutlinedButton(enabled = !busy, onClick = { review = choice }) {
                Text(choice.label + if (selected == choice) tr(" · geselecteerd") else "")
            }
        }
        review?.let { choice ->
            AlertDialog(onDismissRequest = { review = null }, title = { Text(tr("Vertrouw deze capability?")) },
                text = { Column { Text(choice.component.packageName); SelectionContainer { Text(choice.fingerprint.chunked(8).joinToString(" ")) } } },
                confirmButton = { TextButton(onClick = {
                    if (selection.choose(choice)) { selected = choice; confirmHost(choice) }
                    review = null
                }) { Text(tr("Vertrouw")) } }, dismissButton = { TextButton(onClick = { review = null }) { Text(tr("Annuleren")) } })
        }
        selected?.let { choice ->
            Button(enabled = !busy, onClick = { confirmHost(choice) }) { Text(tr("Toegang bevestigen")) }
            TextButton(onClick = { diagnostics = !diagnostics }) { Text(if (diagnostics) tr("Diagnose verbergen") else tr("Diagnose")) }
            if (diagnostics) {
            OutlinedButton(enabled = !busy, onClick = { request(KnowledgeWire.STATUS) }) { Text(tr("Controleer IPC")) }
            OutlinedButton(enabled = !busy, onClick = { request(KnowledgeWire.SYNTHETIC_DELIVERY) }) { Text(tr("Ontvang synthetische kennis")) }
            }
            TextButton(enabled = !busy, onClick = {
                selection.clear(); SyntheticKnowledgeReceipts(context).clear(); selected = null; status = tr("Lokale koppeling verwijderd.")
            }) { Text(tr("Verwijder koppeling")) }
            if (diagnostics) { HorizontalDivider(); RealKnowledgePanel(choice) }
        }
        if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
    }
}
