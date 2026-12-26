package nl.streamcore

import android.content.*
import android.os.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import nl.streamcore.ipc.SigningIdentity
import org.json.JSONObject
import java.util.Base64
import java.util.Locale
import java.util.UUID

/** Selected actual item. Local IDs/generation never cross IPC or the peer connection. */
internal data class RealSelection(val source: String, val kind: String, val normalizedTitle: String, val year: Int)
internal data class RealLocalItem(val selection: RealSelection, val row: VisibleCatalog, val domain: String,
    val canonical: String, val language: String, val match: RememberedMetadataMatch?) {
    override fun toString() = "RealLocalItem(redacted)"
    val identity get() = MetadataFilterIdentity(row.source, row.id, row.title, row.kind, row.releaseDate)
    val cacheKey get() = identity.key(language)
    fun sameRevision(other: RealLocalItem) = selection == other.selection && row.source == other.row.source &&
        row.id == other.row.id && row.generation == other.row.generation && row.changeToken == other.row.changeToken &&
        row.title == other.row.title && row.releaseDate == other.row.releaseDate && canonical == other.canonical &&
        language == other.language && domain == other.domain && match == other.match
}
internal data class RealMetadataCandidate(val namespace: String, val externalId: String) {
    init { require(namespace.matches(Regex("[A-Za-z0-9._-]{1,64}")) && externalId.matches(Regex("[A-Za-z0-9._-]{1,64}"))) }
}
/** One decision for both the validation UI and the live IPC export. No derived or legacy
 * match becomes human-confirmed merely because the displayed artwork is the same. */
internal enum class RealMatchStatus(private val nl:String) {
    READY("bevestigde match beschikbaar voor delen"),
    MISSING("geen opgeslagen bevestiging voor deze fysieke stream en taal"),
    NOT_MANUAL("lokale match is automatisch, afgeleid of zonder bevestigde herkomst"),
    YEAR_OR_KIND("bevestiging wijkt af in type of releasejaar"),
    UNTRUSTED("metadata-app of ondertekening niet meer vertrouwd"),
    INVALID_ID("metadata-ID niet geschikt voor het kennisprotocol");
    val description get()=tr(nl)
}
internal fun realMatchStatus(item: RealLocalItem, trusted: Boolean): RealMatchStatus {
    val match = item.match ?: return RealMatchStatus.MISSING
    if (match.origin != "MANUAL") return RealMatchStatus.NOT_MANUAL
    if (match.kind != item.row.kind || match.year != item.selection.year ||
        match.sourceYear != item.selection.year) return RealMatchStatus.YEAR_OR_KIND
    if (!trusted) return RealMatchStatus.UNTRUSTED
    if (runCatching { RealMetadataCandidate(match.provider,match.externalId) }.isFailure)
        return RealMatchStatus.INVALID_ID
    return RealMatchStatus.READY
}
internal class RealKnowledgeCatalog(private val context: Context) {
    private val store = Store(context)
    private val db = CatalogDb.open(context)
    private val crypto = store.catalogCrypto()
    private val cache = MetadataCache(MetadataCacheDb.get(context), crypto, db)
    fun sources() = store.sources().filter { it.enabled && ProviderIntersection.domain(it.url) != null }
    suspend fun resolve(selection: RealSelection): RealLocalItem = withContext(Dispatchers.IO) {
        require(selection.kind in setOf("MOVIE","SERIES") && selection.year in 1888..2100 &&
            selection.normalizedTitle.length in 1..200)
        val enabled = sources()
        val source = enabled.singleOrNull { it.id == selection.source } ?: error("Source unavailable")
        val domain = requireNotNull(ProviderIntersection.domain(source.url))
        val sameDomain = enabled.filter { ProviderIntersection.domain(it.url) == domain }.map { it.id }
        val row = db.catalog().knowledgePilotRows(sameDomain, selection.kind, selection.normalizedTitle, selection.year)
            .singleOrNull() ?: error("No unique eligible title")
        require(row.source == source.id && row.releaseYear == selection.year && row.changeToken != null)
        // Keep the entire raw normalized provider title, including edition/language markers.
        // Never infer that two URLs or different editions are the same stream.
        val language = MetadataPreferences(context).language()
        val raw = java.text.Normalizer.normalize(row.title, java.text.Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)
        require(raw.isNotBlank() && raw.length <= 200 && raw.none { it.isISOControl() } && !raw.contains("://") && !raw.contains('@'))
        val canonical = "${row.kind}|${selection.year}|$language|$raw"
        val identity = MetadataFilterIdentity(row.source,row.id,row.title,row.kind,row.releaseDate)
        val match = cache.match(identity.key(language))
        RealLocalItem(selection,row,domain,canonical,language,match)
    }
    fun status(item: RealLocalItem): RealMatchStatus = realMatchStatus(item,
        item.match?.let { match -> ExtensionPreference(context).read()?.let(match::trusted) } == true)
    fun media(item: RealLocalItem): Media = crypto.media(item.row)

