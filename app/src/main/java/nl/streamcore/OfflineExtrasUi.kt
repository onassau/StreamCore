package nl.streamcore

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Titles that wait for an answer about their sound. [better]: another version that has it. */
internal data class OfflineSound(val list:List<Media>,val series:Media?,val picture:ImageBitmap?,val wish:String,val answered:Boolean=false,val better:Media?=null){var job:Job?=null}

@Composable internal fun AheadMenuItem(series:Media,vm:MainModel,close:()->Unit){
    val rules by OfflineAhead.state.collectAsState()
    if(!vm.canManageSources)return
    val on=rules.orEmpty().any{it.same(series)}
    DropdownMenuItem(text={Text(tr("Altijd drie afleveringen vooruit"))},leadingIcon={Icon(Icons.Default.PlaylistPlay,null)},trailingIcon={if(on)Icon(Icons.Default.Check,tr("Aan"))},modifier=Modifier.testTag("offline-ahead"),onClick={close();vm.offlineAhead=series})
}
/** In the sheet of a stored series, only when it is on. */
@Composable internal fun AheadLine(series:Media,vm:MainModel){
    val rules by OfflineAhead.state.collectAsState();val rule=rules.orEmpty().firstOrNull{it.same(series)} ?: return
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(enabled=vm.canManageSources){vm.offlineAhead=series}.heightIn(min=40.dp).testTag("offline-ahead-line").helpTopic("library.ahead"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Icon(Icons.Default.PlaylistPlay,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.primary)
        Text(if(rule.clear)tr("Blijft drie afleveringen vooruit, bekeken gaat eraf") else tr("Blijft drie afleveringen vooruit"),style=MaterialTheme.typography.bodySmall)
    }
}
@Composable internal fun AheadDialog(series:Media,vm:MainModel,close:()->Unit){
    val context=LocalContext.current.applicationContext;val scope=rememberCoroutineScope()
    val rule=OfflineAhead.state.collectAsState().value.orEmpty().firstOrNull{it.same(series)}
    var clear by remember{mutableStateOf(rule?.clear ?: false)}
    AlertDialog(onDismissRequest=close,title={Text(tr("Altijd drie afleveringen vooruit"))},text={Column(Modifier.testTag("ahead-dialog"),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text(tr("Van {0} staan steeds de volgende drie afleveringen klaar. Heb je er een gekeken, dan komt de volgende erbij zodra er wifi is, ook in een hotel.",series.displayTitle()))
        Row(Modifier.fillMaxWidth().toggleable(clear,role=Role.Switch){clear=it}.testTag("ahead-clear"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("Bekeken afleveringen van dit toestel halen"),Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium);Switch(clear,null)
        }
        if(!vm.historyEnabled && !vm.continuityEnabled)Text(tr("Zet kijkposities onthouden aan. Anders weet StreamCore niet waar je bent."),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
    }},confirmButton={TextButton(onClick={close();if(rule==null || rule.clear!=clear)vm.keepAhead(series,clear)},modifier=Modifier.testTag("ahead-on")){Text(if(rule==null)tr("Aanzetten") else tr("Bewaren"))}},
        dismissButton={if(rule==null)TextButton(onClick=close){Text(tr("Annuleren"))} else TextButton(onClick={vm.offlineOrder{OfflineAhead.stop(context,series.source,series.id)};close()},modifier=Modifier.testTag("ahead-off")){Text(tr("Uitzetten"))}})
}
/** The chosen version lacks the wished sound. Nothing is decided for the user, and nothing is asked when it is not known. */
@Composable internal fun SoundDialog(ask:OfflineSound,vm:MainModel){
    val name=languageName(ask.wish);val first=ask.list.first();val source=ask.better?.let{b->vm.sources.find{it.id==b.source}?.name}
    AlertDialog(onDismissRequest={vm.offlineSoundDone(null)},title={Text(when{!ask.answered->tr("Geluid controleren…");ask.better!=null->tr("Er is een versie in het {0}",name);else->tr("Geen geluid in het {0}",name)})},
        text={Column(Modifier.testTag("sound-dialog"),verticalArrangement=Arrangement.spacedBy(12.dp)){when{
            !ask.answered->{Text(tr("StreamCore zoekt een versie in het {0}.",name));LinearProgressIndicator(Modifier.fillMaxWidth())}
            ask.better!=null->{Text(tr("De versie die je koos heeft dat geluid niet. Deze wel:"));Text(listOfNotNull(ask.better.title,source).joinToString(" · "),style=MaterialTheme.typography.titleSmall)}
            ask.series!=null->Text(tr("{0} heeft dat geluid niet.",episodeCode(first)))
            else->Text(tr("Bij je bronnen is geen andere versie gevonden die dat geluid zeker heeft."))
        }}},
        confirmButton={if(ask.better!=null)TextButton(onClick={vm.offlineSoundDone(ask.better)},modifier=Modifier.testTag("sound-better")){Text(tr("Die klaarzetten"))} else TextButton(onClick={vm.offlineSoundDone(first)},modifier=Modifier.testTag("sound-anyway")){Text(tr("Toch klaarzetten"))}},
        dismissButton={if(ask.better!=null)TextButton(onClick={vm.offlineSoundDone(first)}){Text(tr("Mijn keuze houden"))} else TextButton(onClick={vm.offlineSoundDone(null)}){Text(tr("Annuleren"))}})
}

/** A proposal that is ready to accept: everything is chosen, except what is known to lack the wished sound. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun FillSheet(trip:OfflineTrip,minutes:Int,free:Long,vm:MainModel,close:()->Unit){
    val context=LocalContext.current;val wish=remember(trip){offlineLanguage(context,vm.profile,trip)}
    var found by remember{mutableStateOf<List<FillTitle>?>(null)};var out by remember{mutableStateOf(setOf<Int>())}
    val sounds=remember{mutableStateMapOf<Int,Boolean?>()};val sizes=remember{mutableStateMapOf<Int,Long>()};var looking by remember{mutableStateOf(true)}
    LaunchedEffect(Unit){
        val list=try{fillTrip(vm.fillLists(trip),minutes)}catch(e:CancellationException){throw e}catch(_:Exception){emptyList()}
        found=list
        // One question at a time, so the provider sees no more than a single connection.
        for((i,t) in list.withIndex()){
            if(t.why==FillWhy.HERE || vm.playing!=null)continue
            val (best,speaks)=try{vm.fillSound(t,wish)}catch(e:CancellationException){throw e}catch(_:Exception){t to null}
            sounds[i]=speaks;if(speaks==false)out=out+i;if(best!==t)found=found!!.toMutableList().also{it[i]=best}
            vm.sources.find{it.id==best.media.source && it.enabled && !DemoVideo.missing(it)}?.let{OfflineShelf.size(best.media,it)}?.let{sizes[i]=it}
        }
        looking=false
    }
    val list=found;val chosen=list.orEmpty().filterIndexed{i,_->i !in out};val fetch=list.orEmpty().indices.filter{it !in out && list!![it].why!=FillWhy.HERE}
    val size=fetch.sumOf{sizes[it] ?: 0L};val sum=chosen.sumOf{it.minutes}
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().padding(horizontal=20.dp).padding(bottom=24.dp).testTag("fill-sheet"),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(tr("Voorstel voor je reis"),style=MaterialTheme.typography.titleLarge)
            when{
                list==null->PlaceholderText(6)
                list.isEmpty()->Text(tr("Nog niets om uit te kiezen. Zet films op je watchlist of begin aan een serie, dan stelt StreamCore hier iets voor."))
                else->{
                    Text((if(chosen.all{it.exact})"" else "± ")+tr("{0} kijktijd voor de {1} die nog open zijn",offlineLength(sum),offlineLength(minutes)),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())){list.forEachIndexed{i,t->FillRow(t,i !in out,sounds[i],wish,vm){on->out=if(on)out-i else out+i}}}
                    if(fetch.isNotEmpty())Text(when{size>free->offlineReason(nl.streamcore.ipc.OfflineReason.SPACE);size==0L->if(looking)tr("Grootte optellen… {0}",offlineSize(0)) else tr("De grootte volgt tijdens het ophalen.");fetch.all{it in sizes}->tr("Samen {0}, vrij {1}",offlineSize(size),offlineSize(free));else->tr("Minstens {0}, vrij {1}",offlineSize(size),offlineSize(free))},
                        style=MaterialTheme.typography.bodySmall,color=if(size>free)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick={vm.fillOffline(chosen);close()},enabled=chosen.isNotEmpty(),modifier=Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("fill-go"),shape=MaterialTheme.shapes.small){Text(if(chosen.size==1)tr("1 titel klaarzetten") else tr("{0} titels klaarzetten",chosen.size),style=MaterialTheme.typography.titleMedium)}
                }
            }
        }
    }
}
@Composable private fun FillRow(t:FillTitle,on:Boolean,speaks:Boolean?,wish:String,vm:MainModel,set:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).toggleable(on,role=Role.Checkbox,onValueChange=set).testTag("fill-title").padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        val face=t.series ?: t.media
        Surface(Modifier.width(46.dp).aspectRatio(2f/3f),shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceVariant){
            val kept=OfflineShelf.state.collectAsState().value.item(t.media)?.let{rememberOfflinePoster(it)}
            if(kept!=null)Image(kept,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) else ProviderArtwork(face,vm.sources.find{it.id==face.source},Modifier.fillMaxSize(),ContentScale.Crop)
        }
        Column(Modifier.weight(1f)){
            Text(if(t.series!=null)t.series.displayTitle()+" · "+episodeCode(t.media) else t.media.displayTitle(),style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(when(t.why){FillWhy.HERE->tr("Staat al op dit toestel");FillWhy.NEXT->if(t.series!=null)tr("Volgende aflevering") else tr("Verder kijken");FillWhy.WATCHLIST->"Watchlist";FillWhy.FAVORITE->tr("Favorieten")}+" · "+(if(t.exact)"" else "± ")+offlineLength(t.minutes),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(wish.isNotBlank() && speaks!=null)Text(if(speaks)tr("In het {0}",languageName(wish)) else tr("niet in het {0}",languageName(wish)),style=MaterialTheme.typography.bodySmall,color=if(speaks)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
        Checkbox(on,null)
    }
}
