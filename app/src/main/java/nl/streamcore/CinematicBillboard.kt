package nl.streamcore

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

internal const val HERO_LIMIT=5
private const val HERO_CANDIDATES=60
private const val HERO_BEST=30

/**
 * Once per bundle: the newest and most popular titles of all rails that are shown, then the top of the first rails in the
 * order in which the user sees them. Those are described first, so there is a picture among them early on.
 */
internal fun heroCandidates(rails:List<CatalogRail>,ranking:CatalogRanking?=null,limit:Int=HERO_CANDIDATES):List<CatalogRailRow>{
    val best=if(ranking==null)emptyList() else rails.asSequence().flatMap{it.cards.asSequence().take(HERO_BEST)}.distinctBy{it.presentationKey}
        .sortedByDescending(ranking::of).take(HERO_BEST).toList()
    return (best.asSequence()+rails.asSequence().take(4).flatMap{it.cards.asSequence().take(10)}).distinctBy{it.presentationKey}.take(limit).toList()
}

/** Which stream was featured, and how many versions its bundle had. */
internal data class FeaturedRef(val source:String,val id:String,val versions:Int=1)
internal fun formatFeatured(ref:FeaturedRef)="${ref.versions}\n${ref.source}\n${ref.id}"
internal fun parseFeatured(value:String?):FeaturedRef?=value?.split("\n",limit=3)?.takeIf{it.size==3 && it[1].isNotBlank() && it[2].isNotBlank()}
    ?.let{(versions,source,id)->FeaturedRef(source,id,versions.toIntOrNull()?.coerceAtLeast(1) ?: 1)}

/** A featured title stays the same page when its bundle changes. */
internal val HeroTitle.place get()=media.source+":"+media.id
/** The same film or series, also when another stream of it was found. */
internal fun HeroTitle.sameTitle(other:HeroTitle)=place==other.place || media.presentationKey!=null && media.presentationKey==other.media.presentationKey ||
    record!=null && other.record!=null && record.provider==other.record.provider && record.externalId==other.record.externalId && record.kind==other.record.kind
/** The new titles, then the one that was there already: it keeps its turn and never moves out from under the viewer. */
internal fun featuredOrder(fresh:List<HeroTitle>,kept:HeroTitle?,limit:Int=HERO_LIMIT):List<HeroTitle> =
    if(kept==null)fresh.take(limit) else fresh.filterNot{it.sameTitle(kept)}.take(limit-1)+kept

/** The title of an earlier visit, only when these sources, filters and this profile still show it. */
internal suspend fun MainModel.keptMedia(ref:FeaturedRef,scope:CatalogBrowseScope):Media?=try{
    if(ref.source !in scope.sources)null else withContext(Dispatchers.IO){
        dao.shownRow(ref.source,scope.kind.name,ref.id)?.let{engine.crypto.media(it)}?.takeIf{scope.canonicalEligible(dao,it)}?.copy(variantCount=ref.versions)
    }
}catch(e:CancellationException){throw e}catch(_:Exception){null}

/**
 * The title that was kept from an earlier visit is there at once; the rails of a large catalog take seconds. The new titles
 * come before it, and the first of them is kept for the next visit, so that one starts with another title.
 * Titles with a real backdrop win. Without any metadata add-on the first title keeps its own provider poster.
 */
