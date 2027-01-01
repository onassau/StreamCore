package nl.streamcore

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import nl.streamcore.ipc.ExternalListItem
import nl.streamcore.ipc.ListsWire
import java.io.File
import java.time.LocalDate

/** Pictures of titles that are not in the catalog: only what is on screen, in small batches, kept locally. */
internal object ExternalArt{
    private data class Key(val ref:String,val landscape:Boolean,val large:Boolean,val portrait:Boolean=false){val file get()=ref+(if(portrait)(if(large)"-h" else "-s") else if(landscape)"-b" else if(large)"-l" else "-p")}
    private data class Wanted(val key:Key,val path:String,val result:CompletableDeferred<ByteArray?>)
    private const val MAX_DISK=64L*1024*1024
    private val memory=LruCache<String,ImageBitmap>(80)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val queue=Channel<Wanted>(Channel.UNLIMITED)
    private val missing=LruCache<String,Long>(400)
    private var worker:Job?=null
    private val waiting=java.util.concurrent.atomic.AtomicInteger()
    /** A picture on screen waits. Its download has its own lane; background work steps aside for it. */
    val wanted get()=waiting.get()>0
    private fun folder(context:Context)=File(context.cacheDir,"list-art").apply{mkdirs()}
    fun peek(ref:String,landscape:Boolean=false,large:Boolean=false,portrait:Boolean=false)=memory.get(Key(ref,landscape,large,portrait).file)
    /** [path]: the artwork key of something that is not one of the stored titles, such as a person. Empty when it has none. */
    suspend fun load(context:Context,ref:String,landscape:Boolean=false,large:Boolean=false,portrait:Boolean=false,path:String?=null):ImageBitmap?{
        val key=Key(ref,landscape,large,portrait);memory.get(key.file)?.let{return it}
        val bytes=withContext(Dispatchers.IO){
            val file=File(folder(context),key.file)
            if(file.isFile)runCatching{file.readBytes().also{file.setLastModified(System.currentTimeMillis())}}.getOrNull()?.let{safePosterBytes(it,landscape)}?.let{return@withContext it}
            // Do not ask again and again while the extension is away.
            if((missing.get(key.file) ?: 0L)>System.currentTimeMillis())return@withContext null
            if(path!=null)return@withContext path.ifEmpty{null}?.let{fetch(context,key,it)}
            val item=Collections.engine(context).title(ref)?.item ?: return@withContext null
            fetch(context,key,(if(landscape)item.backdrop else item.poster) ?: return@withContext null)
        } ?: return null
        return withContext(Dispatchers.Default){runCatching{BitmapFactory.decodeByteArray(bytes,0,bytes.size)?.asImageBitmap()}.getOrNull()}?.also{memory.put(key.file,it)}
    }
    suspend fun bytes(context:Context,ref:String,landscape:Boolean):ByteArray?{
        load(context,ref,landscape)
        return withContext(Dispatchers.IO){runCatching{File(folder(context),Key(ref,landscape,false).file).takeIf{it.isFile}?.readBytes()}.getOrNull()}
    }
    private suspend fun fetch(context:Context,key:Key,path:String):ByteArray?{
        val wanted=Wanted(key,path,CompletableDeferred())
        synchronized(this){if(worker?.isActive!=true)worker=scope.launch{work(context.applicationContext)}}
        waiting.incrementAndGet()
        // A card that scrolled away no longer waits, so its picture is skipped.
        return try{queue.send(wanted);wanted.result.await()}catch(e:CancellationException){wanted.result.cancel();throw e}finally{waiting.decrementAndGet()}
    }
    private suspend fun work(context:Context){
        while(true){
            val batch=mutableListOf(queue.receive());delay(40)
            while(batch.size<ListsWire.MAX_ARTWORK)batch+=queue.tryReceive().getOrNull() ?: break
            for((shape,rows) in batch.filter{!it.result.isCompleted}.groupBy{Triple(it.key.landscape,it.key.large,it.key.portrait)}){
                val found=try{Collections.request(context){it.listArtwork(rows.map{r->r.path}.distinct(),shape.first,shape.second,shape.third)}}
                    catch(e:TimeoutCancellationException){emptyMap()}catch(e:CancellationException){if(!currentCoroutineContext().isActive)throw e;emptyMap()}catch(_:Exception){emptyMap<String,ByteArray>()}
                for(row in rows){
                    val bytes=found[row.path]
                    if(bytes==null)missing.put(row.key.file,System.currentTimeMillis()+60_000L)
                    else runCatching{File(folder(context),row.key.file+".tmp").let{it.writeBytes(bytes);it.renameTo(File(folder(context),row.key.file))}}
                    row.result.complete(bytes)
                }
                trim(context)
            }
        }
    }
    private var writes=0
    private fun trim(context:Context){
        if(writes++%40!=0)return
        var total=0L
        for(file in folder(context).listFiles().orEmpty().sortedByDescending{it.lastModified()}){total+=file.length();if(total>MAX_DISK)file.delete()}
    }
}
@Composable internal fun rememberExternalArt(ref:String?,landscape:Boolean=false,large:Boolean=false,portrait:Boolean=false,path:String?=null):ImageBitmap?{
    val context=LocalContext.current.applicationContext
    var image by remember(ref,landscape,large,portrait){mutableStateOf(ref?.let{ExternalArt.peek(it,landscape,large,portrait)})}
    LaunchedEffect(ref,landscape,large,portrait,path){if(ref!=null && image==null)try{image=ExternalArt.load(context,ref,landscape,large,portrait,path)}catch(e:CancellationException){throw e}catch(_:Exception){}}
    return image
}

