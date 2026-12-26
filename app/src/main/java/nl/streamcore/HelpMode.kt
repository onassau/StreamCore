package nl.streamcore

import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.*
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal enum class HelpPhase{OFF,PICK,STORY}
/** One page of the story. A page of the tour looks for its topic only once its screen is open. */
internal class HelpCard(val step:HelpStep,val screen:String?=null,val topic:String?=null,var anchor:HelpAnchorNode?=null)

/** One per window: what can be explained there, and what is being explained now. */
internal class HelpController{
    var phase by mutableStateOf(HelpPhase.OFF);private set
    var cards by mutableStateOf(emptyList<HelpCard>());private set
    var index by mutableIntStateOf(0);private set
    var tour by mutableStateOf(false);private set
    /** Counts taps on something without an explanation, so the hint can answer. */
    var missed by mutableIntStateOf(0);private set
    internal var host:LayoutCoordinates?=null
    private val anchors=LinkedHashSet<HelpAnchorNode>()
    private var book:HelpBook?=null
    private var entering:Job?=null
    private var finished:()->Unit={}
    val card get()=cards.getOrNull(index)
    fun add(node:HelpAnchorNode){anchors+=node}
    fun remove(node:HelpAnchorNode){anchors-=node}

    /** Everything stays where it is; the next tap explains instead of opens. */
    fun start(book:HelpBook){this.book=book;tour=false;finished={};cards=emptyList();index=0;phase=HelpPhase.PICK}
    fun startTour(book:HelpBook,finish:()->Unit){
        this.book=book;tour=true;finished=finish;cards=book.tour.map{HelpCard(it.step,it.screen,it.topic)};index=0
        if(cards.isEmpty())close() else phase=HelpPhase.STORY
    }
    fun close(){entering?.cancel();phase=HelpPhase.OFF;cards=emptyList();index=0;val done=finished;finished={};tour=false;done()}
    fun next(){if(index<cards.lastIndex)index++ else if(tour)close() else stopStory()}
    fun previous(){if(index>0)index--}
    /** Back to choosing something else. */
    fun stopStory(){cards=emptyList();index=0;phase=HelpPhase.PICK}

    internal fun bounds(node:HelpAnchorNode):Rect?{
        val h=host?.takeIf{it.isAttached} ?: return null;val c=node.placed?.takeIf{it.isAttached && node.isAttached} ?: return null
        return h.localBoundingBoxOf(c,true).takeIf{it.width>=8f && it.height>=8f}
    }
    private fun shown()=anchors.filter{!it.covered() && book?.topics?.containsKey(it.topic)==true}.mapNotNull{n->bounds(n)?.let{n to it}}
    fun find(topic:String):HelpAnchorNode?=shown().filter{it.first.topic==topic}.minWithOrNull(compareBy({it.second.top},{it.second.left}))?.first
    fun pick(at:Offset,scope:CoroutineScope){
        val hit=shown().filter{it.second.contains(at)}.maxWithOrNull(compareBy<Pair<HelpAnchorNode,Rect>>{it.first.depth()}.thenByDescending{it.second.width*it.second.height})?.first
        if(hit==null){missed++;return}
        val enter=hit.enter;val then=hit.then
        if(enter==null || then==null){tell(hit);return}
        // A tab opens its screen first: the explanation is about what then appears.
        entering?.cancel();enter()
        entering=scope.launch{
            var target:HelpAnchorNode?=null
            for(i in 0 until 12){delay(100);target=find(then);if(target!=null && i>=4)break}
            if(phase==HelpPhase.PICK)tell(target ?: hit)
        }
    }
    private fun tell(node:HelpAnchorNode){
        val b=book ?: return;val topic=b.topics[node.topic] ?: return
        val parts=shown().filter{(n,_)->n.owner{it.topic in b.topics}===node}
        val spots=parts.associate{(n,r)->HelpSpot(n.topic,r.top,r.left) to n}
        cards=helpStory(b,topic,spots.keys.toList()).map{(step,spot)->HelpCard(step,anchor=spot?.let(spots::get) ?: node)}
        index=0;if(cards.isNotEmpty())phase=HelpPhase.STORY
    }
}
internal val LocalHelp=compositionLocalOf<HelpController?>{null}
/** True for screens that are composed but lie under another one. */
internal val LocalHelpCovered=compositionLocalOf{false}

