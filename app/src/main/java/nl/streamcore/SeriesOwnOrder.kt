package nl.streamcore

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
/** Per profile, or of all profiles that share, see [SeriesShare]. Nothing that is fetched ever writes here, so an update cannot undo a choice. */
internal class SeriesOwnOrders(context:Context,profile:ProfileContext){
    private val prefs=profilePrefs(context,"series-own",profile)
    private val sharing=SeriesShare.sharing(context,profile)
    /** The order itself can be shared; which order is on screen is up to each profile. */
    private val orders=if(sharing)profilePrefs(context,"series-own",SeriesShare.SCOPE) else prefs
    private fun list(key:String)=list(prefs,key)
    fun own(series:String)=list(orders,"order:$series")
    /** A shared order shows itself until the profile picks another. */
    fun active(series:String)=prefs.getBoolean("active:$series",sharing) && own(series)!=null
    fun skipped(series:String)=list("skip:$series").orEmpty().toSet()
    fun suggest()=prefs.getBoolean("suggest",true)
    fun suggest(value:Boolean){prefs.edit().putBoolean("suggest",value).apply();revision.intValue++}
    fun save(series:String,refs:List<String>){orders.edit().putString("order:$series",refs.joinToString(",")).apply();prefs.edit().putBoolean("active:$series",true).apply();revision.intValue++}
    fun activate(series:String,value:Boolean){prefs.edit().putBoolean("active:$series",value).apply();revision.intValue++}
    fun skip(series:String,ref:String){prefs.edit().putString("skip:$series",(skipped(series)+ref).joinToString(",")).apply();revision.intValue++}
    fun clear(series:String){orders.edit().remove("order:$series").apply();prefs.edit().remove("active:$series").apply();revision.intValue++}
    /** An order that was already made under the new key wins; ignored suggestions of both count. */
    fun move(from:String,to:String){
        val order=list("order:$from");val skip=skipped(from)
        if(order==null && skip.isEmpty())return
        prefs.edit().apply{
            if(order!=null && list("order:$to")==null)putString("order:$to",order.joinToString(",")).apply{if(prefs.contains("active:$from"))putBoolean("active:$to",prefs.getBoolean("active:$from",false))}
            if(skip.isNotEmpty())putString("skip:$to",(skipped(to)+skip).joinToString(","))
            remove("order:$from").remove("active:$from").remove("skip:$from")
        }.apply();revision.intValue++
    }
    companion object{
        val revision=mutableIntStateOf(0)
        fun move(context:Context,from:String,to:String)=(LocalProfiles(context).read().profiles.map{it.context}+SeriesShare.SCOPE).forEach{SeriesOwnOrders(context,it).move(from,to)}
        fun changed(){androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot{revision.intValue++}}
        private fun list(prefs:android.content.SharedPreferences,key:String)=prefs.getString(key,null)?.split(",")?.filter{it.isNotBlank()}?.takeIf{it.isNotEmpty()}
        fun orders(context:Context,profile:ProfileContext):Map<String,List<String>> = profilePrefs(context,"series-own",profile).let{p->p.all.keys.filter{it.startsWith("order:")}.mapNotNull{k->list(p,k)?.let{k.removePrefix("order:") to it}}.toMap()}
        /** An empty order takes it away. */
        fun put(context:Context,profile:ProfileContext,orders:Map<String,List<String>>){
            check(profilePrefs(context,"series-own",profile).edit().apply{for((k,refs) in orders)if(refs.isEmpty())remove("order:$k") else putString("order:$k",refs.joinToString(","))}.commit())
        }
    }
}

