package nl.streamcore

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A trailer request carries only the approved descriptive title, never a returned URL or ID. */
internal fun metadataTrailerIntent(q:MetadataQuery,trailer:MetadataTrailer):Intent{
    require(q.valid() && trailer.valid())
    return Intent(MetadataProtocol.TRAILER_ACTION)
        .putExtra("version",MetadataProtocol.VERSION).putExtra("title",q.title)
        .putExtra("kind",q.kind).putExtra("year",q.year ?: 0)
        .putExtra("language",q.language).putExtra("trailerTitle",trailer.title)
}
@Composable internal fun ExtendedMetadataPreview(e:MetadataExtended?){
    if(e==null)return
    val summary=buildList{
        if(e.cast.isNotEmpty())add("${e.cast.size} cast")
        if(e.crew.isNotEmpty())add("${e.crew.size} crew")
        if(e.companies.isNotEmpty())add(tr("{0} productiebedrijven",e.companies.size))
        if(e.related.isNotEmpty())add(tr("{0} gerelateerde titels",e.related.size))
        if(e.trailers.isNotEmpty())add("${e.trailers.size} trailers")
        if(e.identifiers.isNotEmpty())add(tr("{0} externe referenties",e.identifiers.size))
    }
    if(summary.isNotEmpty())Text(summary.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
}

@Composable internal fun ExtendedMetadataSection(media:Media,record:MetadataRecord,language:String,vm:MainModel,onClose:()->Unit){
    val e=record.extended ?: return
    val enabled=vm.sources.filter{it.enabled}
    val ids=enabled.map{it.id}
    var related by remember(record){mutableStateOf<MetadataRelated?>(null)}
    var matches by remember(record,related,ids){mutableStateOf<List<Media>?>(null)}
    var failed by remember(record,related,ids){mutableStateOf(false)}
    LaunchedEffect(related,ids,vm.counts){
        val selected=related ?: return@LaunchedEffect
        matches=null;failed=false
        try{
            matches=withContext(Dispatchers.IO){
                if(ids.isEmpty())emptyList()
                else vm.dao.detailCandidates(ids,selected.kind,mediaIdentity(selected.kind,selected.title,null,selected.year).key)
                    .mapNotNull{row->runCatching{vm.engine.crypto.media(row)}.getOrNull()}
                    .filter{m->
                        val year=m.identity().year
                        !(m.source==media.source && m.id==media.id) &&
                            (m.kind==MediaKind.SERIES || m.url.isNotBlank()) &&
                            (selected.year==null || year==null || selected.year==year)
                    }
            }
        }catch(ex:CancellationException){throw ex}
        catch(_:Exception){failed=true}
    }
    if(e.cast.isNotEmpty())DetailSection("Cast · "+e.cast.size){
        e.cast.forEach{Text(it.name+(if(it.role.isBlank())"" else " · "+it.role),style=MaterialTheme.typography.bodyMedium)}
    }
    if(e.crew.isNotEmpty())DetailSection("Crew · "+e.crew.size){
        e.crew.forEach{Text(it.name+if(it.role.isBlank())"" else " · "+it.role,style=MaterialTheme.typography.bodyMedium)}
    }
    if(e.companies.isNotEmpty())DetailSection(tr("Productiebedrijven")){
        Text(e.companies.joinToString(" · "))
    }
    if(e.identifiers.isNotEmpty())DetailSection(tr("Externe referenties")){
        Text(tr("{0} externe referenties lokaal opgeslagen.",e.identifiers.size),style=MaterialTheme.typography.bodySmall)
    }
    if(e.related.isNotEmpty())DetailSection(tr("Gerelateerde titels · ")+e.related.size){
        Text(tr("Zoek lokaal naar mogelijke versies; dit is geen bevestiging van beschikbaarheid."),style=MaterialTheme.typography.bodySmall)
        e.related.forEach{item->
            var localPoster by remember(item,ids){mutableStateOf<Media?>(null)}
            LaunchedEffect(item,ids,vm.counts){
                localPoster=try{withContext(Dispatchers.IO){
                    if(ids.isEmpty() || item.year==null)null else vm.dao.detailCandidates(ids,item.kind,mediaIdentity(item.kind,item.title,null,item.year).key)
                        .mapNotNull{runCatching{vm.engine.crypto.media(it)}.getOrNull()}
                        .firstOrNull{m->m.identity().year==item.year && !m.identity().conflict && enabled.any{src->src.id==m.source && playableDetailSource(m,src)}}
                }}catch(e:CancellationException){throw e}catch(_:Exception){null}
            }
            MatchSuggestionCard(recommended=false,onClick={related=item}){
                Row(Modifier.fillMaxWidth().heightIn(min=24.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                    localPoster?.let{m->MetadataCardArtwork(m,enabled.find{it.id==m.source},rememberMetadataVisual(m),Modifier.width(24.dp).height(36.dp))}
                    Text(item.title+(item.year?.let{" ($it)"} ?: "")+" · "+(if(item.kind=="MOVIE")tr("Film") else tr("Serie")),Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    related?.let{item->
        AlertDialog(onDismissRequest={related=null},title={Text(tr("Lokale resultaten · ")+item.title)},text={
            Column(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(tr("Maximaal 100 exacte titel-kandidaten. Controleer titel, jaar en bron zelf."),style=MaterialTheme.typography.bodySmall)
                when{
                    failed->Text(tr("Lokale zoekopdracht mislukt."))
                    matches==null->LinearProgressIndicator(Modifier.fillMaxWidth())
                    matches!!.isEmpty()->Text(tr("Geen lokale kandidaten gevonden."))
                    else->matches!!.forEach{m->
                        val name=enabled.find{it.id==m.source}?.name ?: return@forEach
                        val year=m.identity().year
                        Text(m.displayTitle()+" · "+(year?.toString() ?: tr("jaar onbekend"))+" · "+name)
                        TextButton(onClick={related=null;onClose();vm.play(m)}){
                            Text(if(m.kind==MediaKind.SERIES)tr("Afleveringen openen") else tr("Afspelen"))
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick={related=null}){Text(tr("Sluiten"))}})
    }
}
