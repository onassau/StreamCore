package nl.streamcore

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What goes to another device. [fromPlayer]: it was playing here a moment ago. */
internal data class WatchOnRequest(val media:Media,val title:String,val position:Long,val duration:Long,val fromPlayer:Boolean=false)

/** The linked devices. Empty hides everything; without the add-on nothing is asked. */
@Composable internal fun rememberWatchDevices():List<SyncDevice>{
    val context=LocalContext.current.applicationContext
    var devices by remember{mutableStateOf(emptyList<SyncDevice>())}
    LaunchedEffect(Unit){devices=WatchOn.devices(context)}
    return devices
}
@Composable private fun rememberSentStates(refs:List<String>):Map<String,PeerSyncState>{
    val context=LocalContext.current.applicationContext
    return remember(refs){if(refs.isEmpty())flowOf(emptyMap()) else MetadataCacheDb.get(context).knowledge().watchPeersOf(refs).map{rows->rows.associate{it.ref to (runCatching{PeerSyncState.valueOf(it.state)}.getOrNull() ?: PeerSyncState.FAILED)}}}.collectAsState(emptyMap()).value
}
/** The reply of the other device when there is one, and otherwise how far the question is. */
internal fun watchText(sent:WatchSent,state:PeerSyncState?,now:Long):String=when(sent.reply){
    WatchReply.WATCHING->tr("Speelt daar verder")
    WatchReply.LATER->tr("Nu niet, zegt iemand daar")
    WatchReply.UNABLE->tr("Kon daar niet worden geopend")
    null->when{
        sent.over(now)->tr("Geen antwoord gekregen")
        else->when(state){
            null,PeerSyncState.IDLE,PeerSyncState.PLANNED,PeerSyncState.WAITING->tr("Wacht tot dit toestel bereikbaar is")
            PeerSyncState.ACTIVE,PeerSyncState.SENT->tr("Wordt gestuurd…")
            PeerSyncState.APPLIED,PeerSyncState.SAME->tr("Staat daar op het scherm, wacht op antwoord")
            PeerSyncState.NO_MATCH,PeerSyncState.CONFLICT->tr("Niet gevonden: de titel ontbreekt daar, of StreamCore is er te oud")
            PeerSyncState.NO_KNOWLEDGE->tr("Dit toestel neemt nu niets aan")
            PeerSyncState.FAILED->tr("Werk daar eerst de add-on voor synchroniseren bij")
        }
    }
}
/** While true there is nothing to press but taking it back. */
internal fun watchPending(sent:WatchSent,state:PeerSyncState?,now:Long)=!sent.ask.stop && sent.reply==null && !sent.over(now) && (state==null || state.pending || state.done || state==PeerSyncState.IDLE)
internal fun watchPlaceText(k:WatchKnown)=tr("{0} · gebleven bij {1}",k.place.from,playbackClock(k.place.spot.position))+(k.place.spot.episode?.let{" · "+tr("S{0} A{1}",it.season,it.number)} ?: "")

