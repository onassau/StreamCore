package nl.streamcore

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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val GUIDE_DAYS=7
private const val HALF_HOUR=30*60_000L
private val minuteWidth=4.dp
private val channelWidth=72.dp
private val rowHeight=68.dp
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
internal fun guideTimes(p:VisibleProgramme)=guideTime(p.start)+" – "+guideTime(p.end)

/** One horizontal position for the hours and all channels together. */
@Stable internal class GuideScroll(initial:Float=Float.NaN){
    var offset by mutableFloatStateOf(initial);private set
    private var max=0f
    val placed get()=!offset.isNaN()
    val state=ScrollableState{delta->
        val before=offset;offset=(before+delta).coerceIn(0f,max);offset-before
    }
    fun bounds(content:Float,viewport:Float,first:Float){
        max=(content-viewport).coerceAtLeast(0f)
        val next=(if(placed)offset else first).coerceIn(0f,max)
        if(next!=offset)offset=next
    }
    suspend fun to(target:Float){if(placed)state.animateScrollBy(target.coerceIn(0f,max)-offset)}
    companion object{val saver=Saver<GuideScroll,Float>({it.offset.takeIf{_->it.placed} ?: -1f},{GuideScroll(if(it<0f)Float.NaN else it)})}
}
@Composable internal fun rememberMinute():State<Long> =
    produceState(System.currentTimeMillis()){while(true){delay(60_000L-System.currentTimeMillis()%60_000L);value=System.currentTimeMillis()}}

/**
 * Channels below each other, time from left to right. The channels stay at the left and the hours at the top;
 * a swipe in any row moves all of them. Only what is near the screen is composed.
 */
@Composable internal fun GuideTimeline(count:Int,key:(Int)->Any,channel:(Int)->Media?,programmes:@Composable (Media)->List<VisibleProgramme>?,
    start:Long,end:Long,now:Long,scroll:GuideScroll,logo:@Composable (Media,Modifier)->Unit,picture:@Composable (Media,VisibleProgramme)->Unit,play:(Media)->Unit,
    open:(Media,VisibleProgramme)->Unit,matches:@Composable (List<VisibleProgramme>?)->Map<String,GuideMatch> ={emptyMap()}){
    val density=LocalDensity.current
    val perMilli=with(density){minuteWidth.toPx()}/60_000f
    val list=rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()){
        val side=with(density){channelWidth.toPx()}
        val view=(constraints.maxWidth-side).coerceAtLeast(1f)
        remember(start,end,view,perMilli){scroll.apply{bounds((end-start)*perMilli,view,guideTarget(start,now,view,perMilli))}}
        val line=MaterialTheme.colorScheme.primary
        Column(Modifier.fillMaxSize().testTag("guide-timeline").scrollable(scroll.state,Orientation.Horizontal,reverseDirection=true)){
            Row(Modifier.fillMaxWidth().height(32.dp)){
                Spacer(Modifier.width(channelWidth))
                GuideHours(start,end,now,scroll,perMilli,view,Modifier.weight(1f).fillMaxHeight())
            }
            LazyColumn(Modifier.fillMaxSize().drawWithContent{
                drawContent()
                val x=side+(now-start)*perMilli-scroll.offset
                if(now in start until end && x>=side)drawLine(line,Offset(x,0f),Offset(x,size.height),2.dp.toPx())
            },state=list,contentPadding=PaddingValues(bottom=72.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                items(count,key=key){i->
                    channel(i)?.let{m->
                        val rows=programmes(m);val known=matches(rows)
                        Row(Modifier.fillMaxWidth().height(rowHeight)){
                            GuideChannel(m,logo){play(m)}
                            GuideTrack(rows,known,start,end,now,scroll,perMilli,view,Modifier.weight(1f).fillMaxHeight(),{picture(m,it)}){open(m,it)}
                        }
                    }
                }
            }
        }
    }
}
/** Now at a quarter of the width: a little of what was, mostly what comes. */
internal fun guideTarget(start:Long,now:Long,view:Float,perMilli:Float)=(now-start)*perMilli-view/4

