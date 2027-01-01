package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** While typing, after the search key, and the whole list of one kind with the views and filters of its tab. */
internal enum class SearchStep{SUGGEST,RESULTS,LIST}
/** From two letters on; one letter is a word in some scripts. */
internal fun searchable(text:String)=SearchNormalizer.normalize(text).let{it.length>=2 || it.any{c->c.code>=0x2E80}}
internal val SearchKind.label get()=when(this){
    SearchKind.CHANNEL->tr("Zenders");SearchKind.PROGRAMME->tr("Programma’s");SearchKind.MOVIE->tr("Films");SearchKind.SERIES->tr("Series");SearchKind.PERSON->tr("Acteurs en crew")
}
private fun MediaKind.searchKind()=when(this){MediaKind.TV->SearchKind.CHANNEL;MediaKind.SERIES->SearchKind.SERIES;else->SearchKind.MOVIE}
private fun SearchKind.media()=when(this){SearchKind.SERIES->MediaKind.SERIES;SearchKind.MOVIE->MediaKind.MOVIE;else->MediaKind.TV}

/** Nothing when the search does not work at all; the words themselves then still filter the list. */
private data class SearchNow(val index:SearchIndex?=null,val answer:SearchAnswer?=null,val failed:Boolean=false)
@Composable private fun rememberSearch(vm:MainModel,query:String,tab:SearchKind):SearchNow{
    val sources=vm.sources.filter{it.enabled}
    var index by remember(sources){mutableStateOf<SearchIndex?>(null)}
    var failed by remember(sources){mutableStateOf(false)}
    var answer by remember(sources,tab){mutableStateOf<SearchAnswer?>(null)}
    LaunchedEffect(sources){try{vm.search.index(sources).collect{index=it}}catch(e:CancellationException){throw e}catch(_:Exception){failed=index==null}}
    // The answer to the last words stays until the next one is there, so nothing blinks while somebody types.
    LaunchedEffect(index,query,tab){
        val from=index ?: return@LaunchedEffect
        try{answer=vm.search.answer(from,query,tab,sources.map{it.id})}catch(e:CancellationException){throw e}catch(_:Exception){failed=answer==null}
    }
    return SearchNow(index,answer,failed)
}
/** Somebody is in the field: what can be found is ready before the second letter. */
@Composable internal fun WarmSearch(vm:MainModel){
    val sources=vm.sources.filter{it.enabled}
    LaunchedEffect(sources){try{vm.search.index(sources).collect{}}catch(e:CancellationException){throw e}catch(_:Exception){}}
}

/** What opens from a hit, over the page. */
private class SearchOpened{
    var media by mutableStateOf<Media?>(null)
    var person by mutableStateOf<CreditedPerson?>(null)
    /** Somebody of whom only the name is known: the titles of the catalog with them. */
    var works by mutableStateOf<SearchPerson?>(null)
    var programme by mutableStateOf<Pair<Media,VisibleProgramme>?>(null)
    var people by mutableStateOf(false)
    val any get()=media!=null || person!=null || works!=null || programme!=null || people
}

