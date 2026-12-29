package nl.streamcore

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything about playing on a TV that can appear above the rest of the app. */
@Composable internal fun StreamToLayer(vm:MainModel){
    val problem by StreamTo.problem.collectAsState()
    if(vm.tvRemoteOpen && vm.tv!=null && vm.playing==null)StreamToRemote(vm,vm.tv!!)
    vm.tvPick?.let{StreamToPicker(vm)}
    vm.tvChoice?.let{choice->
        AlertDialog(onDismissRequest={vm.tvChoice=null},title={Text(choice.media.displayTitle(),maxLines=2,overflow=TextOverflow.Ellipsis)},
            text={Text(if(choice.sameSource)tr("Er speelt nu iets op {0}. Beide gebruiken hetzelfde account; op dit apparaat kijken stopt de TV.",choice.device) else tr("Er speelt nu iets op {0}. Waar wil je dit afspelen?",choice.device))},
            confirmButton={TextButton(onClick={vm.playOnTv(choice)}){Text(tr("Op de TV"))}},dismissButton={TextButton(onClick={vm.playHere(choice)}){Text(tr("Op dit apparaat"))}})
    }
    problem?.let{AlertDialog(onDismissRequest=StreamTo::dismissProblem,title={Text(tr("Streamen naar TV"))},text={Text(it)},confirmButton={TextButton(onClick=StreamTo::dismissProblem){Text("OK")}})}
}