@Composable internal fun WatchOnMenuItem(media:Media,vm:MainModel,close:()->Unit){
    if(watchTitle(media)!=null && rememberWatchDevices().isNotEmpty())DropdownMenuItem(text={Text(tr("Kijken op een ander toestel"))},leadingIcon={Icon(Icons.Default.Devices,null)},modifier=Modifier.testTag("watch-on-add"),onClick={close();vm.pickWatchOn(media)})
}
/** Which device. The other one asks its user, and plays from its own source. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun WatchOnSheet(request:WatchOnRequest,vm:MainModel){
    val context=LocalContext.current.applicationContext;val scope=rememberCoroutineScope()
    val devices=rememberWatchDevices();val book by WatchOn.state.collectAsState();val now by rememberMinute()
    val title=watchTitle(request.media)
    val sent=book.sent.filter{it.profile==vm.profile.id && it.source==request.media.source && it.kind==title?.first && it.media==title.second && it.ask.spot.episode==title.third && !it.ask.stop}
    val states=rememberSentStates(sent.map{it.ask.id})
    ModalBottomSheet(onDismissRequest={vm.closeWatchOn()},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=28.dp).testTag("watch-on-sheet"),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Column{
                Text(tr("Kijken op een ander toestel"),style=MaterialTheme.typography.titleLarge)
                Text(request.title+(if(request.position>=60_000)" · "+tr("vanaf {0}",playbackClock(request.position)) else ""),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
            devices.forEach{d->
                val mine=sent.firstOrNull{it.peer==d.id};val state=mine?.let{states[it.ask.id]};val waits=mine!=null && watchPending(mine,state,now)
                Surface(Modifier.fillMaxWidth().testTag("watch-on-device"),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerHighest){
                    Row(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        Icon(when{mine?.reply==WatchReply.WATCHING->Icons.Default.PlayCircle;waits->Icons.Default.Schedule;else->Icons.Default.TabletAndroid},null,tint=if(mine?.reply==WatchReply.WATCHING)MaterialTheme.colorScheme.primary else LocalContentColor.current)
                        Column(Modifier.weight(1f)){
                            Text(d.label,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                            mine?.let{Text(watchText(it,state,now),Modifier.testTag("watch-on-state").semantics{liveRegion=LiveRegionMode.Polite},style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                        }
                        when{
                            vm.watchOnBusy==d.id->CircularProgressIndicator(Modifier.size(24.dp),strokeWidth=2.5.dp)
                            waits->TextButton(onClick={scope.launch{runCatching{WatchOn.stop(context,mine!!.ask.id)}}},modifier=Modifier.testTag("watch-on-stop")){Text(tr("Annuleren"))}
                            else->Button(onClick={vm.sendWatchOn(d)},enabled=vm.watchOnBusy==null,modifier=Modifier.testTag("watch-on-send")){Text(if(mine==null)tr("Sturen") else tr("Opnieuw"))}
                        }
                    }
                }
            }
            vm.watchOnNote?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)}
            if(request.fromPlayer)OutlinedButton(onClick={vm.closeWatchOn();vm.play(request.media)},modifier=Modifier.fillMaxWidth().testTag("watch-on-here")){Text(tr("Toch hier verder kijken"))}
            Text(tr("Daar verschijnt de vraag om te kijken of niet. Het toestel speelt van zijn eigen bron; er gaat geen adres of wachtwoord mee."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
/** What was sent and what was asked, above the rest of the app. */
@Composable internal fun WatchOnLayer(vm:MainModel){
    val context=LocalContext.current.applicationContext
    val book by WatchOn.state.collectAsState();val tap by WatchOnNews.tapped.collectAsState();val now by rememberMinute()
    LaunchedEffect(Unit){WatchOn.load(context)}
    vm.watchOn?.let{WatchOnSheet(it,vm)}
    if(!vm.initialized || !book.loaded)return
    if(KidsMode.on){LaunchedEffect(tap){WatchOnNews.tapped.value=null};return}
    val call=tap?.let{t->book.calls.firstOrNull{it.id==t.id && it.open(now)}} ?: book.call(maxOf(now,System.currentTimeMillis()))
    LaunchedEffect(tap,book){
        val t=tap ?: return@LaunchedEffect
        if(call?.id!=t.id)WatchOnNews.tapped.value=null
        else if(t.play){WatchOnNews.tapped.value=null;vm.answerWatch(call)}
    }
    // The choice for a TV was cancelled, or it did not come to playing there: the question is still open.
    val opened=vm.playing!=null || vm.tv!=null || vm.tvChoice!=null || vm.demoVideoWanted!=null
    LaunchedEffect(vm.watchStarting,opened){if(vm.watchStarting!=null && !opened){delay(5_000);vm.watchNotStarted()}}
    // Whoever watches here is not disturbed; Android shows the question as a notification then.
    if(call!=null && vm.watchOn==null && vm.answering!=call.id && vm.watchStarting?.first!=call.id && vm.problem==null && tap?.play!=true && (tap!=null || vm.playing==null && vm.pendingFailover==null))WatchCallSheet(call,vm)
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun WatchCallSheet(call:WatchCall,vm:MainModel){
    val context=LocalContext.current
    var media by remember(call.id){mutableStateOf<Media?>(null)}
    LaunchedEffect(call.id){media=withContext(Dispatchers.IO){runCatching{vm.dao.playableRow(call.source,call.kind,call.media)?.let(vm.engine.crypto::media)}.getOrNull()}}
    var permitted by remember{mutableStateOf(WatchlistNews.permitted(context))}
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){permitted=it}
    ModalBottomSheet(onDismissRequest={vm.refuseWatch(call)},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=28.dp).testTag("watch-call"),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Row(horizontalArrangement=Arrangement.spacedBy(16.dp),verticalAlignment=Alignment.CenterVertically){
                // The room stays the same while the picture loads.
                Box(Modifier.width(96.dp).aspectRatio(2f/3f).clip(MaterialTheme.shapes.medium)){media?.let{m->MetadataCardArtwork(m,vm.sources.find{it.id==m.source},rememberMetadataVisual(m),Modifier.fillMaxSize())}}
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(tr("Hier kijken?"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                    Text(watchName(call),style=MaterialTheme.typography.titleLarge,maxLines=3,overflow=TextOverflow.Ellipsis)
                    Text(watchFrom(call),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Button(onClick={vm.answerWatch(call)},modifier=Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("watch-call-yes")){Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(8.dp));Text(if(call.ask.spot.position<60_000)tr("Ja, kijken") else tr("Ja, verder kijken"))}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                if(call.ask.spot.position>=60_000)OutlinedButton(onClick={vm.answerWatch(call,true)},modifier=Modifier.weight(1f).testTag("watch-call-start")){Text(tr("Vanaf het begin"))}
                OutlinedButton(onClick={vm.refuseWatch(call)},modifier=Modifier.weight(1f).testTag("watch-call-no")){Text(tr("Niet nu"))}
            }
            if(!permitted)TextButton(onClick={ask.launch("android.permission.POST_NOTIFICATIONS")}){Text(tr("Ook een melding als StreamCore dicht is"))}
        }
    }
}

