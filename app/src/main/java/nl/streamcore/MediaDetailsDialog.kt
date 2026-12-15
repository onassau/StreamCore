package nl.streamcore

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable internal fun MetadataFacts(details:MetadataDetails?){
    if(details==null)return
    if(details.genres.isNotEmpty())Text("Genres: "+details.genres.joinToString(" · "))
    details.runtime?.let{Text("Speelduur: $it min")}
    details.originalLanguage?.let{Text("Originele taal: $it")}
    details.certification?.let{Text("Classificatie: "+it+(details.certificationRegion?.let{region->" ($region)"} ?: ""))}
    details.seasons?.let{Text("Seizoenen volgens metadata: $it")}
}
@Composable private fun DetailsBackdrop(encoded:String?){
    var backdrop by remember(encoded){mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(encoded){
        backdrop=withContext(Dispatchers.IO){decodeMetadataPoster(encoded,landscape=true)?.asImageBitmap()}
    }
    backdrop?.let{Image(it,contentDescription=null,modifier=Modifier.fillMaxWidth().aspectRatio(16f/9f),contentScale=ContentScale.Fit)}
}

private data class LocalDetailResult(val versions:List<LocalStreamVersion>,val episodes:List<Media>,
    val tracks:Map<String,StreamTrackSnapshot>,val truncated:Boolean)

@Composable internal fun DetailSection(title:String,initiallyOpen:Boolean=false,content:@Composable ()->Unit){
    var open by rememberSaveable(title){mutableStateOf(initiallyOpen)}
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().clickable{open=!open}.padding(vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically){
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Icon(if(open)Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                if(open)"Inklappen" else "Uitklappen")
        }
        if(open)content()
    }
}
@Composable internal fun StreamVersionCard(version:LocalStreamVersion,sourceName:String,selected:Boolean,
    tracks:StreamTrackSnapshot?,select:()->Unit){
    val m=version.media
    Card(Modifier.fillMaxWidth().selectable(selected=selected,role=Role.RadioButton,onClick=select),
        colors=CardDefaults.cardColors(containerColor=if(selected)MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceVariant)){
        Row(Modifier.padding(10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            RadioButton(selected=selected,onClick=null)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(sourceName,style=MaterialTheme.typography.titleSmall)
                Text(m.displayTitle(),style=MaterialTheme.typography.bodyMedium)
                Text(m.group.ifBlank{"Zonder groep"},style=MaterialTheme.typography.bodySmall)
                Text(listOfNotNull(m.identity().year?.toString(),
                    when(version.confidence){
                        LocalVersionConfidence.CURRENT->"Huidige versie"
                        LocalVersionConfidence.CONFIRMED->"Bevestigde match"
                        LocalVersionConfidence.POSSIBLE->"Mogelijke match · controleer zelf"
                    }).joinToString(" · "),style=MaterialTheme.typography.labelSmall)
                if(m.kind!=MediaKind.SERIES){
                    Text("Audio: "+trackSummary(tracks?.audio),style=MaterialTheme.typography.bodySmall)
                    Text("Ondertiteling: "+trackSummary(tracks?.subtitles),style=MaterialTheme.typography.bodySmall)
                    Text(if(tracks==null)"Nog geen recente trackinformatie" else "Waargenomen bij eerdere weergave",
                        style=MaterialTheme.typography.labelSmall)
                }else Text("Audio en ondertiteling verschillen per aflevering.",style=MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Playback and local candidate discovery never require an external match. */
@Composable internal fun MediaDetailsDialog(media:Media,vm:MainModel,onClose:()->Unit){
    val context=LocalContext.current.applicationContext
    val visual=rememberMetadataVisual(media)
    val record=visual?.record
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    val enabled=vm.sources.filter{it.enabled}
    val ids=enabled.map{it.id}
    val source=enabled.find{it.id==media.source}
    var edit by rememberSaveable(media.source,media.id){mutableStateOf(false)}
    var manualOpened by remember(media.source,media.id){mutableStateOf(false)}
    var menu by remember{mutableStateOf(false)}
    var local by remember(media.source,media.id){mutableStateOf<LocalDetailResult?>(null)}
    var failed by remember(media.source,media.id){mutableStateOf(false)}
    var selectedKey by rememberSaveable(media.source,media.id){mutableStateOf(detailVersionKey(media))}
    val current=LocalStreamVersion(media,LocalVersionConfidence.CURRENT)
    LaunchedEffect(media,vm.identityEpoch,vm.identityEnabled){if(vm.identityEnabled)vm.identityRunner.offer(listOf(media),2)}
    LaunchedEffect(media,record,language,ids,vm.counts){
        failed=false
        try{
            local=withContext(Dispatchers.IO){
                val crypto=vm.engine.crypto
                val cache=MetadataCache(MetadataCacheDb.get(context),crypto)
                val candidates=if(ids.isNotEmpty() && media.identity().key.isNotBlank())
                    vm.dao.detailCandidates(ids,media.kind.name,media.identity().key) else emptyList()
                val versions=candidates.mapNotNull{row->
                    if(row.source==media.source && row.id==media.id)return@mapNotNull null
                    val candidate=runCatching{crypto.media(row)}.getOrNull() ?: return@mapNotNull null
                    if(!playableDetailSource(candidate,enabled.find{it.id==candidate.source}))return@mapNotNull null
                    val other=cache.read(metadataCacheKey(candidate,language))
                    val confidence=localVersionConfidence(media,candidate,record,other) ?: return@mapNotNull null
                    LocalStreamVersion(candidate,confidence)
                }.sortedWith(compareBy<LocalStreamVersion>{it.confidence.ordinal}.thenBy{it.media.source}.thenBy{it.media.id})
                val rows=if(media.kind==MediaKind.SERIES && source!=null)vm.dao.detailEpisodes(media.source,media.id) else emptyList()
                val episodes=rows.mapNotNull{runCatching{crypto.media(it)}.getOrNull()}.filter{it.url.isNotBlank()}
                val tracks=Store(context).readStreamTracks(listOf(media)+versions.map{it.media})
                LocalDetailResult(versions,episodes,tracks,candidates.size==100 || rows.size==200)
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){local=null;failed=true}
    }
    val versions=(listOf(current)+local?.versions.orEmpty()).filter{v->
        playableDetailSource(v.media,enabled.find{it.id==v.media.source})}
    val selected=versions.find{detailVersionKey(it.media)==selectedKey}
    val active=selected?.media
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(modifier=Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surface){
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick=onClose){Icon(Icons.Default.ArrowBack,"Terug")}
                    Text("Details",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    IconButton(onClick={vm.favorite(media)}){
                        Icon(if(media.id in vm.favorites)Icons.Default.Star else Icons.Default.StarBorder,
                            if(media.id in vm.favorites)"Favoriet verwijderen" else "Favoriet toevoegen")
                    }
                    Box{
                        IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,"Metadata-opties")}
                        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                            DropdownMenuItem(text={Text("Metadata zoeken, wijzigen of verwijderen")},onClick={
                                menu=false;manualOpened=true;edit=true
                            })
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
                        MetadataCardArtwork(media,source,visual,Modifier.width(90.dp).height(135.dp))
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                            val text=metadataCardText(media,record)
                            Text(text.title,style=MaterialTheme.typography.headlineSmall)
                            MetadataCardDetails(text)
                            record?.details?.runtime?.let{Text("$it min",style=MaterialTheme.typography.bodySmall)}
                            record?.details?.genres?.takeIf{it.isNotEmpty()}?.let{
                                Text(it.take(4).joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Text("Beschikbare streams",style=MaterialTheme.typography.titleMedium)
                    if(versions.isEmpty())Text("Geen actieve lokale stream beschikbaar.")
                    versions.forEach{v->
                        val m=v.media
                        val name=enabled.find{it.id==m.source}?.name ?: return@forEach
                        StreamVersionCard(v,name,selectedKey==detailVersionKey(m),local?.tracks?.get(streamTrackKey(m))){
                            selectedKey=detailVersionKey(m)
                        }
                    }
                    if(active==null && versions.isNotEmpty())Text("Kies een beschikbare versie.",style=MaterialTheme.typography.bodySmall)
                    if(local==null && !failed)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(failed)Text("Extra lokale versies konden niet worden geladen.",style=MaterialTheme.typography.bodySmall)
                    if(local?.truncated==true)Text("Lokale resultaten zijn begrensd; de lijst kan onvolledig zijn.",style=MaterialTheme.typography.bodySmall)
                    if(!edit && !manualOpened && source!=null)AutomaticMetadataPanel(media,language){manualOpened=true;edit=true}
                    val overview=record?.overview?.takeIf{it.isNotBlank()} ?: media.description.takeIf{it.isNotBlank()}
                    DetailSection("Samenvatting",initiallyOpen=true){
                        Text(overview ?: "Geen samenvatting beschikbaar.")
                    }
                    if(record?.details!=null)DetailSection("Film- en serie-informatie"){MetadataFacts(record.details)}
                    if(record?.details?.backdropBase64!=null)DetailSection("Artwork"){DetailsBackdrop(record.details.backdropBase64)}
                    record?.extended?.let{ExtendedMetadataSection(media,record,language,vm,onClose)}
                    local?.episodes?.takeIf{it.isNotEmpty()}?.let{episodes->
                        DetailSection("Lokaal geïmporteerde afleveringen"){
                            episodes.groupBy{it.season}.toSortedMap().forEach{(season,items)->
                                Text("Seizoen $season · "+items.size,style=MaterialTheme.typography.titleSmall)
                                items.forEach{episode->Text("E"+episode.episode+" · "+episode.displayTitle(),style=MaterialTheme.typography.bodySmall)}
                            }
                            Text("Kies de serieversie en open de normale seizoensnavigatie.",style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    record?.details?.episodes?.takeIf{it.isNotEmpty()}?.let{episodes->
                        DetailSection("Afleveringsinformatie uit metadata"){
                            Text("Geen bevestiging van lokale afspeelbaarheid.",style=MaterialTheme.typography.bodySmall)
                            episodes.sortedWith(compareBy<MetadataEpisode>{it.season}.thenBy{it.number}).forEach{e->
                                Text("S"+e.season+" E"+e.number+" · "+e.title,style=MaterialTheme.typography.titleSmall)
                                e.runtime?.let{Text("$it min",style=MaterialTheme.typography.bodySmall)}
                                if(e.overview.isNotBlank())Text(e.overview)
                            }
                        }
                    }
                    DetailSection("Technische informatie"){
                        Text("Originele providertitel: "+media.title,style=MaterialTheme.typography.bodySmall)
                        if(active!=null && active!=media)Text("Geselecteerde versie: "+active.title,style=MaterialTheme.typography.bodySmall)
                        Text("Taal uit metadata is niet hetzelfde als beschikbare audiotracks. Trackinformatie komt uitsluitend uit eerdere weergave van de betreffende stream.",style=MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                HorizontalDivider()
                // Outside the scroll container: available even during a slow lookup or long cast list.
                Column(Modifier.fillMaxWidth().padding(vertical=8.dp)){
                    active?.let{m->
                        Text((enabled.find{it.id==m.source}?.name ?: "")+
                            if(selected?.confidence==LocalVersionConfidence.POSSIBLE)" · Mogelijke match" else "",
                            style=MaterialTheme.typography.labelSmall)
                    }
                    Button(enabled=active!=null,onClick={active?.let{onClose();vm.play(it)}},modifier=Modifier.fillMaxWidth()){
                        Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(6.dp))
                        Text(if(active?.kind==MediaKind.SERIES)"Afleveringen openen"
                            else if(active!=null && (vm.positions[active.id] ?: 0L)>0L)"Verder kijken" else "Afspelen")
                    }
                }
            }
        }
    }
    if(edit)MetadataDialog(media){edit=false}
}
