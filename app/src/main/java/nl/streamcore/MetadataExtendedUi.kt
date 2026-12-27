package nl.streamcore

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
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

/** What the catalog has of one suggested title. Only the same title, kind and year counts as found; an unknown year stays possible. */
internal data class RelatedMatch(val media:Media?,val state:Availability)
/** [years] holds years that accepted metadata adds for streams without one of their own. */
internal fun relatedMatch(item:MetadataRelated,candidates:List<Media>,years:Map<PhysicalCatalogKey,Int> = emptyMap()):RelatedMatch{
    val known=candidates.filter{it.kind.name==item.kind && !it.identity().conflict}.map{it to (it.identity().year ?: years[PhysicalCatalogKey(it.source,it.id)])}
    if(item.year!=null)known.firstOrNull{it.second==item.year}?.let{return RelatedMatch(it.first,Availability.AVAILABLE)}
    return known.firstOrNull{item.year==null || it.second==null}?.let{RelatedMatch(it.first,Availability.POSSIBLE)} ?: RelatedMatch(null,Availability.MISSING)
}
private suspend fun findRelated(context:Context,vm:MainModel,current:Media,item:MetadataRelated,sources:List<Source>,language:String):RelatedMatch{
    val rows=if(sources.isEmpty())emptyList() else vm.dao.detailCandidates(sources.map{it.id},item.kind,mediaIdentity(item.kind,item.title,null,item.year).key)
    val candidates=rows.mapNotNull{runCatching{vm.engine.crypto.media(it)}.getOrNull()}
        .filter{m->!(m.source==current.source && m.id==current.id) && playableDetailSource(m,sources.find{it.id==m.source})}
    val first=relatedMatch(item,candidates)
    if(first.state!=Availability.POSSIBLE || item.year==null)return first
    val years=candidates.filter{it.identity().year==null}.take(8).mapNotNull{m->acceptedMetadata(context,m,language)?.year?.let{PhysicalCatalogKey(m.source,m.id) to it}}.toMap()
    return relatedMatch(item,candidates,years)
}
/** A suggestion looks the same with and without artwork. Found: play or open its details. Otherwise: search for it. */
@Composable private fun RelatedTitleRow(item:MetadataRelated,found:RelatedMatch?,source:Source?,play:(Media)->Unit,open:(Media)->Unit,search:()->Unit){
    val media=found?.media?.takeIf{found.state==Availability.AVAILABLE}
    val shown=media ?: remember(item){Media("related:"+item.title,"",item.title,if(item.kind=="SERIES")MediaKind.SERIES else MediaKind.MOVIE,providerYear=item.year)}
    MatchSuggestionCard(recommended=false,enabled=found!=null,onClick={if(media!=null)open(media) else search()}){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
            // Without artwork this is the placeholder of the catalog, in the same place and size.
            MetadataCardArtwork(shown,source.takeIf{media!=null},if(media!=null)rememberMetadataVisual(shown) else null,Modifier.width(38.dp).height(57.dp),ContentScale.Crop)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                Text(item.title,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(listOfNotNull(item.year?.toString(),if(item.kind=="MOVIE")tr("Film") else tr("Serie")).joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(found!=null && media==null)AvailabilityBadge(found.state,filled=false)
            }
            when{
                media!=null->Row{
                    IconButton(onClick={play(media)},modifier=Modifier.testTag("related-play")){Icon(Icons.Default.PlayArrow,if(media.kind==MediaKind.SERIES)tr("Afleveringen openen") else tr("Afspelen"),tint=MaterialTheme.colorScheme.primary)}
                    IconButton(onClick={open(media)},modifier=Modifier.testTag("related-details")){Icon(Icons.Default.Info,tr("Details van {0}",item.title))}
                }
                found!=null->IconButton(onClick=search,modifier=Modifier.testTag("related-search")){Icon(Icons.Default.Search,tr("Zoeken naar {0}",item.title))}
            }
        }
    }
}

@Composable internal fun ExtendedMetadataSection(media:Media,record:MetadataRecord,language:String,vm:MainModel,openMedia:(Media)->Unit){
    val e=record.extended ?: return
    val context=LocalContext.current.applicationContext
    val enabled=vm.sources.filter{it.enabled}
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
        Text(tr("Een vergrootglas betekent: niet of niet zeker in je catalogus. Tik erop om te zoeken."),style=MaterialTheme.typography.bodySmall)
        e.related.forEach{item->
            var found by remember(item,enabled){mutableStateOf<RelatedMatch?>(null)}
            LaunchedEffect(item,enabled,vm.counts,language){
                found=try{withContext(Dispatchers.IO){findRelated(context,vm,media,item,enabled,language)}}
                    catch(ex:CancellationException){throw ex}catch(_:Exception){RelatedMatch(null,Availability.MISSING)}
            }
            RelatedTitleRow(item,found,enabled.find{it.id==found?.media?.source},{vm.play(it)},openMedia){vm.searchTitle(item.title,kind=if(item.kind=="SERIES")MediaKind.SERIES else MediaKind.MOVIE)}
        }
    }
}
