package nl.streamcore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.ExternalListItem
import nl.streamcore.ipc.ListKind
import kotlin.math.roundToInt

/** Contents and order of one series on one screen, on top of the page it was opened from. */
@Composable internal fun SeriesEditorDialog(series:FilmSeries,all:List<FilmSeries>,vm:MainModel,close:()->Unit){
    val context=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    val library=remember(context){SeriesSync.library(context)}
    val profile=SeriesOwnOrders.revision.intValue.let{SeriesShare.scope(context,vm.profile).id};val key=series.key
    var adding by rememberSaveable(key){mutableStateOf(false)}
    var problem by remember{mutableStateOf(false)}
    fun change(block:suspend ()->Unit){scope.launch{problem=try{withContext(Dispatchers.IO){block()};SeriesShare.changedSoon(context,vm.profile,key);false}catch(e:CancellationException){throw e}catch(_:Exception){true}}}
    val back={if(adding)adding=false else close()}
    val arrangement=rememberSeriesArrangement(vm,series)
    BackScreenChrome()
    Dialog(onDismissRequest=back,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onBackground){
            Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.TopCenter){
                if(adding)AddFilmPage(series,remember(series,all){relatedFilms(series,all)},back,close,{ref->change{library.edit(profile,key,ref,true)}},{item->change{library.add(profile,key,item)}})
                else SeriesEditor(arrangement,close,problem,add={adding=true},change={ref,present->change{library.edit(profile,key,ref,present)}},restore={change{library.restore(profile,key)}})
            }
        }
    }
}
/** Every move is saved at once. Rows have one height, so dragging needs no measuring; the arrows do the same without dragging. */
@Composable internal fun SeriesEditor(a:SeriesArrangement,close:()->Unit,problem:Boolean=false,add:()->Unit={},change:(String,Boolean)->Unit={_,_->},restore:()->Unit={}){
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
        SettingsBar(tr("Films en volgorde"),close,close)
        Column(Modifier.padding(horizontal=16.dp)){
            Text(series.title,style=MaterialTheme.typography.titleMedium)
            SettingsNote(if(a.sharing)tr("Slepen of de pijlen maken de volgorde. Toevoegen en weglaten geldt voor elke volgorde. Alles wordt meteen bewaard en gedeeld, en blijft zo als de reeks wordt bijgewerkt.") else tr("Slepen of de pijlen maken je eigen volgorde. Toevoegen en weglaten geldt voor elke volgorde. Alles wordt meteen bewaard in dit profiel, en blijft zo als de reeks wordt bijgewerkt."))
            if(problem)Text(tr("De wijziging is niet bewaard. Probeer het opnieuw."),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            FilledTonalButton(onClick=add,modifier=Modifier.fillMaxWidth().padding(vertical=6.dp).testTag("series-add")){Icon(Icons.Default.Add,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(tr("Film toevoegen"))}
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                AssistChip(onClick={use(series.ordered(SeriesOrder.RELEASE))},label={Text(tr("Begin vanaf jaartal"))})
                if(series.hasStory)AssistChip(onClick={use(series.ordered(SeriesOrder.STORY))},label={Text(tr("Begin vanaf tijdlijn"))})
                if(a.own!=null)AssistChip(onClick={a.clear()},label={Text(tr("Mijn volgorde wissen"))})
                if(series.added.isNotEmpty() || series.removed.isNotEmpty())AssistChip(onClick=restore,label={Text(tr("Oorspronkelijke films terugzetten"))},modifier=Modifier.testTag("series-restore"))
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
                        Text(f.entry.title,style=MaterialTheme.typography.bodyMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Text(listOfNotNull(f.entry.year?.toString(),tr("Zelf toegevoegd").takeIf{f.ref in series.added},f.label.takeIf{it.isNotBlank()}?.let(::storyLabel)).joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    IconButton(onClick={use(films.moved(i,i-1))},modifier=Modifier.width(40.dp),enabled=i>0 && held==null){Icon(Icons.Default.KeyboardArrowUp,tr("{0} omhoog",f.entry.title))}
                    IconButton(onClick={use(films.moved(i,i+1))},modifier=Modifier.width(40.dp),enabled=i<films.lastIndex && held==null){Icon(Icons.Default.KeyboardArrowDown,tr("{0} omlaag",f.entry.title))}
                    // One film always stays, otherwise the series could not be found again to undo it.
                    IconButton(onClick={films=films-f;change(f.ref,false)},modifier=Modifier.width(40.dp).testTag("leave-out:"+f.ref),enabled=films.size>1 && held==null){Icon(Icons.Default.Close,tr("{0} weglaten",f.entry.title),Modifier.size(20.dp))}
                }
            }}
            if(series.removed.isNotEmpty()){
                HorizontalDivider(Modifier.padding(vertical=8.dp))
                Text(tr("Weggelaten uit deze reeks"),Modifier.padding(horizontal=8.dp).semantics{heading()},style=MaterialTheme.typography.titleSmall)
                series.removed.forEach{f->key("out:"+f.ref){
                    Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(start=8.dp),verticalAlignment=Alignment.CenterVertically){
                        Text(f.entry.title+(f.entry.year?.let{" ($it)"} ?: ""),Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
                        TextButton(onClick={change(f.ref,true)},modifier=Modifier.testTag("put-back:"+f.ref)){Text(tr("Terugzetten"))}
                    }
                }}
            }
        }
    }
}
/** A film that can be added: known from another collection, or found by the extension and then kept as [item]. */
private data class FilmChoice(val entry:ExternalEntry,val item:ExternalListItem?)
/** First what other collections of these films hold, then whatever the extension finds. Any film can be added, also one that is not in the catalog. */
@Composable private fun AddFilmPage(series:FilmSeries,related:List<SeriesFilm>,back:()->Unit,close:()->Unit,put:(String)->Unit,add:(ExternalListItem)->Unit){
    val context=LocalContext.current.applicationContext
    var query by rememberSaveable{mutableStateOf("")}
    var found by remember{mutableStateOf<List<FilmChoice>?>(null)}
    var busy by remember{mutableStateOf(false)}
    var problem by remember{mutableStateOf<String?>(null)}
    val text=query.trim()
    LaunchedEffect(text){
        found=null;problem=null;busy=false
        if(text.length<2)return@LaunchedEffect
        busy=true
        // Not a question per letter.
        delay(500)
        try{found=searchFilms(context,text)}
        catch(e:TimeoutCancellationException){problem=listProblem(e)}catch(e:CancellationException){throw e}catch(e:Exception){problem=listProblem(e)}
        busy=false
    }
    val inside=series.films.mapTo(HashSet()){it.ref}
    // The film that was tapped shows its tick at once; the series follows a moment later.
    var chosen by remember{mutableStateOf(emptySet<String>())}
    val shown=if(text.length<2)related.map{FilmChoice(it.entry,null)} else found.orEmpty()
    // What was added here stays in the list, so the tick is seen.
    val kept=remember{mutableStateListOf<FilmChoice>()}
    val rows=if(text.length<2)(kept+shown).distinctBy{it.entry.ref} else shown
    SearchBack(query){query=""}
    Column(Modifier.widthIn(max=720.dp).fillMaxSize()){
        SettingsBar(tr("Film toevoegen"),back,close)
        OutlinedTextField(query,{query=it.take(100)},Modifier.fillMaxWidth().padding(horizontal=16.dp).testTag("add-film-query"),singleLine=true,label={Text(tr("Zoek een film"))},
            leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={SearchClearAction(query,{query=""})})
        LazyColumn(Modifier.weight(1f).testTag("add-film"),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            item(key="state"){
                when{
                    problem!=null->Text(problem!!,color=MaterialTheme.colorScheme.error)
                    busy->Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp);Text(tr("Zoeken…"))}
                    text.length<2 && rows.isEmpty()->SettingsNote(tr("Typ de titel van een film. Hij hoeft niet in je catalogus te staan."))
                    text.length<2->Text(tr("Uit verwante collecties"),Modifier.semantics{heading()},style=MaterialTheme.typography.titleSmall)
                    rows.isEmpty()->Text(tr("Niets gevonden."),color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(rows,key={it.entry.ref}){c->
                val ref=c.entry.ref;val has=ref in inside || ref in chosen
                Surface(onClick={if(!has){chosen=chosen+ref;if(c.item==null){if(c !in kept)kept+=c;put(ref)} else add(c.item)}},enabled=!has,modifier=Modifier.fillMaxWidth().testTag("add:"+c.entry.title),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainer){
                    Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        ExternalPoster(ref,"",Modifier.size(48.dp,72.dp))
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                            Text(c.entry.title,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                            Text(c.entry.year?.toString() ?: tr("Jaar onbekend"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            AvailabilityBadge(c.entry.state,filled=false)
                        }
                        Icon(if(has)Icons.Default.Check else Icons.Default.Add,if(has)tr("Zit in de reeks") else tr("Toevoegen"),Modifier.padding(8.dp),tint=MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
/** One question to the extension. Its answers are compared with the catalog like every list, so a card says at once whether you have the film. */
private suspend fun searchFilms(context:android.content.Context,text:String):List<FilmChoice>{
    val language=Collections.language(context)
    val items=Collections.request(context){client->
        val source=client.listSources(language).firstOrNull{it.kind==ListKind.TITLES && it.search} ?: return@request emptyList()
        client.browseLists(source.id,text,emptyMap(),language).firstOrNull()?.let{client.listItems(source.id,it.id,1,language).items}.orEmpty()
    }.filter{it.kind=="MOVIE"}
    return withContext(Dispatchers.IO){
        val engine=Collections.engine(context)
        engine.keepAll(items);engine.resolve(items.map(engine::ref))
        items.distinctBy(engine::ref).mapNotNull{i->engine.title(engine.ref(i))?.let{t->FilmChoice(ExternalEntry(t.ref,i.kind,i.title,"",i.year,releaseMillis(i.released),t.state),i)}}
    }
}