    suspend fun tokens(initial: RealLocalItem, key: ByteArray): Bundle {
        val current = resolve(initial.selection)
        require(initial.sameRevision(current))
        val providerToken = requireNotNull(ProviderIntersection.providerToken("https://" + current.domain, key))
        val itemToken = ProviderIntersection.itemToken(providerToken,current.canonical,key)
        val local = current.match?.takeIf { status(current) == RealMatchStatus.READY }
        return Bundle().apply {
            putString("providerToken",providerToken); putString("itemToken",itemToken)
            putString("kind",current.row.kind); putInt("year",current.selection.year)
            putString("locale",current.language.substringBefore('-'))
            local?.let { putString("namespace",it.provider); putString("externalId",it.externalId) }
        }
    }
    private val prefs = context.getSharedPreferences("knowledge_real_review_v1", Context.MODE_PRIVATE)
    private fun localKey(item: RealLocalItem) = crypto.identityToken("real-knowledge-review-v1",item.row.source,item.row.id,
        item.row.generation,requireNotNull(item.row.changeToken),item.language)
    suspend fun remember(item: RealLocalItem, candidate: RealMetadataCandidate) = withContext(Dispatchers.IO) {
        require(item.sameRevision(resolve(item.selection)))
        val token = localKey(item)
        val raw = JSONObject().put("namespace",candidate.namespace).put("externalId",candidate.externalId)
            .put("expires",System.currentTimeMillis()+600_000L).toString()
        check(prefs.edit().putString("locator",token).putString("payload",
            Base64.getEncoder().encodeToString(crypto.seal("knowledge-review:"+token,raw))).commit())
    }
    fun recalled(item: RealLocalItem): RealMetadataCandidate? = runCatching {
        val token = localKey(item)
        if (prefs.getString("locator",null) != token) return null
        val raw = requireNotNull(prefs.getString("payload",null))
        val j = JSONObject(crypto.open("knowledge-review:"+token,Base64.getDecoder().decode(raw)))
        require(j.getLong("expires") > System.currentTimeMillis())
        RealMetadataCandidate(j.getString("namespace"),j.getString("externalId"))
    }.getOrNull()
    suspend fun accept(item: RealLocalItem, candidate: RealMetadataCandidate) {
        require(item.match == null && item.sameRevision(resolve(item.selection)) && recalled(item) == candidate)
        val choice = ExtensionPreference(context).read() ?: error("Metadata capability unavailable")
        val title = mediaIdentity(item.row.kind,item.row.title,item.row.releaseDate).title
        val query = MetadataQuery(title,item.row.kind,item.selection.year,item.language)
        require(query.valid() && cache.readState(item.cacheKey)==null)
        val temporary = RememberedMetadataMatch(choice.component.flattenToString(),choice.fingerprint,candidate.namespace,
            candidate.externalId,title,item.row.kind,item.selection.year,item.selection.year,"MANUAL")
        val client = MetadataServiceClient(context,choice)
        val record = try {
            client.connect(); client.status(); client.refresh(temporary,item.language)
        } finally { client.close() }
        require(metadataMatches(query,record) && record.provider==candidate.namespace && record.externalId==candidate.externalId)
        val approved = RememberedMetadataMatch.from(choice,record,item.selection.year,"MANUAL")
        val committed=cache.save(item.cacheKey,record,identity=item.identity,language=item.language,match=approved,
            expectedMatch=null,requireUnchanged=true,guard={
                item.sameRevision(resolve(item.selection)) && choice.trusted(context) && recalled(item)==candidate
            })
        require(committed && cache.match(item.cacheKey)==approved)
        prefs.edit().clear().commit()
    }
}

