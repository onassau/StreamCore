package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** The rails that one catalog view shows now, so a rail can open in full with the same filters and at once. */
internal data class CatalogShelf(val scope:CatalogBrowseScope,val index:CatalogRailIndex)

@Composable internal fun rememberCollectionData(vm:MainModel):List<CollectionData>?{
    val context=LocalContext.current.applicationContext
    val engine=remember(context){Collections.engine(context)}
    return remember(engine,vm.profile){engine.observe(vm.profile.id).catch{e->if(e is CancellationException)throw e;emit(emptyList())}.flowOn(Dispatchers.IO)}.collectAsState(initial=null).value
}
internal fun collectionRails(data:List<CollectionData>,rows:CollectionRows,search:String="",includeEmpty:Boolean=false):List<CatalogRail> =data.mapNotNull{d->
    fun matching(list:List<CollectionEntry>)=if(search.isBlank())list else list.filter{it.row!=null || SearchNormalizer.matches(search,it.title!!.title)}
    val entries=matching(collectionEntries(d,rows))
    if(!includeEmpty && (entries.isEmpty() || !d.definition.visible))return@mapNotNull null
    val external=d.definition.sources.any{it.type==CollectionSourceType.EXTERNAL}
    val all=if(d.definition.filter==AvailabilityFilter.ALL && !d.definition.hideSeen)entries else matching(collectionEntries(d.copy(definition=d.definition.copy(hideSeen=false)),rows,AvailabilityFilter.ALL))
    CatalogRail(d.definition.name,entries.mapNotNull{it.row},"x:"+d.definition.id,d.definition,entries,collectionCount(all,external),if(d.pending)tr("Lijst wordt opgehaald…") else null)
}
@Composable internal fun rememberCollectionRails(vm:MainModel,index:CatalogRailIndex?,kind:MediaKind,search:String="",includeEmpty:Boolean=false):List<CatalogRail>{
    val data=rememberCollectionData(vm)
    // Playback stores its position every few seconds; only a changed set of watched films matters here.
    val seen=seenItems(kind,vm.watchProgress,vm.historyEnabled)
    var rails by remember(kind){mutableStateOf<List<CatalogRail>>(emptyList())}
    LaunchedEffect(index,data,kind,search,seen){
        val current=index ?: return@LaunchedEffect;val collections=data ?: return@LaunchedEffect
        rails=withContext(Dispatchers.Default){
            if(collections.isEmpty())emptyList() else collectionRails(collections,CollectionRows(current.rows,current,kind.name,seen),search,includeEmpty)
        }
    }
    return rails
}
internal fun collectionRows(index:CatalogRailIndex,kind:MediaKind,progress:Map<String,WatchProgress>,history:Boolean)=CollectionRows(index.rows,index,kind.name,seenItems(kind,progress,history))
internal fun seenItems(kind:MediaKind,progress:Map<String,WatchProgress>,history:Boolean):Set<PhysicalCatalogKey> =
    if(!history || kind!=MediaKind.MOVIE)emptySet() else progress.values.filter{it.seen && !it.deleted && it.kind==kind}.mapTo(HashSet()){PhysicalCatalogKey(it.source,it.id)}

/** Every rail opens in full and can be swiped, whatever its origin. */
@Composable internal fun RailHeader(rail:CatalogRail,series:Boolean,open:(()->Unit)?,swipe:(()->Unit)?){
    Row(Modifier.fillMaxWidth().padding(start=16.dp,end=4.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f).helpTopic("rail.title").then(if(open!=null)Modifier.clickable(onClickLabel=tr("Openen"),onClick=open) else Modifier)){
            Text(railName(rail.label),Modifier.semantics{heading()},style=MaterialTheme.typography.titleLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
            (rail.note ?: rail.count?.label(series))?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        }
        if(swipe!=null)IconButton(onClick=swipe,modifier=Modifier.helpTopic("rail.swipe")){Icon(Icons.Default.Style,tr("Swipen door ")+railName(rail.label),Modifier.size(20.dp))}
        if(open!=null && rail.series.isNotEmpty())TextButton(onClick=open){Text(tr("Bekijk alles"))}
        else if(open!=null)IconButton(onClick=open){Icon(Icons.Default.ChevronRight,railName(rail.label)+tr(" openen"))}
    }
}
/** Playable titles come first in a rail; the rest is one tap away. */
internal fun railEntries(rail:CatalogRail):List<CollectionEntry> =
    if(rail.collection==null || rail.cards.isEmpty() || rail.collection.filter==AvailabilityFilter.UNAVAILABLE)rail.entries else rail.entries.filter{it.row!=null}