@Composable internal fun rememberHeroes(vm:MainModel,scope:CatalogBrowseScope,mode:CatalogRailMode,rails:List<CatalogRail>?,enabled:Boolean,featured:Boolean=true,ranking:CatalogRanking?=null):List<HeroTitle>{
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    val request=remember(scope){scope.request()}
    var heroes by remember(request,mode,language){mutableStateOf<List<HeroTitle>>(emptyList())}
    LaunchedEffect(request,mode,language,rails,enabled,featured){
        // Ineligible or hidden titles disappear together with the rails.
        if(rails==null || !featured)heroes=emptyList()
        if(!enabled || !featured)return@LaunchedEffect
        try{
            val before=heroes.firstOrNull{it.kept}
            val media=(before?.let{FeaturedRef(it.media.source,it.media.id,it.media.variantCount)} ?: vm.browsePreferences.featured(scope.kind).takeIf{heroes.isEmpty()})
                ?.let{vm.keptMedia(it,scope)}
            var kept=when{
                media==null->null
                before!=null->before
                else->localHero(context,media,language)?.takeIf{it.image!=null}?.copy(kept=true)
            }
            if(rails==null){
                // Without metadata the picture comes from the provider; that must never hold up the new titles.
                if(kept==null && media!=null)kept=HeroTitle(media,null,loadProviderStage(context,media,vm.sources.find{it.id==media.source}),kept=true)
                heroes=listOfNotNull(kept)
                return@LaunchedEffect
            }
            val candidates=withContext(Dispatchers.Default){heroCandidates(rails,ranking)}
            if(candidates.isEmpty()){heroes=emptyList();return@LaunchedEffect}
            val rows=rails.asSequence().flatMap{it.cards}
            // The same stream stays featured when its bundle changes.
            kept=kept?.let{hero->rows.firstOrNull{it.source==hero.media.source && it.id==hero.media.id}?.let{hero.inBundle(it)} ?: hero}
            val allowed=candidates.associateBy{it.physicalKey}
            val found=heroes.filter{!it.kept && it.record!=null && it.image!=null}
                .mapNotNull{hero->allowed[PhysicalCatalogKey(hero.media.source,hero.media.id)]?.let{hero.inBundle(it)}}.toMutableList()
            if(found.isNotEmpty() || heroes.all{it.kept})featuredOrder(found,kept).let{if(it!=heroes)heroes=it}
            val limit=if(kept==null)HERO_LIMIT else HERO_LIMIT-1
            var fallback:Media?=null
            for(row in candidates){
                if(found.size>=limit)break
                if(found.any{it.media.source==row.source && it.media.id==row.id})continue
                val next=vm.engine.cards.resolve(row,scope.kind) ?: continue
                if(fallback==null)fallback=next
                val hero=localHero(context,next,language)?.takeIf{it.image!=null} ?: continue
                if(kept?.sameTitle(hero)==true)continue
                found+=hero
                // Somebody who still sees a placeholder gets the first one now; next to a kept title they come together.
                if(found.size==1 && kept==null)heroes=found.toList()
            }
            if(found.isEmpty() && kept?.record==null)fallback?.let{next->
                val plain=HeroTitle(next,null,null)
                if(kept?.sameTitle(plain)!=true)found+=plain.copy(image=loadProviderStage(context,next,vm.sources.find{it.id==next.source}))
            }
            heroes=featuredOrder(found,kept)
            (found.firstOrNull() ?: kept)?.media?.let{vm.browsePreferences.setFeatured(scope.kind,FeaturedRef(it.source,it.id,it.variantCount))}
        }catch(e:CancellationException){throw e}catch(_:Exception){/* The rails work without a billboard. */}
    }
    return heroes
}
private fun HeroTitle.inBundle(row:CatalogRailRow)=if(media.presentationKey==row.presentationKey && media.variantCount==row.variantCount)this
    else copy(media=media.copy(presentationKey=row.presentationKey,variantCount=row.variantCount))

/** A landscape phone has little height: title and buttons must stay visible without scrolling. */
internal fun billboardHeightDp(width:Int,height:Int):Float=if(width>height && height<500)158f else (height*.5f).coerceIn(250f,520f)
@Composable internal fun billboardHeight()=LocalConfiguration.current.let{billboardHeightDp(it.screenWidthDp,it.screenHeightDp)}.dp

/** How long a featured title stays, and how often its bar moves: less than a pixel at a time. */
internal const val HERO_TURN_MS=7000
private const val HERO_TICK_MS=100
/** Going from the last title to the first is a short fade, not a slide back past all the others. */
internal class BillboardLight{var value by mutableFloatStateOf(1f)}

@Composable internal fun BillboardStage(heroes:List<HeroTitle>,pager:PagerState,list:LazyListState,active:Boolean,light:BillboardLight){
    val stage=LocalCinematicStage.current ?: return
    val token=remember{Any()}
    val last=remember(pager,list){arrayOfNulls<StageScene>(1)}
    DisposableEffect(stage,heroes,active,pager,list){
        if(active && heroes.isNotEmpty()){
            val images=heroes.map{it.image}
            // The picture in view stays when others join, so there is nothing to fade.
            val seen=last[0]?.let{it.images.getOrNull(it.page().roundToInt().coerceIn(0,it.images.lastIndex))}
            val scene=last[0]?.takeIf{seen!=null && images.any{it===seen}}?.also{it.images=images} ?: StageScene(images,1f,
                page={pager.currentPage+pager.currentPageOffsetFraction},
                scroll={if(list.firstVisibleItemIndex==0)list.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE/4},light={light.value})
            last[0]=scene
            stage.show(token,scene)
        }else{last[0]=null;stage.clear(token)}
        onDispose{stage.clear(token)}
    }
}