/** Live three-minute Binder session. Mesh never receives the raw provider domain/title.
 * Each challenge recomputes private tokens from the current Core snapshot; no stale export. */
internal suspend fun realKnowledgeCall(context: Context, choice: KnowledgeChoice, catalog: RealKnowledgeCatalog,
    item: RealLocalItem, staged: () -> Unit): Pair<String,RealMetadataCandidate?> = coroutineScope {
    val sessionScope = this
    withContext(Dispatchers.Main.immediate) {
        require(choice.trusted(context))
        val expected = requireNotNull(SigningIdentity.uid(context,choice.component.packageName))
        require(SigningIdentity.ownsUid(context,choice.component.packageName,expected))
        val id = UUID.randomUUID().toString()
        val ready = CompletableDeferred<Messenger>()
        val result = CompletableDeferred<Pair<String,RealMetadataCandidate?>>()
        var remote: Messenger? = null
        var latestItemToken: String? = null
        var challenges = 0
        var announced = false
        var challengeActive = false
        val replies = Messenger(object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                if (msg.sendingUid != expected || !choice.trusted(context) ||
                    !SigningIdentity.ownsUid(context,choice.component.packageName,expected) || result.isCompleted) return
                runCatching {
                    val data = msg.data
                    require(data.getString("id") == id)
                    when(msg.what) {
                        203 -> {
                            require(!announced && data.getInt("version")==1)
                            announced=true; staged()
                        }
                        201 -> {
                            require(announced && !challengeActive && ++challenges<=3 && data.keySet()==setOf("id","challenge","key"))
                            val challenge = requireNotNull(data.getString("challenge"))
                            require(UUID.fromString(challenge).toString()==challenge)
                            val secret = requireNotNull(data.getByteArray("key"))
                            require(secret.size==32)
                            challengeActive=true
                            sessionScope.launch(Dispatchers.Main.immediate) {
                                try {
                                    val answer = catalog.tokens(item,secret)
                                    latestItemToken = answer.getString("itemToken")
                                    answer.putString("status","OK");answer.putString("id",id);answer.putString("challenge",challenge)
                                    require(choice.trusted(context))
                                    requireNotNull(remote).send(Message.obtain(null,202).apply { this.data=answer })
                                } catch(e: CancellationException) { throw e }
                                catch(_: Exception) { result.completeExceptionally(IllegalStateException("Local item changed")) }
                                finally { secret.fill(0); challengeActive=false }
                            }
                        }
                        KnowledgeWire.RESPONSE -> {
                            require(data.getInt("version")==1 && data.getInt("operation")==91 && !challengeActive)
                            val status = requireNotNull(data.getString("status"))
                            require(status in setOf("OK","NO_OVERLAP"))
                            val candidate = if (data.containsKey("externalId")) {
                                require(challenges==3 && status=="OK" && data.getString("itemToken")==latestItemToken)
                                RealMetadataCandidate(requireNotNull(data.getString("namespace")),requireNotNull(data.getString("externalId")))
                            } else null
                            result.complete(status to candidate)
                        }
                        else -> error("Invalid operation")
                    }
                }.onFailure { result.completeExceptionally(IllegalStateException("Invalid real-knowledge response")) }
            }
        })
        val connection = object: ServiceConnection {
            override fun onServiceConnected(name:ComponentName,binder:IBinder) {
                if(name==choice.component && choice.trusted(context)) ready.complete(Messenger(binder))
                else ready.cancel()
            }
            override fun onServiceDisconnected(name:ComponentName) { ready.cancel(); result.cancel() }
            override fun onBindingDied(name:ComponentName) = onServiceDisconnected(name)
            override fun onNullBinding(name:ComponentName) = onServiceDisconnected(name)
        }
        val app = context.applicationContext
        require(app.bindService(Intent(KnowledgeWire.SERVICE).setComponent(choice.component),connection,Context.BIND_AUTO_CREATE))
        try {
            remote=withTimeout(5_000){ready.await()}
            requireNotNull(remote).send(Message.obtain(null,91).apply {
                replyTo=replies;data=Bundle().apply { putInt("version",1);putString("id",id) }
            })
            val response=withTimeout(180_000){result.await()}
            require(item.sameRevision(catalog.resolve(item.selection)) && choice.trusted(context))
            response.second?.let { catalog.remember(item,it) }
            response
        } finally { ready.cancel();result.cancel();runCatching{app.unbindService(connection)} }
    }
}

