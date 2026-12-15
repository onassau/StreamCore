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

private data class LocalDetailResult(val versions:List<Media>,val episodes:List<Media>,val truncated:Boolean)

/** A title query only discovers candidates; a second user-approved, matching opaque identity
 * is required before listing another local provider version. No remote availability claims. */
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
    var local by remember(media.source,media.id,record,language,ids){mutableStateOf<LocalDetailResult?>(null)}
    var failed by remember(media.source,media.id,record,language,ids){mutableStateOf(false)}
    LaunchedEffect(media,record,language,ids,vm.counts){
        local=null
        failed=false
        try{
            local=withContext(Dispatchers.IO){
                val crypto=vm.engine.crypto
                val cache=MetadataCache(MetadataCacheDb.get(context),crypto)
                val candidates=if(record!=null && ids.isNotEmpty()){
                    vm.dao.detailCandidates(ids,media.kind.name,media.identity().key)
                }else emptyList()
                val versions=candidates.mapNotNull{row->
                    if(row.source==media.source && row.id==media.id)return@mapNotNull null
                    val candidate=runCatching{crypto.media(row)}.getOrNull() ?: return@mapNotNull null
                    if(candidate.kind==MediaKind.MOVIE && candidate.url.isBlank())return@mapNotNull null
                    val other=cache.read(metadataCacheKey(candidate,language))
                    candidate.takeIf{record!=null && other!=null && sameApprovedIdentity(record,other)}
                }
                val rows=if(media.kind==MediaKind.SERIES && source!=null)vm.dao.detailEpisodes(media.source,media.id) else emptyList()
                val episodes=rows.mapNotNull{runCatching{crypto.media(it)}.getOrNull()}.filter{it.url.isNotBlank()}
                LocalDetailResult(versions,episodes,candidates.size==100 || rows.size==200)
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){failed=true}
    }
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(modifier=Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surface){
            Column(Modifier.fillMaxSize().padding(16.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick=onClose){Icon(Icons.Default.ArrowBack,"Terug")}
                    Text("Details",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    IconButton(onClick={vm.favorite(media)}){
                        Icon(if(media.id in vm.favorites)Icons.Default.Star else Icons.Default.StarBorder,
                            if(media.id in vm.favorites)"Favoriet verwijderen" else "Favoriet toevoegen")
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement=Arrangement.spacedBy(12.dp)){
                    if(source!=null)Button(onClick={onClose();vm.play(media)},modifier=Modifier.fillMaxWidth()){
                        Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(6.dp))
                        Text(if(media.kind==MediaKind.SERIES)"Afleveringen openen" else if((vm.positions[media.id] ?: 0L)>0L)"Verder kijken" else "Afspelen")
                    }
                    DetailsBackdrop(record?.details?.backdropBase64)
                    Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
                        MetadataCardArtwork(media,source,visual,Modifier.width(100.dp).height(150.dp))
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                            val text=metadataCardText(media,record)
                            Text(text.title,style=MaterialTheme.typography.headlineSmall)
                            MetadataCardDetails(text)
                            MetadataFacts(record?.details)
                        }
                    }
                    if(!edit && !manualOpened && source!=null)AutomaticMetadataPanel(media,language){manualOpened=true;edit=true}
                    val overview=record?.overview?.takeIf{it.isNotBlank()} ?: media.description.takeIf{it.isNotBlank()}
                    if(overview!=null){Text("Samenvatting",style=MaterialTheme.typography.titleMedium);Text(overview)}
                    else Text("Geen samenvatting beschikbaar.",style=MaterialTheme.typography.bodySmall)
                    record?.extended?.let{ExtendedMetadataSection(media,record,language,vm,onClose)}
                    OutlinedButton(onClick={manualOpened=true;edit=true}){Text("Metadata zoeken of wijzigen")}
                    HorizontalDivider()
                    Text("Beschikbaar in mijn catalogus",style=MaterialTheme.typography.titleMedium)
                    if(source!=null){
                        Text(source.name+" · "+media.group.ifBlank{"Huidige versie"})
                        Button(onClick={onClose();vm.play(media)}){
                            Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(6.dp))
                            Text(if(media.kind==MediaKind.SERIES)"Seizoenen en afleveringen openen" else if((vm.positions[media.id] ?: 0L)>0L)"Verder kijken" else "Afspelen")
                        }
                    }else Text("Deze bron is niet actief.")
                    if(local==null && !failed)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(failed)Text("Lokale versies konden niet worden geladen.")
                    local?.let{result->
                        result.versions.forEach{version->
                            val name=enabled.find{it.id==version.source}?.name ?: return@forEach
                            OutlinedButton(onClick={onClose();vm.play(version)}){
                                Text(name+" · "+version.displayTitle())
                            }
                        }
                        if(result.versions.isEmpty())Text("Geen extra lokaal bevestigde versies gevonden.",style=MaterialTheme.typography.bodySmall)
                        Text("Extra versies vereisen een reeds goedgekeurde match. Een lege lijst sluit andere versies niet uit.",style=MaterialTheme.typography.bodySmall)
                        if(media.kind==MediaKind.SERIES && result.episodes.isNotEmpty()){
                            Text("Lokaal geïmporteerde afleveringen",style=MaterialTheme.typography.titleMedium)
                            result.episodes.groupBy{it.season}.toSortedMap().forEach{(season,episodes)->
                                Text("Seizoen $season · "+episodes.size+" in deze lijst",style=MaterialTheme.typography.titleSmall)
                                episodes.forEach{episode->
                                    Text("E"+episode.episode+" · "+episode.displayTitle(),style=MaterialTheme.typography.bodySmall)
                                }
                            }
                            Text("Gebruik de afspeelknop hierboven om de normale seizoensnavigatie te openen.",style=MaterialTheme.typography.bodySmall)
                        }
                        if(result.truncated)Text("Lokale zoekresultaten zijn begrensd; de lijst is mogelijk onvolledig.",style=MaterialTheme.typography.bodySmall)
                    }
                    record?.details?.episodes?.takeIf{it.isNotEmpty()}?.let{episodes->
                        HorizontalDivider()
                        Text("Afleveringsinformatie uit metadata",style=MaterialTheme.typography.titleMedium)
                        Text("Deze informatie zegt niets over afspeelbaarheid in jouw catalogus.",style=MaterialTheme.typography.bodySmall)
                        episodes.sortedWith(compareBy<MetadataEpisode>{it.season}.thenBy{it.number}).forEach{e->
                            Text("S"+e.season+" E"+e.number+" · "+e.title,style=MaterialTheme.typography.titleSmall)
                            e.runtime?.let{Text("$it min",style=MaterialTheme.typography.bodySmall)}
                            if(e.overview.isNotBlank())Text(e.overview,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    var rawTitleVisible by remember(media.source,media.id){mutableStateOf(false)}
                    TextButton(onClick={rawTitleVisible=!rawTitleVisible}){Text(if(rawTitleVisible)"Originele titel verbergen" else "Originele providertitel")}
                    if(rawTitleVisible)Text(media.title,style=MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
    if(edit)MetadataDialog(media){edit=false}
}