@Composable private fun GuideChannel(m:Media,logo:@Composable (Media,Modifier)->Unit,play:()->Unit){
    val name=m.displayTitle();val label=tr("{0} afspelen",name)
    Column(Modifier.width(channelWidth).fillMaxHeight().helpTopic("guide.channel").clickable(onClickLabel=tr("Afspelen"),onClick=play).semantics(mergeDescendants=true){contentDescription=label}.padding(end=8.dp),
        verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
        logo(m,Modifier.fillMaxWidth().height(38.dp))
        Text(name,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable private fun GuideHours(start:Long,end:Long,now:Long,scroll:GuideScroll,perMilli:Float,view:Float,modifier:Modifier){
    val half=HALF_HOUR*perMilli
    val first by remember(start,half){derivedStateOf{floor(scroll.offset/half).toInt()}}
    val marks=(first..first+(view/half).toInt()+1).filter{start+it*HALF_HOUR<end}
    val today=now in start until end
    Layout({
        marks.forEach{Text(guideTime(start+it*HALF_HOUR),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)}
        if(today)Text(guideTime(now),Modifier.testTag("guide-now").background(MaterialTheme.colorScheme.primary,RoundedCornerShape(50)).padding(horizontal=8.dp,vertical=2.dp),
            style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onPrimary,maxLines=1)
    },modifier.clipToBounds()){measurables,c->
        val items=measurables.map{it.measure(Constraints())}
        layout(c.maxWidth,c.maxHeight){
            val pill=if(today)items.last() else null
            val middle=(now-start)*perMilli-scroll.offset
            marks.forEachIndexed{i,mark->
                val x=(mark*half-scroll.offset).roundToInt();val p=items[i]
                // An hour under the current time would make both unreadable.
                if(pill==null || x+p.width<middle-pill.width/2 || x>middle+pill.width/2)p.place(x,(c.maxHeight-p.height)/2)
            }
            pill?.place((middle-pill.width/2).roundToInt(),(c.maxHeight-pill.height)/2,1f)
        }
    }
}
@Composable private fun GuideTrack(programmes:List<VisibleProgramme>?,known:Map<String,GuideMatch>,start:Long,end:Long,now:Long,scroll:GuideScroll,perMilli:Float,view:Float,modifier:Modifier,picture:@Composable (VisibleProgramme)->Unit,open:(VisibleProgramme)->Unit){
    if(programmes==null){
        Box(modifier.padding(start=4.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp),contentAlignment=Alignment.CenterStart){PlaceholderText(2)}
        return
    }
    val blocks=remember(programmes,start,end){guideBlocks(programmes,start,end)}
    val step=HALF_HOUR*perMilli
    // Changes twice per hour of movement; in between only the places change, not what is composed.
    val first by remember(step){derivedStateOf{floor(scroll.offset/step).toLong()}}
    val from=start+(first-1)*HALF_HOUR;val until=start+(first+2)*HALF_HOUR+(view/perMilli).toLong()
    val near=remember(blocks,from,until){blocks.filter{it.end>from && it.start<until}}
    Layout({near.forEach{b->key(b.start){GuideCell(b,b.programme?.id in known,now,{(b.start-start)*perMilli-scroll.offset},picture,open)}}},modifier.clipToBounds()){measurables,c->
        val gap=3.dp.roundToPx()
        val items=measurables.mapIndexed{i,m->m.measure(Constraints.fixed(((near[i].end-near[i].start)*perMilli-gap).roundToInt().coerceAtLeast(1),c.maxHeight))}
        layout(c.maxWidth,c.maxHeight){items.forEachIndexed{i,p->p.place(((near[i].start-start)*perMilli-scroll.offset).roundToInt(),0)}}
    }
}
@Composable private fun GuideCell(b:GuideBlock,own:Boolean,now:Long,left:()->Float,picture:@Composable (VisibleProgramme)->Unit,open:(VisibleProgramme)->Unit){
    val p=b.programme;val live=p!=null && now in b.start until b.end;val past=b.end<=now
    val scheme=MaterialTheme.colorScheme
    val fill=when{live->onAir;p==null || past->SolidColor(scheme.surfaceContainerLow);else->SolidColor(scheme.surfaceContainerHighest)}
    // Too small for both times and for dots; the start and the first letters say more.
    val narrow=b.end-b.start<HALF_HOUR;val overflow=if(narrow)TextOverflow.Clip else TextOverflow.Ellipsis
    val quiet=if(live)Color(0xFFD3DEFF) else scheme.onSurfaceVariant
    Box(Modifier.then(if(p!=null)Modifier.helpTopic("guide.programme") else Modifier).clip(MaterialTheme.shapes.medium).background(fill)
        .then(if(p!=null)Modifier.clickable(onClickLabel=tr("Details")){open(p)} else Modifier),contentAlignment=Alignment.CenterStart){
        // The words stay in sight as long as a part of the programme is.
        Row(Modifier.layout{m,c->
            val hidden=(-left()).roundToInt().coerceIn(0,c.maxWidth)
            val words=m.measure(c.copy(minWidth=0,minHeight=0,maxWidth=maxOf(c.maxWidth-hidden,minOf(64.dp.roundToPx(),c.maxWidth))))
            layout(c.maxWidth,words.height){words.place(minOf(hidden,c.maxWidth-words.width),0)}
        }.padding(horizontal=if(narrow)6.dp else 10.dp),verticalAlignment=Alignment.CenterVertically){
            if(own && !narrow)Icon(Icons.Default.Replay,tr("Ook in je catalogus"),Modifier.padding(end=6.dp).size(18.dp),tint=if(live)Color.White else scheme.primary)
            // A short programme needs its width for the title.
            if(p!=null && live && b.end-b.start>=45*60_000L)picture(p)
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
    var menu by remember{mutableStateOf(false)}
    val shape=RoundedCornerShape(12.dp);val scheme=MaterialTheme.colorScheme
    Row(Modifier.clip(shape).background(scheme.surface).border(1.dp,scheme.outline,shape),verticalAlignment=Alignment.CenterVertically){
        Row(Modifier.helpTopic("tv.view").selectableGroup()){
            TvView.entries.forEachIndexed{index,option->
                val chosen=view==option
                if(index>0)Box(Modifier.width(1.dp).height(48.dp).background(scheme.outline))
                Box(Modifier.size(48.dp).background(if(chosen)scheme.secondaryContainer else scheme.surface).selectable(selected=chosen,role=Role.RadioButton){select(option)}
                    .semantics{contentDescription=option.label},contentAlignment=Alignment.Center){
                    Icon(if(option==TvView.GUIDE)guideIcon else Icons.Default.LiveTv,null,Modifier.size(if(option==TvView.GUIDE)27.dp else 24.dp),tint=if(chosen)scheme.onSecondaryContainer else scheme.primary)
                }
            }
        }
        if(sources.isNotEmpty()){
            Box(Modifier.width(1.dp).height(48.dp).background(scheme.outline))
            Box{
                // As narrow as the dots allow, so that the search field stays readable on a small phone.
                Box(Modifier.size(32.dp,48.dp).helpTopic("tv.manage").clickable(role=Role.Button){menu=true}.semantics{contentDescription=tr("Meer voor zenders en gids")},contentAlignment=Alignment.Center){
                    Icon(Icons.Default.MoreVert,null,Modifier.size(20.dp),tint=scheme.primary)
                }
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                    sources.forEach{s->DropdownMenuItem(text={Text(tr("Groepen beheren")+if(sources.size>1)" · "+s.name else "",maxLines=1,overflow=TextOverflow.Ellipsis)},
                        onClick={menu=false;manage(s)},leadingIcon={Icon(Icons.Default.Tune,null)})}
                }
            }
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
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val density=LocalDensity.current
        val view=with(density){(maxWidth-channelWidth).toPx()};val perMilli=with(density){minuteWidth.toPx()}/60_000f
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                Button(onClick={
                    time.day=0;val first=time.start
                    coroutine.launch{time.scroll.to(guideTarget(first,System.currentTimeMillis(),view,perMilli))}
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
    val rows=remember(scope,navCountry,navCategory,start,end){vm.guidePage(scope,navCountry,navCategory,start,end)}.collectAsLazyPagingItems()
    var opened by remember{mutableStateOf<Pair<Media,VisibleProgramme>?>(null)}
    when{
        rows.loadState.refresh is LoadState.Loading && rows.itemCount==0 -> LinearProgressIndicator(Modifier.fillMaxWidth())
        rows.loadState.refresh is LoadState.Error -> TextButton(onClick={rows.retry()}){Text(tr("Opnieuw proberen"))}
        rows.itemCount==0 -> if(vm.guideCounts.any{it.source in scope.sources && it.count>0})
            Empty(tr("Geen overeenkomende programma's of zenders"),if(scope.choice.favorites)tr("Je favoriete zenders hebben op deze dag geen gids. Zet Favorieten uit in de zoekfilters.") else tr("Pas de zoekopdracht, landenfilter of dag aan."))
        else Empty(tr("Geen EPG beschikbaar"),tr("Synchroniseer TV via vernieuwen; de gids volgt vanzelf."))
        search.isBlank() -> GuideTimeline(rows.itemCount,rows.itemKey{it.source+":"+it.id},{rows[it]},{m->guideProgrammes(vm,m,start,end)},start,end,now,time.scroll,
            {m,modifier->ProviderArtwork(m,vm.sources.find{it.id==m.source},modifier)},{m,p->GuidePicture(vm,m,p)},{vm.play(it)},{m,p->opened=m to p}){rememberGuideMatches(vm,it)}
        // Hits can be hours apart, so a search lists them per channel instead of on the timeline.
        else -> LazyColumn(contentPadding=PaddingValues(bottom=72.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            items(rows.itemCount,key=rows.itemKey{it.source+":"+it.id}){i->
                rows[i]?.let{m->GuideHits(vm,m,start,end,now,search){opened=m to it}}
            }
        }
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
@Composable private fun GuideHits(vm:MainModel,m:Media,start:Long,end:Long,now:Long,search:String,open:(VisibleProgramme)->Unit){
    val programmes=guideProgrammes(vm,m,start,end).orEmpty()
    val terms=remember(search){SearchNormalizer.terms(search)}
    val displayed=remember(programmes,terms,m.title){
        if(SearchNormalizer.matches(search,m.title))programmes
        else programmes.filter{p->terms.all{p.normalizedTitle.contains(it)}}
    }
    Card{
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(m.displayTitle(),style=MaterialTheme.typography.titleMedium,modifier=Modifier.fillMaxWidth().clickable(onClickLabel=tr("Afspelen")){vm.play(m)}.padding(vertical=8.dp))
            // Starts at what is on now or still comes; what was is one swipe back.
            val hits=remember(displayed.firstOrNull()?.id,displayed.size){LazyListState(displayed.indexOfFirst{it.end>now}.coerceAtLeast(0))}
            LazyRow(state=hits,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                items(displayed.size,key={displayed[it].id}){i->
                    val p=displayed[i]
                    val live=now in p.start until p.end
                    Surface(onClick={open(p)},color=if(live) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,shape=MaterialTheme.shapes.small,modifier=Modifier.width(((p.end-p.start)/60000f*1.7f).coerceIn(100f,320f).dp)){
                        Column(Modifier.padding(8.dp)){
                            Text(guideTimes(p),style=MaterialTheme.typography.labelSmall)
                            Text(stripMediaTitleTags(p.title),minLines=2,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