/** Marks something that help can explain. [topic] is an entry in assets/help; [enter] and [then] lead to another screen first. */
internal fun Modifier.helpTopic(topic:String,enter:(()->Unit)?=null,then:String?=null):Modifier=this then HelpAnchorElement(topic,enter,then)
private data class HelpAnchorElement(val topic:String,val enter:(()->Unit)?,val then:String?):ModifierNodeElement<HelpAnchorNode>(){
    override fun create()=HelpAnchorNode(topic,enter,then)
    override fun update(node:HelpAnchorNode){node.topic=topic;node.enter=enter;node.then=then}
    override fun InspectorInfo.inspectableProperties(){name="helpTopic";value=topic}
}
/** Costs one reference per element. Positions are only read at the moment somebody asks for help. */
internal class HelpAnchorNode(var topic:String,var enter:(()->Unit)?,var then:String?):Modifier.Node(),LayoutAwareModifierNode,CompositionLocalConsumerModifierNode,ObserverModifierNode,TraversableNode{
    override val traverseKey:Any get()=KEY
    var placed:LayoutCoordinates?=null
    private var registry:HelpController?=null
    override fun onAttach(){register()}
    override fun onObservedReadsChanged(){register()}
    private fun register(){
        var next:HelpController?=null
        observeReads{next=currentValueOf(LocalHelp)}
        if(next!==registry){registry?.remove(this);registry=next;next?.add(this)}
    }
    override fun onDetach(){registry?.remove(this);registry=null;placed=null}
    override fun onPlaced(coordinates:LayoutCoordinates){placed=coordinates}
    fun covered()=!isAttached || currentValueOf(LocalHelpCovered)
    fun depth():Int{var n=0;if(isAttached)traverseAncestors(KEY){n++;true};return n}
    /** The nearest larger element that has an explanation of its own. */
    fun owner(known:(HelpAnchorNode)->Boolean):HelpAnchorNode?{
        var found:HelpAnchorNode?=null
        if(isAttached)traverseAncestors(KEY){n->if(n is HelpAnchorNode && known(n)){found=n;false}else true}
        return found
    }
    private companion object{const val KEY="nl.streamcore.help"}
}