/** At a film or series: where another device is, and otherwise what became of the last question. */
@Composable internal fun WatchOnStatus(media:Media,vm:MainModel){
    val book by WatchOn.state.collectAsState();val now by rememberMinute();val context=LocalContext.current.applicationContext
    LaunchedEffect(Unit){WatchOn.load(context)}
    val offer=if(vm.continuityEnabled)watchOffers(book,vm.watchProgress.values,vm.profile).firstOrNull{it.of(media)} else null
    if(offer!=null){
        Row(Modifier.fillMaxWidth().heightIn(min=40.dp).testTag("watch-place").helpTopic("details.watchon"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Icon(Icons.Default.Devices,null,Modifier.size(18.dp))
            Text(watchPlaceText(offer),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
            TextButton(onClick={vm.watchPlace(offer)},enabled=!vm.busy && vm.answering==null){Text(tr("Hier verder kijken"))}
        }
        return
    }
    val last=book.sent.filter{it.profile==vm.profile.id && it.source==media.source && it.media==media.id && it.kind==media.kind.name && !it.ask.stop && !it.over(now)}.maxByOrNull{it.ask.at} ?: return
    val states=rememberSentStates(listOf(last.ask.id))
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).then(if(media.kind==MediaKind.MOVIE)Modifier.clickable{vm.pickWatchOn(media)} else Modifier).heightIn(min=40.dp).padding(horizontal=4.dp).testTag("watch-sent").helpTopic("details.watchon"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Icon(Icons.Default.Devices,null,Modifier.size(18.dp))
        Text(last.label+" · "+watchText(last,states[last.ask.id],now),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
/** Above the own list of what is not finished: where the other devices are. */
@Composable internal fun WatchOnCard(vm:MainModel,offers:List<WatchKnown>){
    Surface(Modifier.fillMaxWidth().testTag("watch-places"),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerHigh){
        Column(Modifier.padding(vertical=8.dp)){
            Text(tr("Op je andere toestellen"),Modifier.padding(horizontal=16.dp,vertical=6.dp),style=MaterialTheme.typography.titleSmall)
            offers.forEach{k->
                Row(Modifier.fillMaxWidth().clickable(enabled=!vm.busy && vm.answering==null){vm.watchPlace(k)}.padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Icon(Icons.Default.PlayCircle,tr("Hier verder kijken"),tint=MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(k.title,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(watchPlaceText(k),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                        k.place.spot.let{if(it.duration>0)WatchProgressBar((it.position.toDouble()/it.duration).toFloat())}
                    }
                }
            }
        }
    }
}
@Composable internal fun WatchOnSettings(){
    val context=LocalContext.current
    var allowed by remember{mutableStateOf(WatchOn.allowed(context))}
    SettingsToggle(tr("Films van mijn andere toestellen ontvangen"),allowed){allowed=it;WatchOn.setAllowed(context,it)}
    SettingsNote(tr("Je krijgt dan de vraag om hier te kijken of niet. Er speelt nooit iets vanzelf."))
}
/** For the profile in use: everybody decides for themselves whether other devices know where they are. */
@Composable internal fun WatchOnProfile(vm:MainModel){
    val context=LocalContext.current;val profile=vm.profileDirectory.selected
    var sharing by remember(profile){mutableStateOf(WatchOn.sharing(context,profile.context))}
    val named=WatchOn.named(profile)
    SettingsToggle(tr("Verder kijken op mijn andere toestellen"),sharing && named){if(named){sharing=it;WatchOn.setSharing(context,profile.context,it)}}
    SettingsNote(if(named)tr("Voor {0}. Zet dit ook aan op je andere toestel, in het profiel met dezelfde naam. Je ziet dan overal waar je was gebleven.",profile.name)
        else tr("Geef dit profiel eerst een eigen naam. Een profiel met dezelfde naam op je andere toestel hoort dan bij jou."))
}