internal val AvailableGreen=Color(0xFF3DDC97)
@Composable internal fun Availability.color():Color=when(this){
    Availability.AVAILABLE->AvailableGreen
    Availability.POSSIBLE->Color(0xFFFFB74D)
    Availability.SOON->MaterialTheme.colorScheme.tertiary
    Availability.REMOVED->MaterialTheme.colorScheme.error
    Availability.MISSING->MaterialTheme.colorScheme.onSurfaceVariant
}
internal fun Availability.icon()=when(this){
    Availability.AVAILABLE->Icons.Default.CheckCircle
    Availability.POSSIBLE->Icons.Default.HelpOutline
    Availability.SOON->Icons.Default.Schedule
    Availability.REMOVED->Icons.Default.RemoveCircleOutline
    Availability.MISSING->Icons.Default.RadioButtonUnchecked
}
/** The room of the lines under a poster, so nothing below it moves when they arrive. The same styles as in MediaGridCard. */
@Composable internal fun CardLines(){
    Text("",Modifier.padding(top=6.dp).clearAndSetSemantics{},style=MaterialTheme.typography.labelLarge)
    Text("",Modifier.clearAndSetSemantics{},style=MaterialTheme.typography.labelSmall)
}
/** A quarter means three calendar months, not 90 fixed days. Dates from the extension are UTC dates. */
internal fun announcedRelease(releaseDate:Long?,today:LocalDate=LocalDate.now()):Boolean =
    releaseDate==null || java.time.Instant.ofEpochMilli(releaseDate).atZone(java.time.ZoneOffset.UTC).toLocalDate().isAfter(today.plusMonths(3))
internal fun availabilityLabel(state:Availability,releaseDate:Long?,today:LocalDate=LocalDate.now())=
    if(state==Availability.SOON && announcedRelease(releaseDate,today))tr("Aangekondigd") else state.label

