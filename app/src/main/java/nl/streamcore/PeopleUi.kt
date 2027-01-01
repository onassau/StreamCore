package nl.streamcore

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Common jobs in the language of the app. A character name or anything else stays as the source wrote it. */
internal fun jobName(role:String)=when(role){
    "Director"->tr("Regisseur")
    "Creator"->tr("Bedenker")
    "Writer"->tr("Schrijver")
    "Screenplay"->tr("Scenario")
    "Story"->tr("Verhaal")
    "Novel"->tr("Schrijver van het boek")
    "Producer"->tr("Producent")
    "Executive Producer"->tr("Uitvoerend producent")
    "Original Music Composer"->tr("Muziek")
    "Director of Photography"->tr("Camera")
    "Editor"->tr("Montage")
    else->role
}
internal fun initials(name:String)=name.split(' ').filter{it.firstOrNull()?.isLetter()==true}.let{listOfNotNull(it.firstOrNull(),it.lastOrNull().takeIf{_->it.size>1})}.joinToString(""){it.take(1).uppercase()}
private const val FILMS="\uD83C\uDF9E\uFE0F"
private const val SERIES="\uD83C\uDFAC"
/** "🎞️ 3/16", "🎬 6/7". A kind that somebody never worked in is left out. */
internal fun PersonShelf.counts()=listOfNotNull(films.takeIf{it.total>0}?.let{"$FILMS ${it.available}/${it.total}"},series.takeIf{it.total>0}?.let{"$SERIES ${it.available}/${it.total}"})
internal fun PersonShelf.countsInWords()=listOfNotNull(films.takeIf{it.total>0}?.let{if(it.total==1)tr("{0} van 1 film in je catalogus",it.available) else tr("{0} van {1} films in je catalogus",it.available,it.total)},
    series.takeIf{it.total>0}?.let{if(it.total==1)tr("{0} van 1 serie in je catalogus",it.available) else tr("{0} van {1} series in je catalogus",it.available,it.total)})

internal data class PersonState(val shelf:PersonShelf?=null,val loading:Boolean=true,val problem:String?=null)
/**
 * What is stored shows at once; the add-on is asked only for somebody who is on screen ([wanted]) and is not known or no
 * longer fresh. The counts follow the catalog without asking again. [page]: somebody opened this person.
 */
@Composable internal fun rememberPerson(person:CreditedPerson,language:String,vm:MainModel,wanted:Boolean,page:Boolean=false,retry:Int=0):PersonState{
    val context=LocalContext.current.applicationContext
    val pausedLevels by PriorityExecution.paused.collectAsState()
    val executionPaused by ProcessTrace.executionPaused.collectAsState()
    val paused=0 in pausedLevels || executionPaused
    val revision by MetadataPreferences.changes.collectAsState()
    var work by remember(person.id,language){mutableStateOf<nl.streamcore.ipc.PersonWork?>(null)}
    var fresh by remember(person.id,language){mutableStateOf(false)}
    var shelf by remember(person.id,language){mutableStateOf<PersonShelf?>(null)}
    var problem by remember(person.id,language){mutableStateOf<String?>(null)}
    LaunchedEffect(person.id,language,wanted,retry,paused,revision){
        if(!wanted || person.id==null || fresh)return@LaunchedEffect
        problem=null
        try{
            val known=withContext(Dispatchers.IO){People.store(context).let{it.read(it.key(person.namespace,person.id,language))}}
            if(known!=null){work=known.work;fresh=!known.stale}
            if(fresh)return@LaunchedEffect
            problem=when{
                !page && !MetadataPreferences(context).automatic()->tr("Automatische metadata uit")
                paused->tr("Metadata ophalen staat op pauze.")
                else->{
                    // Scrolling past somebody asks nothing.
                    if(!page)delay(300)
                    val found=People.fetch(context,person,language,page)
                    if(found!=null){work=found;fresh=true;null} else tr("Metadata ophalen staat op pauze.")
                }
            }
        }catch(e:TimeoutCancellationException){problem=People.problem(e)}catch(e:CancellationException){throw e}catch(e:Exception){problem=People.problem(e)}
    }
    val sources=vm.sources.filter{it.enabled}.map{it.id}
    // A title that is recognised or confirmed counts at once; somebody in a row may follow a little later.
    LaunchedEffect(work,vm.counts,sources,wanted){
        val now=work ?: return@LaunchedEffect
        if(!wanted && shelf!=null)return@LaunchedEffect
        Collections.engine(context).recognised().collect{
            shelf=try{withContext(Dispatchers.IO){Collections.engine(context).shelf(person.namespace,now)}}catch(e:CancellationException){throw e}catch(_:Exception){problem=tr("Je catalogus kon niet worden vergeleken.");shelf}
            delay(if(page)200 else 2000)
        }
    }
    return PersonState(shelf,shelf==null && problem==null,problem.takeIf{shelf==null})
}

