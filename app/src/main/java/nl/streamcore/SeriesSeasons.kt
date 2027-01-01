package nl.streamcore

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Episode lists of a moment ago, only in memory: the page of a series and the page of its episodes ask the provider once. */
internal class EpisodeLists(private val clock:()->Long=SystemClock::elapsedRealtime){
    private class Entry(val source:Source,val locator:String,val at:Long,val list:List<Media>)
    private val entries=object:LinkedHashMap<String,Entry>(16,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Entry>)=size>24
    }
    /** A changed source, such as another password, makes its old addresses worthless. */
    @Synchronized fun get(source:Source,parent:Media):List<Media>? =entries[watchKey(parent)]
        ?.takeIf{it.source==source && it.locator==watchLocator(parent) && clock()-it.at in 0L until KEEP}?.list
    @Synchronized fun put(source:Source,parent:Media,list:List<Media>){if(list.isNotEmpty())entries[watchKey(parent)]=Entry(source,watchLocator(parent),clock(),list)}
    companion object{const val KEEP=5*60_000L}
}

/** One season on the page of a series. [here] is what the source in use has; [available] counts every source that was checked. */
internal data class SeasonRow(val number:Int?,val here:List<Media>,val released:Int?,val hereOfReleased:Int,val available:Int,val missing:List<Int>,
    val next:PlannedEpisode?,val elsewhere:PhysicalCatalogKey?){
    val key get()=number?.toString() ?: "unknown"
    val label get()=SeasonSection(number,here).label
    /** Only what opens from this row counts, so a tap never shows less than was promised. */
    val complete get()=released!=null && released>0 && hereOfReleased==released
}
/** What the source in use has, next to what was released according to the add-on, if that is known. */
internal fun seasonRows(episodes:List<Media>,plan:List<PlannedEpisode>,found:Map<EpisodeKey,List<PhysicalCatalogKey>>,today:LocalDate):List<SeasonRow>{
    val sections=seasonSections(episodes).associateBy{it.number}
    val own=episodes.mapNotNull{m->episodeNumber(m).let{n->if(n.season!=null && n.episode!=null)EpisodeKey(n.season,n.episode) else null}}.toSet()
    val status=seriesStatus(plan,found.keys+own,today).seasons.associateBy{it.season}
    val numbers=(sections.keys+status.keys).sortedWith(compareBy{when(it){null->Int.MAX_VALUE;0->Int.MAX_VALUE-1;else->it}})
    return numbers.map{n->
        val s=n?.let(status::get)
        val planned=plan.filter{it.key.season==n}.map{it.key}
        SeasonRow(n,sections[n]?.episodes.orEmpty(),s?.released,planned.count{it in own},s?.available ?: 0,s?.missing.orEmpty(),s?.upcoming?.firstOrNull(),
            found.filterKeys{it.season==n && it !in own}.values.flatten().groupingBy{it}.eachCount().maxByOrNull{it.value}?.key)
    }
}
internal fun seasonText(r:SeasonRow):String=when{
    r.here.isEmpty() && r.released==0->r.next?.date?.let{tr("Nog niet uit · {0}",shortDay(it))} ?: tr("Nog niet uit")
    r.here.isEmpty() && r.elsewhere!=null->tr("{0} van {1} bij een andere bron",r.available,r.released ?: r.available)
    r.here.isEmpty()->tr("Niet beschikbaar")
    r.complete->episodeCount(r.here.size)+" · "+tr("Compleet").lowercase(AppLanguage.locale)
    r.released==null || r.released==0->episodeCount(r.here.size)
    r.available>r.hereOfReleased->tr("{0} van {1} afleveringen · meer bij een andere bron",r.hereOfReleased,r.released)
    else->tr("{0} van {1} afleveringen",r.hereOfReleased,r.released)
}
internal fun episodeCount(n:Int)=if(n==1)tr("1 aflevering") else tr("{0} afleveringen",n)
internal fun seasonCount(n:Int)=if(n==1)tr("1 seizoen") else tr("{0} seizoenen",n)
/** Specials and episodes without a season do not make a season. */
internal fun seriesSize(seasons:Int,episodes:Int)=listOfNotNull(seasons.takeIf{it>0}?.let(::seasonCount),episodes.takeIf{it>0}?.let(::episodeCount)).joinToString(" · ")
internal fun seriesSize(episodes:List<Media>)=seriesSize(seasonSections(episodes).count{(it.number ?: 0)>0},episodes.size)
/** With many seasons, the one to go on with and what follows it. */
internal fun shownSeasons(rows:List<SeasonRow>,start:String?,all:Boolean):List<SeasonRow> =
    if(all || rows.size<=SEASONS_SHOWN)rows else rows.indexOfFirst{it.key==start}.coerceIn(0,rows.size-SEASONS_SHOWN).let{rows.subList(it,it+SEASONS_SHOWN)}
private const val SEASONS_SHOWN=6

