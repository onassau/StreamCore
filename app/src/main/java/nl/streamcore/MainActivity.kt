package nl.streamcore

import android.app.Application
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); enableEdgeToEdge(); setContent { StreamTheme { StreamCore() } } }
}
class MainModel(app: Application): AndroidViewModel(app) {
    private val store=Store(app); private val provider=Provider()
    var sources by mutableStateOf<List<Source>>(emptyList()); private set
    var snapshots by mutableStateOf<Map<String,Snapshot>>(emptyMap()); private set
    var positions by mutableStateOf<Map<String,Long>>(emptyMap()); private set
    var favorites by mutableStateOf<Set<String>>(emptySet()); private set
    var busy by mutableStateOf(true); private set
    var syncStage by mutableStateOf<String?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var episodes by mutableStateOf<List<Media>>(emptyList()); private set
    var selectedSeries by mutableStateOf<Media?>(null); private set
    var playing by mutableStateOf<Media?>(null); private set
    var initialized by mutableStateOf(false); private set
    init { viewModelScope.launch { try { val values=withContext(Dispatchers.IO) { val src=store.sources(); Triple(src,src.associate { it.id to store.snapshot(it.id) },store.positions() to store.favorites()) }; sources=values.first; snapshots=values.second; positions=values.third.first; favorites=values.third.second; initialized=true } catch(e: Exception) { problem="Lokale opslag kan niet worden geopend. Wis appgegevens alleen als je opnieuw wilt beginnen." } finally { busy=false }; if(initialized && sources.any { it.enabled }) refreshAccounts() } }
    fun dismissProblem() { problem=null }
    private fun task(block: suspend () -> Unit) { if(busy || !initialized) return; busy=true; viewModelScope.launch { try { block() } catch(e: kotlinx.coroutines.CancellationException) { throw e } catch(e: Exception) { problem=syncError("Bewerking mislukt",e) } finally { busy=false; syncStage=null } } }
    private suspend fun saveList(list: List<Source>) { withContext(Dispatchers.IO) { store.saveSources(list) }; sources=list }
    fun saveSource(s: Source) = task {
        val existing=sources.find { it.id==s.id }; saveList(sources.filterNot { it.id==s.id } + s)
        if(existing != null && existing.copy(name=s.name,enabled=s.enabled) != s) { withContext(Dispatchers.IO) { store.remove(s.id) }; snapshots=snapshots-s.id }
        if(s.enabled) syncOne(s)
    }
    fun delete(s: Source) = task { saveList(sources.filterNot { it.id==s.id }); snapshots=snapshots-s.id; withContext(Dispatchers.IO) { store.remove(s.id) } }
    fun toggle(s: Source) = task { saveList(sources.map { if(it.id==s.id) it.copy(enabled=!s.enabled) else it }); if(!s.enabled && snapshots[s.id]==null) syncOne(s.copy(enabled=true)) }
    private suspend fun syncOne(s: Source) {
        var previous=snapshots[s.id] ?: Snapshot()
        withContext(Dispatchers.IO) {
            provider.sync(s,previous) { result,stage ->
                store.saveSnapshot(s.id,result,previous)
                previous=result
                withContext(Dispatchers.Main) {
                    snapshots=snapshots+(s.id to result)
                    syncStage=stage
                }
            }
        }
    }
    fun sync(s: Source?=null) = task {
        for(source in (if(s==null) sources.filter{it.enabled} else listOf(s))) {
            syncStage="Catalogus: ${source.name}"
            syncOne(source)
        }
    }
    fun syncEpg(s: Source?=null) = task {
        for(source in (if(s==null) sources.filter{it.enabled} else listOf(s))) {
            syncStage="EPG: ${source.name}"
            val old=snapshots[source.id] ?: Snapshot()
            val next=withContext(Dispatchers.IO) { provider.syncEpg(source,old).also{store.saveSnapshot(source.id,it,old)} }
            snapshots=snapshots+(source.id to next)
        }
    }
    fun refreshAccounts() = task {
        for(s in sources.filter{it.enabled}) {
            val old=snapshots[s.id] ?: Snapshot()
            val a=withContext(Dispatchers.IO) { try { Result.success(provider.account(s)) } catch(e: kotlinx.coroutines.CancellationException) { throw e } catch(e: Exception) { Result.failure(e) } }
            if(a.isFailure || a.getOrNull()!=null) {
                val next=if(a.isFailure) old.copy(warning=listOfNotNull(old.warning,"Accountstatus niet vernieuwd").distinct().joinToString(" · ")) else old.copy(account=a.getOrNull())
                withContext(Dispatchers.IO) { store.saveSnapshot(s.id,next,old) }
                snapshots=snapshots+(s.id to next)
            }
        }
    }
    fun openSeries(m: Media) { if(busy) return; selectedSeries=m; episodes=emptyList(); task { val s=sources.first { it.id==m.source }; episodes=withContext(Dispatchers.IO) { provider.episodes(s,m,snapshots[s.id] ?: Snapshot()) } } }
    fun closeSeries() { selectedSeries=null; episodes=emptyList() }
    fun play(m: Media) { if(m.kind==MediaKind.SERIES) { openSeries(m); return }; val s=sources.find { it.id==m.source } ?: return; val ok=runCatching { validateUrl(m.url,s.allowHttp) }.isSuccess; if(!ok) { problem="Onveilige of ongeldige stream-URL"; return }; val a=snapshots[s.id]?.account; if(a?.maximum != null && a.maximum>0 && a.active != null && a.active>=a.maximum && System.currentTimeMillis()-a.checked<60000) { problem="Alle providerconnecties zijn momenteel bezet. Probeer opnieuw na verversen."; return }; playing=m }
    fun stop() { playing=null }
    fun position(m: Media, pos: Long) { if(m.kind==MediaKind.TV || pos<0) return; positions=positions+(m.id to pos); val copy=positions; viewModelScope.launch(Dispatchers.IO) { runCatching { store.savePositions(copy) } } }
    fun favorite(m: Media) { favorites=if(m.id in favorites) favorites-m.id else favorites+m.id; val copy=favorites; viewModelScope.launch(Dispatchers.IO) { runCatching { store.saveFavorites(copy) } } }
}
@Composable fun StreamTheme(content: @Composable ()->Unit) {
    val dark=isSystemInDarkTheme()
    val colors=if(dark) darkColorScheme(primary=Color(0xFFA6D8B5),onPrimary=Color(0xFF173B25),secondaryContainer=Color(0xFF304E39),background=Color(0xFF101714),surface=Color(0xFF101714),surfaceVariant=Color(0xFF26362C),surfaceContainer=Color(0xFF1D2621)) else lightColorScheme(primary=Color(0xFF306743),secondaryContainer=Color(0xFFD4EADB),background=Color(0xFFF6FAF6),surface=Color(0xFFF6FAF6))
    MaterialTheme(colorScheme=colors,content=content)
}
private val tabs=listOf("Connecties","Movies","Series","TV","EPG")
private val icons=listOf(Icons.Default.Storage,Icons.Default.Movie,Icons.Default.VideoLibrary,Icons.Default.LiveTv,Icons.Default.CalendarToday)
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun StreamCore(vm: MainModel=viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }; var editing by remember { mutableStateOf<Source?>(null) }; var add by remember { mutableStateOf(false) }; var settings by remember { mutableStateOf(false) }
    val playing=vm.playing; val series=vm.selectedSeries
    if(playing!=null) { Playback(playing,vm.sources.find { it.id==playing.source }?.allowHttp ?: false,vm.positions[playing.id] ?: 0L,{ vm.position(playing,it) },{ vm.stop() }); return }
    BackHandler(series!=null) { vm.closeSeries() }
    Scaffold(topBar={ TopAppBar(title={ Column { Text(if(series!=null) series.title else "StreamCore",maxLines=1,overflow=TextOverflow.Ellipsis); if(series==null) Text(tabs[tab],style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant) } },navigationIcon={ if(series!=null) IconButton(onClick=vm::closeSeries) { Icon(Icons.Default.ArrowBack,"Terug") } },actions={ IconButton(onClick={ if(tab==4) vm.syncEpg() else vm.sync() },enabled=!vm.busy) { Icon(Icons.Default.Refresh,"Synchroniseren") }; IconButton(onClick={settings=true}) { Icon(Icons.Default.Settings,"Instellingen") } }) },floatingActionButton={ if(tab==0 && series==null && !vm.busy && vm.initialized) ExtendedFloatingActionButton(onClick={add=true},icon={Icon(Icons.Default.Add,null)},text={Text("Bron toevoegen")},expanded=true,containerColor=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary) },bottomBar={ NavigationBar { tabs.forEachIndexed { index,title -> NavigationBarItem(selected=tab==index,onClick={tab=index;vm.closeSeries()},icon={Icon(icons[index],null)},label={Text(title,style=MaterialTheme.typography.labelSmall,maxLines=1)}) } } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if(vm.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); vm.syncStage?.let { Text(it,Modifier.padding(horizontal=16.dp,vertical=4.dp),style=MaterialTheme.typography.labelMedium) } }
            if(series!=null) {
                LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { if(vm.episodes.isEmpty()&&!vm.busy) item { Text("Geen afleveringen beschikbaar") }; items(vm.episodes,key={it.id}) { MediaRow(it,vm) } }
            } else when(tab) { 0 -> Connections(vm,{editing=it}); 1 -> Catalog(vm,MediaKind.MOVIE); 2 -> Catalog(vm,MediaKind.SERIES); 3 -> Catalog(vm,MediaKind.TV); 4 -> Guide(vm) }
        }
    }
    if(add || editing!=null) SourceDialog(editing,{add=false;editing=null},{vm.saveSource(it);add=false;editing=null})
    vm.problem?.let { msg -> AlertDialog(onDismissRequest=vm::dismissProblem,title={Text("StreamCore")},text={Text(msg)},confirmButton={TextButton(onClick=vm::dismissProblem){Text("OK")}}) }
    if(settings) AlertDialog(onDismissRequest={settings=false},title={Text("StreamCore · 0.1.1 alpha")},text={Text("Local-first • geen advertenties • geen tracking\n\nAccountstatus wordt bij starten opgehaald. Catalogus en EPG worden afzonderlijk gesynchroniseerd. Open EPG en tik op vernieuwen voor de programmagids. HTTP is alleen per bron met toestemming mogelijk.\n\nGebruik alleen bronnen waarvoor je toegang hebt.")},confirmButton={TextButton(onClick={settings=false}){Text("Sluiten")}})
}
@Composable fun Connections(vm: MainModel,edit:(Source)->Unit) {
    val active=vm.sources.filter { it.enabled }; val unique=active.distinctBy { runCatching { xtream(it)?.accountKey() }.getOrNull() ?: it.id }; val accounts=unique.mapNotNull { vm.snapshots[it.id]?.account }
    val full=accounts.size==unique.size && accounts.isNotEmpty() && accounts.all { it.active!=null && it.maximum!=null && it.maximum>0 }
    LazyColumn(contentPadding=PaddingValues(start=16.dp,end=16.dp,top=12.dp,bottom=100.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) { Metric("Bronnen",vm.sources.size.toString(),Modifier.weight(1f)); Metric("Ingeschakeld",active.size.toString(),Modifier.weight(1f)); Metric("Connecties",if(full) "${accounts.sumOf { it.active ?: 0 }} / ${accounts.sumOf { it.maximum ?: 0 }}" else "—",Modifier.weight(1f)) } }
        item { Row(verticalAlignment=Alignment.CenterVertically) { Text("Mijn bronnen",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f)); TextButton(onClick=vm::refreshAccounts,enabled=!vm.busy){Text("Status vernieuwen")} } }
        if(vm.sources.isEmpty()) item { Empty("Geen bronnen ingesteld","Voeg een M3U-, Xtream- of directe stream-URL toe.") }
        items(vm.sources,key={it.id}) { s -> SourceCard(s,vm.snapshots[s.id],vm,edit) }
    }
}
@Composable fun Metric(label:String,value:String,modifier:Modifier=Modifier) { Card(modifier) { Column(Modifier.padding(12.dp)) { Text(value,style=MaterialTheme.typography.headlineSmall); Text(label,style=MaterialTheme.typography.labelSmall,maxLines=1) } } }
@Composable fun SourceCard(s:Source,snap:Snapshot?,vm:MainModel,edit:(Source)->Unit) {
    var menu by remember { mutableStateOf(false) }; var confirm by remember { mutableStateOf(false) }; val a=snap?.account
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Storage,null,tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(s.name,style=MaterialTheme.typography.titleMedium); Text(runCatching { java.net.URI(s.url).host }.getOrNull().orEmpty(),style=MaterialTheme.typography.bodySmall) }; Box { IconButton(onClick={menu=true},enabled=!vm.busy) { Icon(Icons.Default.MoreVert,null) }; DropdownMenu(expanded=menu,onDismissRequest={menu=false}) { DropdownMenuItem(text={Text("Bewerken")},onClick={menu=false;edit(s)}); DropdownMenuItem(text={Text("Catalogus synchroniseren")},onClick={menu=false;vm.sync(s)}); DropdownMenuItem(text={Text("EPG synchroniseren")},onClick={menu=false;vm.syncEpg(s)}); DropdownMenuItem(text={Text(if(s.enabled) "Uitschakelen" else "Inschakelen")},onClick={menu=false;vm.toggle(s)}); DropdownMenuItem(text={Text("Verwijderen")},onClick={menu=false;confirm=true}) } } }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(if(!s.enabled) "Uitgeschakeld" else a?.status ?: if((snap?.synced ?: 0L) > 0) "Geconfigureerd" else "Niet gesynchroniseerd",color=MaterialTheme.colorScheme.primary); Text(if(runCatching{xtream(s)}.getOrNull()!=null) "Xtream" else s.kind.name) }
        HorizontalDivider(); Info("Actief / maximaal",if(a?.active!=null && a.maximum!=null) "${a.active} / ${a.maximum}" else "Onbekend")
        if(a?.active!=null && a.maximum!=null && a.maximum>0) LinearProgressIndicator(progress={ (a.active.toFloat()/a.maximum).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
        Info("Verloopdatum",displayExpiry(a?.expiry)); a?.expiry?.let { val days=(it-System.currentTimeMillis())/86400000L; Text(if(it<System.currentTimeMillis()) "Verlopen" else "$days dagen resterend",style=MaterialTheme.typography.labelMedium,color=if(days<14) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        if(!a?.formats.isNullOrEmpty()) Info("Streamformaten",a!!.formats.joinToString(", ")); Info("Accountstatus opgehaald",a?.checked?.let(::dateTime) ?: "Onbekend")
        Info("Catalogus",snap?.items?.size?.let { "$it items" } ?: "—"); Info("Laatste poging",snap?.synced?.takeIf{it>0}?.let(::dateTime) ?: "Nog niet")
        snap?.warning?.let { Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall) }
    } }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Bron verwijderen?")},text={Text(s.name)},confirmButton={TextButton(onClick={confirm=false;vm.delete(s)}){Text("Verwijderen")}},dismissButton={TextButton(onClick={confirm=false}){Text("Annuleren")}})
}
@Composable fun Info(label:String,value:String) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(label,style=MaterialTheme.typography.bodySmall,modifier=Modifier.weight(1f)); Text(value,style=MaterialTheme.typography.bodyMedium) } }
@Composable fun Empty(title:String,body:String) { Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) { Icon(Icons.Default.Inbox,null,Modifier.size(44.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant); Text(title,style=MaterialTheme.typography.titleMedium); Text(body,style=MaterialTheme.typography.bodyMedium) } }
@Composable fun SourceDialog(existing:Source?,close:()->Unit,save:(Source)->Unit) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }; var url by remember { mutableStateOf(existing?.url.orEmpty()) }; var kind by remember { mutableStateOf(existing?.kind ?: SourceKind.AUTO) }; var user by remember { mutableStateOf(existing?.user.orEmpty()) }; var pass by remember { mutableStateOf(existing?.password.orEmpty()) }; var epg by remember { mutableStateOf(existing?.epg.orEmpty()) }; var http by remember { mutableStateOf(existing?.allowHttp ?: false) }; var visible by remember { mutableStateOf(false) }; var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=close,title={Text(if(existing==null) "Bron toevoegen" else "Bron bewerken")},text={ Column(Modifier.heightIn(max=550.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(name,{name=it},label={Text("Naam")},singleLine=true,modifier=Modifier.fillMaxWidth()); Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) { SourceKind.entries.forEach { k -> FilterChip(selected=kind==k,onClick={kind=k},label={Text(k.name)}) } }
        OutlinedTextField(url,{url=it},label={Text("Server of URL")},singleLine=true,modifier=Modifier.fillMaxWidth(),visualTransformation=if(visible) VisualTransformation.None else PasswordVisualTransformation(),trailingIcon={IconButton(onClick={visible=!visible}){Icon(if(visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,"URL tonen")}})
        val parsedLink=remember(url) { parseXtreamLink(url) }
        if(parsedLink!=null) {
            Text("Xtream-gegevens herkend",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            TextButton(onClick={
                url=parsedLink.base
                user=parsedLink.user
                pass=parsedLink.password
                kind=SourceKind.XTREAM
                if(name.isBlank()) name=runCatching { java.net.URI(parsedLink.base).host }.getOrNull().orEmpty()
            }) { Text("Gebruik als Xtream-login") }
        }
        if(kind==SourceKind.AUTO || kind==SourceKind.XTREAM) { OutlinedTextField(user,{user=it},label={Text("Gebruikersnaam")},singleLine=true,modifier=Modifier.fillMaxWidth()); OutlinedTextField(pass,{pass=it},label={Text("Wachtwoord")},singleLine=true,modifier=Modifier.fillMaxWidth(),visualTransformation=PasswordVisualTransformation()) }
        OutlinedTextField(epg,{epg=it},label={Text("EPG URL (optioneel)")},singleLine=true,modifier=Modifier.fillMaxWidth(),visualTransformation=if(visible) VisualTransformation.None else PasswordVisualTransformation())
        Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(http,{http=it}); Text("Sta onversleutelde HTTP toe") }; if(http) Text("Inloggegevens kunnen onderweg leesbaar zijn.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall); if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
    } },confirmButton={TextButton(onClick={ val candidate=Source(existing?.id ?: java.util.UUID.randomUUID().toString(),name.trim(),url.trim(),kind,user,pass,epg.trim(),http,existing?.enabled ?: true); val valid=runCatching { require(name.isNotBlank()); validateUrl(candidate.url,http); if(epg.isNotBlank()) validateUrl(epg,http); if(kind==SourceKind.XTREAM) require(xtream(candidate)!=null) }.isSuccess; if(valid) save(candidate) else error="Vul een naam, geldige URL en indien nodig inloggegevens in." }) {Text("Opslaan en testen")}},dismissButton={TextButton(onClick=close){Text("Annuleren")}})
}
@Composable fun Catalog(vm:MainModel,kind:MediaKind) {
    var search by rememberSaveable(kind) { mutableStateOf("") }; var source by rememberSaveable(kind) { mutableStateOf("") }; var group by rememberSaveable(kind) { mutableStateOf("") }; var favorites by rememberSaveable(kind) { mutableStateOf(false) }
    val sources=vm.sources.filter { it.enabled }; val media=remember(vm.snapshots,sources,kind,source) { sources.filter { source.isBlank() || it.id==source }.flatMap { vm.snapshots[it.id]?.items.orEmpty() }.filter { it.kind==kind } }; val groups=remember(media) { media.map { it.group }.filter { it.isNotBlank() }.distinct().sorted() }; val filtered=remember(media,search,group,favorites,vm.favorites) { media.filter { (search.isBlank() || it.title.contains(search,true)) && (group.isBlank() || it.group==group) && (!favorites || it.id in vm.favorites) }.sortedBy { it.title.lowercase() } }
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedTextField(search,{search=it},modifier=Modifier.fillMaxWidth(),placeholder={Text("Zoeken")},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true); Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) { FilterChip(source.isBlank(),{source="";group=""},{Text("Alle bronnen")}); sources.forEach { s -> FilterChip(source==s.id,{source=s.id;group=""},{Text(s.name)}) }; FilterChip(favorites,{favorites=!favorites},{Text("Favorieten")}) }; if(groups.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) { FilterChip(group.isBlank(),{group=""},{Text("Alle groepen")}); groups.forEach { g -> FilterChip(group==g,{group=g},{Text(g)}) } }; Text("${filtered.size} items",style=MaterialTheme.typography.labelMedium); if(filtered.isEmpty()) Empty("Geen resultaten","Synchroniseer je bronnen of wijzig de filters.") else LazyColumn(verticalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(bottom=16.dp)) { items(filtered,key={it.id}) { MediaRow(it,vm) } } }
}
@Composable fun MediaRow(m:Media,vm:MainModel) { val favorite=m.id in vm.favorites; val provider=vm.sources.find{it.id==m.source}?.name.orEmpty(); val current=if(m.kind==MediaKind.TV && m.epgId.isNotBlank()) vm.snapshots[m.source]?.programmes?.firstOrNull{it.channel==m.epgId && System.currentTimeMillis() in it.start until it.end} else null
    Card(Modifier.fillMaxWidth().clickable { vm.play(m) }) { Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) { Icon(when(m.kind){MediaKind.TV->Icons.Default.LiveTv;MediaKind.SERIES->Icons.Default.VideoLibrary;else->Icons.Default.Movie},null,Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(m.title,maxLines=2,overflow=TextOverflow.Ellipsis); Text(listOf(provider,m.group,if(m.kind==MediaKind.EPISODE) "S${m.season} E${m.episode}" else "").filter{it.isNotBlank()}.joinToString(" · "),style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis); current?.let { Text(it.title,style=MaterialTheme.typography.labelMedium) }; vm.positions[m.id]?.takeIf{it>0}?.let { Text("Verder kijken · ${it/60000} min",style=MaterialTheme.typography.labelSmall) } }; IconButton(onClick={vm.favorite(m)}){Icon(if(favorite) Icons.Default.Star else Icons.Default.StarBorder,"Favoriet")}; Icon(if(m.kind==MediaKind.SERIES) Icons.Default.ChevronRight else Icons.Default.PlayArrow,null) } }
}
private fun dateTime(t:Long)=Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd-MM HH:mm"))
private fun time(t:Long)=Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
@Composable fun Guide(vm:MainModel) {
    var day by rememberSaveable { mutableIntStateOf(0) }; var search by rememberSaveable { mutableStateOf("") }; var filter by rememberSaveable { mutableStateOf("") }; val sources=vm.sources.filter{it.enabled}; val zone=ZoneId.systemDefault(); val date=java.time.LocalDate.now(zone).plusDays(day.toLong()); val start=date.atStartOfDay(zone).toInstant().toEpochMilli(); val end=date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(); val rows=remember(vm.snapshots,sources,filter,search,start) { sources.filter{filter.isBlank()||it.id==filter}.flatMap { s -> val snap=vm.snapshots[s.id] ?: Snapshot(); val p=snap.programmes.filter{it.end>start && it.start<end}.groupBy{it.channel}; snap.items.filter{it.kind==MediaKind.TV && it.epgId.isNotBlank() && it.title.contains(search,true)}.mapNotNull{m->p[m.epgId]?.let{m to it.sortedBy{v->v.start}}} } }
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedTextField(search,{search=it},modifier=Modifier.fillMaxWidth(),placeholder={Text("Zender zoeken")},singleLine=true); Row(verticalAlignment=Alignment.CenterVertically) { IconButton(onClick={day--},enabled=day>0){Icon(Icons.Default.ChevronLeft,"Vorige dag")}; Text(if(day==0) "Vandaag" else date.toString(),modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleMedium); IconButton(onClick={day++},enabled=day<6){Icon(Icons.Default.ChevronRight,"Volgende dag")} }; Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) { FilterChip(filter.isBlank(),{filter=""},{Text("Alle bronnen")}); sources.forEach{s->FilterChip(filter==s.id,{filter=s.id},{Text(s.name)})} }; if(rows.isEmpty()) Empty("Geen EPG beschikbaar","Synchroniseer een XMLTV-bron met passende tvg-id's.") else LazyColumn(contentPadding=PaddingValues(bottom=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) { items(rows,key={it.first.id}) { (m,programmes) -> Card { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) { Text(m.title,style=MaterialTheme.typography.titleMedium,modifier=Modifier.clickable{vm.play(m)}); Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) { programmes.forEach { p -> val now=System.currentTimeMillis() in p.start until p.end; Surface(color=if(now) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,shape=MaterialTheme.shapes.small,modifier=Modifier.width(((p.end-p.start)/60000f*1.7f).coerceIn(100f,320f).dp)) { Column(Modifier.padding(8.dp)) { Text("${time(p.start)} – ${time(p.end)}",style=MaterialTheme.typography.labelSmall); Text(p.title,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall) } } } } } } } } }
}
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable fun Playback(m:Media,allowHttp:Boolean,resume:Long,save:(Long)->Unit,close:()->Unit) {
    val context=LocalContext.current; val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle; var error by remember { mutableStateOf(false) }; val player=remember(m.id) { ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(okhttp3.OkHttpClient.Builder().followSslRedirects(false).addInterceptor { chain -> if(!allowHttp && !chain.request().url.isHttps) throw java.io.IOException("HTTP niet toegestaan"); chain.proceed(chain.request()) }.addNetworkInterceptor { chain -> if(!allowHttp && !chain.request().url.isHttps) throw java.io.IOException("HTTP niet toegestaan"); chain.proceed(chain.request()) }.build()))).build().apply { val media=MediaItem.Builder().setUri(m.url).apply { if(m.hls) setMimeType(MimeTypes.APPLICATION_M3U8) }.build(); setMediaItem(media); if(m.kind!=MediaKind.TV && resume>0) seekTo(resume); prepare(); playWhenReady=true } }
    DisposableEffect(player,lifecycle) { val listener=object: Player.Listener { override fun onPlayerError(e:PlaybackException) { error=true } }; player.addListener(listener); val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_STOP) { save(player.currentPosition); player.pause() } }; lifecycle.addObserver(observer); val window=(context as? ComponentActivity)?.window; window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); onDispose { save(player.currentPosition); lifecycle.removeObserver(observer); player.removeListener(listener); player.release(); window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }
    BackHandler(onBack=close)
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) { Row(Modifier.fillMaxWidth().padding(6.dp),verticalAlignment=Alignment.CenterVertically) { IconButton(onClick=close){Icon(Icons.Default.ArrowBack,"Terug",tint=Color.White)}; Text(m.title,color=Color.White,modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis) }; AndroidView(factory={PlayerView(it).apply{this.player=player;useController=true}},modifier=Modifier.fillMaxWidth().weight(1f),update={it.player=player}); if(error) { Text("Stream kan niet worden afgespeeld.",color=Color.White,modifier=Modifier.padding(12.dp)); TextButton(onClick={error=false;player.prepare();player.play()}){Text("Opnieuw proberen")} } }
}