// --- screens ---------------------------------------------------------------------------------------------------
/** The order in which one series is shown, with everything that can change it. */
internal class SeriesArrangement(private val context:Context,private val profile:ProfileContext,val series:FilmSeries,val order:SeriesOrder,val own:List<String>?,val suggestion:SeriesSuggestion?,val sharing:Boolean=false,val offer:SharedEntry?=null,private val changed:(SeriesOrder)->Unit){
    private val store=SeriesOwnOrders(context,profile)
    val films=if(order==SeriesOrder.OWN)ownOrder(series.films,own.orEmpty()) else series.ordered(order)
    /** The own order belongs to this series; the other two are the preference for all series. Switching keeps the own order. */
    fun select(value:SeriesOrder){
        if(value==SeriesOrder.OWN){if(own==null)save(films.map{it.ref}) else store.activate(series.key,true)}
        else{store.activate(series.key,false);SeriesSync.setOrder(context,profile,value);changed(value)}
    }
    fun save(refs:List<String>){store.save(series.key,refs);SeriesShare.changedSoon(context,profile,series.key)}
    fun clear(){store.clear(series.key);SeriesShare.changedSoon(context,profile,series.key)}
    fun share(on:Boolean)=SeriesShare.choose(context,profile,on)
    fun decline()=SeriesShare.decline(context,profile)
    fun skip(ref:String)=store.skip(series.key,ref)
}
@Composable internal fun rememberSeriesArrangement(vm:MainModel,series:FilmSeries):SeriesArrangement{
    val context=LocalContext.current.applicationContext
    var general by remember(vm.profile){mutableStateOf(SeriesSync.order(context,vm.profile))}
    val revision=SeriesOwnOrders.revision.intValue
    val book by SeriesShare.state.collectAsState()
    LaunchedEffect(Unit){SeriesShare.load(context)}
    return remember(vm.profile,series,general,revision,book){
        val store=SeriesOwnOrders(context,vm.profile);val own=store.own(series.key)
        // The preference stays, also when this one series has no known story order.
        val order=if(store.active(series.key))SeriesOrder.OWN else if(series.hasStory)general else SeriesOrder.RELEASE
        SeriesArrangement(context,vm.profile,series,order,own,if(store.suggest())seriesSuggestion(series,own,store.skipped(series.key)) else null,SeriesShare.sharing(context,vm.profile),
            SeriesShare.offer(book,SeriesShare.choice(context,vm.profile),series.key)){general=it}
    }
}
@Composable internal fun OrderSwitch(a:SeriesArrangement,edit:()->Unit){
    val series=a.series
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
        val scheme=MaterialTheme.colorScheme
        ChoiceBar(Modifier.fillMaxWidth()){
            Row(Modifier.weight(1f).selectableGroup()){
                SeriesOrder.entries.forEachIndexed{i,o->
                    val chosen=a.order==o;val enabled=o!=SeriesOrder.STORY || series.hasStory
                    if(i>0)ChoiceDivider()
                    Box(Modifier.weight(1f).height(48.dp).background(if(chosen)scheme.secondaryContainer else scheme.surface).testTag("series-order:"+o.name)
                        .selectable(selected=chosen,enabled=enabled,role=Role.RadioButton){if(o==SeriesOrder.OWN && a.own==null)edit();a.select(o)}.padding(horizontal=4.dp),contentAlignment=Alignment.Center){
                        Text(o.label,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis,
                            color=if(chosen)scheme.onSecondaryContainer else scheme.onSurface.copy(alpha=if(enabled)1f else .38f))
                    }
                }
            }
            // Opening the editor changes nothing yet. Adding and leaving out hold for every order; the first move makes it the own one.
            ChoiceMenu(tr("Meer voor deze reeks"),Modifier.testTag("series-menu")){close->
                DropdownMenuItem(text={Text(tr("Films en volgorde aanpassen"))},onClick={close();edit()},leadingIcon={Icon(Icons.Default.SwapVert,null)},modifier=Modifier.testTag("series-edit"))
                // Stays open, so the switch is seen to change.
                DropdownMenuItem(text={Column{Text(tr("Aanpassingen delen"));Text(tr("Met andere profielen en apparaten"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}},onClick={a.share(!a.sharing)},
                    leadingIcon={Icon(Icons.Default.Group,null)},trailingIcon={Switch(a.sharing,null)},modifier=Modifier.testTag("series-share").semantics{toggleableState=androidx.compose.ui.state.ToggleableState(a.sharing);role=Role.Switch})
            }
        }
        if(a.order==SeriesOrder.OWN)Unit
        else if(!series.hasStory)SettingsNote(tr("Van deze reeks is geen aparte tijdlijn bekend."))
        else if(a.order==SeriesOrder.STORY){
            if(series.note.isNotBlank())SettingsNote(series.note)
            if(series.unplaced>0)SettingsNote(if(series.unplaced==1)tr("1 film heeft nog geen bekende plek in de tijdlijn en staat achteraan.") else tr("{0} films hebben nog geen bekende plek in de tijdlijn en staan achteraan.",series.unplaced))
        }
    }
}
/** Nothing changes before the user agrees. */
@Composable internal fun SuggestionCard(a:SeriesArrangement,edit:()->Unit){
    val s=a.suggestion ?: return
    Card(Modifier.fillMaxWidth().testTag("series-suggestion"),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainerHigh)){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(tr("Nog zonder vaste plek: ")+s.film.entry.title+(s.film.entry.year?.let{" ($it)"} ?: ""),style=MaterialTheme.typography.titleSmall)
            SettingsNote(tr("Voorstel voor ")+(if(s.own)tr("je eigen volgorde") else tr("de tijdlijn"))+": "+(s.after?.let{tr("na ")+it.entry.title} ?: tr("helemaal vooraan"))+tr(". Gebaseerd op het jaar van uitkomst, dus controleer of het klopt met het verhaal."))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                TextButton(onClick={a.save(s.result)},modifier=Modifier.testTag("suggestion-accept")){Text(tr("Overnemen"))}
                TextButton(onClick={a.save(s.result);edit()}){Text(tr("Zelf plaatsen"))}
                TextButton(onClick={a.skip(s.film.ref)}){Text(tr("Negeren"))}
            }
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
        val shared=SeriesOwnOrders.revision.intValue.let{SeriesShare.sharing(context,vm.profile)}
        SettingsToggle(tr("Reeksaanpassingen delen"),shared){SeriesShare.choose(context,vm.profile,it)}
        SettingsNote(tr("Profielen die dit aanzetten, zien en bewerken dezelfde films en volgorde: op dit apparaat en, met Synced Devices Mesh, op je gekoppelde apparaten. De nieuwste aanpassing telt. Zet je het uit, dan houd je wat je nu ziet."))
        if(owner){
            ChoiceRow(tr("Controleren op nieuwe films"),SeriesCheck.entries,check,{it.label}){check=it;SeriesSync.check(context,it)}
            SettingsNote(tr("Geldt voor alle profielen en werkt zolang StreamCore open is. Uit: bekende reeksen blijven zoals ze zijn; een reeks die je voor het eerst tegenkomt wordt nog wel opgehaald."))
            OutlinedButton(onClick={asked=true;at=0L;scope.launch{try{withContext(Dispatchers.IO){SeriesSync.checkNow(context)}}catch(e:CancellationException){throw e}catch(_:Exception){asked=false}}},enabled=!asked){Text(if(asked)tr("Controle staat klaar…") else tr("Nu controleren"))}
            if(at>0)SettingsNote(tr("Lijst laatst gelezen: ")+DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(Date(at)))
        }
    }
}
