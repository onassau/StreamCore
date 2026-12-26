package nl.streamcore

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*

/** Only physical streams actually exposed in the open detail, never a title-wide background sweep. */
@Composable internal fun rememberMkvDetailInspection(candidates:List<Media>,vm:MainModel,visible:Boolean,onSaved:()->Unit={}):String{
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val prefs=remember(context,revision){MetadataPreferences(context)}
    val enabled=prefs.inspection()
    val manual=prefs.manualHeaderKiB()
    val paused by PriorityExecution.paused.collectAsState()
    val globalPause by ProcessTrace.executionPaused.collectAsState()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val sources=vm.sources.filter{it.enabled}
    val eligible=remember(candidates,sources){candidates.distinctBy(::streamTrackKey).filter{mkvEligible(it,sources.find{s->s.id==it.source})}}
    var status by remember(eligible){mutableStateOf(tr("Niet onderzocht"))}
    val updatedOnSaved by rememberUpdatedState(onSaved)
    LaunchedEffect(eligible,sources,visible,enabled,manual,vm.playing,vm.busy,0 in paused,globalPause,lifecycle){
        if(!visible || !enabled || vm.playing!=null || vm.busy || 0 in paused || globalPause)return@LaunchedEffect
        if(eligible.isEmpty()){status=tr("Geen geschikte MKV-stream");return@LaunchedEffect}
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            val store=Store(context)
            val cached=withContext(Dispatchers.IO){store.readStreamTracks(eligible)}
            var done=cached.size
            for(m in eligible){
                ensureActive()
                if(streamTrackKey(m) in cached)continue
                if(vm.playing!=null || vm.busy || !PriorityExecution.enabled(0))break
                val source=sources.find{it.id==m.source} ?: continue
                if(accountBlock(vm.snapshots[source.id]?.account,System.currentTimeMillis())!=null){status=tr("Providerconnectie niet beschikbaar · {0}/{1}",done,eligible.size);continue}
                if(withContext(Dispatchers.IO){store.readStreamTracks(listOf(m)).isNotEmpty()}){done++;continue}
                status=tr("MKV-header uitlezen · {0}/{1}",done,eligible.size)
                val result=PriorityExecution.run(0){ProcessTrace.run(ProcessTrace.media(m,"P0",prefs.language()).copy(key=streamTrackKey(m)),tr("MKV-header inspecteren"),
                    {r->(if(r.tracks!=null)TraceResult.SUCCESS else TraceResult.FAILED) to r.reason}){
                    MkvInspection.inspect(m,source,manual,prefs.learnedHeaderKiB())
                }}
                val tracks=result?.tracks
                if(tracks!=null && result!=null){
                    withContext(Dispatchers.IO){if(store.readStreamTracks(listOf(m)).isEmpty())store.saveStreamTracks(m,tracks)}
                    prefs.recordHeaderBytes(result.requiredBytes)
                    done++;updatedOnSaved()
                }else if(result==null)break
                else status=result.reason+" · $done/${eligible.size}"
                delay(500)
            }
            status=tr("Trackinformatie beschikbaar · {0}/{1}",done,eligible.size)+if(done<eligible.size)tr(" · overige onbekend") else ""
        }
    }
    return status
}
