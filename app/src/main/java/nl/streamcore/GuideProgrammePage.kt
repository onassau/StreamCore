package nl.streamcore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

internal enum class GuideMoment{PAST,LIVE,LATER}
internal fun guideMoment(start:Long,end:Long,now:Long)=when{now>=end->GuideMoment.PAST;now>=start->GuideMoment.LIVE;else->GuideMoment.LATER}
/** Only a live channel can be played, so what is over or still to come never looks playable itself. */
internal fun guideStatus(p:VisibleProgramme,now:Long):String=when(guideMoment(p.start,p.end,now)){
    GuideMoment.PAST->tr("Al geweest")
    GuideMoment.LIVE->tr("Nog {0} min",((p.end-now+59_999)/60_000).toInt())
    GuideMoment.LATER->tr("Begint om {0}",guideTime(p.start))
}
/** What the guide itself knows about a programme. Everything here also works without any add-on. */
@Composable internal fun GuideProgrammePage(channel:Media,p:VisibleProgramme,vm:MainModel,now:Long,select:(VisibleProgramme)->Unit,close:()->Unit){
    val source=vm.sources.find{it.id==channel.source}
    // Both at once, so the page takes its final shape in one step.
    var known by remember(p.source,p.id,p.generation){mutableStateOf<Pair<ProgrammeDetails,GuideMatch?>?>(null)}
    LaunchedEffect(p.source,p.id,p.generation,vm.sources,vm.importing){
        val details=withContext(Dispatchers.IO){runCatching{vm.engine.crypto.programme(p)}.getOrDefault(ProgrammeDetails())}
        val own=try{vm.guideMatches(listOf(p))[p.id]}catch(e:CancellationException){throw e}catch(_:Exception){null}
        known=details to own
    }
    val details=known?.first;val own=known?.second
    var ownDetails by remember(p.source,p.id){mutableStateOf<Media?>(null)}
    val coroutine=rememberCoroutineScope();val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val following by remember(channel.source,channel.epgId,p.end){vm.dao.programmes(channel.source,channel.epgId,p.end,p.end+24*3600_000L)}.collectAsState(initial=null)
    BackScreenChrome()
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surface){WithProcessBar(vm,Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))){
            GuideProgrammeContent(channel,p,now,details,following?.filter{it.start>=p.end}?.distinctBy{it.start}?.take(3),
                {ProviderArtwork(channel,source,it)},{icon,m->ProviderArtwork(programmeArtwork(channel,p,icon),source,m,ContentScale.Fit)},{vm.play(channel)},select,close,
                own?.let{match->{GuideOwnTitle(match,{ProviderArtwork(match.media,vm.sources.find{it.id==match.media.source},it)},{
                    if(match.media.kind==MediaKind.SERIES)vm.openSeries(match.media)
                    else vm.entryActions.start(coroutine){vm.playChecked(match.media,smart=true,stillHere={lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)},restart=true)}
                }){ownDetails=match.media}}})
        }}
    }
    ownDetails?.let{MediaDetailsDialog(it,vm){ownDetails=null}}
}
@Composable internal fun GuideProgrammeContent(channel:Media,p:VisibleProgramme,now:Long,details:ProgrammeDetails?,following:List<VisibleProgramme>?,
    logo:@Composable (Modifier)->Unit,picture:@Composable (String,Modifier)->Unit,play:()->Unit,select:(VisibleProgramme)->Unit,close:()->Unit,own:(@Composable ()->Unit)?=null){
    val scroll=remember(p.source,p.id){androidx.compose.foundation.ScrollState(0)}
    val scheme=MaterialTheme.colorScheme
    val live=guideMoment(p.start,p.end,now)==GuideMoment.LIVE
    val day=remember(p.start,now){val zone=ZoneId.systemDefault();guideDayLabel(Instant.ofEpochMilli(p.start).atZone(zone).toLocalDate(),Instant.ofEpochMilli(now).atZone(zone).toLocalDate())}
    Column(Modifier.fillMaxSize().safeDrawingPadding()){
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=close){Icon(Icons.Default.ArrowBack,tr("Terug"))}
            Text(tr("Programma"),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).testTag("guide-programme")){
            val glow=stageGlow()
            Column(Modifier.fillMaxWidth().drawBehind{drawRect(glow(size))}.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    logo(Modifier.size(72.dp,48.dp))
                    Text(channel.displayTitle(),style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
                Text(stripMediaTitleTags(p.title),Modifier.semantics{heading()},style=MaterialTheme.typography.headlineMedium)
                // One line in every state: loading, known or not sent by the guide.
                val facts=details?.let(::programmeFacts)
                if(details==null)PlaceholderText(1) else Text(facts.orEmpty().ifBlank{tr("Geen aflevering of genre in de gids")},style=MaterialTheme.typography.titleSmall,color=if(facts.isNullOrBlank())scheme.onSurfaceVariant else scheme.onSurface,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(day+" · "+guideTimes(p)+" · "+tr("{0} min",((p.end-p.start)/60_000).toInt()),style=MaterialTheme.typography.bodyMedium,color=scheme.onSurfaceVariant)
                // The bar keeps its place, so nothing moves when a programme begins or ends.
                LinearProgressIndicator(progress={((now-p.start).toFloat()/(p.end-p.start)).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(4.dp).clip(MaterialTheme.shapes.small),trackColor=scheme.surfaceContainerHighest,drawStopIndicator={})
                Text(guideStatus(p,now),style=MaterialTheme.typography.labelLarge,color=if(live)scheme.primary else scheme.onSurfaceVariant)
            }
            Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                val action:@Composable RowScope.()->Unit={Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(8.dp));Text(if(live)tr("Kijk live") else tr("Kijk nu naar {0}",channel.displayTitle()),maxLines=1,overflow=TextOverflow.Ellipsis)}
                if(live)Button(onClick=play,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),content=action)
                else FilledTonalButton(onClick=play,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),content=action)
                own?.invoke()
                GuideSection(tr("In deze uitzending")){
                    val description=details?.description?.trim()
                    if(description==null)PlaceholderText()
                    else Text(description.ifBlank{tr("De tv-gids van je bron geeft geen beschrijving.")},style=MaterialTheme.typography.bodyMedium,color=if(description.isBlank())scheme.onSurfaceVariant else scheme.onSurface)
                }
                details?.icon?.takeIf{it.isNotEmpty()}?.let{picture(it,Modifier.fillMaxWidth().height(200.dp))}
                HorizontalDivider(color=scheme.outlineVariant)
                GuideSection(tr("Hierna op {0}",channel.displayTitle())){
                    when{
                        following==null->PlaceholderText(3)
                        following.isEmpty()->Text(tr("Nog niet bekend"),style=MaterialTheme.typography.bodyMedium,color=scheme.onSurfaceVariant)
                        else->following.forEach{next->
                            Row(Modifier.fillMaxWidth().clickable{select(next)}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
                                Text(guideTime(next.start),style=MaterialTheme.typography.bodyMedium,color=scheme.onSurfaceVariant)
                                Text(stripMediaTitleTags(next.title),Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable private fun GuideSection(title:String,content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Text(title,Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium);content()
    }
}