@Composable internal fun MoreCard(rest:Int,open:()->Unit){
    Surface(onClick=open,modifier=Modifier.fillMaxWidth().aspectRatio(2f/3f),shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceContainer){
        Column(Modifier.fillMaxSize().padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            Icon(Icons.Default.Visibility,null,tint=MaterialTheme.colorScheme.primary)
            Text(tr("Nog {0} titels",rest),Modifier.padding(top=8.dp),style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center)
            Text(tr("niet in je catalogus"),style=MaterialTheme.typography.bodySmall,textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One list for provider channels, genres and collections: order and visibility work the same for all. */
@Composable internal fun RailManager(vm:MainModel,kind:MediaKind,mode:CatalogRailMode,rails:List<CatalogRail>,usual:List<String>,layout:RailLayout,save:(RailLayout)->Unit,
    addList:()->Unit,addOwn:()->Unit,edit:(MediaCollection)->Unit,editLocal:()->Unit,close:()->Unit){
    val shown=remember(rails,layout,usual){arrangeRails(rails,layout,includeHidden=true,usual=usual)}
    fun store(order:List<String>,hidden:Set<String> =layout.hidden)=save(RailLayout(order,hidden))
    fun move(from:Int,to:Int){store(shown.map{it.key}.toMutableList().apply{add(to.coerceIn(0,size-1),removeAt(from))})}
    BackScreenChrome()
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
            Column(Modifier.fillMaxSize().safeDrawingPadding()){
                SettingsBar(tr("Categorieën beheren"),close,close)
                LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(start=16.dp,end=8.dp,bottom=24.dp)){
                    item{
                        SettingsNote((if(kind==MediaKind.MOVIE)tr("Films") else tr("Series"))+" · "+mode.label+tr(". Bepaal de volgorde en wat je ziet. Verbergen verwijdert niets."))
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            TextButton(onClick=addList){Icon(Icons.Default.Add,null);Text(tr(" Lijst ontdekken"))}
                            TextButton(onClick=addOwn){Icon(Icons.Default.Add,null);Text(tr(" Zelf samenstellen"))}
                        }
                        TextButton(onClick=editLocal){Text(if(mode==CatalogRailMode.GENRE)tr("Genres en aliassen bewerken") else tr("Kanalen en koppelingen bewerken"))}
                    }
                    itemsIndexed(shown,key={_,r->r.key}){i,rail->
                        val hidden=rail.key in layout.hidden
                        Column(Modifier.testTag("manage:"+rail.key)){
                            Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f).alpha(if(hidden).5f else 1f)){
                                    Text(railName(rail.label),style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                                    Text(if(rail.series.isNotEmpty())tr("Filmreeksen · {0}",rail.series.size) else if(rail.collection!=null)rail.count?.label(kind==MediaKind.SERIES).orEmpty().let{tr("Collectie · {0}",it)} else rail.cards.size.toString()+tr(" titels"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                rail.collection?.let{c->IconButton(onClick={edit(c)}){Icon(Icons.Default.Edit,c.name+tr(" bewerken"))}}
                                IconButton(enabled=i>0,onClick={move(i,i-1)}){Icon(Icons.Default.KeyboardArrowUp,railName(rail.label)+tr(" omhoog"))}
                                IconButton(enabled=i<shown.lastIndex,onClick={move(i,i+1)}){Icon(Icons.Default.KeyboardArrowDown,railName(rail.label)+tr(" omlaag"))}
                                var menu by remember{mutableStateOf(false)}
                                Box{
                                    IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,tr("Meer voor ")+railName(rail.label))}
                                    DropdownMenu(menu,{menu=false}){
                                        DropdownMenuItem(text={Text(tr("Helemaal bovenaan"))},onClick={menu=false;move(i,0)})
                                        DropdownMenuItem(text={Text(tr("Helemaal onderaan"))},onClick={menu=false;move(i,shown.lastIndex)})
                                        DropdownMenuItem(text={Text(if(hidden)tr("Tonen") else tr("Verbergen"))},onClick={menu=false;store(layout.order,if(hidden)layout.hidden-rail.key else layout.hidden+rail.key)})
                                    }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                    item{TextButton(onClick={save(RailLayout())}){Text(tr("Standaardvolgorde herstellen"))}}
                }
            }
        }
    }
}