/** The seasons of one title, without a choice of source. [parent] is the version that gave them. */
@Stable internal class SeriesEpisodes(first:Media){
    var parent by mutableStateOf(first)
    var list by mutableStateOf<List<Media>>(emptyList())
    var reading by mutableStateOf(true)
    /** No source answered, which is not the same as a series without episodes. */
    var failed by mutableStateOf(false)
    var retry by mutableIntStateOf(0)
}
/** Reads the version that was opened and, only when that one has nothing, the next certain one. Asking for episodes is no playback, so it never waits for a free connection. */
@Composable internal fun rememberSeriesEpisodes(series:Media,others:List<Media>,ready:Boolean,vm:MainModel,visible:Boolean):SeriesEpisodes{
    val state=remember(series.source,series.id){SeriesEpisodes(series)}
    val latest by rememberUpdatedState(others)
    val settled by rememberUpdatedState(ready)
    val paused by PriorityExecution.paused.collectAsState()
    val stopped by ProcessTrace.executionPaused.collectAsState()
    LaunchedEffect(state,visible,state.retry,0 in paused,stopped){
        if(!visible || series.kind!=MediaKind.SERIES)return@LaunchedEffect
        // Written where the screen is drawn: a change from another thread in the middle of a first drawing can go unnoticed.
        withContext(Dispatchers.Main.immediate){
            state.reading=state.list.isEmpty()
            var unanswered=false
            suspend fun read(m:Media):Boolean{
                val list=try{vm.episodesOf(m)}catch(e:CancellationException){throw e}catch(_:Exception){null}
                if(list==null)unanswered=true
                if(list.isNullOrEmpty())return false
                state.parent=m;state.list=list
                return true
            }
            if(!read(state.parent)){
                snapshotFlow{settled}.first{it}
                for(m in latest.filterNot{it.source==state.parent.source && it.id==state.parent.id}.take(4))if(read(m))break
            }
            state.failed=unanswered && state.list.isEmpty();state.reading=false
        }
    }
    return state
}

/** Seasons first: how many there are, what is missing and what was seen. A tap opens the episodes of that season. */
@Composable internal fun SeriesSeasonsSection(series:Media,state:SeriesEpisodes,record:MetadataRecord?,vm:MainModel,open:(Media,String?)->Unit){
    val ref=rememberSeriesRef(series,record?.externalId)
    val view=if(ref==null)null else key(ref){rememberSeriesView(ref,vm,automatic=true)}
    val rows=remember(state.list,view){seasonRows(state.list,view?.plan?.takeIf{it.row.fetchedAt>0}?.episodes.orEmpty(),view?.stock?.found.orEmpty(),LocalDate.now())}
    val start=vm.startEpisode(state.parent,state.list)?.let{m->startSeason(seasonSections(state.list),m)?.key}
    var all by rememberSaveable(series.source,series.id){mutableStateOf(false)}
    Column(Modifier.fillMaxWidth().helpTopic("details.seasons").testTag("series-seasons"),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(tr("Seizoenen"),Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium)
        when{
            rows.isNotEmpty()->{
                shownSeasons(rows,start,all).forEach{r->key(r.key){SeasonLine(r,vm.seasonProgress(state.parent,r.here),r.key==start){
                    val other=r.elsewhere?.takeIf{r.here.isEmpty()}?.let{k->view?.links?.firstOrNull{it.source==k.source && it.id==k.id}}
                    open(other ?: state.parent,r.key)
                }}}
                if(!all && rows.size>SEASONS_SHOWN)TextButton(onClick={all=true}){Text(tr("Alle {0} seizoenen tonen",rows.size))}
            }
            state.reading->Column(Modifier.fillMaxWidth().testTag("seasons-loading").semantics(mergeDescendants=true){contentDescription=tr("Seizoenen laden…")},verticalArrangement=Arrangement.spacedBy(8.dp)){
                repeat(3){Surface(Modifier.fillMaxWidth().height(60.dp),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.5f)){
                    Column(Modifier.padding(horizontal=14.dp),verticalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterVertically)){PlaceholderBar(.35f);PlaceholderBar(.55f,8.dp)}
                }}
            }
            else->Row(verticalAlignment=Alignment.CenterVertically){
                Text(if(!PriorityExecution.enabled(0))tr("Ophalen staat op pauze.") else if(state.failed)tr("Je bron gaf geen antwoord.") else tr("Geen afleveringen beschikbaar"),Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick={state.retry++}){Text(tr("Opnieuw proberen"))}
            }
        }
        SeriesCompleteness(series,vm,record?.externalId)
    }
}
@Composable private fun SeasonLine(r:SeasonRow,progress:SeriesSummary?,current:Boolean,open:()->Unit){
    val enabled=r.here.isNotEmpty() || r.elsewhere!=null
    Surface(Modifier.fillMaxWidth().testTag("season-${r.key}"),shape=MaterialTheme.shapes.medium,
        color=if(current)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha=if(enabled)1f else .5f)){
        Row(Modifier.fillMaxWidth().clickable(enabled=enabled,onClickLabel=tr("Afleveringen openen"),onClick=open).heightIn(min=60.dp).padding(horizontal=14.dp,vertical=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(r.label,style=MaterialTheme.typography.titleSmall)
                Text(seasonText(r),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(r.here.isNotEmpty() && r.missing.isNotEmpty())Text(tr("Ontbreekt: ")+episodeRanges(r.missing),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                progress?.takeIf{it.seen+it.started+it.fresh>0}?.let{SeriesProgressLabel(it)}
            }
            if(r.complete)Icon(Icons.Default.CheckCircle,null,Modifier.size(18.dp),tint=AvailableGreen)
            if(enabled)Icon(Icons.Default.ChevronRight,null)
        }
    }
}