/** Wrap once around everything in a window. Without help it only passes the content on. */
@Composable internal fun HelpHost(help:HelpController,modifier:Modifier=Modifier,go:(String)->Unit={},content:@Composable BoxScope.()->Unit){
    var focus by remember{mutableStateOf<Rect?>(null)}
    val strength=animateFloatAsState(if(help.phase==HelpPhase.STORY)1f else 0f,tween(260),label="help dim")
    val scope=rememberCoroutineScope()
    Box(modifier.onPlaced{help.host=it}){
        Box(Modifier.matchParentSize().spotlight(strength,help.phase!=HelpPhase.OFF){focus}.then(if(help.phase!=HelpPhase.PICK)Modifier else Modifier.pointerInput(help){
            // The press is taken away from buttons, but dragging still works: scrolling along is part of exploring.
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial);down.consume()
                var moved=false
                while(true){
                    val change=awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull{it.id==down.id} ?: break
                    if((change.position-down.position).getDistance()>viewConfiguration.touchSlop)moved=true
                    if(!change.pressed){if(!moved){change.consume();help.pick(down.position,scope)};break}
                }
            }
        }).then(if(help.phase==HelpPhase.STORY)Modifier.clearAndSetSemantics{} else Modifier)){CompositionLocalProvider(LocalHelp provides help){content()}}
        if(help.phase!=HelpPhase.OFF){
            BackHandler{if(help.phase==HelpPhase.STORY && !help.tour){help.stopStory()}else help.close()}
        }
        if(help.phase==HelpPhase.PICK)HelpHint(help,Modifier.align(Alignment.BottomCenter))
        if(help.phase==HelpPhase.STORY)HelpStoryLayer(help,go){focus=it}
    }
}
/** Lights [focus]: the same frame is drawn twice, blurred and dimmed everywhere and sharp only there. */
@Composable private fun Modifier.spotlight(strength:State<Float>,active:Boolean,focus:()->Rect?):Modifier{
    if(!active && strength.value==0f)return this
    val sharp=rememberGraphicsLayer();val soft=rememberGraphicsLayer()
    val target=focus()
    val rect=remember{Animatable(target ?: Rect.Zero,Rect.VectorConverter)}
    var last by remember{mutableStateOf(target)}
    LaunchedEffect(target){
        if(target!=null){if(last==null)rect.snapTo(target) else rect.animateTo(target,spring(dampingRatio=.85f,stiffness=380f));last=target}
    }
    val hole by animateFloatAsState(if(target==null)0f else 1f,tween(220),label="help hole")
    val accent=MaterialTheme.colorScheme.primary
    return drawWithContent{
        val s=strength.value
        if(s<=0f){drawContent();return@drawWithContent}
        val whole=this
        sharp.record(IntSize(size.width.roundToInt(),size.height.roundToInt())){whole.drawContent()}
        val radius=7.dp.toPx()*s
        soft.renderEffect=if(Build.VERSION.SDK_INT>=31 && radius>=.5f)BlurEffect(radius,radius,TileMode.Clamp) else null
        soft.record(IntSize(size.width.roundToInt(),size.height.roundToInt())){drawLayer(sharp)}
        drawLayer(soft)
        drawRect(Color.Black,alpha=.58f*s)
        val r=rect.value
        if(hole>0f && r.width>0f){
            val gap=6.dp.toPx();val inset=2.dp.toPx()
            val box=Rect((r.left-gap).coerceAtLeast(inset),(r.top-gap).coerceAtLeast(inset),(r.right+gap).coerceAtMost(size.width-inset),(r.bottom+gap).coerceAtMost(size.height-inset))
            val corner=CornerRadius(14.dp.toPx())
            val path=Path().apply{addRoundRect(RoundRect(box,corner))}
            sharp.alpha=1f
            clipPath(path){drawRect(Color.Black,alpha=hole*s);drawLayer(sharp)}
            if(hole<1f)drawPath(path,Color.Black,alpha=.58f*(1f-hole))
            drawPath(path,accent,alpha=.9f*hole*s,style=Stroke(1.5.dp.toPx()))
        }
    }
}
@Composable private fun HelpHint(help:HelpController,modifier:Modifier){
    val shake=remember{Animatable(0f)}
    LaunchedEffect(help.missed){if(help.missed>0){shake.snapTo(1f);shake.animateTo(0f,spring(dampingRatio=.25f,stiffness=700f))}}
    Surface(modifier.navigationBarsPadding().padding(start=16.dp,end=16.dp,bottom=96.dp).graphicsLayer{translationX=shake.value*10.dp.toPx()}.testTag("help-hint"),
        shape=CircleShape,color=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary,shadowElevation=10.dp){
        Row(Modifier.padding(start=18.dp,end=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Icon(Icons.Default.TouchApp,null,Modifier.size(20.dp))
            Text(tr("Tik iets aan voor uitleg. Scrollen kan gewoon."),Modifier.weight(1f,false).semantics{liveRegion=LiveRegionMode.Polite},style=MaterialTheme.typography.labelLarge)
            IconButton(onClick=help::close,modifier=Modifier.testTag("help-close")){Icon(Icons.Default.Close,tr("Hulp sluiten"))}
        }
    }
}
@Composable private fun HelpStoryLayer(help:HelpController,go:(String)->Unit,light:(Rect?)->Unit){
    val card=help.card ?: return
    val context=LocalContext.current
    val density=LocalDensity.current
    // Whoever has the screen read aloud decides when to go on.
    val manual=remember{(context.getSystemService(AccessibilityManager::class.java))?.isTouchExplorationEnabled==true}
    var held by remember{mutableStateOf(false)}
    val stopped by rememberUpdatedState(held || manual)
    var progress by remember{mutableFloatStateOf(0f)}
    var rect by remember{mutableStateOf<Rect?>(null)}
    var ready by remember{mutableStateOf(false)}
    var box by remember{mutableStateOf(IntSize.Zero)}
    LaunchedEffect(card){
        progress=0f
        card.screen?.let(go)
        if(card.topic!=null){
            if(card.screen!=null)delay(350)
            var tries=0
            while(isActive && tries++<30){card.anchor=help.find(card.topic);if(card.anchor!=null)break;delay(100)}
        }
        rect=card.anchor?.let(help::bounds);light(rect);ready=true
        val total=helpMillis(card.step).toFloat();var before=withFrameMillis{it};var passed=0f;var checked=0f
        while(isActive){
            val now=withFrameMillis{it};val step=(now-before).coerceAtMost(100);before=now
            if(!stopped){passed+=step;progress=(passed/total).coerceAtMost(1f)}
            checked+=step
            // Artwork may still arrive and push things aside; the light follows.
            if(checked>400){checked=0f;val r=card.anchor?.let(help::bounds);if(r!=rect){rect=r;light(r)}}
            if(passed>=total){help.next();break}
        }
    }
    DisposableEffect(Unit){onDispose{light(null)}}
    val next=tr("Volgende");val previous=tr("Vorige")
    Box(Modifier.fillMaxSize().onSizeChanged{box=it}.pointerInput(help){
        detectTapGestures(onPress={held=true;tryAwaitRelease();held=false},onLongPress={}){at->if(at.x<size.width*.35f)help.previous() else help.next()}
    }.testTag("help-story")){
        val place=rect
        val below=place==null || with(density){(box.height-place.bottom).toDp()}>=250.dp
        val above=place!=null && !below && with(density){place.top.toDp()}>=300.dp
        val edge=with(density){if(place==null)0 else if(below)place.bottom.roundToInt()+18.dp.roundToPx() else 0}
        val align=when{place==null->Alignment.Center;below->Alignment.TopCenter;above->Alignment.BottomCenter;else->Alignment.BottomCenter}
        val lift=if(above)with(density){(box.height-place!!.top).toDp()+18.dp} else 0.dp
        if(ready)AnimatedContent(card,Modifier.align(align).then(if(below && place!=null)Modifier.offset{IntOffset(0,edge)} else Modifier).padding(bottom=lift)
            .then(if(!below && !above)Modifier.navigationBarsPadding().padding(bottom=16.dp) else Modifier),
            transitionSpec={(fadeIn(tween(220,60))+slideInVertically(tween(260)){it/8}) togetherWith fadeOut(tween(90)) using SizeTransform(clip=false)},label="help card"){c->
            Surface(Modifier.padding(horizontal=20.dp).widthIn(max=460.dp).semantics(mergeDescendants=true){
                liveRegion=LiveRegionMode.Polite
                customActions=listOf(CustomAccessibilityAction(next){help.next();true},CustomAccessibilityAction(previous){help.previous();true})
            }.testTag("help-card"),shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer.copy(alpha=.96f),shadowElevation=12.dp){
                Column(Modifier.padding(horizontal=20.dp,vertical=18.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(c.step.title,style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.onSurface)
                    Text(c.step.text,style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // The cross makes room when the thing being explained stands in the corner it would cover.
        val corner=place!=null && with(density){place.top.toDp()<72.dp && (box.width-place.right).toDp()<56.dp && place.width.toDp()<96.dp}
        val aside=if(corner)with(density){(box.width-place!!.left).toDp()} else 0.dp
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha=.6f),Color.Transparent))).statusBarsPadding().padding(start=12.dp,end=4.dp,top=8.dp)){
            Row(Modifier.fillMaxWidth().padding(end=8.dp).height(2.dp).semantics{contentDescription=tr("Stap {0} van {1}",help.index+1,help.cards.size)},horizontalArrangement=Arrangement.spacedBy(4.dp)){
                help.cards.forEachIndexed{i,_->Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(Color.White.copy(alpha=.32f)).drawBehind{
                    val done=if(i<help.index)1f else if(i==help.index)progress else 0f
                    drawRect(Color.White,size=Size(size.width*done,size.height))
                })}
            }
            Row(Modifier.padding(end=aside),verticalAlignment=Alignment.CenterVertically){
                Text(if(help.tour)tr("Rondleiding") else tr("Uitleg"),Modifier.weight(1f),style=MaterialTheme.typography.labelLarge,color=Color.White)
                IconButton(onClick=help::close,modifier=Modifier.testTag("help-close")){Icon(Icons.Default.Close,if(help.tour)tr("Rondleiding sluiten") else tr("Hulp sluiten"),tint=Color.White)}
            }
        }
    }
}
