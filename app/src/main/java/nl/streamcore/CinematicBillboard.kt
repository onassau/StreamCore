package nl.streamcore

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue

internal const val HERO_LIMIT=5
private const val HERO_CANDIDATES=30

/** The top of the first rails, once per bundle, in the order in which the user sees them. */
internal fun heroCandidates(rails:List<CatalogRail>,limit:Int=HERO_CANDIDATES):List<CatalogRailRow> =
    rails.asSequence().take(4).flatMap{it.cards.asSequence().take(10)}.distinctBy{it.presentationKey}.take(limit).toList()

/** Titles with a real backdrop win. Without any metadata add-on the first title keeps its own provider poster. */
@Composable internal fun rememberHeroes(vm:MainModel,scope:CatalogBrowseScope,mode:CatalogRailMode,rails:List<CatalogRail>?,enabled:Boolean):List<HeroTitle>{
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    val request=remember(scope){scope.request()}
    var heroes by remember(request,mode,language){mutableStateOf<List<Pair<CatalogRailRow,HeroTitle>>>(emptyList())}
    LaunchedEffect(request,mode,language,rails,enabled){
        if(!enabled || rails==null){
            // Ineligible or hidden titles disappear together with the rails.
            if(rails==null)heroes=emptyList()
            return@LaunchedEffect
        }
        try{
            val candidates=heroCandidates(rails)
            // The same stream stays featured when its bundle changes.
            val allowed=candidates.associateBy{it.physicalKey to it.generation}
            val found=heroes.filter{it.second.record!=null && it.second.image!=null}.mapNotNull{(row,hero)->
                allowed[row.physicalKey to row.generation]?.let{it to if(it==row)hero else hero.copy(media=hero.media.copy(presentationKey=it.presentationKey,variantCount=it.variantCount))}
            }.toMutableList()
            if(found!=heroes && (found.isNotEmpty() || candidates.isEmpty()))heroes=found.toList()
            var fallback:Pair<CatalogRailRow,Media>?=null
            for(row in candidates){
                if(found.size>=HERO_LIMIT)break
                if(found.any{it.first==row})continue
                val media=vm.railMedia(row,scope.kind) ?: continue
                if(fallback==null)fallback=row to media
                val hero=localHero(context,media,language)?.takeIf{it.image!=null} ?: continue
                found+=row to hero
                if(found.size==1)heroes=found.toList()
            }
            if(found.isNotEmpty())heroes=found.toList()
            else fallback?.let{(row,media)->
                heroes=listOf(row to HeroTitle(media,null,loadProviderStage(context,media,vm.sources.find{it.id==media.source})))
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){/* The rails work without a billboard. */}
    }
    return remember(heroes){heroes.map{it.second}}
}

/** A landscape phone has little height: title and buttons must stay visible without scrolling. */
internal fun billboardHeightDp(width:Int,height:Int):Float=if(width>height && height<500)158f else (height*.5f).coerceIn(250f,520f)
@Composable internal fun billboardHeight()=LocalConfiguration.current.let{billboardHeightDp(it.screenWidthDp,it.screenHeightDp)}.dp

@Composable internal fun BillboardStage(heroes:List<HeroTitle>,pager:PagerState,list:LazyListState,active:Boolean){
    val stage=LocalCinematicStage.current ?: return
    val token=remember{Any()}
    DisposableEffect(stage,heroes,active,pager,list){
        if(active && heroes.isNotEmpty())stage.show(token,StageScene(heroes.map{it.image},1f,
            page={pager.currentPage+pager.currentPageOffsetFraction},
            scroll={if(list.firstVisibleItemIndex==0)list.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE/4}))
        else stage.clear(token)
        onDispose{stage.clear(token)}
    }
}

@Composable internal fun Billboard(heroes:List<HeroTitle>,pager:PagerState,running:Boolean,
    play:(Media)->Unit,details:(Media)->Unit,modifier:Modifier=Modifier){
    var touched by remember{mutableStateOf(false)}
    LaunchedEffect(pager){pager.interactionSource.interactions.collect{if(it is DragInteraction.Start)touched=true}}
    // Whoever is reading an explanation keeps the title it is about.
    val still=LocalHelp.current?.phase.let{it!=null && it!=HelpPhase.OFF}
    // One calm round; any swipe hands control to the viewer, and "remove animations" is respected.
    LaunchedEffect(running,still,touched,heroes.size,pager.settledPage){
        if(!running || still || touched || !motionEnabled() || pager.settledPage>=heroes.lastIndex)return@LaunchedEffect
        delay(7000L)
        pager.animateScrollToPage(pager.settledPage+1,animationSpec=tween(650,easing=FastOutSlowInEasing))
    }
    Column(modifier.fillMaxWidth().height(billboardHeight())){
        HorizontalPager(pager,Modifier.weight(1f).fillMaxWidth(),key={i->heroes.getOrNull(i)?.media?.catalogKey() ?: i}){page->
            heroes.getOrNull(page)?.let{hero->
                BillboardPage(hero,{play(hero.media)},{details(hero.media)},Modifier.graphicsLayer{
                    val distance=((pager.currentPage-page)+pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f,1f)
                    alpha=1f-distance
                })
            }
        }
        if(heroes.size>1)Row(Modifier.fillMaxWidth().padding(top=10.dp).semantics{contentDescription=tr("Uitgelicht {0} van {1}",pager.currentPage+1,heroes.size)},
            horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
            repeat(heroes.size){i->
                val width by animateDpAsState(if(i==pager.currentPage)18.dp else 6.dp,tween(220),label="dot")
                Box(Modifier.padding(horizontal=3.dp).width(width).height(4.dp).clip(CircleShape)
                    .background(if(i==pager.currentPage)Color.White else Color.White.copy(alpha=.35f)))
            }
        }
    }
}

/** The featured title before it is known: picture, title, facts, text, both buttons and the dots, each in its own place. */
@Composable internal fun BillboardPlaceholder(kind:MediaKind,modifier:Modifier=Modifier){
    val fill=placeholderFill()
    val label=if(kind==MediaKind.SERIES)tr("Uitgelichte serie laden…") else tr("Uitgelichte film laden…")
    val quiet=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.7f)
    val wide=LocalConfiguration.current.let{it.screenWidthDp>it.screenHeightDp}
    val tall=LocalConfiguration.current.screenHeightDp>=500
    val align=if(wide)Alignment.Start else Alignment.CenterHorizontally
    @Composable fun bar(fraction:Float,height:Int)=Box(Modifier.fillMaxWidth(fraction).height(height.dp).clip(RoundedCornerShape(8.dp)).background(fill))
    Column(modifier.fillMaxWidth().height(billboardHeight()).testTag("billboard-placeholder").clearAndSetSemantics{contentDescription=label}){
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal=20.dp),horizontalAlignment=align){
            Column(Modifier.weight(1f).fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterVertically)){
                if(tall){
                    Icon(if(kind==MediaKind.SERIES)Icons.Default.VideoLibrary else Icons.Default.Movie,null,Modifier.size(44.dp),tint=quiet)
                    Text(label,color=quiet,style=MaterialTheme.typography.labelLarge,maxLines=1)
                }
            }
            Column(Modifier.widthIn(max=460.dp).fillMaxWidth(),horizontalAlignment=align,verticalArrangement=Arrangement.spacedBy(10.dp)){
                bar(.78f,34)
                bar(.6f,14)
                if(tall){bar(1f,10);bar(.86f,10)}
                Row(Modifier.fillMaxWidth().padding(top=4.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    for(icon in listOf(Icons.Default.PlayArrow,Icons.Default.Info))Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(6.dp)).background(fill),contentAlignment=Alignment.Center){Icon(icon,null,tint=quiet)}
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=10.dp),horizontalArrangement=Arrangement.Center){
            repeat(HERO_LIMIT){i->Box(Modifier.padding(horizontal=3.dp).width(if(i==0)18.dp else 6.dp).height(4.dp).clip(CircleShape).background(fill))}
        }
    }
}