/** What is kept for one screen: how it gets MKV files, and forgetting it. */
@Composable private fun DeviceMenu(device:StreamToDevice,known:Boolean,choose:(Boolean?)->Unit,forget:()->Unit){
    var open by remember{mutableStateOf(false)}
    Box{
        IconButton(onClick={open=true}){Icon(Icons.Default.MoreVert,tr("Instellingen voor {0}",device.name))}
        DropdownMenu(open,{open=false}){
            if(device.dlna.isNotEmpty()){
                Text(tr("MKV-bestanden op deze TV"),Modifier.padding(horizontal=12.dp,vertical=8.dp),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                for((value,label) in listOf(null to tr("Automatisch herkennen"),false to tr("Altijd omzetten"),true to tr("Niet omzetten")))
                    DropdownMenuItem(text={Text(label)},onClick={open=false;choose(value)},trailingIcon={if(device.mkv==value)Icon(Icons.Default.Check,tr("Gekozen"))})
            }
            if(known)DropdownMenuItem(text={Text(tr("Apparaat vergeten"))},onClick={open=false;forget()},leadingIcon={Icon(Icons.Default.Close,null)})
        }
    }
}
@Composable private fun StreamToPicker(vm:MainModel){
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    val store=remember{StreamToDevices(context)}
    var remembered by remember{mutableStateOf<List<StreamToDevice>>(emptyList())}
    var found by remember{mutableStateOf<List<StreamToDevice>>(emptyList())}
    var searching by remember{mutableStateOf(true)}
    var noNetwork by remember{mutableStateOf(false)}
    var own by remember{mutableStateOf("")}
    var failed by remember{mutableStateOf(false)}
    var round by remember{mutableIntStateOf(0)}
    var manual by remember{mutableStateOf<String?>(null)}
    var sharingMissing by remember{mutableStateOf(false)}
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
    LaunchedEffect(round){
        searching=true
        remembered=withContext(Dispatchers.IO){store.read()}
        try{
            val home=withContext(Dispatchers.IO){HomeNetwork.current(context)};noNetwork=home==null
            if(home!=null){val result=findScreens(context,home);found=result.devices;own=result.own};failed=false
        }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
        searching=false
    }
    fun choose(device:StreamToDevice){
        if(!WatchlistNews.permitted(context))ask.launch("android.permission.POST_NOTIFICATIONS")
        vm.streamTo(device)
    }
    AlertDialog(onDismissRequest={vm.tvPick=null},icon={Icon(Icons.Default.Cast,null)},title={Text(tr("Streamen naar"))},text={
        val kept=vm.tvPick?.let{vm.keptHere(it.media)}==true
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            if(kept)KeptNote(tr("Deze titel staat op dit apparaat. De TV haalt hem hier op via je eigen wifi, dus een storing bij je internet of provider merk je niet."),Modifier.padding(bottom=8.dp))
            if(vm.tvPick?.media?.let(::watchTitle)!=null)rememberWatchDevices().forEach{d->
                Row(Modifier.fillMaxWidth().clickable{vm.watchOnFromPicker(d)}.heightIn(min=56.dp).testTag("watch-on-screen"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Icon(Icons.Default.TabletAndroid,null,tint=MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)){
                        Text(d.label,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(tr("StreamCore · vraagt daar of iemand wil kijken"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            val online=found.map{it.id}.toSet()
            for(device in mergeDevices(remembered,found).filter{it.id.startsWith("ip:") || it.routes().isNotEmpty()}){
                val known=device.lastUsed>0
                Row(Modifier.fillMaxWidth().clickable{choose(device)}.heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Icon(Icons.Default.Tv,null,tint=if(device.id in online)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)){
                        Text(device.name,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(listOfNotNull(device.routes(kept).firstOrNull()?.let{when(it){StreamToRoute.DLNA,StreamToRoute.DLNA_RELAY,StreamToRoute.DLNA_TS->"DLNA";StreamToRoute.FCAST->"FCast";StreamToRoute.PAGE->"TV-browser"}},if(device.streamCore)"StreamCore" else null,if(device.mkv==false)tr("MKV wordt omgezet") else null,if(known)tr("Laatst gebruikt {0}",dateTime(device.lastUsed)) else tr("Nieuw"),
                            if(!searching && device.id !in online)tr("niet gevonden") else null).joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if(known || device.dlna.isNotEmpty())DeviceMenu(device,remembered.any{it.id==device.id},
                        choose={mkv->scope.launch{remembered=withContext(Dispatchers.IO){store.remember((store.read().firstOrNull{it.id==device.id} ?: device).copy(mkv=mkv));store.read()}}},
                        forget={scope.launch{withContext(Dispatchers.IO){store.forget(device.id)};remembered=remembered.filter{it.id!=device.id}}})
                }
            }
            when{
                searching->Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp);Text(tr("Schermen zoeken…"))}
                noNetwork->Text(tr("Verbind dit apparaat met hetzelfde wifi-netwerk als de TV."))
                failed->Text(tr("Zoeken op het netwerk is mislukt. Vul het IP-adres van de TV in."),style=MaterialTheme.typography.bodySmall)
                found.isEmpty()->Text(tr("Geen scherm gevonden. Zet de TV aan en zet daar het delen van media (DLNA, SmartShare of DMR) aan.\n\nDit apparaat heeft adres {0}. Meestal beginnen beide adressen met dezelfde drie getallen.",own),style=MaterialTheme.typography.bodySmall)
            }
            manual?.let{value->
                OutlinedTextField(value,{manual=it.take(15)},label={Text(tr("IP-adres van de TV"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
                Button(onClick={choose(StreamToDevice("ip:"+value.trim(),"TV "+value.trim(),value.trim()))},enabled=privateIpv4(value.trim())){Text(tr("Verbinden"))}
            }
            if(manual==null)TextButton(onClick={manual=""}){Text(tr("IP-adres invullen"))}
            TextButton(onClick={if(!openScreenSharing(context))sharingMissing=true}){Icon(Icons.Default.ScreenShare,null);Spacer(Modifier.width(8.dp));Text(tr("Heel scherm delen (Miracast/WiDi)"))}
            if(sharingMissing)Text(tr("Dit apparaat heeft geen instelling voor schermdelen."),style=MaterialTheme.typography.bodySmall)
            Text(if(kept)tr("Het bestand gaat onversleuteld over je eigen netwerk, alleen zolang de TV speelt.") else tr("Bij DLNA en FCast haalt het scherm de stream meestal zelf op. Het adres, soms met je accountgegevens, gaat dan onversleuteld over je eigen netwerk."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    },confirmButton={TextButton(onClick={round++},enabled=!searching){Text(tr("Opnieuw zoeken"))}},dismissButton={TextButton(onClick={vm.tvPick=null}){Text(tr("Annuleren"))}})
}

/** Mirroring is Android's own function; apps can only open it. */
private fun openScreenSharing(context:android.content.Context)=listOf("android.settings.CAST_SETTINGS","android.settings.WIFI_DISPLAY_SETTINGS").any{
    runCatching{context.startActivity(android.content.Intent(it).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))}.isSuccess
}

private fun stageText(s:StreamToSession)=when(s.stage){
    StreamToStage.CONNECTING->if(s.finding)tr("Extra ondertitels zoeken…") else if(s.reading!=null)tr("Ondertitels lezen… {0}%",(s.reading*100).toInt()) else tr("Verbinden met {0}…",s.device.name)
    StreamToStage.ASKING->tr("Kies op de TV voor toestaan")
    StreamToStage.OPENING->tr("Starten op {0}…",s.device.name)
    StreamToStage.ACTIVE->when{
        !s.online->if(s.item.kept!=null)tr("Geen verbinding met de TV") else tr("Geen verbinding; de TV speelt zelf verder")
        s.receiver?.blocked==true->tr("Druk op OK op de afstandsbediening van de TV")
        else->when(s.receiver?.phase){
            ReceiverPhase.PLAYING->tr("Speelt op {0}",s.device.name);ReceiverPhase.PAUSED->tr("Gepauzeerd op {0}",s.device.name)
            ReceiverPhase.ENDED->tr("Afgelopen");ReceiverPhase.ERROR->tr("Deze stream speelt niet op deze TV")
            ReceiverPhase.IDLE->tr("Gestopt op {0}",s.device.name);else->tr("Laden op {0}…",s.device.name)
        }
    }
}

/** Small bar at the bottom of the app; opens the remote. */
@Composable internal fun StreamToBar(vm:MainModel,s:StreamToSession){
    Surface(color=MaterialTheme.colorScheme.surfaceContainerHigh,modifier=Modifier.fillMaxWidth().clickable{vm.tvRemoteOpen=true}){
        Row(Modifier.padding(start=16.dp,end=4.dp).heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Icon(Icons.Default.CastConnected,null,tint=MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)){
                Text(s.item.title,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
                Text(stageText(s),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(s.stage==StreamToStage.ACTIVE)IconButton(onClick=StreamTo::toggle,enabled=s.online){Icon(if(s.playing)Icons.Default.Pause else Icons.Default.PlayArrow,if(s.playing)tr("Pauze") else tr("Afspelen"))}
            IconButton(onClick=StreamTo::stop){Icon(Icons.Default.Close,tr("Stoppen op de TV"))}
        }
    }
}

/** Says where the picture comes from when it is not a provider. */
@Composable private fun KeptNote(text:String,modifier:Modifier=Modifier){
    Surface(modifier.fillMaxWidth().testTag("kept-note"),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer){
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){Icon(Icons.Default.OfflinePin,null);Text(text,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)}
    }
}
/** The sounds can be chosen here when this device makes the file that the TV gets. */
private fun ownSounds(s:StreamToSession)=s.sounds.size>1 && StreamToFeature.TRACKS !in s.features && s.route!=StreamToRoute.FCAST
internal fun MkvTrack.title()=trackLanguage(baseLanguage(language)).let{l->(listOf(l)+listOfNotNull(name.takeIf{it.isNotBlank() && !it.equals(l,true)},if(forced)tr("Forced") else null,if(hearing)"SDH / CC" else null,
    if(type==2)when(codec){"A_AC3"->"Dolby Digital";"A_EAC3"->"Dolby Digital Plus";"A_AAC"->"AAC";else->null} else null,if(type==2)when(channels){1->tr("Mono");2->tr("Stereo");6->"5.1";8->"7.1";else->null} else null)).joinToString(" · ")}
private fun trackName(t:StreamToTrack,index:Int)=trackTitle(t.language.ifBlank{null},index+1,t.label,false,false,0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun StreamToRemote(vm:MainModel,s:StreamToSession){
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var sheet by remember{mutableStateOf<String?>(null)}
    var dragging by remember{mutableStateOf<Float?>(null)}
    var fileProblem by remember{mutableStateOf<String?>(null)}
    val ready=s.stage==StreamToStage.ACTIVE && s.online
    val file=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{
            val read=withContext(Dispatchers.IO){runCatching{subtitleFile(context,uri)}.getOrNull()}
            if(read==null || read.second.isEmpty())fileProblem=tr("Dit bestand bevat geen leesbare SRT- of WebVTT-ondertitels.") else StreamTo.subtitles(read.first,read.second)
        }
    }
    BackHandler{if(sheet!=null)sheet=null else vm.tvRemoteOpen=false}
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(20.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                IconButton(onClick={vm.tvRemoteOpen=false}){Icon(Icons.Default.KeyboardArrowDown,tr("Afstandsbediening sluiten"))}
                Text(s.device.name,Modifier.weight(1f),textAlign=TextAlign.Center,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(StreamToFeature.FULLSCREEN in s.features)IconButton(onClick=StreamTo::fullscreen,enabled=ready){Icon(Icons.Default.Fullscreen,tr("Volledig scherm op de TV"))} else Spacer(Modifier.size(48.dp))
            }
            Icon(Icons.Default.Tv,null,Modifier.size(96.dp),tint=MaterialTheme.colorScheme.primary)
            Text(s.item.title,style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
            Text(stageText(s),color=MaterialTheme.colorScheme.onSurfaceVariant,textAlign=TextAlign.Center)
            s.route?.let{Text(it.label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            if(s.item.kept!=null)KeptNote(tr("Speelt vanaf dit apparaat. Laat het aan en op wifi, liefst aan de lader. Het scherm mag uit."))
            if(s.stage!=StreamToStage.ACTIVE){
                if(s.reading!=null)LinearProgressIndicator({s.reading},Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
                if(s.reading!=null || s.finding)TextButton(onClick=StreamTo::skipText){Text(tr("Nu starten zonder ondertitels"))}
            }
            if(s.stage==StreamToStage.ACTIVE && !s.item.live){
                val total=s.duration.coerceAtLeast(1L).toFloat()
                Column(Modifier.fillMaxWidth()){
                    Slider(dragging ?: s.position.toFloat().coerceIn(0f,total),{dragging=it},enabled=ready && s.duration>0,valueRange=0f..total,onValueChangeFinished={dragging?.let{StreamTo.seek(it.toLong())};dragging=null})
                    Row{Text(playbackClock(dragging?.toLong() ?: s.position),Modifier.weight(1f));Text(if(s.duration>0)playbackClock(s.duration) else "—")}
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(20.dp)){
                if(!s.item.live)IconButton(onClick={StreamTo.seek(s.position-10_000)},enabled=ready){Icon(Icons.Default.Replay10,tr("10 seconden terug"),Modifier.size(36.dp))}
                FilledIconButton(onClick=StreamTo::toggle,enabled=ready,modifier=Modifier.size(72.dp)){Icon(if(s.playing)Icons.Default.Pause else Icons.Default.PlayArrow,if(s.playing)tr("Pauze") else tr("Afspelen"),Modifier.size(40.dp))}
                if(!s.item.live)IconButton(onClick={StreamTo.seek(s.position+10_000)},enabled=ready){Icon(Icons.Default.Forward10,tr("10 seconden vooruit"),Modifier.size(36.dp))}
            }
            if(s.volume!=null)Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                IconButton(onClick={StreamTo.volume(false)}){Icon(Icons.AutoMirrored.Filled.VolumeDown,tr("Zachter"))}
                TextButton(onClick=StreamTo::mute){if(s.muted)Icon(Icons.AutoMirrored.Filled.VolumeOff,tr("Geluid aan")) else Text(tr("Volume {0}",s.volume))}
                IconButton(onClick={StreamTo.volume(true)}){Icon(Icons.AutoMirrored.Filled.VolumeUp,tr("Harder"))}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                OutlinedButton(onClick={sheet="text"},enabled=ready){Icon(Icons.Default.Subtitles,null);Spacer(Modifier.width(8.dp));Text(tr("Ondertitels"))}
                if(StreamToFeature.TRACKS in s.features || s.device.webOs || ownSounds(s))OutlinedButton(onClick={sheet="audio"},enabled=ready){Icon(Icons.Default.Audiotrack,null);Spacer(Modifier.width(8.dp));Text(tr("Audio"))}
            }
            vm.nextOnTv(s.item.media)?.let{next->TextButton(onClick={vm.playNextOnTv(s.item.media)},enabled=ready){Icon(Icons.Default.SkipNext,null);Text(tr("Volgende: {0}",next.displayTitle()),maxLines=1,overflow=TextOverflow.Ellipsis)}}
            if(s.receiver?.phase==ReceiverPhase.ERROR)Button(onClick=StreamTo::retry,enabled=ready){Text(tr("Opnieuw proberen"))}
            if(s.otherRoute && s.receiver?.phase in setOf(ReceiverPhase.ERROR,ReceiverPhase.IDLE))OutlinedButton(onClick={StreamTo.otherRoute(context)}){Text(tr("Andere manier proberen"))}
            if(s.stage==StreamToStage.ACTIVE && !s.online)Button(onClick={vm.reopenOnTv(s)}){Text(tr("Opnieuw openen op de TV"))}
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                TextButton(onClick={vm.continueHere(s)}){Text(tr("Verder op dit apparaat"))}
                TextButton(onClick=StreamTo::stop){Text(tr("Stoppen"))}
            }
        }
    }
    if(sheet=="extra")SubtitleFinder(s.item.media,s.item.profile,null,{found->if(found!=null)StreamTo.extra(found);sheet=null}){sheet=null}
    else if(sheet!=null)ModalBottomSheet(onDismissRequest={sheet=null}){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=32.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(sheet=="audio"){
                Text(tr("Audio op de TV"),style=MaterialTheme.typography.titleMedium)
                val tracks=s.receiver?.audio.orEmpty()
                if(ownSounds(s)){
                    val first=s.sounds.firstOrNull{it.number==s.sound}
                    Choice(tr("Automatisch"),first==null){StreamTo.sound(context,0)}
                    s.sounds.forEach{t->Choice(t.title(),t===first){StreamTo.sound(context,t.number)}}
                    Text(tr("De film start kort opnieuw op dezelfde plek."),style=MaterialTheme.typography.bodySmall)
                }else if(StreamToFeature.TRACKS !in s.features)TvKeys(ready)
                else if(tracks.size<2)Text(tr("De TV meldt geen andere audiosporen voor deze stream."))
                tracks.forEachIndexed{i,t->Choice(trackName(t,i),t.active){StreamTo.audio(i)}}
            }else{
                Text(tr("Ondertitels op de TV"),style=MaterialTheme.typography.titleMedium)
                val tracks=if(s.texts.isEmpty())s.receiver?.text.orEmpty() else emptyList()
                Choice(tr("Uit"),s.subtitle==null && tracks.none{it.active}){if(s.extra)scope.launch{ExtraSubtitles.keep(context,s.item.profile,s.item.media,null)};StreamTo.text(-1)}
                tracks.forEachIndexed{i,t->Choice(flagged(t.language,trackName(t,i)),t.active){StreamTo.text(i)}}
                s.texts.forEach{t->Choice(flagged(t.language,t.title()),s.text==t.number){if(s.text!=t.number)StreamTo.ownText(t.number)}}
                if(s.text==0L)s.subtitle?.let{Choice(it,true){}}
                s.reading?.let{Text(tr("Ondertitels lezen… {0}%",(it*100).toInt()),style=MaterialTheme.typography.bodySmall);LinearProgressIndicator({it},Modifier.fillMaxWidth())}
                if(s.texts.isEmpty() && s.pictureTexts)Text(tr("De ondertitels in dit bestand zijn plaatjes. Die kan StreamCore niet naar de TV sturen; kies een SRT-bestand."),style=MaterialTheme.typography.bodySmall)
                if(s.item.kept==null && s.matroska)Text(tr("Ondertitels uit de film zelf gaan alleen mee als je de film eerst op dit apparaat klaarzet."),style=MaterialTheme.typography.bodySmall)
                if(s.finding)Text(tr("Extra ondertitels zoeken…"),style=MaterialTheme.typography.bodySmall)
                if(s.route!=StreamToRoute.FCAST && !s.item.live)TextButton(onClick={sheet="extra"}){Icon(Icons.Default.Search,null);Spacer(Modifier.width(8.dp));Text(tr("Extra ondertitels zoeken"))}
                if(s.route!=StreamToRoute.FCAST)TextButton(onClick={file.launch(arrayOf("*/*"))}){Icon(Icons.Default.FileOpen,null);Spacer(Modifier.width(8.dp));Text(tr("SRT- of WebVTT-bestand kiezen"))}
                if(StreamToFeature.TRACKS !in s.features){
                    Text(if(s.route==StreamToRoute.FCAST)tr("FCast kan geen los ondertitelbestand tonen.") else tr("Een ander bestand of een andere timing start de stream kort opnieuw op dezelfde plek."),style=MaterialTheme.typography.bodySmall)
                    if(s.device.webOs && s.texts.isEmpty()){Text(tr("Ondertitels in de film zelf"),style=MaterialTheme.typography.titleSmall);TvKeys(ready)}
                }else if(tracks.isEmpty() && s.texts.isEmpty())Text(tr("De TV meldt geen ondertitels in deze stream."),style=MaterialTheme.typography.bodySmall)
                if(s.subtitle!=null){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(tr("Timing {0} s","%+.1f".format(java.util.Locale.ROOT,s.delay/1000.0)),Modifier.weight(1f))
                        TextButton(onClick={StreamTo.shiftSubtitles(-500)}){Text(tr("Eerder"))};TextButton(onClick={StreamTo.shiftSubtitles(500)}){Text(tr("Later"))}
                    }
                    if(StreamToFeature.INSTANT_SUBTITLES in s.features)Row(verticalAlignment=Alignment.CenterVertically){
                        Text(tr("Grootte"),Modifier.weight(1f))
                        for((label,size) in listOf(tr("Klein") to 3.4,tr("Normaal") to 4.4,tr("Groot") to 5.8))FilterChip(s.size==size,{StreamTo.subtitleSize(size)},{Text(label)},Modifier.padding(start=6.dp))
                    }
                }
            }
        }
    }
    fileProblem?.let{AlertDialog(onDismissRequest={fileProblem=null},text={Text(it)},confirmButton={TextButton(onClick={fileProblem=null}){Text("OK")}})}
}
/** The keys of the TV's own remote: only its player knows the tracks inside a file. */
@Composable private fun TvKeys(enabled:Boolean){
    val context=LocalContext.current
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally){
        Text(tr("Sporen in het bestand kies je in het menu van de TV-speler. De TV vraagt hiervoor één keer om toestemming."),style=MaterialTheme.typography.bodySmall)
        @Composable fun key(name:String,icon:androidx.compose.ui.graphics.vector.ImageVector,label:String)=FilledTonalIconButton(onClick={StreamTo.key(context,name)},enabled=enabled,modifier=Modifier.padding(4.dp).size(56.dp)){Icon(icon,label)}
        key("UP",Icons.Default.KeyboardArrowUp,tr("Omhoog"))
        Row{key("LEFT",Icons.Default.KeyboardArrowLeft,tr("Links"));key("ENTER",Icons.Default.Check,"OK");key("RIGHT",Icons.Default.KeyboardArrowRight,tr("Rechts"))}
        Row{key("DOWN",Icons.Default.KeyboardArrowDown,tr("Omlaag"));key("BACK",Icons.Default.ArrowBack,tr("Terug op de TV"))}
    }
}
@Composable private fun Choice(label:String,selected:Boolean,choose:()->Unit){
    Row(Modifier.fillMaxWidth().clickable(onClick=choose).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){RadioButton(selected,choose);Text(label)}
}
private fun subtitleFile(context:android.content.Context,uri:Uri):Pair<String,List<SubtitleCue>>?{
    val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0) else null}?.take(80) ?: tr("Ondertitels")
    val bytes=context.contentResolver.openInputStream(uri)?.use{input->
        val out=java.io.ByteArrayOutputStream();val part=ByteArray(16*1024)
        while(true){val n=input.read(part);if(n<0)break;out.write(part,0,n);if(out.size()>SubtitleFile.MAX_BYTES)return null}
        out.toByteArray()
    } ?: return null
    return name to SubtitleFile.parse(SubtitleFile.text(bytes))
}