/** Lies over the page of the tab, which stays as it was. [place]: where the results were left, for who comes back from a list. [whole]: the whole list of this kind, in this tab. */
@Composable internal fun SearchOver(vm:MainModel,query:String,kind:MediaKind,step:SearchStep,active:Boolean,place:LazyListState,submit:()->Unit,whole:(SearchKind)->Unit){
    val tab=kind.searchKind()
    val now=rememberSearch(vm,query,tab)
    val opened=remember{SearchOpened()}
    val coroutine=rememberCoroutineScope()
    val keyboard=LocalSoftwareKeyboardController.current
    val known=remember{RailCards()}
    fun open(hit:SearchHit){keyboard?.hide();vm.entryActions.cancel();coroutine.launch{try{when(hit){
        is SearchHit.Title->vm.railMedia(hit.row,hit.kind.media())?.let{if(hit.kind==SearchKind.CHANNEL)vm.play(it) else opened.media=it}
        is SearchHit.Person->now.index?.let{index->vm.search.person(index,hit.person).let{if(it.id!=null)opened.person=it else opened.works=hit.person}}
        is SearchHit.Programme->withContext(Dispatchers.IO){vm.dao.shownRow(hit.found.programme.source,"TV",hit.found.channelId)?.let(vm.engine.crypto::media)}?.let{opened.programme=it to hit.found.programme}
    }}catch(e:CancellationException){throw e}catch(_:Exception){/* The title is gone; the next index leaves it out. */}}}
    fun all(group:SearchKind){when{
        group==SearchKind.PERSON->{keyboard?.hide();opened.people=true}
        group==tab || group==SearchKind.PROGRAMME->whole(group)
        else->vm.searchTitle(query.trim(),kind=group.media())
    }}
    Surface(Modifier.fillMaxSize().testTag("search-over"),color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onBackground){
        CompositionLocalProvider(LocalSearchIndex provides now.index){OnScreenPosters(vm,active && !opened.any){
            val answer=now.answer
            when{
                now.failed->Column(Modifier.padding(16.dp)){Text(tr("Zoeken lukt nu niet."));TextButton(onClick={whole(tab)}){Text(tr("Doorzoek {0}",tab.label))}}
                answer==null->SearchPlaceholder()
                answer.groups.isEmpty()->Empty(tr("Geen resultaten"),tr("Er is geen film, serie, acteur of maker met deze naam in je catalogus. Mensen zijn te vinden zodra een titel met hen is herkend."))
                step==SearchStep.SUGGEST->Suggestions(vm,answer,known,::open,::all,submit)
                else->Results(vm,answer,known,place,::open,::all,{opened.media=it})
            }
        }}
    }
    val language=Collections.language(LocalContext.current.applicationContext)
    opened.people.takeIf{it}?.let{now.index?.let{index->PeopleFound(vm,index,query,::open){opened.people=false}}}
    opened.works?.let{p->now.index?.let{WorksFound(vm,it,p,known,{m->opened.media=m}){opened.works=null}}}
    opened.person?.let{PersonDialog(it,vm,language,0){opened.person=null}}
    opened.programme?.let{(channel,p)->
        val minute by rememberMinute()
        GuideProgrammePage(channel,p,vm,minute,{opened.programme=channel to it}){opened.programme=null}
    }
    opened.media?.let{MediaDetailsDialog(it,vm){opened.media=null}}
}

private const val SUGGESTIONS=3
private const val ROWS=5
/** The same film twice, because its versions were not recognised yet, is one suggestion. */
internal fun suggestions(hits:List<SearchHit>,count:Int=SUGGESTIONS)=hits.distinctBy{if(it is SearchHit.Title)SearchNormalizer.normalize(it.name)+":"+it.year else it.id}.take(count)

