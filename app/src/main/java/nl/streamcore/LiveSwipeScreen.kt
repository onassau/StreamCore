package nl.streamcore

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Who joins, and how much there is to choose from. The same page for the host and for a guest. */
@Composable internal fun LiveLobbyPage(c:DiscoveryContext){
    val context=LocalContext.current.applicationContext
    val engine=remember(context){LiveSwipe.engine(context)};val state by engine.state.collectAsState()
    val coroutine=rememberCoroutineScope();var busy by remember{mutableStateOf(false)}
    val lobby=state.lobby;val session=state.session
    fun leave(close:Boolean){engine.leave();if(close)c.nav.close() else c.nav.back()}
    BackHandler{leave(false)}
    LaunchedEffect(session?.id){if(session!=null)c.nav.replace(DiscoveryRoute.Swipe(session.id))}
    Column(Modifier.widthIn(max=720.dp).fillMaxSize()){
        SettingsBar(tr("Samen swipen"),{leave(false)},{leave(true)})
        if(session!=null)return@Column
        if(lobby==null || lobby.ended){
            Empty(if(lobby==null)tr("Deze swipe is gesloten") else tr("De swipe is gestopt"),tr("Start zelf een nieuwe of wacht op een uitnodiging."))
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(if(lobby.hosting)tr("Uitnodiging verstuurd") else tr("Wachten tot {0} begint",lobby.people.first().label),Modifier.semantics{heading()},style=MaterialTheme.typography.headlineSmall)
            lobby.people.forEach{p->
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp).semantics(mergeDescendants=true){},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Icon(Icons.Default.PhoneAndroid,null,tint=if(p.state==LivePresence.JOINED)AvailableGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)){
                        Text(p.label,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(if(lobby.hosting)p.state.label else tr("Nodigt je uit"),style=MaterialTheme.typography.bodySmall,color=if(p.state==LivePresence.JOINED)AvailableGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if(p.state==LivePresence.JOINED)Icon(Icons.Default.Check,null,tint=AvailableGreen)
                    else if(p.state in setOf(LivePresence.SEARCHING,LivePresence.INVITED))CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp)
                }
            }
            val kind=if(lobby.series)"series" else "films";val common=lobby.common
            Text(when{
                lobby.hosting && lobby.people.none{it.state==LivePresence.JOINED}->tr("Open StreamCore op het andere toestel en kies Meedoen.")
                common==null->tr("Catalogi vergelijken…")
                common==0->tr("Geen {0} die jullie allemaal kunnen afspelen. Samen swipen werkt met titels van dezelfde provider.",kind)
                else->tr("{0} {1} die jullie allemaal kunnen afspelen",common,kind)
            },Modifier.fillMaxWidth().semantics{liveRegion=LiveRegionMode.Polite}.testTag("live-common"),textAlign=TextAlign.Center)
        }
        if(lobby.hosting)Button(onClick={busy=true;coroutine.launch{try{engine.start()}finally{busy=false}}},enabled=lobby.ready && !busy,modifier=Modifier.fillMaxWidth().padding(20.dp).testTag("live-start")){Text(tr("Start"))}
    }
}
/** Shown over whatever is on screen, except while something plays. */
@Composable internal fun LiveInvitationDialog(join:(series:Boolean)->Unit){
    val context=LocalContext.current.applicationContext
    val engine=remember(context){LiveSwipe.engine(context)};val state by engine.state.collectAsState()
    val i=state.invitation ?: return
    AlertDialog(onDismissRequest=engine::decline,icon={Icon(Icons.Default.Style,null)},title={Text(tr("Samen swipen met {0}?",i.label))},
        text={Text(tr("Kies ieder op je eigen toestel. Jullie zien meteen welke {0} iedereen wil.",if(i.series)tr("serie") else "film"))},
        confirmButton={Button(onClick={engine.accept();join(i.series)},modifier=Modifier.testTag("live-join")){Text(tr("Meedoen"))}},dismissButton={TextButton(onClick=engine::decline){Text(tr("Niet nu"))}})
}
/** How far the others are. Their choices stay hidden until everybody is done. */
@Composable internal fun LiveStrip(s:SwipeSession,online:Set<String>,ended:Boolean){
    val live=s.live ?: return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=6.dp).testTag("live-strip"),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
        s.participants.forEachIndexed{i,p->if(i!=live.me){
            val rated=s.rated(p.id);val done=rated==s.candidates.size
            // A guest hears everybody through the host.
            val here=!ended && (if(live.host)live.peers.getOrNull(i) in online else online.isNotEmpty())
            Row(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal=12.dp,vertical=6.dp).clearAndSetSemantics{contentDescription=tr("{0}: {1} van {2}, {3}",p.name,rated,s.candidates.size,if(here)tr("verbonden") else tr("niet verbonden"))},
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Box(Modifier.size(8.dp).clip(CircleShape).background(if(here)AvailableGreen else MaterialTheme.colorScheme.outline))
                Text(p.name,Modifier.widthIn(max=140.dp),style=MaterialTheme.typography.labelLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(if(done)tr("klaar") else "$rated/${s.candidates.size}",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }}
        if(ended)Text(tr("Gestopt"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
/** A new match, for a moment and without taking a touch: swiping goes on underneath. */
@Composable internal fun LiveMatch(s:SwipeSession,modifier:Modifier){
    val matches=remember(s){s.matches()};val seen=remember(s.id){matches.mapTo(HashSet()){it.subject}}
    var shown by remember(s.id){mutableStateOf<String?>(null)};var title by remember(s.id){mutableStateOf("")}
    val haptic=LocalHapticFeedback.current
    LaunchedEffect(matches){
        val fresh=matches.filter{it.subject !in seen};seen.clear();seen+=matches.map{it.subject}
        if(shown!=null && matches.none{it.subject==shown})shown=null
        fresh.lastOrNull()?.let{title=it.title;shown=it.subject;haptic.performHapticFeedback(HapticFeedbackType.LongPress)}
    }
    LaunchedEffect(shown){if(shown!=null){delay(2600);shown=null}}
    AnimatedVisibility(shown!=null,modifier,enter=if(motionEnabled())scaleIn(spring(dampingRatio=.55f,stiffness=420f),initialScale=.7f)+fadeIn() else fadeIn(),exit=fadeOut()){
        Surface(shape=MaterialTheme.shapes.extraLarge,color=AvailableGreen,contentColor=androidx.compose.ui.graphics.Color.Black,shadowElevation=8.dp,modifier=Modifier.testTag("live-match").semantics(mergeDescendants=true){liveRegion=LiveRegionMode.Polite}){
            Row(Modifier.padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Icon(Icons.Default.Favorite,null)
                Column{Text("Match!",fontWeight=FontWeight.Black,style=MaterialTheme.typography.titleMedium);Text(title,Modifier.widthIn(max=240.dp),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)}
            }
        }
    }
}