/** Colour is never the only signal: every state has its own symbol and text. */
@Composable internal fun AvailabilityBadge(state:Availability,modifier:Modifier=Modifier,filled:Boolean=true,label:String=state.label){
    val color by animateColorAsState(state.color(),tween(300),label="availability")
    Row(modifier.then(if(filled)Modifier.background(Color.Black.copy(alpha=.72f),MaterialTheme.shapes.small).padding(horizontal=5.dp,vertical=3.dp) else Modifier),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
        Icon(state.icon(),null,Modifier.size(11.dp),tint=color)
        Text(label,style=MaterialTheme.typography.labelSmall.copy(letterSpacing=0.sp),color=if(filled)Color.White else color,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
@Composable internal fun ExternalPoster(ref:String?,title:String,modifier:Modifier=Modifier,large:Boolean=false,path:String?=null){
    val image=rememberExternalArt(ref,large=large,path=path)
    Surface(modifier,shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceVariant){
        Crossfade(image,Modifier.fillMaxSize(),tween(180),label="poster"){shown->
        if(shown!=null)Image(shown,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
        else Box(Modifier.fillMaxSize().padding(8.dp),contentAlignment=Alignment.Center){Text(title,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=5,overflow=TextOverflow.Ellipsis)}
        }
    }
}
/** A title without a playable version. Same size and position as a regular card, clearly not playable. */
@Composable internal fun ExternalTitleCard(title:ExternalEntry,watched:Boolean,modifier:Modifier=Modifier,open:()->Unit){
    Column(modifier.fillMaxWidth().helpTopic("card.missing").clickable(onClickLabel=tr("Details"),onClick=open).semantics(mergeDescendants=true){}.testTag("external:"+title.ref)){
        Box{
            ExternalPoster(title.ref,title.title,Modifier.fillMaxWidth().aspectRatio(2f/3f).alpha(if(title.state==Availability.POSSIBLE)1f else .55f))
            AvailabilityBadge(currentState(title.state,title.releaseDate),Modifier.align(Alignment.BottomStart).padding(3.dp),label=availabilityLabel(currentState(title.state,title.releaseDate),title.releaseDate))
            if(watched)Icon(Icons.Default.Bookmark,tr("Op watchlist"),Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp),tint=MaterialTheme.colorScheme.primary)
        }
        Text(title.title,Modifier.padding(top=6.dp),style=MaterialTheme.typography.labelLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(title.year?.toString() ?: tr("Jaar onbekend"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
/** The regular catalog card, resolved from its row. Used by rails, collections and swipe results alike. */
@Composable internal fun CatalogRowCard(row:CatalogRailRow,kind:MediaKind,vm:MainModel,scope:CatalogBrowseScope?,known:RailCards,openDetails:(Media,Boolean)->Unit,
    /** Offers the title for comparison with others, as the catalog does with what is on screen. */
    compare:Boolean=false){
    val (m,resolved)=rememberRailMedia(row,kind,vm,known)
    if(m==null)Column{
        Surface(Modifier.fillMaxWidth().aspectRatio(2f/3f),shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceVariant){if(resolved)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text(tr("Niet beschikbaar"),style=MaterialTheme.typography.labelSmall)}}
        CardLines()
    }
    else{
        val place=remember{Any()}
        if(compare){
            LaunchedEffect(m,vm.identityEnabled,vm.identityEpoch){if(vm.identityEnabled){delay(SCREEN_REST);vm.identityRunner.show(place,listOf(m))}}
            DisposableEffect(place){onDispose{vm.identityRunner.hide(place)}}
        }
        Box(Modifier.joined(row.source+":"+row.id,row.variantCount)){
            MediaGridCard(m,vm.sources.find{it.id==m.source},vm.isFavorite(m),vm.resumePosition(m),play={vm.play(m)},favorite={vm.favorite(m)},vm=vm,scope=scope,openDetails=openDetails,poster=true)
        }
    }
}

/** Details of a title that is not, or not certainly, in the catalog. Found versions always open the regular details. An announced title leads with its trailer and facts. */
@Composable internal fun ExternalTitleDialog(ref:String,vm:MainModel,visible:Boolean=true,openMedia:(Media)->Unit,notice:String?=null,depth:Int=0,close:()->Unit){
    var person by remember(ref){mutableStateOf<CreditedPerson?>(null)}
    ExternalTitlePage(ref,vm,visible,person!=null,openMedia,notice,if(depth<8){{person=it}} else null,close)
    person?.let{PersonDialog(it,vm,Collections.language(LocalContext.current.applicationContext),depth){person=null}}
}
@Composable private fun ExternalTitlePage(ref:String,vm:MainModel,visible:Boolean,behind:Boolean,openMedia:(Media)->Unit,notice:String?,openPerson:((CreditedPerson)->Unit)?,close:()->Unit){
    val context=LocalContext.current.applicationContext
    val askNotice=rememberWatchlistPermission(vm.profile)
    val engine=remember(context){Collections.engine(context)}
    val coroutine=rememberCoroutineScope()
    var info by remember(ref){mutableStateOf<ExternalTitleInfo?>(null)}
    var links by remember(ref){mutableStateOf<List<PossibleLink>>(emptyList())}
    var attribution by remember(ref){mutableStateOf("")}
    var backdrop by remember(ref){mutableStateOf<ByteArray?>(null)}
    var services by remember(ref){mutableStateOf<Pair<List<String>,String>?>(null)}
    var serviceError by remember(ref){mutableStateOf<String?>(null)}
    var loading by remember(ref){mutableStateOf(false)}
    var revision by remember(ref){mutableIntStateOf(0)}
    val watched by remember(engine,vm.profile){engine.dao.observeWatch(vm.profile.id)}.collectAsState(initial=emptyList())
    LaunchedEffect(ref,revision){withContext(Dispatchers.IO){info=engine.title(ref);links=engine.links(ref);attribution=engine.dao.attribution(ref).orEmpty()}}
    LaunchedEffect(ref){try{backdrop=ExternalArt.bytes(context,ref,true)}catch(e:CancellationException){throw e}catch(_:Exception){}}
    val upcoming=info?.let{stillToCome(it.state,releaseMillis(it.item.released))}==true
    val scroll=rememberScrollState()
    // A search that was opened from this page lies on top of it.
    val covered=!visible || vm.titleSearches.size>LocalSearchLayer.current
    KeepScroll(scroll,covered)
    var retry by remember(ref){mutableIntStateOf(0)}
    // A title from a person's page came with little more than its name.
    val sparse=info?.item?.overview?.isBlank()==true
    val more=rememberUpcomingDetails(ref,info?.item,!covered,retry)
    if(covered)return
    val poster=rememberExternalArt(ref)
    BackScreenChrome()
    FullScreenDialog(close){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surface){WithProcessBar(vm,Modifier.safeDrawingPadding()){
            val title=info
            Column(Modifier.fillMaxSize()){
                Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick=close){Icon(Icons.Default.ArrowBack,tr("Terug"))}
                    Text(tr("Details"),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    if(title!=null && upcoming)IconButton(onClick={vm.searchTitle(title.item.title,ref,MediaKind.valueOf(title.item.kind))}){Icon(Icons.Default.Search,tr("Zoeken naar {0}",title.item.title))}
                }
                if(title==null){LinearProgressIndicator(Modifier.fillMaxWidth());return@Column}
                val item=title.item
                // The stored state is from the last import; the date decides whether it is still to come.
                val state=currentState(title.state,releaseMillis(item.released))
                val picture=remember(backdrop){safePosterBase64(backdrop,true)}
                val basic=remember(item,picture){item.record(picture)}
                val record=remember(item,picture,more.record){item.record(picture,more.record) ?: basic}
                val media=remember(item){Media(ref,"",item.title,MediaKind.valueOf(item.kind),releaseDate=releaseMillis(item.released),providerYear=item.year)}
                Column(Modifier.weight(1f).verticalScroll(scroll)){
                    ImmersiveDetailsHeader(media,null,record?.let{MetadataVisual(it,poster)},false,poster={ExternalPoster(ref,item.title,it)}){scroll.value}
                    Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                        notice?.let{ArrivalNote(it,item.title,title.state==Availability.AVAILABLE)}
                        AvailabilityBadge(state,filled=false,label=availabilityLabel(state,releaseMillis(item.released)))
                        Text(when(state){
                            Availability.AVAILABLE->tr("Gevonden in je catalogus.")
                            Availability.POSSIBLE->tr("Er is een titel die hierop lijkt. Kies hieronder zelf of het dezelfde is.")
                            Availability.SOON->tr("Verschijnt ")+(item.released?.let{releaseCountdown(LocalDate.parse(it))} ?: tr("binnenkort"))+"."
                            Availability.REMOVED->tr("Stond eerder in je catalogus, maar je bronnen bieden deze titel nu niet aan.")
                            Availability.MISSING->tr("Niet gevonden bij je bronnen. Zodra een synchronisatie deze titel vindt, verandert dit vanzelf.")
                        },style=MaterialTheme.typography.bodyMedium)
                        // The same title and year without the full answer, so that the search for trailers runs once.
                        if(upcoming)LocalTrailerSection(media,basic,vm,emptyList(),true,featured=true,stage=rememberBackdrop(record?.details?.backdropBase64))
                        links.firstOrNull{it.confirmed}?.let{found->
                            Button(onClick={openMedia(vm.engine.crypto.media(found.row))},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(8.dp));Text(tr("Bekijk versies"))}
                        }
                        if(links.isNotEmpty())DetailSection(tr("Gevonden bij je bronnen · ")+links.size,initiallyOpen=title.state==Availability.POSSIBLE){
                            links.forEach{link->
                                val m=remember(link.row){vm.engine.crypto.media(link.row)}
                                Row(Modifier.fillMaxWidth().clickable{openMedia(m)}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f)){
                                        Text(m.title,style=MaterialTheme.typography.bodyMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                                        Text(listOf(vm.sources.find{it.id==m.source}?.name.orEmpty(),m.group,if(link.byUser)tr("door jou bevestigd") else if(link.confirmed)tr("herkend") else tr("mogelijk")).filter{it.isNotBlank()}.joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                                    }
                                    fun decide(value:Boolean){coroutine.launch{withContext(Dispatchers.IO){engine.decide(ref,link.row,value)};revision++}}
                                    if(!link.confirmed)IconButton(onClick={decide(true)}){Icon(Icons.Default.Check,tr("Dit is dezelfde titel"),tint=AvailableGreen)}
                                    IconButton(onClick={decide(false)}){Icon(Icons.Default.Close,tr("Dit is een andere titel"))}
                                }
                            }
                        }
                        val saved=ref in watched
                        if(saved)OutlinedButton(onClick={coroutine.launch(Dispatchers.IO){engine.watch(vm.profile.id,ref,false)}},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Bookmark,null);Spacer(Modifier.width(8.dp));Text(tr("Van watchlist verwijderen"))}
                        else FilledTonalButton(onClick={askNotice();coroutine.launch(Dispatchers.IO){engine.watch(vm.profile.id,ref,true)}},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.BookmarkBorder,null);Spacer(Modifier.width(8.dp));Text(tr("Op watchlist zetten"))}
                        if(saved && title.state!=Availability.AVAILABLE)WatchlistNotice(vm.profile)
                        if(upcoming || sparse){
                            DetailSection(tr("Samenvatting"),initiallyOpen=true){
                                val overview=record?.overview.orEmpty()
                                if(overview.isBlank() && more.loading)PlaceholderText() else Text(overview.ifBlank{tr("Nog geen samenvatting beschikbaar.")},style=MaterialTheme.typography.bodyMedium)
                            }
                            DetailSection(tr("Informatie"),initiallyOpen=true){UpcomingFacts(item,more){retry++}}
                        }else if(item.overview.isNotBlank())Text(item.overview,style=MaterialTheme.typography.bodyMedium)
                        if(item.kind=="SERIES")DetailSection(tr("Seizoenen en afleveringen")){EpisodeOverview(ref,vm,null,openMedia)}
                        if(!upcoming)LocalTrailerSection(media,basic,vm,emptyList(),true)
                        if(openPerson!=null){
                            PeopleSections(more.record,more.loading,Collections.language(context),vm,behind,open=openPerson)
                            more.record?.let{ExtendedMetadataSection(media,it,Collections.language(context),vm,behind,openMedia)}
                        }
                        if(!upcoming)DetailSection(tr("Te zien bij streamingdiensten")){
                            val now=services
                            if(now==null){
                                Text(tr("Opgevraagd via de gekoppelde add-on, alleen als je hierop tikt."),style=MaterialTheme.typography.bodySmall)
                                TextButton(enabled=!loading,onClick={coroutine.launch{
                                    loading=true;serviceError=null
                                    try{services=Collections.request(context){it.titleServices(item.kind,item.externalId,Collections.language(context))}}
                                    catch(e:TimeoutCancellationException){serviceError=listProblem(e)}catch(e:CancellationException){throw e}catch(e:Exception){serviceError=listProblem(e)}finally{loading=false}
                                }}){Text(if(loading)tr("Opvragen…") else tr("Opvragen"))}
                                serviceError?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
                            }else{
                                Text(now.first.joinToString(" · ").ifBlank{tr("Geen streamingdienst bekend in jouw regio.")})
                                if(now.second.isNotBlank())SettingsNote(now.second)
                            }
                        }
                        if(attribution.isNotBlank())SettingsNote(attribution)
                    }
                }
            }
        }}
    }
}
/** Says why the app opened, before anything else on the page. */
@Composable private fun ArrivalNote(note:String,title:String,available:Boolean){
    Surface(Modifier.fillMaxWidth().testTag("watchlist-arrival"),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer){
        Row(Modifier.padding(14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Icon(Icons.Default.NotificationsActive,null)
            Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
                Text(if(available)tr("{0} is nu te bekijken",title) else title,style=MaterialTheme.typography.titleMedium)
                Text(note,style=MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
/** The page behind a tapped notification: what it was about, and from there straight to the versions. */
@Composable internal fun WatchlistArrival(vm:MainModel,clear:()->Unit){
    val arrival=WatchlistNews.arrival.collectAsState().value ?: return
    val context=LocalContext.current
    var found by remember(arrival){mutableStateOf<Boolean?>(null)}
    var media by remember(arrival){mutableStateOf<Media?>(null)}
    LaunchedEffect(arrival){clear();found=withContext(Dispatchers.IO){runCatching{Collections.engine(context).title(arrival.ref)!=null}.getOrDefault(false)}}
    fun close(){WatchlistNews.arrival.value=null}
    val owner=vm.profileDirectory.profiles.firstOrNull{it.context.id==arrival.profile}
    val note=if(owner==null || owner.context==vm.profile)tr("Je kreeg een melding omdat deze titel op je watchlist staat en bij je bronnen is gevonden.")
        else tr("Je kreeg een melding omdat deze titel op de watchlist van {0} staat en bij je bronnen is gevonden.",owner.name)
    val chosen=media
    when{
        found==null->Unit
        found==false->AlertDialog(onDismissRequest=::close,title={Text(tr("Melding van je watchlist"))},text={Text(tr("De titel van deze melding staat niet meer in de app. Waarschijnlijk is de lijst of de watchlist intussen veranderd."))},confirmButton={TextButton(onClick=::close){Text(tr("Sluiten"))}})
        chosen!=null->MediaDetailsDialog(chosen,vm){media=null}
        else->ExternalTitleDialog(arrival.ref,vm,openMedia={media=it},notice=note,close=::close)
    }
}
/** Notifications are on by default; Android asks once, at the first title someone wants to wait for. */
@Composable internal fun rememberWatchlistPermission(profile:ProfileContext):()->Unit{
    val context=LocalContext.current
    val ask=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()){}
    return {
        val prefs=profilePrefs(context,"discovery",profile)
        if(WatchlistNews.enabled(context,profile) && !WatchlistNews.permitted(context) && !prefs.getBoolean("notify_asked",false)){
            prefs.edit().putBoolean("notify_asked",true).apply()
            runCatching{ask.launch("android.permission.POST_NOTIFICATIONS")}
        }
    }
}
/** On by default; Android asks for its own permission. */
@Composable internal fun WatchlistNotice(profile:ProfileContext){
    val context=LocalContext.current
    var on by remember(profile){mutableStateOf(WatchlistNews.enabled(context,profile) && WatchlistNews.permitted(context))}
    val ask=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()){ok->on=ok;WatchlistNews.set(context,profile,ok)}
    fun change(value:Boolean){
        if(value && !WatchlistNews.permitted(context))ask.launch("android.permission.POST_NOTIFICATIONS")
        else{on=value;WatchlistNews.set(context,profile,value)}
    }
    Row(Modifier.fillMaxWidth().clickable{change(!on)},verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Text(tr("Meld als een titel beschikbaar komt"),style=MaterialTheme.typography.bodyMedium)
            Text(tr("Geldt voor je hele watchlist. Gecontroleerd op dit apparaat, na een synchronisatie."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on,{change(it)},Modifier.semantics{contentDescription=tr("Meldingen voor de watchlist")})
    }
}