@Composable private fun Suggestions(vm:MainModel,answer:SearchAnswer,known:RailCards,open:(SearchHit)->Unit,all:(SearchKind)->Unit,submit:()->Unit){
    val list=rememberLazyListState()
    LaunchedEffect(answer.query){list.scrollToItem(0)}
    LazyColumn(Modifier.fillMaxSize().imePadding().testTag("search-suggestions"),list,contentPadding=PaddingValues(bottom=24.dp)){
        for(group in answer.groups){
            item(key="head:"+group.kind,contentType="head"){GroupHead(group,quietly()){all(group.kind)}}
            hits(vm,suggestions(group.hits),answer.query,known,open)
        }
        item(key="all",contentType="all"){TextButton(onClick=submit,modifier=quietly().padding(horizontal=8.dp)){Icon(Icons.Default.Search,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Toon alle resultaten"))}}
    }
}
private fun LazyListScope.hits(vm:MainModel,hits:List<SearchHit>,query:String,known:RailCards,open:(SearchHit)->Unit){
    items(hits,key={it.id},contentType={it::class}){hit->HitRow(vm,hit,query,known,quietly()){open(hit)}}
}
@Composable private fun GroupHead(group:SearchGroup,modifier:Modifier,open:()->Unit){
    Row(modifier.fillMaxWidth().clickable(onClickLabel=tr("Alles tonen"),onClick=open).padding(start=16.dp,end=8.dp).heightIn(min=48.dp).testTag("search-group:"+group.kind),verticalAlignment=Alignment.CenterVertically){
        Text(group.kind.label,Modifier.weight(1f).semantics{heading()},style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(tr("Alle {0}",group.total),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
        Icon(Icons.Default.ChevronRight,null,tint=MaterialTheme.colorScheme.primary)
    }
}
@Composable private fun found(name:String,query:String)=remember(name,query){buildAnnotatedString{append(name);foundLetters(name,query).forEach{addStyle(SpanStyle(fontWeight=FontWeight.Bold),it.first,it.last+1)}}}
private val PICTURE=44.dp
@Composable private fun HitRow(vm:MainModel,hit:SearchHit,query:String,known:RailCards,modifier:Modifier,open:()->Unit){
    Row(modifier.fillMaxWidth().clickable(onClick=open).padding(horizontal=16.dp,vertical=6.dp).testTag(hit.id),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        when(hit){
            is SearchHit.Title->TitleHit(vm,hit,query,known)
            is SearchHit.Person->{
                val person=rememberFound(vm,hit.person)
                PersonPhoto(person ?: CreditedPerson("",null,hit.person.name,null,emptyList()),CircleShape,MaterialTheme.typography.titleSmall,Modifier.size(PICTURE))
                HitText(hit.person.name,personLine(hit,person),query)
            }
            is SearchHit.Programme->{
                Icon(Icons.Default.Schedule,null,Modifier.size(PICTURE).padding(8.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                val p=hit.found.programme
                val day=Instant.ofEpochMilli(p.start).atZone(ZoneId.systemDefault()).toLocalDate()
                HitText(stripMediaTitleTags(p.title),stripMediaTitleTags(hit.found.channelTitle)+" · "+guideDayLabel(day,LocalDate.now())+" "+guideTime(p.start),query)
            }
        }
    }
}
@Composable private fun RowScope.HitText(name:String,line:String,query:String){
    Column(Modifier.weight(1f)){
        Text(found(name,query),style=MaterialTheme.typography.bodyLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
        // Always there, so a row does not move when its line arrives.
        Text(line,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
@Composable private fun RowScope.TitleHit(vm:MainModel,hit:SearchHit.Title,query:String,known:RailCards){
    val (media,_)=rememberRailMedia(hit.row,hit.kind.media(),vm,known)
    val channel=hit.kind==SearchKind.CHANNEL
    val place=if(channel)Modifier.size(PICTURE) else Modifier.width(PICTURE).height(PICTURE*3/2)
    if(media==null){
        Surface(place,shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceVariant){if(channel)Icon(Icons.Default.LiveTv,null,Modifier.padding(8.dp))}
        HitText(hit.name,hit.year?.toString().orEmpty(),query);return
    }
    val visual=rememberMetadataVisual(media);val text=rememberMetadataCardText(media,visual?.record)
    MetadataCardArtwork(media,vm.sources.find{it.id==media.source},visual,place)
    HitText(if(channel)hit.name else text.title,if(channel)media.group else listOfNotNull(text.detail.takeIf{it.isNotBlank()},
        hit.also?.takeIf{!saysItself(text.title,query)}?.let{tr("Ook: {0}",it)}).joinToString(" · "),query)
}
/** The title on the card already shows what was typed, so another name of it explains nothing. */
internal fun saysItself(title:String,query:String):Boolean{
    val name=SearchNormalizer.normalize(title).replace(" ","")
    return SearchNormalizer.terms(query).let{terms->terms.all{it in name} || terms.joinToString("") in name}
}
/** Photo and number of somebody who is on screen; read from what is stored, never asked for. */
@Composable private fun rememberFound(vm:MainModel,person:SearchPerson):CreditedPerson?{
    val index=LocalSearchIndex.current
    var known by remember(person){mutableStateOf<CreditedPerson?>(null)}
    LaunchedEffect(person,index){
        val found=try{index?.let{vm.search.person(it,person)}}catch(e:CancellationException){throw e}catch(_:Exception){null}
        if(found!=null)known=found
    }
    return known
}
private val LocalSearchIndex=staticCompositionLocalOf<SearchIndex?>{null}
private fun works(hit:SearchHit.Person)=listOfNotNull(hit.films.takeIf{it>0}?.let{if(it==1)tr("1 film") else tr("{0} films",it)},hit.series.takeIf{it>0}?.let{if(it==1)tr("1 serie") else tr("{0} series",it)}).joinToString(", ")
private fun personLine(hit:SearchHit.Person,known:CreditedPerson?):String{
    val jobs=listOfNotNull(tr("Acteur").takeIf{hit.person.acts},(known?.roles.orEmpty().firstOrNull{jobName(it)!=it || it in CREW_JOBS}?.let(::jobName) ?: tr("Maker").takeIf{hit.person.makes} ?: tr("Crew").takeIf{hit.person.crew}))
    return listOf(jobs.joinToString(", "),works(hit)).filter{it.isNotBlank()}.joinToString(" · ")
}
private val CREW_JOBS=setOf("Director","Creator","Writer","Producer")

@Composable private fun Results(vm:MainModel,answer:SearchAnswer,known:RailCards,place:LazyListState,open:(SearchHit)->Unit,all:(SearchKind)->Unit,details:(Media)->Unit){
    LazyColumn(Modifier.fillMaxSize().testTag("search-results"),place,contentPadding=PaddingValues(bottom=24.dp)){
        for(group in answer.groups){
            item(key="head:"+group.kind,contentType="head"){GroupHead(group,quietly()){all(group.kind)}}
            when(group.kind){
                SearchKind.CHANNEL,SearchKind.PROGRAMME->hits(vm,suggestions(group.hits,ROWS),answer.query,known,open)
                SearchKind.PERSON->item(key="row:"+group.kind,contentType="people"){
                    LazyRow(quietly(),horizontalArrangement=Arrangement.spacedBy(4.dp),contentPadding=PaddingValues(horizontal=12.dp)){
                        items(group.hits,key={it.id}){hit->PersonHit(vm,hit as SearchHit.Person,quietly().width(112.dp)){open(hit)}}
                    }
                }
                else->item(key="row:"+group.kind,contentType="posters"){
                    LazyRow(quietly().padding(bottom=14.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(horizontal=16.dp)){
                        items(group.hits,key={it.id}){hit->Box(quietly().width(124.dp)){CatalogRowCard((hit as SearchHit.Title).row,hit.kind.media(),vm,null,known,{m,_->details(m)},compare=true)}}
                        if(group.total>group.hits.size)item(key="more"){Box(Modifier.width(124.dp)){MoreCard(group.total-group.hits.size){all(group.kind)}}}
                    }
                }
            }
        }
    }
}
@Composable private fun PersonHit(vm:MainModel,hit:SearchHit.Person,modifier:Modifier,open:()->Unit){
    val person=rememberFound(vm,hit.person)
    Column(modifier.clickable(onClick=open).semantics(mergeDescendants=true){}.testTag(hit.id).padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally){
        PersonPhoto(person ?: CreditedPerson("",null,hit.person.name,null,emptyList()),CircleShape,MaterialTheme.typography.titleLarge,Modifier.size(76.dp))
        Text(hit.person.name,Modifier.padding(top=6.dp),style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center,minLines=2,maxLines=2,overflow=TextOverflow.Ellipsis)
        Text(works(hit),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,textAlign=TextAlign.Center,maxLines=2,minLines=2,overflow=TextOverflow.Ellipsis)
    }
}
private const val ALL_PEOPLE=600
/** Everybody with this name; the best known first. */
@Composable private fun PeopleFound(vm:MainModel,index:SearchIndex,query:String,open:(SearchHit)->Unit,close:()->Unit){
    var people by remember{mutableStateOf<List<SearchHit.Person>?>(null)}
    LaunchedEffect(index,query){
        people=withContext(Dispatchers.Default){index.answer(query,SearchKind.PERSON,limit=ALL_PEOPLE).groups.find{it.kind==SearchKind.PERSON}?.hits.orEmpty().filterIsInstance<SearchHit.Person>()}
    }
    SearchPage(vm,SearchKind.PERSON.label+" · "+query.trim(),close){
        CompositionLocalProvider(LocalSearchIndex provides index){
            LazyVerticalGrid(GridCells.Adaptive(104.dp),Modifier.fillMaxSize().testTag("search-people"),contentPadding=PaddingValues(12.dp)){
                items(people.orEmpty(),key={it.id}){hit->PersonHit(vm,hit,quietly()){open(hit)}}
            }
        }
    }
}
/** An older add-on stored only the name of somebody. What the catalog has of them is known all the same. */
@Composable private fun WorksFound(vm:MainModel,index:SearchIndex,person:SearchPerson,known:RailCards,open:(Media)->Unit,close:()->Unit){
    SearchPage(vm,person.name,close){
        LazyVerticalGrid(GridCells.Adaptive(104.dp),Modifier.fillMaxSize().testTag("search-works"),contentPadding=PaddingValues(16.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            items(index.titlesOf(person).sortedByDescending{it.votes},key={it.kind.name+":"+it.row.source+":"+it.row.id}){t->Box(quietly()){CatalogRowCard(t.row,t.kind.media(),vm,null,known,{m,_->open(m)},compare=true)}}
        }
    }
}
@Composable private fun SearchPage(vm:MainModel,title:String,close:()->Unit,content:@Composable ()->Unit){
    BackScreenChrome()
    FullScreenDialog(close){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onBackground){
            WithProcessBar(vm,Modifier.safeDrawingPadding()){Column(Modifier.fillMaxSize()){SettingsBar(title,close,close);Box(Modifier.weight(1f)){OnScreenPosters(vm,true,content)}}}
        }
    }
}
@Composable private fun SearchPlaceholder(){
    Column(Modifier.fillMaxWidth().clearAndSetSemantics{contentDescription=tr("Zoeken…")}.padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        PlaceholderBar(.3f,16.dp)
        repeat(3){Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
            Surface(Modifier.width(PICTURE).height(PICTURE*3/2),shape=MaterialTheme.shapes.small,color=placeholderFill()){}
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)){PlaceholderBar(.7f);PlaceholderBar(.4f,10.dp)}
        }}
    }
}