@Composable
internal fun RealKnowledgePanel(choice: KnowledgeChoice) {
    val context=LocalContext.current
    val catalog=remember(context){RealKnowledgeCatalog(context)}
    val scope=rememberCoroutineScope()
    var sources by remember { mutableStateOf(catalog.sources()) }
    var source by remember { mutableStateOf<String?>(null) }
    var kind by remember { mutableStateOf("MOVIE") }
    var title by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<RealLocalItem?>(null) }
    var candidate by remember { mutableStateOf<RealMetadataCandidate?>(null) }
    var status by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var confirmItem by remember { mutableStateOf<RealLocalItem?>(null) }
    val busy=job!=null
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(tr("Echte kennissynchronisatie · één expliciet gekozen film of serie"),style=MaterialTheme.typography.titleSmall)
        Text(tr("Selecteer op beide apparaten hetzelfde toegankelijke item en jaar. Alleen een bevestigde metadata-ID wordt als kandidaat gedeeld."))
        sources.forEach { s ->
            Row { RadioButton(selected=source==s.id,enabled=!busy,onClick={source=s.id;selected=null;candidate=null});Text(s.name) }
        }
        Row {
            FilterChip(selected=kind=="MOVIE",onClick={if(!busy){kind="MOVIE";selected=null;candidate=null}},label={Text(tr("Film"))})
            FilterChip(selected=kind=="SERIES",onClick={if(!busy){kind="SERIES";selected=null;candidate=null}},label={Text(tr("Serie"))})
        }
        OutlinedTextField(value=title,onValueChange={title=it.take(200);selected=null;candidate=null},enabled=!busy,label={Text(tr("Exacte providertitel"))},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(value=year,onValueChange={year=it.filter(Char::isDigit).take(4);selected=null;candidate=null},enabled=!busy,label={Text(tr("Jaar"))},singleLine=true)
        Button(enabled=!busy && source!=null && title.isNotBlank() && (year.toIntOrNull() ?: 0) in 1888..2100,onClick={
            job=scope.launch {
                try {
                    val item=catalog.resolve(RealSelection(requireNotNull(source),kind,SearchNormalizer.normalize(title),requireNotNull(year.toIntOrNull())))
                    selected=item;candidate=catalog.recalled(item)
                    status=tr("Lokaal gevalideerd: {0} · {1} · {2} · {3}",item.row.title,item.selection.year,item.language,catalog.status(item).description)
                } catch(e:CancellationException){throw e}
                catch(_:Exception){selected=null;candidate=null;status=tr("Geen uniek, zichtbaar item met bekend jaar binnen dit provider-domein.")}
                finally{job=null}
            }
        }){Text(tr("Valideer lokaal item"))}
        selected?.let { item ->
            // Reconfirm the exact validated physical row, not whichever representative a
            // grouped detail card happens to show. The existing pinned metadata service
            // and explicit candidate review are required; nothing is promoted from cache.
            if (catalog.status(item) != RealMatchStatus.READY) {
                TextButton(enabled=!busy,onClick={confirmItem=item}) { Text(tr("Bevestig metadata voor dit exacte item")) }
            }
            Button(enabled=!busy,onClick={
                job=scope.launch {
                    try {
                        val (outcome,received)=realKnowledgeCall(context,choice,catalog,item){
                            status=tr("Sessie actief (maximaal 3 minuten). Open Mesh en kies Real scoped knowledge.")
                            context.packageManager.getLaunchIntentForPackage(choice.component.packageName)?.let { context.startActivity(it) }
                        }
                        candidate=received ?: catalog.recalled(item)
                        status=when { outcome=="NO_OVERLAP" -> tr("Provider of item verschilt; geen kennis gedeeld.")
                            received==null -> tr("Gevalideerde overlap; geen peer-kandidaat ontvangen.")
                            else -> tr("Gevalideerde peer-kandidaat ontvangen. Beoordeel vóór toepassing.")}
                    }catch(e:CancellationException){if(e is TimeoutCancellationException)status=tr("Sessie verlopen.") else throw e}
                    catch(_:Exception){status=tr("Sessie niet voltooid; lokale catalogus ongewijzigd.")}
                    finally{job=null}
                }
            }) { Text(tr("Start echte kennisuitwisseling")) }
            candidate?.let { c ->
                Text(tr("Ontvangen: {0} · {1}",c.namespace,c.externalId))
                Button(enabled=!busy && item.match==null,onClick={
                    job=scope.launch{
                        try { catalog.accept(item,c);candidate=null;selected=null;status=tr("Metadata lokaal opgehaald en bevestigd.") }
                        catch(e:CancellationException){throw e}
                        catch(_:Exception){status=tr("Niet toegepast: lokale match, bron, metadata of identiteit is gewijzigd of niet beschikbaar.")}
                        finally{job=null}
                    }
                }){Text(tr("Bevestig en haal metadata op"))}
            }
        }
        if(busy)TextButton(onClick={job?.cancel();job=null;status=tr("Sessie geannuleerd.")}){Text(tr("Annuleren"))}
        if(status.isNotBlank())Text(status,style=MaterialTheme.typography.bodySmall)
    }
    confirmItem?.let { item ->
        val media=remember(item){catalog.media(item)}
        AlertDialog(onDismissRequest={confirmItem=null},title={Text(tr("Bevestig metadata voor dit item"))},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(item.row.title+" · "+item.selection.year+" · "+item.language)
                HeadlessLookupPanel(media,metadataQuery(media,item.language),guard={
                    item.sameRevision(catalog.resolve(item.selection))
                }) {
                    confirmItem=null
                    job=scope.launch {
                        try {
                            val refreshed=catalog.resolve(item.selection)
                            selected=refreshed;candidate=catalog.recalled(refreshed)
                            status=tr("Lokaal gevalideerd: {0} · {1} · {2} · {3}",refreshed.row.title,refreshed.selection.year,refreshed.language,catalog.status(refreshed).description)
                        }catch(e:CancellationException){throw e}
                        catch(_:Exception){selected=null;candidate=null;status=tr("Item gewijzigd. Valideer opnieuw.")}
                        finally{job=null}
                    }
                }
            }
        },confirmButton={TextButton(onClick={confirmItem=null}){Text(tr("Sluiten"))}})
    }
}