@Composable private fun BillboardPage(hero:HeroTitle,play:()->Unit,details:()->Unit,modifier:Modifier){
    val text=rememberMetadataCardText(hero.media,hero.record)
    val wide=LocalConfiguration.current.let{it.screenWidthDp>it.screenHeightDp}
    val align=if(wide)Alignment.Start else Alignment.CenterHorizontally
    val textAlign=if(wide)TextAlign.Start else TextAlign.Center
    Box(modifier.fillMaxSize().padding(horizontal=20.dp),contentAlignment=if(wide)Alignment.BottomStart else Alignment.BottomCenter){
        Column(Modifier.widthIn(max=460.dp).fillMaxWidth(),horizontalAlignment=align,verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(text.title,Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel=tr("Meer info"),role=Role.Button,onClick=details).semantics{heading()}.testTag("billboard-title"),color=Color.White,textAlign=textAlign,maxLines=if(wide)1 else 3,overflow=TextOverflow.Ellipsis,
                style=if(text.title.length>22)MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displaySmall)
            val facts=(listOf(text.detail)+hero.record?.details?.genres.orEmpty().take(3)).filter{it.isNotBlank()}
            if(facts.isNotEmpty())Text(facts.joinToString("  ·  "),color=Color.White.copy(alpha=.86f),textAlign=textAlign,maxLines=1,
                overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelLarge)
            hero.record?.overview?.takeIf{it.isNotBlank() && LocalConfiguration.current.screenHeightDp>=500}?.let{
                Text(it,color=Color.White.copy(alpha=.72f),textAlign=textAlign,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth().padding(top=4.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                val series=hero.media.kind==MediaKind.SERIES
                Button(onClick=play,modifier=Modifier.helpTopic("billboard.play").weight(1f).height(48.dp),shape=RoundedCornerShape(6.dp),contentPadding=PaddingValues(horizontal=8.dp),
                    colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){
                    Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(6.dp))
                    Text(if(series)tr("Afleveringen") else tr("Afspelen"),maxLines=1,fontWeight=FontWeight.Bold)
                }
                Button(onClick=details,modifier=Modifier.helpTopic("billboard.info").weight(1f).height(48.dp),shape=RoundedCornerShape(6.dp),contentPadding=PaddingValues(horizontal=8.dp),
                    colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF6B6B76).copy(alpha=.55f),contentColor=Color.White)){
                    Icon(Icons.Default.Info,null);Spacer(Modifier.width(6.dp))
                    Text(tr("Meer info"),maxLines=1,fontWeight=FontWeight.Bold)
                }
            }
        }
    }
}