/** A finger that rests on the featured title pauses it. After such a hold, letting go does not press what is underneath. */
private fun Modifier.holding(held:(Boolean)->Unit)=pointerInput(Unit){
    awaitEachGesture{
        val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
        var moved=false
        held(true)
        try{
            while(true){
                val event=awaitPointerEvent(PointerEventPass.Initial)
                val change=event.changes.firstOrNull{it.id==down.id}
                if(change!=null && (change.position-down.position).getDistance()>viewConfiguration.touchSlop)moved=true
                if(event.changes.none{it.pressed}){
                    if(!moved && change!=null && change.uptimeMillis-down.uptimeMillis>=viewConfiguration.longPressTimeoutMillis)event.changes.forEach{it.consume()}
                    break
                }
            }
        }finally{held(false)}
    }
}

@Composable internal fun Billboard(heroes:List<HeroTitle>,pager:PagerState,running:Boolean,
    play:(Media)->Unit,details:(Media)->Unit,modifier:Modifier=Modifier,light:BillboardLight=remember{BillboardLight()},motion:Boolean=motionEnabled()){
    var held by remember{mutableStateOf(false)}
    var spent by remember{mutableIntStateOf(0)}
    val context=LocalContext.current
    // Whoever is reading an explanation keeps the title it is about; so does whoever has the screen read aloud.
    val still=LocalHelp.current?.phase.let{it!=null && it!=HelpPhase.OFF} || !motion ||
        remember(context,running){context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled==true}
    val going=running && !still && !held && heroes.size>1
    val place=heroes.getOrNull(pager.settledPage)?.place
    val moving=rememberCoroutineScope()
    LaunchedEffect(place){spent=0}
    LaunchedEffect(going,place,heroes.size){
        if(!going)return@LaunchedEffect
        while(spent<HERO_TURN_MS){delay(HERO_TICK_MS.toLong());spent+=HERO_TICK_MS}
        // Outside this effect, because arriving at the next title ends it.
        moving.launch{
            try{
                if(pager.settledPage<heroes.lastIndex)pager.animateScrollToPage(pager.settledPage+1,animationSpec=tween(650,easing=FastOutSlowInEasing))
                else{
                    animate(1f,0f,animationSpec=tween(260)){value,_->light.value=value}
                    if(!held)pager.scrollToPage(0)
                    animate(0f,1f,animationSpec=tween(420)){value,_->light.value=value}
                }
            }finally{light.value=1f;spent=0}
        }
    }
    Column(modifier.fillMaxWidth().height(billboardHeight()).holding{held=it}){
        HorizontalPager(pager,Modifier.weight(1f).fillMaxWidth(),key={i->heroes.getOrNull(i)?.place ?: i}){page->
            heroes.getOrNull(page)?.let{hero->
                BillboardPage(hero,{play(hero.media)},{details(hero.media)},Modifier.graphicsLayer{
                    val distance=((pager.currentPage-page)+pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f,1f)
                    alpha=(1f-distance)*light.value
                })
            }
        }
        // The room of the dots is always there, so the title does not move up when others join.
        if(heroes.size<2)Spacer(Modifier.height(14.dp))
        else Row(Modifier.fillMaxWidth().padding(top=10.dp).semantics{contentDescription=tr("Uitgelicht {0} van {1}",pager.currentPage+1,heroes.size)},
            horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
            repeat(heroes.size){i->
                val current=i==pager.currentPage
                val width by animateDpAsState(if(current)28.dp else 6.dp,tween(220),label="dot")
                Box(Modifier.padding(horizontal=3.dp).width(width).height(4.dp).clip(CircleShape).drawBehind{
                    drawRect(Color.White.copy(alpha=.35f))
                    // The bar of the title in view fills while its turn runs. Without rotation it is simply full.
                    if(current)drawRect(Color.White,size=size.copy(width=if(still)size.width else size.width*(spent.toFloat()/HERO_TURN_MS).coerceIn(0f,1f)))
                })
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
            repeat(HERO_LIMIT){i->Box(Modifier.padding(horizontal=3.dp).width(if(i==0)28.dp else 6.dp).height(4.dp).clip(CircleShape).background(fill))}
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
