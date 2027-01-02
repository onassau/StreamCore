package nl.streamcore

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal const val GUIDE_DAYS=7
private const val HALF_HOUR=30*60_000L
private val minuteWidth=4.dp
private val channelWidth=72.dp
private val rowHeight=68.dp
private val foldWidth=56.dp
/** What is on now, from dark to bright, readable with white text along its whole length. */
private val onAir=Brush.horizontalGradient(listOf(Color(0xFF0B1D4D),Color(0xFF1A45D0)))

/** A piece of one channel's day; without a programme the guide of the source has a hole there. */
internal data class GuideBlock(val start:Long,val end:Long,val programme:VisibleProgramme?)
/**
 * The day of one channel without overlap and without holes, so every block stands exactly under its time.
 * Guides repeat programmes and let them run into each other; the next one then ends the previous one.
 */
internal fun guideBlocks(programmes:List<VisibleProgramme>,start:Long,end:Long):List<GuideBlock>{
    val blocks=mutableListOf<GuideBlock>();var at=start
    val sorted=programmes.filter{it.end>it.start && it.end>start && it.start<end}.sortedWith(compareBy({it.start},{-it.end})).distinctBy{it.start}
    sorted.forEachIndexed{i,p->
        val from=maxOf(p.start,at);val until=minOf(p.end,end,sorted.getOrNull(i+1)?.start ?: Long.MAX_VALUE)
        if(until<=from)return@forEachIndexed
        if(from>at)blocks+=GuideBlock(at,from,null)
        blocks+=GuideBlock(from,until,p);at=until
    }
    if(at<end)blocks+=GuideBlock(at,end,null)
    return blocks
}
internal fun guideDayLabel(date:LocalDate,today:LocalDate):String=when(date){
    today->tr("Vandaag")
    today.plusDays(1)->tr("Morgen")
    else->date.format(DateTimeFormatter.ofPattern("EEE d",AppLanguage.locale)).replaceFirstChar{it.titlecase(AppLanguage.locale)}
}
internal fun guideTime(t:Long):String=Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
/** The programmes that a search is about; empty when only the name of the channel was found. */
internal fun guideHits(programmes:List<VisibleProgramme>,terms:List<String>,whole:String=""):List<VisibleProgramme> =
    if(terms.isEmpty())emptyList() else programmes.filter{p->terms.all{p.normalizedTitle.contains(it)} || whole.isNotEmpty() && p.normalizedTitle.contains(whole)}

