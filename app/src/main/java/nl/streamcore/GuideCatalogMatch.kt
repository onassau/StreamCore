package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A programme that also stands in the user's own catalog. Only when [certain] do title and year, or title and episode, agree. */
internal data class GuideMatch(val media:Media,val certain:Boolean)
/** A known year needs less proof from the length: a channel may cut a film, or show it in two parts. */
private const val FILM_MINUTES=60
private const val DATED_FILM_MINUTES=40
/** The key under which a film or series with the title of this programme stands in the catalog. */
internal fun guideTitleKey(p:VisibleProgramme):String=mediaIdentity("MOVIE",p.title,null).key

/**
 * Looks only at what the guide and the catalog say themselves; no service is asked anything.
 * A film needs the length of a film and may not contradict the year. A numbered or named episode is never a film.
 */
internal fun guideMatch(p:VisibleProgramme,details:ProgrammeDetails,candidates:List<Media>):GuideMatch?{
    val key=guideTitleKey(p);if(key.isBlank())return null
    val same=candidates.filter{it.identity().key==key}
    val episode=details.episodes.isNotEmpty() || details.subTitle.isNotBlank()
    val minutes=(p.end-p.start)/60_000L
    if(!episode && minutes>=DATED_FILM_MINUTES){
        val year=Regex("^\\d{4}").find(details.date)?.value?.toIntOrNull() ?: mediaIdentity("MOVIE",p.title,null).year
        val films=same.filter{it.kind==MediaKind.MOVIE}
        // Guides often name the year of the premiere in another country.
        val near=films.filter{f->year!=null && f.identity().year?.let{kotlin.math.abs(it-year)<=1}==true}.sortedBy{f->kotlin.math.abs(f.identity().year!!-year!!)}
        near.firstOrNull()?.let{return GuideMatch(it,true)}
        if(minutes>=FILM_MINUTES)films.firstOrNull{year==null || it.identity().year==null}?.let{return GuideMatch(it,false)}
    }
    return same.firstOrNull{it.kind==MediaKind.SERIES}?.let{GuideMatch(it,episode)}
}
/** Reads the catalog once for all these programmes, and opens only the details of those with a known title. */
internal suspend fun MainModel.guideMatches(programmes:List<VisibleProgramme>):Map<String,GuideMatch> =withContext(Dispatchers.IO){
    val enabled=sources.filter{it.enabled}
    val titles=programmes.map(::guideTitleKey).filter{it.isNotBlank()}.distinct()
    if(enabled.isEmpty() || titles.isEmpty())return@withContext emptyMap()
    val found=titles.chunked(300).flatMap{dao.titlesInCatalog(enabled.map{s->s.id},it)}
        .mapNotNull{runCatching{engine.crypto.media(it)}.getOrNull()}.filter{m->playableDetailSource(m,enabled.find{it.id==m.source})}.groupBy{it.identity().key}
    programmes.mapNotNull{p->
        val own=found[guideTitleKey(p)] ?: return@mapNotNull null
        guideMatch(p,runCatching{engine.crypto.programme(p)}.getOrDefault(ProgrammeDetails()),own)?.let{p.id to it}
    }.toMap()
}
@Composable internal fun rememberGuideMatches(vm:MainModel,programmes:List<VisibleProgramme>?):Map<String,GuideMatch>{
    val matches=remember{mutableStateOf<Map<String,GuideMatch>>(emptyMap())}
    // A finished import can bring the film in or take it away.
    LaunchedEffect(programmes,vm.sources,vm.importing){
        if(!programmes.isNullOrEmpty())matches.value=try{vm.guideMatches(programmes)}catch(e:CancellationException){throw e}catch(_:Exception){emptyMap()}
    }
    return matches.value
}

/** Live is halfway; the own catalog always starts at the beginning. */
@Composable internal fun GuideOwnTitle(match:GuideMatch,picture:@Composable (Modifier)->Unit,play:()->Unit,details:()->Unit){
    val m=match.media;val film=m.kind==MediaKind.MOVIE
    Card(Modifier.fillMaxWidth().testTag("guide-own"),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClickLabel=tr("Details"),onClick=details),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                picture(Modifier.size(52.dp,78.dp))
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Text(if(match.certain)tr("In je catalogus") else tr("Mogelijk in je catalogus"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                    Text(m.displayTitle(),style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(listOfNotNull(if(film)tr("Film") else tr("Serie"),m.identity().year?.toString()).joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.KeyboardArrowRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick=play,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){
                Icon(if(film)Icons.Default.Replay else Icons.Default.VideoLibrary,null);Spacer(Modifier.width(8.dp))
                Text(if(film)tr("Kijk vanaf het begin") else tr("Bekijk de afleveringen"),maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
    }
}
