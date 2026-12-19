package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable internal fun ContinueWatchingDialog(vm:MainModel,close:()->Unit){
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var alive by remember{mutableStateOf(true)}
    DisposableEffect(Unit){onDispose{alive=false}}
    fun stillHere()=alive && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    var legacy by remember{mutableStateOf<List<Media>>(emptyList())}
    LaunchedEffect(vm.watchProgress,vm.sources,vm.counts){
        legacy=try{vm.legacyContinueRows()}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){emptyList()}
    }
    val entries=vm.watchProgress.values.filter{it.resume()>0}
        .sortedByDescending{it.lastPlayed}
    AlertDialog(onDismissRequest=close,title={Text("Verder kijken")},
        text={
            if(entries.isEmpty() && legacy.isEmpty())Text("Nog geen onafgeronde afspeelposities.")
            else LazyColumn(Modifier.heightIn(max=480.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                items(entries,key={watchKey(it.source,it.id)}){entry->
                    Card(Modifier.fillMaxWidth()){
                        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                            Text(entry.title,style=MaterialTheme.typography.titleMedium)
                            if(entry.kind==MediaKind.EPISODE)Text("S${entry.season} · A${entry.episode}")
                            Text(playbackClock(entry.position)+(entry.duration?.let{" / "+playbackClock(it)} ?: " · duur onbekend"))
                            entry.fraction()?.let{fraction->LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth())}
                            val enabled=vm.sources.any{it.enabled && it.id==entry.source} && !vm.busy
                            if(!enabled)Text("Bron niet beschikbaar",style=MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                TextButton(onClick={vm.openWatchProgress(entry,false,::stillHere)},enabled=enabled){Text("Hervatten")}
                                TextButton(onClick={vm.openWatchProgress(entry,true,::stillHere)},enabled=enabled){Text("Opnieuw")}
                            }
                        }
                    }
                }
                if(legacy.isNotEmpty())item{Text("Eerdere afspeelposities · datum onbekend",style=MaterialTheme.typography.labelMedium)}
                items(legacy,key={"legacy:"+watchKey(it)}){m->
                    Card(Modifier.fillMaxWidth()){
                        Column(Modifier.padding(12.dp)){
                            Text(m.displayTitle(),style=MaterialTheme.typography.titleMedium)
                            Text(playbackClock(vm.resumePosition(m)))
                            Row{
                                TextButton(onClick={vm.openLegacyProgress(m,false,::stillHere)},enabled=!vm.busy){Text("Hervatten")}
                                TextButton(onClick={vm.openLegacyProgress(m,true,::stillHere)},enabled=!vm.busy){Text("Opnieuw")}
                            }
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick=close){Text("Sluiten")}})
}
