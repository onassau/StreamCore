package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException

@Composable internal fun WatchHistoryDialog(vm:MainModel,close:()->Unit){
    var mode by rememberSaveable{mutableIntStateOf(0)}
    var confirm by remember{mutableStateOf<WatchProgress?>(null)}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var alive by remember{mutableStateOf(true)}
    DisposableEffect(Unit){onDispose{alive=false}}
    fun stillHere()=alive && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    val generations by remember(vm.dao){vm.dao.identityGenerations()}.collectAsState(initial=emptyList())
    val entries by key(vm.watchProgress,vm.sources,generations){produceState<List<WatchProgress>?>(null){
        value=try{vm.visibleHistory(vm.watchProgress.values.toList())}catch(e:CancellationException){throw e}catch(_:Exception){emptyList()}
    }}
    val filtered=entries.orEmpty().filter{
        when(mode){1->it.seen;2->!it.seen;else->it.recorded}
    }.sortedByDescending{if(mode==0)it.lastPlayed else it.revision}
    AlertDialog(onDismissRequest=close,title={Text(tr("Kijkgeschiedenis"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                listOf(tr("Recent"),tr("Bekeken"),tr("Onbekeken")).forEachIndexed{i,label->
                    FilterChip(selected=mode==i,onClick={mode=i},label={Text(label)})
                }
            }
            if(entries==null)LinearProgressIndicator(Modifier.fillMaxWidth())
            else if(filtered.isEmpty())Text(tr("Geen kijkitems in deze selectie."))
            else LazyColumn(Modifier.heightIn(max=450.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                items(filtered,key={watchKey(it.source,it.id)}){entry->
                    Card(Modifier.fillMaxWidth()){
                        Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                            Text(entry.title,style=MaterialTheme.typography.titleMedium)
                            if(entry.kind==MediaKind.EPISODE)Text("S${entry.season} · A${entry.episode}")
                            Text(if(entry.seen)tr("Bekeken") else tr("Onbekeken"),style=MaterialTheme.typography.labelMedium)
                            if(entry.recorded)Text(java.time.Instant.ofEpochMilli(entry.lastPlayed).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm")),style=MaterialTheme.typography.bodySmall)
                            if(vm.continuityEnabled)DetailWatchProgress(entry.position,entry.fraction(),entry.duration)
                            TextButton(onClick={vm.openWatchProgress(entry,false,::stillHere)},enabled=!vm.busy){Text(tr("Afspelen"))}
                            TextButton(onClick={vm.editHistory(entry,if(entry.seen)WatchEdit.UNSEEN else WatchEdit.SEEN)}){
                                Text(if(entry.seen)tr("Markeer onbekeken") else tr("Markeer bekeken"))
                            }
                            TextButton(onClick={confirm=entry}){Text(tr("Verwijder uit geschiedenis"))}
                        }
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick=close){Text(tr("Sluiten"))}})
    confirm?.let{entry->
        AlertDialog(onDismissRequest={confirm=null},title={Text(tr("Kijkgegevens verwijderen?"))},
            text={Text(tr("De kijkstatus en afspeelpositie voor deze fysieke stream worden gewist."))},
            confirmButton={TextButton(onClick={vm.editHistory(entry,WatchEdit.REMOVE);confirm=null}){Text(tr("Verwijderen"))}},
            dismissButton={TextButton(onClick={confirm=null}){Text(tr("Annuleren"))}})
    }
}