/** A stretch of the day in which no channel has a hit; it takes the width of a few dots. */
internal data class GuideFold(val from:Long,val until:Long)
private const val FOLD_EDGE=15*60_000L
private const val FOLD_LEAST=60*60_000L
/** The time between the [hits] of all channels together, as they share one axis. What stands right next to a hit stays in sight. */
internal fun guideFolds(hits:List<GuideSpan>,start:Long,end:Long):List<GuideFold>{
    if(hits.isEmpty())return emptyList()
    val folds=mutableListOf<GuideFold>();var from=start;var over=start
    for(h in hits.sortedBy{it.start}){
        if(h.start-FOLD_EDGE-from>=FOLD_LEAST)folds+=GuideFold(from,h.start-FOLD_EDGE)
        over=maxOf(over,h.end);from=over+FOLD_EDGE
    }
    if(end-from>=FOLD_LEAST)folds+=GuideFold(from,end)
    return folds
}
/** Where a time stands on the timeline, and which time stands at a place. The hours, the rows and the line of now all ask here. */
@Stable internal class GuideAxis(val start:Long,val end:Long,private val perMilli:Float,val folds:List<GuideFold> =emptyList(),private val dots:Float=0f){
    /** The fold that is being opened, from 0 to 1. Only read while measuring and placing. */
    var opening by mutableStateOf<GuideFold?>(null);private set
    private var stretch by mutableFloatStateOf(0f)
    suspend fun open(f:GuideFold){
        if(opening!=null || f !in folds)return
        opening=f;animate(0f,1f,animationSpec=tween(300)){v,_->stretch=v}
    }
    fun width(f:GuideFold)=if(f==opening)dots+((f.until-f.from)*perMilli-dots)*stretch else dots
    fun x(time:Long):Float{
        var x=0f;var at=start
        for(f in folds){
            if(time<=f.from)break
            x+=(f.from-at)*perMilli
            if(time<f.until)return x+width(f)*(time-f.from)/(f.until-f.from)
            x+=width(f);at=f.until
        }
        return x+(time-at)*perMilli
    }
    fun time(x:Float):Long{
        var left=x;var at=start
        for(f in folds){
            val before=(f.from-at)*perMilli
            if(left<=before)break
            left-=before
            if(left<width(f))return f.from+((f.until-f.from)*(left/width(f)).toDouble()).toLong()
            left-=width(f);at=f.until
        }
        return at+(left/perMilli).toLong()
    }
    /** The part of [b] that is not hidden at its edges; null when all of it is in a fold. */
    fun shown(b:GuideBlock):GuideFold?{
        val from=folds.find{b.start>=it.from && b.start<it.until}?.until ?: b.start
        val until=folds.find{b.end>it.from && b.end<=it.until}?.from ?: b.end
        return if(until>from)GuideFold(from,until) else null
    }
    /** How much time of [part] is drawn at full width. */
    fun visible(part:GuideFold)=part.until-part.from-folds.sumOf{(minOf(it.until,part.until)-maxOf(it.from,part.from)).coerceAtLeast(0)}
}
/** What is on now or comes first; when all of it is over, the last one. */
internal fun nearestHit(hits:List<GuideBlock>,now:Long):GuideBlock? =hits.filter{it.end>now}.minByOrNull{it.start} ?: hits.maxByOrNull{it.start}
internal enum class GuideSide{BEFORE,AFTER}
/** The closest hit that is out of sight, and where; null while the row shows one or has none. */
internal fun hiddenHit(hits:List<GuideBlock>,from:Long,until:Long):Pair<GuideSide,GuideBlock>?{
    if(hits.any{it.end>from && it.start<until})return null
    val after=hits.filter{it.start>=until}.minByOrNull{it.start};val before=hits.filter{it.end<=from}.maxByOrNull{it.end}
    return when{
        after==null->before?.let{GuideSide.BEFORE to it}
        before==null || after.start-until<=from-before.end->GuideSide.AFTER to after
        else->GuideSide.BEFORE to before
    }
}
internal fun guideTimes(p:VisibleProgramme)=guideTime(p.start)+" – "+guideTime(p.end)

/** One horizontal position for the hours and all channels together. */
@Stable internal class GuideScroll(initial:Float=Float.NaN){
    var offset by mutableFloatStateOf(initial);private set
    private var max=0f
    val placed get()=!offset.isNaN()
    val state=ScrollableState{delta->
        val before=offset;offset=(before+delta).coerceIn(0f,max);offset-before
    }
    var axis by mutableStateOf<GuideAxis?>(null);private set
    private var view=0f
    /** Another day or another fold keeps the time of day where it was; the first time it is [now]. */
    fun place(next:GuideAxis,viewport:Float,now:Long){
        val old=axis
        val place=when{
            !placed->guideTarget(next,now,viewport)
            old==null->offset
            else->guideTarget(next,old.time(offset+viewport/4)-old.start+next.start,viewport)
        }
        axis=next;view=viewport;max=(next.x(next.end)-viewport).coerceAtLeast(0f)
        val to=place.coerceIn(0f,max)
        if(to!=offset)offset=to
    }
    suspend fun toTime(time:Long){axis?.let{to(guideTarget(it,time,view))}}
    suspend fun to(target:Float){if(placed)state.animateScrollBy(target.coerceIn(0f,max)-offset)}
    companion object{val saver=Saver<GuideScroll,Float>({it.offset.takeIf{_->it.placed} ?: -1f},{GuideScroll(if(it<0f)Float.NaN else it)})}
}
@Composable internal fun rememberMinute():State<Long> =
    produceState(System.currentTimeMillis()){while(true){delay(60_000L-System.currentTimeMillis()%60_000L);value=System.currentTimeMillis()}}

