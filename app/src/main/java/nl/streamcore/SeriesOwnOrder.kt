package nl.streamcore

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

// --- rules -----------------------------------------------------------------------------------------------------
/** Where a film belongs that nobody placed yet: behind the film that was released before it. */
private fun releaseSpot(list:List<SeriesFilm>,film:SeriesFilm)=list.withIndex().filter{it.value.position<film.position}.maxByOrNull{it.value.position}?.let{it.index+1} ?: 0
/** [own] decides. Films it does not know yet, new ones, get the place of their release; films that are gone are skipped. */
internal fun ownOrder(films:List<SeriesFilm>,own:List<String>):List<SeriesFilm>{
    val known=films.associateBy{it.ref};val out=own.distinct().mapNotNull(known::get).toMutableList();val placed=out.mapTo(HashSet()){it.ref}
    for(f in films.sortedBy{it.position})if(f.ref !in placed)out.add(releaseSpot(out,f),f)
    return out
}
/** A new film with the place it would get. [after] is null at the very start; [result] is the order when it is accepted. */
internal data class SeriesSuggestion(val film:SeriesFilm,val after:SeriesFilm?,val own:Boolean,val result:List<String>)
/** One at a time. A series without a story order and without an own order simply follows the years, so nothing is asked. */
internal fun seriesSuggestion(s:FilmSeries,own:List<String>?,skipped:Set<String>):SeriesSuggestion?{
    val base=if(own!=null)own.distinct().mapNotNull{r->s.films.firstOrNull{it.ref==r}} else s.films.filter{it.story!=null}.sortedBy{it.story}
    if(base.isEmpty())return null
    val placed=base.mapTo(HashSet()){it.ref}
    val film=s.films.sortedBy{it.position}.firstOrNull{it.ref !in placed && it.ref !in skipped} ?: return null
    val at=releaseSpot(base,film)
    return SeriesSuggestion(film,base.getOrNull(at-1),own!=null,base.map{it.ref}.toMutableList().apply{add(at,film.ref)})
}
internal fun <T> List<T>.moved(from:Int,to:Int)=if(from !in indices || to !in indices || from==to)this else toMutableList().apply{add(to,removeAt(from))}

// --- storage ---------------------------------------------------------------------------------------------------
internal enum class SeriesCheck(private val nl:String,val days:Int){OFF("Uit",0),WEEKLY("Wekelijks",7),MONTHLY("Maandelijks",30);val label get()=tr(nl)}
/** Per profile and on this device only. Nothing that is fetched ever writes here, so an update cannot undo a choice. */
internal class SeriesOwnOrders(context:Context,profile:ProfileContext){
    private val prefs=profilePrefs(context,"series-own",profile)
    private fun list(key:String)=prefs.getString(key,null)?.split(",")?.filter{it.isNotBlank()}?.takeIf{it.isNotEmpty()}
    fun own(series:String)=list("order:$series")
    fun active(series:String)=prefs.getBoolean("active:$series",false) && own(series)!=null
    fun skipped(series:String)=list("skip:$series").orEmpty().toSet()
    fun suggest()=prefs.getBoolean("suggest",true)
    fun suggest(value:Boolean){prefs.edit().putBoolean("suggest",value).apply();revision.intValue++}
    fun save(series:String,refs:List<String>){prefs.edit().putString("order:$series",refs.joinToString(",")).putBoolean("active:$series",true).apply();revision.intValue++}
    fun activate(series:String,value:Boolean){prefs.edit().putBoolean("active:$series",value).apply();revision.intValue++}
    fun skip(series:String,ref:String){prefs.edit().putString("skip:$series",(skipped(series)+ref).joinToString(",")).apply();revision.intValue++}
    fun clear(series:String){prefs.edit().remove("order:$series").remove("active:$series").apply();revision.intValue++}
    /** An order that was already made under the new key wins; ignored suggestions of both count. */
    fun move(from:String,to:String){
        val order=list("order:$from");val skip=skipped(from)
        if(order==null && skip.isEmpty())return
        prefs.edit().apply{
            if(order!=null && own(to)==null)putString("order:$to",order.joinToString(",")).putBoolean("active:$to",active(from))
            if(skip.isNotEmpty())putString("skip:$to",(skipped(to)+skip).joinToString(","))
            remove("order:$from").remove("active:$from").remove("skip:$from")
        }.apply();revision.intValue++
    }
    companion object{
        val revision=mutableIntStateOf(0)
        fun move(context:Context,from:String,to:String)=LocalProfiles(context).read().profiles.forEach{SeriesOwnOrders(context,it.context).move(from,to)}
    }
}