@Composable internal fun PersonPhoto(person:CreditedPerson,shape:Shape,style:TextStyle,modifier:Modifier,large:Boolean=false,wanted:Boolean=true){
    val context=LocalContext.current.applicationContext
    val ref=remember(person.namespace,person.photo){person.photo?.let{Collections.engine(context).pictureRef(person.namespace,it)}}
    // The small one is often there already and stands in for the large one.
    val small=rememberExternalArt(ref?.takeIf{wanted},portrait=true,path=person.photo)
    val image=(if(large)rememberExternalArt(ref,large=true,portrait=true,path=person.photo) else null) ?: small
    Surface(modifier,shape=shape,color=MaterialTheme.colorScheme.surfaceVariant){
        if(image!=null)Image(image,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,alignment=Alignment.TopCenter)
        else Box(contentAlignment=Alignment.Center){
            val letters=remember(person.name){initials(person.name)}
            if(letters.isBlank())Icon(Icons.Default.Person,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
            else Text(letters,style=style,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
private val CARD=112.dp
private val PHOTO=76.dp
/** Always the same lines, so a row does not move while photos and counts arrive. */
@Composable private fun PersonCard(person:CreditedPerson,language:String,vm:MainModel,covered:Boolean,open:()->Unit){
    var visible by remember{mutableStateOf(false)}
    var seen by remember{mutableStateOf(false)}
    val state=rememberPerson(person,language,vm,visible && !covered)
    val known=state.shelf;val words=known?.countsInWords().orEmpty().joinToString(", ")
    Column(Modifier.width(CARD).clip(MaterialTheme.shapes.medium).clickable(enabled=person.id!=null,onClickLabel=tr("Films en series bekijken"),onClick=open)
        .onGloballyPositioned{visible=it.boundsInWindow().let{b->b.width>0f && b.height>0f};if(visible)seen=true}
        .semantics(mergeDescendants=true){}.testTag("person:"+person.name).padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally){
        PersonPhoto(person,CircleShape,MaterialTheme.typography.titleLarge,Modifier.size(PHOTO),wanted=seen)
        Text(person.name,Modifier.padding(top=6.dp),style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center,minLines=2,maxLines=2,overflow=TextOverflow.Ellipsis)
        Text(person.roles.joinToString(" · "){jobName(it)},style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,textAlign=TextAlign.Center,maxLines=1,overflow=TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().padding(top=2.dp).heightIn(min=countsHeight()),contentAlignment=Alignment.TopCenter){
            if(person.id!=null && state.loading)Box(Modifier.semantics{contentDescription=tr("Laden…")}.padding(top=4.dp),contentAlignment=Alignment.Center){PlaceholderBar(.7f,10.dp)}
            else PersonCounts(known,words)
        }
    }
}
/** Room for films and series under each other, also for who has only one of them. */
@Composable private fun countsHeight()=with(LocalDensity.current){(MaterialTheme.typography.labelMedium.lineHeight*2).toDp()}+COUNTS_GAP
private val COUNTS_GAP=2.dp
@Composable private fun PersonCounts(shelf:PersonShelf?,words:String){
    val counts=shelf?.counts().orEmpty()
    if(counts.isEmpty())Text("–",Modifier.semantics{contentDescription=tr("Aantal films en series niet beschikbaar")},style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    else Column(Modifier.testTag("person-counts").clearAndSetSemantics{contentDescription=words},verticalArrangement=Arrangement.spacedBy(COUNTS_GAP)){
        for(c in counts)Text(c,style=MaterialTheme.typography.labelMedium,maxLines=1)
    }
}
@Composable private fun PeopleRow(people:List<CreditedPerson>,language:String,vm:MainModel,covered:Boolean,open:(CreditedPerson)->Unit){
    LazyRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        items(people,key={it.id ?: "name:"+it.name}){p->PersonCard(p,language,vm,covered){open(p)}}
    }
}
@Composable private fun PeoplePlaceholder(){
    Row(Modifier.fillMaxWidth().clipToWidth().clearAndSetSemantics{contentDescription=tr("Laden…")},horizontalArrangement=Arrangement.spacedBy(4.dp)){
        repeat(3){Column(Modifier.width(CARD).padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Surface(Modifier.size(PHOTO),shape=CircleShape,color=placeholderFill()){}
            Spacer(Modifier.height(14.dp));PlaceholderBar(.8f);Spacer(Modifier.height(12.dp));PlaceholderBar(.6f,10.dp);Spacer(Modifier.height(12.dp));PlaceholderBar(.7f,10.dp);Spacer(Modifier.height(24.dp))
        }}
    }
}
private fun Modifier.clipToWidth()=clip(androidx.compose.ui.graphics.RectangleShape)
/** [covered]: somebody's page or another title lies over this row, so it asks nothing. [record] null: nothing is known yet. Then the row keeps its place while [loading], and says so when nothing came. */
@Composable internal fun PeopleSections(record:MetadataRecord?,loading:Boolean,language:String,vm:MainModel,covered:Boolean=false,crewOpen:Boolean=false,open:(CreditedPerson)->Unit){
    val credits=record?.extended
    val cast=remember(credits){creditedPeople(record?.provider.orEmpty(),credits?.cast.orEmpty())}
    val crew=remember(credits){creditedPeople(record?.provider.orEmpty(),credits?.crew.orEmpty())}
    // Who played in it and also made it has both on their page.
    fun show(p:CreditedPerson)=open(if(p.id==null)p else p.copy(roles=(cast+crew).filter{it.id==p.id}.flatMap{it.roles}.distinct()))
    DetailSection(tr("Cast"),initiallyOpen=true,topic="details.people"){
        when{
            cast.isNotEmpty()->PeopleRow(cast,language,vm,covered,::show)
            loading->PeoplePlaceholder()
            else->Text(if(record==null)tr("Niet beschikbaar") else tr("Nog niet bekend"),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if(crew.isNotEmpty())DetailSection(tr("Crew"),initiallyOpen=crewOpen){PeopleRow(crew,language,vm,covered,::show)}
}

internal enum class WorkKind{ALL,MOVIE,SERIES}
/** The groups of the page, in the order in which they are shown. */
internal enum class WorkGroup(private val nl:String){
    HERE("In je catalogus"),POSSIBLE("Mogelijk in je catalogus"),REST("Niet in je catalogus"),COMING("Binnenkort of nog zonder datum");
    val label get()=tr(nl)
    val key get()="title:$name"
}
internal fun workGroup(e:WorkEntry,now:Long)=when{
    e.state==Availability.AVAILABLE->WorkGroup.HERE
    e.state==Availability.POSSIBLE->WorkGroup.POSSIBLE
    e.released!=null && e.released<=now->WorkGroup.REST
    else->WorkGroup.COMING
}
/** Everything somebody played in or worked on, what is in the catalog first. Lies on top of the title it was opened from. */
@Composable internal fun PersonDialog(person:CreditedPerson,vm:MainModel,language:String,depth:Int,close:()->Unit){
    var media by remember{mutableStateOf<Media?>(null)}
    // The title from this page that the opened item may be, but is not certainly.
    var sameAs by remember{mutableStateOf<String?>(null)}
    var title by rememberSaveable{mutableStateOf<String?>(null)}
    val holder=rememberSaveableStateHolder()
    if(vm.titleSearches.size<=LocalSearchLayer.current){
        BackScreenChrome()
        FullScreenDialog(close){
            Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onBackground){
                WithProcessBar(vm,Modifier.safeDrawingPadding()){holder.SaveableStateProvider("person"){PersonPage(person,vm,language,close,media!=null || title!=null,{m,ref->media=m;sameAs=ref}){title=it}}}
            }
        }
    }
    title?.let{ExternalTitleDialog(it,vm,openMedia={m->media=m;sameAs=null},depth=depth+1){title=null}}
    media?.let{MediaDetailsDialog(it,vm,depth=depth+1,sameAs=sameAs,onOther={m->media=m}){media=null}}
}
@Composable private fun PersonPage(person:CreditedPerson,vm:MainModel,language:String,close:()->Unit,covered:Boolean,openMedia:(Media,String?)->Unit,openTitle:(String)->Unit){
    val context=LocalContext.current.applicationContext
    val coroutine=rememberCoroutineScope()
    var retry by remember{mutableIntStateOf(0)}
    var kind by rememberSaveable{mutableStateOf(WorkKind.ALL)}
    val state=rememberPerson(person,language,vm,true,page=true,retry=retry)
    val shelf=state.shelf
    val grid=rememberLazyGridState()
    // The regular matching settles most of them. One at a time, only while this page is open, and after the title that somebody opened.
    val sources=vm.sources.filter{it.enabled}.map{it.id}
    val latest by rememberUpdatedState(shelf)
    val behind=covered || vm.titleSearches.size>LocalSearchLayer.current
    LaunchedEffect(person.namespace,person.id,sources,behind){
        if(behind)return@LaunchedEffect
        snapshotFlow{latest?.entries.orEmpty().filter{it.state==Availability.POSSIBLE}}.distinctUntilChangedBy{all->all.map{it.ref}.toSet()}.conflate().collect{all->
            if(all.isEmpty() || !MetadataPreferences(context).visibleAutomatic())return@collect
            try{
                withContext(Dispatchers.IO){Collections.engine(context).keepAll(all.map{it.title.item(person.namespace)})}
                SeriesMetadata.recogniseTitles(context,all.map{it.ref},sources,1){grid.layoutInfo.visibleItemsInfo.mapNotNull{it.key as? String}.toSet()}
            }catch(e:CancellationException){throw e}catch(_:Exception){}
        }
    }
    fun open(e:WorkEntry){coroutine.launch{
        try{
            val found=withContext(Dispatchers.IO){e.found?.let{CatalogDb.open(context).catalog().playableRow(it.source,e.title.kind,it.id)}?.let{vm.engine.crypto.media(it)}}
            if(found!=null){openMedia(found,null);return@launch}
            val titles=Collections.engine(context)
            val (ref,link)=withContext(Dispatchers.IO){titles.openTitle(e.title.item(person.namespace)).let{ref->ref to titles.links(ref).let{all->all.find{it.confirmed} ?: all.firstOrNull()}}}
            // Certain or not, what the catalog has opens as itself. Whether it is this title is asked there.
            if(link!=null)openMedia(withContext(Dispatchers.IO){vm.engine.crypto.media(link.row)},ref.takeIf{!link.confirmed}) else openTitle(ref)
        }catch(e:CancellationException){throw e}catch(_:Exception){}
    }}
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally){
        SettingsBar(tr("Films en series"),close,close)
        WorkGrid(shelf,state.loading,kind,{kind=it},grid,Modifier.weight(1f),{PersonHead(person,state){retry++}},::open)
    }
}
/** What somebody did, in groups. Titles that are recognised change group while the page is open. */
@Composable internal fun WorkGrid(shelf:PersonShelf?,loading:Boolean,kind:WorkKind,select:(WorkKind)->Unit,grid:LazyGridState,modifier:Modifier,head:@Composable ()->Unit,open:(WorkEntry)->Unit){
    val shown=remember(shelf,kind){shelf?.entries.orEmpty().filter{kind==WorkKind.ALL || it.title.kind==kind.name}}
    val now=remember(shelf){System.currentTimeMillis()}
    val current=remember(shown){shown.associateBy{it.ref}}
    // The card itself changes at once; it moves to its group a moment later, together with others.
    val wanted=remember(shown,now){shown.groupBy{workGroup(it,now)}.toSortedMap().toMap()}
    val groups=rememberSettled(kind,wanted.takeIf{shelf!=null},{grid.isScrollInProgress}){old,next->
        cardsThatStay(old,next,grid.layoutInfo.visibleItemsInfo.firstOrNull()?.key){it.ref}
    }.orEmpty()
    // Closed by hand, for this page only: somebody else's page starts with everything open.
    var closed by rememberSaveable{mutableStateOf(emptyList<String>())}
    val kinds=shelf!=null && shelf.films.total>0 && shelf.series.total>0 || kind!=WorkKind.ALL
    LazyVerticalGrid(GridCells.Adaptive(104.dp),modifier.widthIn(max=1200.dp).testTag("person-page"),state=grid,contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=28.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        val wide:LazyGridItemSpanScope.()->GridItemSpan={GridItemSpan(maxLineSpan)}
        item(key="head",span=wide){head()}
        if(kinds)item(key="kinds",span=wide){
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){WorkKind.entries.forEach{k->
                FilterChip(kind==k,{select(k)},label={Text(when(k){WorkKind.ALL->tr("Alles");WorkKind.MOVIE->tr("Films");WorkKind.SERIES->tr("Series")})})
            }}
        }
        if(loading)items(9,key={"wait$it"}){Surface(Modifier.fillMaxWidth().aspectRatio(2f/3f),shape=MaterialTheme.shapes.small,color=placeholderFill()){}}
        for((group,entries) in groups){
            val open=group.name !in closed
            // The number follows at once, like the totals at the top; the cards follow a moment later.
            item(key=group.key,span=wide){WorkGroupTitle(group,wanted[group].orEmpty().size,open,quietly()){closed=if(open)closed+group.name else closed-group.name}}
            if(open)items(entries,key={it.ref}){placed->val e=current[placed.ref] ?: placed;Box(quietly()){WorkCard(e){open(e)}}}
        }
        if(shelf!=null)item(key="foot",span=wide){Column(quietly(),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(shelf.entries.isEmpty())Text(tr("Nog geen films of series bekend."),style=MaterialTheme.typography.bodyMedium)
            val more=(shelf.films.total+shelf.series.total)-shelf.entries.count{it.state==Availability.AVAILABLE || it.released!=null && it.released<=now}
            if(more>0)Text(tr("Nog {0} minder bekende titels tellen mee in het totaal, maar staan niet in deze lijst.",more),style=MaterialTheme.typography.bodySmall)
            if(shelf.attribution.isNotBlank())SettingsNote(shelf.attribution)
        }}
    }
}
/** Opens and closes its group. Titles in a closed group are still looked up. */
@Composable private fun WorkGroupTitle(group:WorkGroup,count:Int,open:Boolean,modifier:Modifier,toggle:()->Unit){
    Column(modifier.fillMaxWidth()){
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().clickable(onClick=toggle).testTag("group:"+group.name).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
            Text(group.label+" · "+count,Modifier.weight(1f).semantics{heading()},style=MaterialTheme.typography.titleMedium)
            Icon(if(open)Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,if(open)tr("Inklappen") else tr("Uitklappen"))
        }
    }
}
@Composable private fun PersonHead(person:CreditedPerson,state:PersonState,retry:()->Unit){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(16.dp),verticalAlignment=Alignment.CenterVertically){
        PersonPhoto(person,MaterialTheme.shapes.medium,MaterialTheme.typography.displaySmall,Modifier.width(120.dp).aspectRatio(2f/3f),large=true)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(person.name,Modifier.semantics{heading()},style=MaterialTheme.typography.headlineSmall)
            if(person.roles.isNotEmpty())Text(tr("In deze titel: {0}",person.roles.joinToString(" · "){jobName(it)}),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            val shelf=state.shelf
            when{
                shelf!=null->{
                    val marks=shelf.counts().map{it.substringBefore(' ')}
                    shelf.countsInWords().forEachIndexed{i,line->Row(Modifier.testTag("person-total"),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(marks[i],Modifier.clearAndSetSemantics{},style=MaterialTheme.typography.bodyMedium);Text(line,style=MaterialTheme.typography.bodyMedium)
                    }}
                    Text(tr("Iedere titel telt één keer, ook als iemand er meer voor deed. Talkshows, nieuws en titels die nog moeten uitkomen tellen niet mee."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.loading->PlaceholderText(2)
                else->{
                    Text(state.problem ?: tr("Niet beschikbaar"),style=MaterialTheme.typography.bodyMedium)
                    TextButton(onClick=retry){Text(tr("Opnieuw proberen"))}
                }
            }
        }
    }
}
@Composable private fun WorkCard(e:WorkEntry,open:()->Unit){
    val state=currentState(e.state,e.released)
    val checking=SeriesMetadata.checking.collectAsState().value==e.ref
    val bright by animateFloatAsState(if(state==Availability.AVAILABLE || state==Availability.POSSIBLE)1f else .55f,tween(300),label="work")
    Column(Modifier.fillMaxWidth().clickable(onClickLabel=tr("Details"),onClick=open).semantics(mergeDescendants=true){}.testTag("work:"+e.title.title)){
        Box{
            ExternalPoster(e.ref,e.title.title,Modifier.fillMaxWidth().aspectRatio(2f/3f).alpha(bright),path=e.title.poster.orEmpty())
            AvailabilityBadge(state,Modifier.align(Alignment.BottomStart).padding(3.dp),label=if(checking)tr("Controleren…") else availabilityLabel(state,e.released))
        }
        Text(e.title.title,Modifier.padding(top=6.dp),style=MaterialTheme.typography.labelLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(listOfNotNull(e.title.year?.toString() ?: tr("Jaar onbekend"),e.title.roles.joinToString(", "){jobName(it)}.ifBlank{null}).joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
    }
}