/**
 * Channels below each other, time from left to right. The channels stay at the left and the hours at the top;
 * a swipe in any row moves all of them. Only what is near the screen is composed.
 * A search keeps the timeline: it goes to the first hit, lights up the hits and points to those out of sight.
 * Long stretches without any hit are [folds]: a few dots, that a tap fills in again for all rows.
 */
@Composable internal fun GuideTimeline(count:Int,key:(Int)->Any,channel:(Int)->Media?,programmes:@Composable (Media)->List<VisibleProgramme>?,
    start:Long,end:Long,now:Long,scroll:GuideScroll,logo:@Composable (Media,Modifier)->Unit,picture:@Composable (Media,VisibleProgramme)->Unit,play:(Media)->Unit,
    open:(Media,VisibleProgramme)->Unit,search:String="",folds:List<GuideFold> =emptyList(),matches:@Composable (List<VisibleProgramme>?)->Map<String,GuideMatch> ={emptyMap()}){
    val density=LocalDensity.current
    val perMilli=with(density){minuteWidth.toPx()}/60_000f
    val list=rememberLazyListState();val coroutine=rememberCoroutineScope()
    val terms=remember(search){SearchNormalizer.terms(search)}
    // What the rows on screen found, for the one move to the first hit of this search on this day.
    val found=remember(search,start){mutableStateMapOf<Any,GuideBlock>()}
    BoxWithConstraints(Modifier.fillMaxSize()){
        val side=with(density){channelWidth.toPx()}
        val view=(constraints.maxWidth-side).coerceAtLeast(1f)
        var opened by remember(search,start){mutableStateOf(emptyList<GuideFold>())}
        val closed=remember(folds,opened){folds.filter{f->opened.none{it.from<f.until && it.until>f.from}}}
        val axis=remember(start,end,view,perMilli,closed){GuideAxis(start,end,perMilli,closed,with(density){foldWidth.toPx()}).also{scroll.place(it,view,now)}}
        val unfold={f:GuideFold->coroutine.launch{if(axis.opening==null){axis.open(f);opened=opened+f}};Unit}
        val line=MaterialTheme.colorScheme.primary
        fun moment(b:GuideBlock)=if(now in b.start until b.end)now else b.start
        if(terms.isNotEmpty())LaunchedEffect(search,start){
            snapshotFlow{found.isNotEmpty()}.first{it}
            // The rows of the first screen arrive one after another.
            delay(150)
            val at=scroll.axis ?: return@LaunchedEffect;val hits=found.values.toList()
            if(hiddenHit(hits,at.time(scroll.offset),at.time(scroll.offset+view))!=null)nearestHit(hits,now)?.let{scroll.toTime(moment(it))}
        }
        Column(Modifier.fillMaxSize().testTag("guide-timeline").scrollable(scroll.state,Orientation.Horizontal,reverseDirection=true)){
            Row(Modifier.fillMaxWidth().height(32.dp)){
                Spacer(Modifier.width(channelWidth))
                GuideHours(axis,now,scroll,view,Modifier.weight(1f).fillMaxHeight())
            }
            LazyColumn(Modifier.fillMaxSize().drawWithContent{
                drawContent()
                val x=side+axis.x(now)-scroll.offset
                if(now in start until end && x>=side)drawLine(line,Offset(x,0f),Offset(x,size.height),2.dp.toPx())
            },state=list,contentPadding=PaddingValues(bottom=72.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                items(count,key=key){i->
                    channel(i)?.let{m->
                        val rows=programmes(m);val known=matches(rows)
                        val hits=remember(rows,terms){guideHits(rows.orEmpty(),terms,SearchNormalizer.normalize(search)).mapTo(HashSet()){it.id}}
                        val blocks=remember(rows,hits,start,end){if(hits.isEmpty())emptyList() else guideBlocks(rows.orEmpty(),start,end).filter{it.programme?.id in hits}}
                        if(blocks.isNotEmpty())LaunchedEffect(found,blocks){nearestHit(blocks,now)?.let{found[key(i)]=it}}
                        Row(Modifier.fillMaxWidth().height(rowHeight)){
                            GuideChannel(m,logo){play(m)}
                            Box(Modifier.weight(1f).fillMaxHeight()){
                                GuideTrack(rows,known,hits,axis,now,scroll,view,Modifier.fillMaxSize(),{picture(m,it)},unfold){open(m,it)}
                                if(blocks.isNotEmpty())GuideHiddenHit(blocks,axis,scroll,view){coroutine.launch{scroll.toTime(moment(it))}}
                            }
                        }
                    }
                }
            }
        }
    }
}
/** Now at a quarter of the width: a little of what was, mostly what comes. */
internal fun guideTarget(axis:GuideAxis,time:Long,view:Float)=axis.x(time)-view/4

@Composable private fun GuideChannel(m:Media,logo:@Composable (Media,Modifier)->Unit,play:()->Unit){
    val name=m.displayTitle();val label=tr("{0} afspelen",name)
    Column(Modifier.width(channelWidth).fillMaxHeight().helpTopic("guide.channel").clickable(onClickLabel=tr("Afspelen"),onClick=play).semantics(mergeDescendants=true){contentDescription=label}.padding(end=8.dp),
        verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
        logo(m,Modifier.fillMaxWidth().height(38.dp))
        Text(name,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
/** The half hours around what is in sight. It changes twice per hour of movement, not with every pixel. */
@Composable private fun nearby(axis:GuideAxis,scroll:GuideScroll,view:Float):Pair<Long,Long>{
    val near by remember(axis,view){derivedStateOf{
        (axis.time(scroll.offset)-axis.start).floorDiv(HALF_HOUR) to (axis.time(scroll.offset+view)-axis.start).floorDiv(HALF_HOUR)
    }}
    return near
}
@Composable private fun GuideHours(axis:GuideAxis,now:Long,scroll:GuideScroll,view:Float,modifier:Modifier){
    val (first,last)=nearby(axis,scroll,view)
    val marks=(first..last+1).map{axis.start+it*HALF_HOUR}.filter{t->t<axis.end && axis.folds.none{t>=it.from && t<it.until}}
    val folds=axis.folds.filter{it.until>axis.start+first*HALF_HOUR && it.from<axis.start+(last+1)*HALF_HOUR}
    val today=now in axis.start until axis.end
    Layout({
        val quiet=MaterialTheme.colorScheme.onSurfaceVariant
        marks.forEach{Text(guideTime(it),style=MaterialTheme.typography.labelMedium,color=quiet,maxLines=1)}
        folds.forEach{Text(tr("{0} u",((it.until-it.from)/3600_000f).roundToInt()),style=MaterialTheme.typography.labelSmall,color=quiet,maxLines=1)}
        if(today)Text(guideTime(now),Modifier.testTag("guide-now").background(MaterialTheme.colorScheme.primary,RoundedCornerShape(50)).padding(horizontal=8.dp,vertical=2.dp),
            style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onPrimary,maxLines=1)
    },modifier.clipToBounds()){measurables,c->
        val items=measurables.map{it.measure(Constraints())}
        layout(c.maxWidth,c.maxHeight){
            // The current time first, then the folds: two of them on one place would make both unreadable.
            val taken=mutableListOf<ClosedFloatingPointRange<Float>>()
            fun put(p:androidx.compose.ui.layout.Placeable,x:Float){
                if(taken.any{x<it.endInclusive && x+p.width>it.start})return
                taken+=x..x+p.width;p.place(x.roundToInt(),(c.maxHeight-p.height)/2)
            }
            if(today)items.last().let{put(it,axis.x(now)-scroll.offset-it.width/2f)}
            folds.forEachIndexed{i,f->items[marks.size+i].let{put(it,axis.x(f.from)+axis.width(f)/2-scroll.offset-it.width/2f)}}
            marks.forEachIndexed{i,t->put(items[i],axis.x(t)-scroll.offset)}
        }
    }
}
/** Hits can be hours apart; this tells that a row has one and goes there. */
@Composable private fun BoxScope.GuideHiddenHit(hits:List<GuideBlock>,axis:GuideAxis,scroll:GuideScroll,view:Float,go:(GuideBlock)->Unit){
    val hidden by remember(hits,axis,view){derivedStateOf{hiddenHit(hits,axis.time(scroll.offset),axis.time(scroll.offset+view))}}
    val (side,hit)=hidden ?: return
    val after=side==GuideSide.AFTER;val time=guideTime(hit.start);val label=tr("Ga naar {0} om {1}",stripMediaTitleTags(hit.programme?.title.orEmpty()),time)
    // The touch area is as high as the row; only the pill is drawn.
    Box(Modifier.align(if(after)Alignment.CenterEnd else Alignment.CenterStart).fillMaxHeight().helpTopic("guide.hit").clickable(role=Role.Button){go(hit)}
        .semantics(mergeDescendants=true){contentDescription=label}.padding(horizontal=6.dp),contentAlignment=Alignment.Center){
        Row(Modifier.background(MaterialTheme.colorScheme.primary,RoundedCornerShape(50)).padding(start=if(after)10.dp else 4.dp,end=if(after)4.dp else 10.dp,top=5.dp,bottom=5.dp),verticalAlignment=Alignment.CenterVertically){
            val tint=MaterialTheme.colorScheme.onPrimary
            if(!after)Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,null,Modifier.size(18.dp),tint=tint)
            Text(time,style=MaterialTheme.typography.labelMedium,color=tint,maxLines=1)
            if(after)Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,null,Modifier.size(18.dp),tint=tint)
        }
    }
}
@Composable private fun GuideTrack(programmes:List<VisibleProgramme>?,known:Map<String,GuideMatch>,hits:Set<String>,axis:GuideAxis,now:Long,scroll:GuideScroll,view:Float,modifier:Modifier,picture:@Composable (VisibleProgramme)->Unit,unfold:(GuideFold)->Unit,open:(VisibleProgramme)->Unit){
    if(programmes==null){
        Box(modifier.padding(start=4.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp),contentAlignment=Alignment.CenterStart){PlaceholderText(2)}
        return
    }
    val blocks=remember(programmes,axis){guideBlocks(programmes,axis.start,axis.end).mapNotNull{b->axis.shown(b)?.let{b to it}}}
    // In between only the places change, not what is composed.
    val (first,last)=nearby(axis,scroll,view)
    val from=axis.start+(first-1)*HALF_HOUR;val until=axis.start+(last+2)*HALF_HOUR
    val near=remember(blocks,from,until){blocks.filter{(_,part)->part.until>from && part.from<until}}
    val folds=axis.folds.filter{it.until>from && it.from<until}
    Layout({
        near.forEach{(b,part)->key(b.start){GuideCell(b,axis.visible(part),b.programme?.id in known,if(hits.isEmpty())null else b.programme?.id in hits,now,{axis.x(part.from)-scroll.offset},picture,open)}}
        folds.forEach{f->key(f.from,f.until){GuideDots(f){unfold(f)}}}
    },modifier.clipToBounds()){measurables,c->
        val gap=3.dp.roundToPx();val parts=near.map{it.second}+folds
        val items=measurables.mapIndexed{i,m->m.measure(Constraints.fixed((axis.x(parts[i].until)-axis.x(parts[i].from)-gap).roundToInt().coerceAtLeast(1),c.maxHeight))}
        // A long programme can go on behind the dots, so those lie on top.
        layout(c.maxWidth,c.maxHeight){items.forEachIndexed{i,p->p.place((axis.x(parts[i].from)-scroll.offset).roundToInt(),0,if(i<near.size)0f else 1f)}}
    }
}
/** Time in which nothing was found. One tap brings back what was on, in every row. */
@Composable private fun GuideDots(f:GuideFold,open:()->Unit){
    val scheme=MaterialTheme.colorScheme;val label=tr("Toon {0} tot {1}",guideTime(f.from),guideTime(f.until))
    Box(Modifier.helpTopic("guide.fold").background(scheme.background).clip(MaterialTheme.shapes.medium).clickable(role=Role.Button,onClick=open).semantics{contentDescription=label},contentAlignment=Alignment.Center){
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){repeat(5){Box(Modifier.size(4.dp).background(scheme.onSurfaceVariant,RoundedCornerShape(50)))}}
    }
}
@Composable private fun GuideCell(b:GuideBlock,open:Long,own:Boolean,hit:Boolean?,now:Long,left:()->Float,picture:@Composable (VisibleProgramme)->Unit,details:(VisibleProgramme)->Unit){
    val p=b.programme;val live=p!=null && now in b.start until b.end;val past=b.end<=now
    val scheme=MaterialTheme.colorScheme
    val fill=when{live->onAir;p==null || past->SolidColor(scheme.surfaceContainerLow);else->SolidColor(scheme.surfaceContainerHighest)}
    // Too small for both times and for dots; the start and the first letters say more.
    val narrow=open<HALF_HOUR;val overflow=if(narrow)TextOverflow.Clip else TextOverflow.Ellipsis
    val quiet=if(live)Color(0xFFD3DEFF) else scheme.onSurfaceVariant
    // Without a search [hit] is null. With one the hits stand out, and what is around them stays to be used.
    Box(Modifier.then(if(p!=null)Modifier.helpTopic("guide.programme") else Modifier).alpha(if(hit==false).4f else 1f).clip(MaterialTheme.shapes.medium).background(fill)
        .then(if(hit==true)Modifier.border(2.dp,scheme.primary,MaterialTheme.shapes.medium).semantics{selected=true} else Modifier)
        .then(if(p!=null)Modifier.clickable(onClickLabel=tr("Details")){details(p)} else Modifier),contentAlignment=Alignment.CenterStart){
        // The words stay in sight as long as a part of the programme is.
        Row(Modifier.layout{m,c->
            val hidden=(-left()).roundToInt().coerceIn(0,c.maxWidth)
            val words=m.measure(c.copy(minWidth=0,minHeight=0,maxWidth=maxOf(c.maxWidth-hidden,minOf(64.dp.roundToPx(),c.maxWidth))))
            layout(c.maxWidth,words.height){words.place(minOf(hidden,c.maxWidth-words.width),0)}
        }.padding(horizontal=if(narrow)6.dp else 10.dp),verticalAlignment=Alignment.CenterVertically){
            if(own && !narrow)Icon(Icons.Default.Replay,tr("Ook in je catalogus"),Modifier.padding(end=6.dp).size(18.dp),tint=if(live)Color.White else scheme.primary)
            // A short programme needs its width for the title.
            if(p!=null && live && open>=45*60_000L)picture(p)
            Column(Modifier.weight(1f,false)){
            Text(if(p!=null)stripMediaTitleTags(p.title) else tr("Geen informatie"),style=MaterialTheme.typography.labelLarge,maxLines=1,softWrap=!narrow,overflow=overflow,
                color=if(live)Color.White else if(p==null || past)quiet else scheme.onSurface)
            if(p!=null)Text(if(narrow)guideTime(p.start) else guideTimes(p),style=MaterialTheme.typography.labelSmall,maxLines=1,softWrap=!narrow,overflow=overflow,color=quiet)
            }
        }
    }
}

/** The two ways to look at the same channels. Source, filters, menu and search belong to both. */
internal enum class TvView(private val nl:String){CHANNELS("Zenders"),GUIDE("Tv-gids");val label get()=tr(nl)}
/** The guide in small: three programmes that start and end at different moments, with the line of now through them. */
private val guideIcon:ImageVector by lazy{
    ImageVector.Builder("Guide",24.dp,24.dp,24f,24f).apply{
        path(fill=SolidColor(Color.Black)){
            fun bar(left:Float,top:Float,right:Float,bottom:Float,start:Float,end:Float){
                moveTo(left+start,top);horizontalLineTo(right-end);arcToRelative(end,end,0f,false,true,end,end);verticalLineTo(bottom-end);arcToRelative(end,end,0f,false,true,-end,end)
                horizontalLineTo(left+start);arcToRelative(start,start,0f,false,true,-start,-start);verticalLineTo(top+start);arcToRelative(start,start,0f,false,true,start,-start);close()
            }
            // The line leaves a gap in every bar, otherwise bar and line become one spot at this size.
            listOf(2f to 16.5f,4.6f to 22f,3.2f to 19.4f).forEachIndexed{i,(from,to)->
                val top=6.6f+i*5.3f
                bar(from,top,7.7f,top+3.8f,1.2f,.3f);bar(11.5f,top,to,top+3.8f,.3f,1.2f)
            }
            bar(8.75f,4f,10.45f,22.4f,.85f,.85f)
            moveTo(6.6f,1.5f);horizontalLineToRelative(6f);lineTo(9.6f,6f);close()
        }
    }.build()
}
/** One button of two halves, like the choice between list and covers, and the menu for both as its last cell. */
@Composable internal fun TvViewToggle(view:TvView,select:(TvView)->Unit,sources:List<Source>,manage:(Source)->Unit){
    val scheme=MaterialTheme.colorScheme
    ChoiceBar{
        Row(Modifier.helpTopic("tv.view").selectableGroup()){
            TvView.entries.forEachIndexed{index,option->
                val chosen=view==option
                if(index>0)ChoiceDivider()
                Box(Modifier.size(48.dp).background(if(chosen)scheme.secondaryContainer else scheme.surface).selectable(selected=chosen,role=Role.RadioButton){select(option)}
                    .semantics{contentDescription=option.label},contentAlignment=Alignment.Center){
                    Icon(if(option==TvView.GUIDE)guideIcon else Icons.Default.LiveTv,null,Modifier.size(if(option==TvView.GUIDE)27.dp else 24.dp),tint=if(chosen)scheme.onSecondaryContainer else scheme.primary)
                }
            }
        }
        if(sources.isNotEmpty())ChoiceMenu(tr("Meer voor zenders en gids"),Modifier.helpTopic("tv.manage")){close->
            sources.forEach{s->DropdownMenuItem(text={Text(tr("Groepen beheren")+if(sources.size>1)" · "+s.name else "",maxLines=1,overflow=TextOverflow.Ellipsis)},
                onClick={close();manage(s)},leadingIcon={Icon(Icons.Default.Tune,null)})}
        }
    }
}
/** The day and the place in it. A new [fresh] starts at today and at now. */
@Stable internal class GuideTime(private val minute:State<Long>,chosen:MutableIntState,val scroll:GuideScroll){
    private val zone=ZoneId.systemDefault()
    /** Read this only where the minute is drawn, so that the rest of the screen does not follow it. */
    val now get()=minute.value
    val today:LocalDate get()=Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    var day by chosen
    val start get()=today.plusDays(day.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
    val end get()=today.plusDays(day+1L).atStartOfDay(zone).toInstant().toEpochMilli()
}
@Composable internal fun rememberGuideTime(fresh:Int):GuideTime{
    val now=rememberMinute()
    val day=rememberSaveable(fresh){mutableIntStateOf(0)}
    val scroll=rememberSaveable(fresh,saver=GuideScroll.saver){GuideScroll()}
    return remember(now,day,scroll){GuideTime(now,day,scroll)}
}
@Composable internal fun GuideDays(time:GuideTime,action:@Composable ()->Unit){
    val coroutine=rememberCoroutineScope()
    Box(Modifier.fillMaxWidth()){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                Button(onClick={
                    time.day=0;val first=time.start
                    coroutine.launch{
                        // Another day first has to stand there with its own hits.
                        withTimeoutOrNull(2000){snapshotFlow{time.scroll.axis?.start}.first{it==first}}
                        time.scroll.toTime(System.currentTimeMillis())
                    }
                },modifier=Modifier.helpTopic("guide.now"),contentPadding=PaddingValues(horizontal=16.dp)){Text(tr("Nu"))}
                Row(Modifier.helpTopic("guide.day"),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    repeat(GUIDE_DAYS){i->FilterChip(selected=time.day==i,onClick={time.day=i},label={Text(guideDayLabel(time.today.plusDays(i.toLong()),time.today))})}
                }
            }
            action()
        }
    }
}
/** The same channels as the list, by the same filters, with the hours beside them. */
@Composable internal fun GuideRows(vm:MainModel,time:GuideTime,scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,visible:Boolean){
    val start=time.start;val end=time.end;val now=time.now;val search=scope.search
    val rows=remember(scope,navCountry,navCategory,start,end){vm.engine.cards.guideChannels(scope,navCountry,navCategory,start,end)}.collectAsLazyPagingItems()
    var opened by remember{mutableStateOf<Pair<Media,VisibleProgramme>?>(null)}
    // A search moves the timeline; without it the guide is back where it was.
    var before by rememberSaveable{mutableFloatStateOf(-1f)}
    LaunchedEffect(search.isBlank()){
        if(search.isNotBlank()){if(before<0f && time.scroll.placed)before=time.scroll.offset}
        else if(before>=0f){
            val place=before;before=-1f
            // The place belongs to the whole day, without folds.
            withTimeoutOrNull(2000){snapshotFlow{time.scroll.axis?.folds?.isEmpty()}.first{it==true}}
            time.scroll.to(place)
        }
    }
    // Every channel counts, also those that are not on screen yet.
    val asked=remember(scope,navCountry,navCategory,start,end){listOf(scope.request(),navCountry,navCategory,start,end)}
    var folds by remember(asked){mutableStateOf(if(search.isBlank())emptyList<GuideFold>() else null)}
    LaunchedEffect(asked,scope.after){if(search.isNotBlank())vm.engine.cards.guideSpans(scope,navCountry,navCategory,start,end).collect{folds=guideFolds(it,start,end)}}
    val closed=folds
    when{
        rows.loadState.refresh is LoadState.Loading && rows.itemCount==0 || closed==null && rows.itemCount>0 -> LinearProgressIndicator(Modifier.fillMaxWidth())
        rows.loadState.refresh is LoadState.Error -> TextButton(onClick={rows.retry()}){Text(tr("Opnieuw proberen"))}
        rows.itemCount==0 -> if(vm.guideCounts.any{it.source in scope.sources && it.count>0})
            Empty(tr("Geen overeenkomende programma's of zenders"),if(scope.choice.favorites)tr("Je favoriete zenders hebben op deze dag geen gids. Zet Favorieten uit in de zoekfilters.") else tr("Pas de zoekopdracht, landenfilter of dag aan."))
        else Empty(tr("Geen EPG beschikbaar"),tr("Synchroniseer TV via vernieuwen; de gids volgt vanzelf."))
        else -> GuideTimeline(rows.itemCount,rows.itemKey{it.source+":"+it.id},{rows[it]},{m->guideProgrammes(vm,m,start,end)},start,end,now,time.scroll,
            {m,modifier->ProviderArtwork(m,vm.sources.find{it.id==m.source},modifier)},{m,p->GuidePicture(vm,m,p)},{vm.play(it)},{m,p->opened=m to p},search,closed.orEmpty()){rememberGuideMatches(vm,it)}
    }
    // The player lies over the page; closing it returns to the programme.
    if(visible)opened?.let{(m,p)->GuideProgrammePage(m,p,vm,now,{opened=m to it}){opened=null}}
}
@Composable private fun guideProgrammes(vm:MainModel,m:Media,start:Long,end:Long):List<VisibleProgramme>? =
    remember(m.source,m.epgId,start,end){vm.dao.programmes(m.source,m.epgId,start,end)}.collectAsState(initial=null).value

/** Null while it is being read, empty when the guide of the source sent nothing besides the times. */
@Composable internal fun rememberProgrammeDetails(vm:MainModel,p:VisibleProgramme):ProgrammeDetails?{
    var details by remember(p.source,p.id,p.generation){mutableStateOf<ProgrammeDetails?>(null)}
    LaunchedEffect(p.source,p.id,p.generation){details=withContext(Dispatchers.IO){runCatching{vm.engine.crypto.programme(p)}.getOrDefault(ProgrammeDetails())}}
    return details
}
/** The picture that the guide itself names, under the same rules as the logo of its channel. */
internal fun programmeArtwork(channel:Media,p:VisibleProgramme,icon:String)=Media(p.id,channel.source,p.title,MediaKind.TV,logo=icon)
@Composable private fun GuidePicture(vm:MainModel,m:Media,p:VisibleProgramme){
    val icon=rememberProgrammeDetails(vm,p)?.icon.orEmpty()
    if(icon.isNotEmpty())ProviderArtwork(programmeArtwork(m,p,icon),vm.sources.find{it.id==m.source},Modifier.padding(end=10.dp).size(76.dp,48.dp),ContentScale.Crop)
}