// --- screens ---------------------------------------------------------------------------------------------------
/** The order in which one series is shown, with everything that can change it. */
internal class SeriesArrangement(private val context:Context,private val profile:ProfileContext,val series:FilmSeries,val order:SeriesOrder,val own:List<String>?,val suggestion:SeriesSuggestion?,private val changed:(SeriesOrder)->Unit){
    private val store=SeriesOwnOrders(context,profile)
    val films=if(order==SeriesOrder.OWN)ownOrder(series.films,own.orEmpty()) else series.ordered(order)
    /** The own order belongs to this series; the other two are the preference for all series. Switching keeps the own order. */
    fun select(value:SeriesOrder){
        if(value==SeriesOrder.OWN){if(own==null)save(films.map{it.ref}) else store.activate(series.key,true)}
        else{store.activate(series.key,false);SeriesSync.setOrder(context,profile,value);changed(value)}
    }
    fun save(refs:List<String>)=store.save(series.key,refs)
    fun clear()=store.clear(series.key)
    fun skip(ref:String)=store.skip(series.key,ref)
}
@Composable internal fun rememberSeriesArrangement(vm:MainModel,series:FilmSeries):SeriesArrangement{
    val context=LocalContext.current.applicationContext
    var general by remember(vm.profile){mutableStateOf(SeriesSync.order(context,vm.profile))}
    val revision=SeriesOwnOrders.revision.intValue
    return remember(vm.profile,series,general,revision){
        val store=SeriesOwnOrders(context,vm.profile);val own=store.own(series.key)
        // The preference stays, also when this one series has no known story order.
        val order=if(store.active(series.key))SeriesOrder.OWN else if(series.hasStory)general else SeriesOrder.RELEASE
        SeriesArrangement(context,vm.profile,series,order,own,if(store.suggest())seriesSuggestion(series,own,store.skipped(series.key)) else null){general=it}
    }
}
@Composable internal fun OrderSwitch(a:SeriesArrangement){
    val series=a.series
    var edit by androidx.compose.runtime.saveable.rememberSaveable(series.key){mutableStateOf(false)}
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){
            SeriesOrder.entries.forEachIndexed{i,o->
                SegmentedButton(selected=a.order==o,onClick={if(o==SeriesOrder.OWN && a.own==null)edit=true;a.select(o)},enabled=o!=SeriesOrder.STORY || series.hasStory,
                    shape=SegmentedButtonDefaults.itemShape(i,SeriesOrder.entries.size),icon={},modifier=Modifier.testTag("series-order:"+o.name)){
                    Text(o.label,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
        }
        if(a.order==SeriesOrder.OWN)TextButton(onClick={edit=true},modifier=Modifier.testTag("series-edit")){Icon(Icons.Default.SwapVert,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(tr("Volgorde aanpassen"))}
        else if(!series.hasStory)SettingsNote(tr("Van deze reeks is geen aparte tijdlijn bekend."))
        else if(a.order==SeriesOrder.STORY){
            if(series.note.isNotBlank())SettingsNote(series.note)
            if(series.unplaced>0)SettingsNote(if(series.unplaced==1)tr("1 film heeft nog geen bekende plek in de tijdlijn en staat achteraan.") else tr("{0} films hebben nog geen bekende plek in de tijdlijn en staan achteraan.",series.unplaced))
        }
    }
    if(edit)OwnOrderDialog(a){edit=false}
}
/** Nothing changes before the user agrees. */
@Composable internal fun SuggestionCard(a:SeriesArrangement){
    val s=a.suggestion ?: return
    var edit by androidx.compose.runtime.saveable.rememberSaveable(a.series.key){mutableStateOf(false)}
    Card(Modifier.fillMaxWidth().testTag("series-suggestion"),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainerHigh)){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(tr("Nog zonder vaste plek: ")+s.film.entry.title+(s.film.entry.year?.let{" ($it)"} ?: ""),style=MaterialTheme.typography.titleSmall)
            SettingsNote(tr("Voorstel voor ")+(if(s.own)tr("je eigen volgorde") else tr("de tijdlijn"))+": "+(s.after?.let{tr("na ")+it.entry.title} ?: tr("helemaal vooraan"))+tr(". Gebaseerd op het jaar van uitkomst, dus controleer of het klopt met het verhaal."))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                TextButton(onClick={a.save(s.result)},modifier=Modifier.testTag("suggestion-accept")){Text(tr("Overnemen"))}
                TextButton(onClick={a.save(s.result);edit=true}){Text(tr("Zelf plaatsen"))}
                TextButton(onClick={a.skip(s.film.ref)}){Text(tr("Negeren"))}
            }
        }
    }
    if(edit)OwnOrderDialog(a){edit=false}
}
@Composable private fun OwnOrderDialog(a:SeriesArrangement,close:()->Unit){
    BackScreenChrome()
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onBackground){
            Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.TopCenter){OwnOrderEditor(a,close)}
        }
    }
}
/** Every move is saved at once. Rows have one height, so dragging needs no measuring; the arrows do the same without dragging. */
@Composable internal fun OwnOrderEditor(a:SeriesArrangement,close:()->Unit){
    val series=a.series
    var films by remember(series){mutableStateOf(ownOrder(series.films,a.own ?: a.films.map{it.ref}))}
    var held by remember{mutableStateOf<String?>(null)}
    var offset by remember{mutableFloatStateOf(0f)}
    var view by remember{mutableIntStateOf(0)}
    val scroll=rememberScrollState()
    val density=LocalDensity.current
    val height=64.dp*density.fontScale.coerceIn(1f,1.6f)
    val row=with(density){height.toPx()}
    fun use(next:List<SeriesFilm>){films=next;a.save(next.map{it.ref})}
    fun settle(){
        val at=films.indexOfFirst{it.ref==held};if(at<0)return
        val to=(at+(offset/row).roundToInt()).coerceIn(films.indices)
        if(to!=at){films=films.moved(at,to);offset-=(to-at)*row}
    }
    // Held near an edge, the list moves along.
    LaunchedEffect(held){
        while(held!=null){
            val y=films.indexOfFirst{it.ref==held}*row+offset-scroll.value
            val step=if(y<row*.4f)-row*.12f else if(view>0 && y>view-row*1.4f)row*.12f else 0f
            if(step!=0f){offset+=scroll.scrollBy(step);settle()}
            delay(16)
        }
    }
    Column(Modifier.widthIn(max=720.dp).fillMaxSize()){
        SettingsBar(tr("Mijn volgorde"),close,close)
        Column(Modifier.padding(horizontal=16.dp)){
            Text(series.title,style=MaterialTheme.typography.titleMedium)
            SettingsNote(tr("Sleep aan de greep of gebruik de pijlen. Alles wordt meteen bewaard, alleen op dit apparaat en in dit profiel."))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                AssistChip(onClick={use(series.ordered(SeriesOrder.RELEASE))},label={Text(tr("Begin vanaf jaartal"))})
                if(series.hasStory)AssistChip(onClick={use(series.ordered(SeriesOrder.STORY))},label={Text(tr("Begin vanaf tijdlijn"))})
                AssistChip(onClick={a.clear();close()},label={Text(tr("Mijn volgorde wissen"))})
            }
        }
        Column(Modifier.weight(1f).onSizeChanged{view=it.height}.verticalScroll(scroll).padding(horizontal=8.dp).testTag("own-order")){
            films.forEachIndexed{i,f->key(f.ref){
                val mine=held==f.ref
                Row(Modifier.fillMaxWidth().height(height).zIndex(if(mine)1f else 0f).graphicsLayer{translationY=if(held==f.ref)offset else 0f}
                    .clip(MaterialTheme.shapes.small).background(if(mine)MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.background)
                    .semantics{stateDescription=tr("Plaats {0} van {1}",i+1,films.size)}.testTag("own:"+f.ref),verticalAlignment=Alignment.CenterVertically){
                    Icon(Icons.Default.DragHandle,tr("Versleep {0}",f.entry.title),Modifier.size(48.dp).testTag("grip:"+f.ref).pointerInput(series,f.ref){
                        detectDragGestures(onDragStart={held=f.ref;offset=0f},onDragEnd={if(held==f.ref){settle();held=null;offset=0f;use(films)}},onDragCancel={if(held==f.ref){held=null;offset=0f;use(films)}}){change,by->change.consume();if(held==f.ref){offset+=by.y;settle()}}
                    }.padding(12.dp))
                    Text("${i+1}",Modifier.widthIn(min=28.dp),style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                    Column(Modifier.weight(1f)){
                        Text(f.entry.title,style=MaterialTheme.typography.bodyLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(listOfNotNull(f.entry.year?.toString(),f.label.takeIf{it.isNotBlank()}?.let(::storyLabel)).joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    IconButton(onClick={use(films.moved(i,i-1))},enabled=i>0 && held==null){Icon(Icons.Default.KeyboardArrowUp,tr("{0} omhoog",f.entry.title))}
                    IconButton(onClick={use(films.moved(i,i+1))},enabled=i<films.lastIndex && held==null){Icon(Icons.Default.KeyboardArrowDown,tr("{0} omlaag",f.entry.title))}
                }
            }}
        }
    }
}
/** The interval is one for the device and therefore a choice of its owner; order and suggestions belong to the profile. */
@Composable internal fun SeriesSettingsPage(vm:MainModel,owner:Boolean,back:()->Unit,close:()->Unit){
    val context=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    val own=remember(vm.profile){SeriesOwnOrders(context,vm.profile)}
    var order by remember(vm.profile){mutableStateOf(SeriesSync.order(context,vm.profile))}
    var suggest by remember(vm.profile){mutableStateOf(own.suggest())}
    var check by remember{mutableStateOf(SeriesSync.check(context))}
    var at by remember{mutableLongStateOf(SeriesSync.checkedAt(context))}
    var asked by remember{mutableStateOf(false)}
    LaunchedEffect(asked){while(asked){delay(1000);at=SeriesSync.checkedAt(context);if(at>0)asked=false}}
    SettingsPage(SettingsPageId.SERIES.title,back,close){
        ChoiceRow(tr("Standaardvolgorde"),listOf(SeriesOrder.RELEASE,SeriesOrder.STORY),order,{it.label}){order=it;SeriesSync.setOrder(context,vm.profile,it)}
        SettingsNote(tr("Reeksen zonder bekende tijdlijn staan op jaartal. Mijn volgorde kies je per reeks; die gaat altijd voor."))
        SettingsToggle(tr("Plek voorstellen voor nieuwe films"),suggest){suggest=it;own.suggest(it)}
        SettingsNote(tr("Heeft een film nog geen plek in de tijdlijn of in jouw volgorde, dan krijg je bij de reeks een voorstel. Er verandert niets zonder jouw akkoord."))
        if(owner){
            ChoiceRow(tr("Controleren op nieuwe films"),SeriesCheck.entries,check,{it.label}){check=it;SeriesSync.check(context,it)}
            SettingsNote(tr("Geldt voor alle profielen en werkt zolang StreamCore open is. Uit: bekende reeksen blijven zoals ze zijn; een reeks die je voor het eerst tegenkomt wordt nog wel opgehaald."))
            OutlinedButton(onClick={asked=true;at=0L;scope.launch{try{withContext(Dispatchers.IO){SeriesSync.checkNow(context)}}catch(e:CancellationException){throw e}catch(_:Exception){asked=false}}},enabled=!asked){Text(if(asked)tr("Controle staat klaar…") else tr("Nu controleren"))}
            if(at>0)SettingsNote(tr("Lijst laatst gelezen: ")+DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(Date(at)))
        }
    }
}
