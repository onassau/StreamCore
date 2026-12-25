package nl.streamcore

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SwipeSetupPage(c:DiscoveryContext,preset:List<String>){
    val context=LocalContext.current.applicationContext
    val vm=c.vm
    val store=remember(context){SwipeStore(CatalogDb.open(context),vm.engine.crypto)}
    val coroutine=rememberCoroutineScope()
    val profiles=vm.profileDirectory.profiles
    val me=profiles.first{it.context==vm.profile}
    var chosen by rememberSaveable(preset){mutableStateOf(preset)}
    var people by rememberSaveable{mutableStateOf(listOf("p:"+me.context.id))}
    var guests by rememberSaveable{mutableStateOf(emptyList<String>())}
    var guest by rememberSaveable{mutableStateOf("")}
    var filter by rememberSaveable{mutableStateOf(AvailabilityFilter.AVAILABLE)}
    var hideSeen by rememberSaveable{mutableStateOf(true)}
    var hideRated by rememberSaveable{mutableStateOf(true)}
    var maximum by rememberSaveable{mutableIntStateOf(30)}
    var random by rememberSaveable{mutableStateOf(true)}
    var age by rememberSaveable{mutableStateOf<Int?>(null)}
    var picker by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var problem by remember{mutableStateOf<String?>(null)}
    val rails=c.rails
    val selected=chosen.mapNotNull{key->rails.firstOrNull{it.key==key}}
    val participants=profiles.map{SwipeParticipant("p:"+it.context.id,it.name)}.filter{it.id in people}+guests.map{SwipeParticipant("g:"+SearchNormalizer.normalize(it),it)}
    fun start(){
        busy=true;problem=null
        coroutine.launch{
            try{
                val session=withContext(Dispatchers.IO){
                    val rows=c.index?.let{collectionRows(it,c.kind,vm.watchProgress,vm.historyEnabled)}
                    // Without a choice: everything in the current view, spread over the rails by the shuffle.
                    val sources=if(selected.isEmpty())listOf(c.index?.rows.orEmpty().distinctBy{it.presentationKey}.map{CollectionEntry(it,null)}) else selected.map{r->
                        if(r.collection==null || rows==null)r.entries else Collections.engine(context).data(vm.profile.id,listOf(r.collection)).flatMap{collectionEntries(it,rows,AvailabilityFilter.ALL)}}
                    val cache=MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto);val language=MetadataPreferences(context).language()
                    val rated=if(hideRated)store.rated(vm.profile.id,participants.map{it.id}) else emptySet()
                    val candidates=swipeCandidates(sources,c.kind.name,SwipeOptions(filter,hideSeen,hideRated,maximum,random,age),rows?.seenKeys.orEmpty(),rated,vm.engine.crypto){e->
                        e.row?.let{r->certificationAge(cache.filterEntry(MetadataFilterIdentity(r.source,r.id,r.title,c.kind.name,r.releaseDate).key(language),System.currentTimeMillis())?.record?.details?.certification)}
                    }
                    if(candidates.isEmpty())null else store.create(vm.profile.id,selected.joinToString(" + "){it.label}.ifBlank{if(c.series)"Alle series" else "Alle films"},participants,candidates)
                }
                if(session==null)problem=if(age!=null)"Geen titels waarvan de leeftijd bekend en geschikt is. Koppel eerst metadata of kies geen leeftijdsgrens." else "Geen titels voor deze keuze."
                else c.nav.replace(DiscoveryRoute.Swipe(session.id))
            }catch(e:CancellationException){throw e}catch(_:Exception){problem="De swipe kon niet worden gestart."}finally{busy=false}
        }
    }
    Column(Modifier.widthIn(max=720.dp).fillMaxSize()){
        SettingsBar("Swipe en kies",c.nav::back,c.nav::close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            KindSwitch(c.kind,c.nav::select)
            Text("Waaruit kiezen jullie?",Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                if(chosen.isEmpty())AssistChip(onClick={picker=true},label={Text(if(c.series)"Alle series" else "Alle films")})
                chosen.filter{key->rails.none{it.key==key}}.forEach{key->InputChip(true,{chosen=chosen-key},label={Text(if(c.index==null)"Laden…" else if(key.startsWith("x:"))"Collectie niet gevonden" else key.drop(2)+" · geen titels")},trailingIcon={Icon(Icons.Default.Close,"Verwijderen",Modifier.size(16.dp))})}
                selected.forEach{r->InputChip(true,{chosen=chosen-r.key},label={Text(r.label)},trailingIcon={Icon(Icons.Default.Close,"Verwijderen",Modifier.size(16.dp))})}
                AssistChip(onClick={picker=true},label={Text("Kiezen")},leadingIcon={Icon(Icons.Default.Add,null,Modifier.size(18.dp))})
            }
            Text("Wie doen er mee?",Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                profiles.forEach{p->val id="p:"+p.context.id;FilterChip(id in people,{people=if(id in people)people-id else people+id},label={Text(p.name)})}
                guests.forEach{g->InputChip(true,{guests=guests-g},label={Text(g)},trailingIcon={Icon(Icons.Default.Close,"$g verwijderen",Modifier.size(16.dp))})}
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(guest,{guest=it.take(24)},Modifier.weight(1f),label={Text("Gast toevoegen")},singleLine=true)
                val name=guest.trim()
                IconButton(enabled=SearchNormalizer.normalize(name).isNotBlank() && participants.size<12 && guests.none{SearchNormalizer.normalize(it)==SearchNormalizer.normalize(name)},onClick={guests=guests+name;guest=""}){Icon(Icons.Default.PersonAdd,"Gast toevoegen")}
            }
            if(participants.size>1)SettingsNote("Ieder swipet zelf op dit toestel, om de beurt. Pas daarna zien jullie elkaars keuzes.")
            ChoiceRow("Toon",AvailabilityFilter.entries,filter,{it.label}){filter=it}
            ChoiceRow("Aantal titels",SwipeOptions.SIZES,maximum,{it.toString()}){maximum=it}
            ChoiceRow("Geschikt voor",listOf<Int?>(null)+SwipeOptions.AGES,age,{it?.let{a->"$a jaar"} ?: "Geen grens"}){age=it}
            if(age!=null)SettingsNote("Titels zonder bekende leeftijdsclassificatie doen dan niet mee.")
            ToggleRow("Willekeurige volgorde",random){random=it}
            ToggleRow("Bekeken films weglaten",hideSeen){hideSeen=it}
            ToggleRow("Eerder beoordeelde titels weglaten",hideRated){hideRated=it}
            problem?.let{Text(it,color=MaterialTheme.colorScheme.error)}
            Button(onClick=::start,enabled=!busy && participants.isNotEmpty() && c.index!=null && selected.size==chosen.size,modifier=Modifier.fillMaxWidth().testTag("start-swipe")){Text(if(busy || c.index==null)"Even geduld…" else "Start")}
            Spacer(Modifier.height(20.dp))
        }
    }
    if(picker){
        var query by remember{mutableStateOf("")}
        AlertDialog(onDismissRequest={picker=false},title={Text("Collecties en categorieën")},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("Zoeken")},singleLine=true)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max=360.dp)){
                    val shown=rails.filter{it.entries.isNotEmpty() && it.label.contains(query,true)}
                    items(shown.size,key={shown[it].key}){i->val r=shown[i]
                        Row(Modifier.fillMaxWidth().clickable{chosen=if(r.key in chosen)chosen-r.key else chosen+r.key},verticalAlignment=Alignment.CenterVertically){
                            Checkbox(r.key in chosen,{chosen=if(r.key in chosen)chosen-r.key else chosen+r.key})
                            Column{Text(r.label,maxLines=1,overflow=TextOverflow.Ellipsis);Text((if(r.collection!=null)"Collectie" else if(r.key.startsWith("g:"))"Genre" else "Kanaal")+" · "+r.entries.size,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick={picker=false}){Text("Gereed")}})
    }
}

/** A candidate as it is now: the availability may have changed since the session started. */
private data class CandidateView(val media:Media?,val info:ExternalTitleInfo?)
@Composable private fun rememberCandidate(vm:MainModel,candidate:SwipeCandidate):CandidateView?{
    val context=LocalContext.current.applicationContext
    var view by remember(candidate){mutableStateOf<CandidateView?>(null)}
    LaunchedEffect(candidate){
        view=try{withContext(Dispatchers.IO){resolveCandidate(vm,context,candidate)}}catch(e:CancellationException){throw e}catch(_:Exception){CandidateView(null,null)}
    }
    return view
}
/** A provider number that now belongs to another title is not played under the old name. */
private suspend fun resolveCandidate(vm:MainModel,context:android.content.Context,candidate:SwipeCandidate):CandidateView{
    val engine=Collections.engine(context);val info=candidate.ref?.let{engine.title(it)}
    val row=candidate.row?.let{vm.dao.playableRow(it.source,candidate.kind,it.id)}?.takeIf{mediaIdentity(candidate.kind,it.title,it.releaseDate).let{i->vm.engine.crypto.swipeSubject(candidate.kind,i.key,i.year)}==candidate.subject || candidate.ref!=null && engine.links(candidate.ref).any{l->l.confirmed && l.row.source==it.source && l.row.id==it.id}}
        ?: candidate.ref?.let{r->engine.links(r).firstOrNull{it.confirmed}?.row}
    return CandidateView(row?.let{vm.engine.crypto.media(it)},info)
}
@Composable internal fun SwipePage(c:DiscoveryContext,id:String){
    val vm=c.vm
    val context=LocalContext.current.applicationContext
    val store=remember(context){SwipeStore(CatalogDb.open(context),vm.engine.crypto)}
    val coroutine=rememberCoroutineScope()
    var session by remember(id){mutableStateOf<SwipeSession?>(null)}
    var missing by remember(id){mutableStateOf(false)}
    var ready by rememberSaveable(id){mutableStateOf("")}
    var results by rememberSaveable(id){mutableStateOf(false)}
    LaunchedEffect(id){session=withContext(Dispatchers.IO){store.session(vm.profile.id,id)};missing=session==null}
    fun vote(participant:String,subject:String,value:Int?){
        val now=session ?: return
        session=now.copy(votes=now.votes.filterNot{it.participant==participant && it.subject==subject}+listOfNotNull(value?.let{SwipeVote(participant,subject,it)}))
        coroutine.launch(Dispatchers.IO){withContext(NonCancellable){store.vote(id,participant,subject,value)}}
    }
    Column(Modifier.widthIn(max=720.dp).fillMaxSize()){
        SettingsBar(session?.name ?: "Swipe",c.nav::back,c.nav::close){
            if(session?.votes?.isNotEmpty()==true && session?.finished==false && session?.participants?.size==1)TextButton(onClick={results=!results}){Text(if(results)"Verder" else "Klaar")}
        }
        val s=session
        if(s==null){if(missing)Empty("Niet gevonden","Deze swipe bestaat niet meer.") else LinearProgressIndicator(Modifier.fillMaxWidth());return@Column}
        val person=s.participants.firstOrNull{!s.done(it.id)}
        when{
            person==null || results->SwipeResults(c,s)
            s.participants.size>1 && ready!=person.id->Column(Modifier.fillMaxSize().padding(32.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(18.dp,Alignment.CenterVertically)){
                Icon(Icons.Default.Person,null,Modifier.size(64.dp),tint=MaterialTheme.colorScheme.primary)
                Text(person.name+" is aan de beurt",style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
                Text("${s.candidates.size} titels. De keuzes van de anderen zie je pas aan het eind.",textAlign=TextAlign.Center)
                Button(onClick={ready=person.id}){Text(if(s.rated(person.id)>0)"Verdergaan" else "Beginnen")}
            }
            else->{
                val candidate=s.next(person.id)!!
                val upcoming=s.candidates.dropWhile{it!=candidate}.drop(1).firstOrNull{s.vote(person.id,it.subject)==null}
                // Load the next card in advance; it appears without a wait.
                if(upcoming!=null)key(upcoming.subject){val next=rememberCandidate(vm,upcoming);if(next?.media==null)rememberExternalArt(upcoming.ref,large=true)}
                key(candidate.subject){SwipeCard(c,candidate,Modifier.weight(1f)){vote(person.id,candidate.subject,it)}}
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                    Text((if(s.participants.size>1)person.name+" · " else "")+"${s.rated(person.id)} van ${s.candidates.size} beoordeeld",Modifier.weight(1f),style=MaterialTheme.typography.labelMedium)
                    val last=s.votes.lastOrNull{it.participant==person.id}
                    if(last!=null)TextButton(onClick={vote(person.id,last.subject,null)}){Text("Vorige herstellen")}
                    Text(s.likes(person.id).let{if(it==1)"1 like" else "$it likes"},style=MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
@Composable private fun SwipeCard(c:DiscoveryContext,candidate:SwipeCandidate,modifier:Modifier,vote:(Int)->Unit){
    val view=rememberCandidate(c.vm,candidate)
    val visual=view?.media?.let{rememberMetadataVisual(it)}
    val offset=remember{Animatable(0f)}
    val coroutine=rememberCoroutineScope()
    var decided by remember{mutableStateOf(false)}
    val motion=motionEnabled()
    BoxWithConstraints(modifier.fillMaxWidth()){
        val width=constraints.maxWidth.toFloat()
        fun decide(value:Int){
            if(decided)return
            decided=true
            coroutine.launch{if(motion && value!=SwipeSession.SKIP)offset.animateTo(value*width*1.2f,tween(180));vote(value)}
        }
        Column(Modifier.fillMaxSize().padding(horizontal=20.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer{translationX=offset.value;rotationZ=offset.value/width*9f}.clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainer)
                .pointerInput(candidate.subject){
                    detectHorizontalDragGestures(onDragEnd={
                        if(kotlin.math.abs(offset.value)>width*.28f)decide(if(offset.value>0)SwipeSession.LIKE else SwipeSession.NOPE) else coroutine.launch{offset.animateTo(0f,spring())}
                    },onDragCancel={coroutine.launch{offset.animateTo(0f,spring())}}){change,amount->change.consume();if(!decided)coroutine.launch{offset.snapTo(offset.value+amount)}}
                }.clickable(onClickLabel="Details"){view?.media?.let{c.openMedia(it,false)} ?: candidate.ref?.let(c.openExternal)}.testTag("swipe-card")
                .semantics{customActions=listOf(CustomAccessibilityAction("Leuk"){decide(1);true},CustomAccessibilityAction("Niet leuk"){decide(-1);true},CustomAccessibilityAction("Overslaan"){decide(0);true})}){
                val media=view?.media
                // The picture of the bundle comes first; without one the list may still know it.
                val listed=media!=null && candidate.ref!=null && visual?.poster==null && media.logo.isBlank()
                if(media!=null && !listed)MetadataCardArtwork(media,c.vm.sources.find{it.id==media.source},visual,Modifier.fillMaxSize(),ContentScale.Crop)
                else if(view!=null)ExternalPoster(candidate.ref,candidate.title,Modifier.fillMaxSize(),large=true)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.45f to Color.Transparent,1f to Color.Black.copy(alpha=.94f))))
                Icon(Icons.Default.Favorite,null,Modifier.align(Alignment.CenterStart).padding(28.dp).size(72.dp).graphicsLayer{alpha=(offset.value/width*2.4f).coerceIn(0f,1f)},tint=AvailableGreen)
                Icon(Icons.Default.Close,null,Modifier.align(Alignment.CenterEnd).padding(28.dp).size(72.dp).graphicsLayer{alpha=(-offset.value/width*2.4f).coerceIn(0f,1f)},tint=MaterialTheme.colorScheme.error)
                Column(Modifier.align(Alignment.BottomStart).padding(20.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    if(view!=null)AvailabilityBadge(if(media!=null)Availability.AVAILABLE else view.info?.state?.takeIf{it!=Availability.AVAILABLE} ?: Availability.MISSING)
                    Text(candidate.title,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=Color.White,maxLines=3,overflow=TextOverflow.Ellipsis)
                    val record=visual?.record;val item=view?.info?.item
                    val runtime=record?.details?.runtime?.let{if(it>=60)"${it/60}u ${it%60}m" else "${it}m"}
                    val facts=listOfNotNull((record?.year ?: item?.year ?: media?.identity()?.year)?.toString(),(record?.details?.genres?.takeIf{it.isNotEmpty()} ?: item?.genres)?.take(2)?.joinToString(" · ")?.takeIf{it.isNotBlank()},runtime)
                    if(facts.isNotEmpty())Text(facts.joinToString(" · "),style=MaterialTheme.typography.bodyMedium,color=Color.White.copy(alpha=.86f))
                    (record?.rating ?: item?.rating)?.let{Text("★ %.1f".format(it),style=MaterialTheme.typography.titleMedium,color=Color(0xFFFFD166))}
                    (record?.overview ?: item?.overview)?.takeIf{it.isNotBlank()}?.let{Text(it,maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall,color=Color.White.copy(alpha=.8f))}
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical=14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp,Alignment.CenterHorizontally)){
                SwipeButton(Icons.Default.Close,"Niet leuk",MaterialTheme.colorScheme.error){decide(SwipeSession.NOPE)}
                SwipeButton(Icons.Default.SkipNext,"Overslaan",MaterialTheme.colorScheme.onSurfaceVariant){decide(SwipeSession.SKIP)}
                SwipeButton(Icons.Default.FavoriteBorder,"Leuk",AvailableGreen){decide(SwipeSession.LIKE)}
            }
        }
    }
}
@Composable private fun SwipeButton(icon:ImageVector,label:String,tint:Color,click:()->Unit){
    FilledTonalButton(onClick=click,modifier=Modifier.width(96.dp).height(56.dp),colors=ButtonDefaults.filledTonalButtonColors(containerColor=MaterialTheme.colorScheme.surfaceContainerHigh)){Icon(icon,label,Modifier.size(28.dp),tint=tint)}
}
@Composable private fun SwipeResults(c:DiscoveryContext,s:SwipeSession){
    val coroutine=rememberCoroutineScope()
    val group=s.participants.size>1
    val matches=s.matches();val almost=if(group)s.almost() else emptyList()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Icon(if(matches.isEmpty())Icons.Default.SentimentNeutral else Icons.Default.Favorite,null,Modifier.size(48.dp).align(Alignment.CenterHorizontally),tint=if(matches.isEmpty())MaterialTheme.colorScheme.onSurfaceVariant else AvailableGreen)
        Text(when{
            matches.isEmpty()->if(group)"Geen titel die iedereen wil" else "Geen likes"
            group->if(matches.size==1)"1 gezamenlijke match" else "${matches.size} gezamenlijke matches"
            else->if(matches.size==1)"1 like" else "${matches.size} likes"
        },Modifier.fillMaxWidth().semantics{heading()},style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
        if(matches.isNotEmpty())Button(onClick={c.openPick(matches.random(),coroutine)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Casino,null);Spacer(Modifier.width(8.dp));Text("Kies er een voor ons".takeIf{group} ?: "Kies er een voor mij")}
        matches.forEach{ResultRow(c,s,it,if(group)"${s.participants.size} van ${s.participants.size} · unaniem" else null)}
        if(almost.isNotEmpty()){
            Text("Bijna",Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium)
            almost.take(10).forEach{ResultRow(c,s,it,"${s.likesFor(it.subject)} van ${s.participants.size}, niemand tegen")}
        }
        if(group)DetailSection("Alle beoordelingen"){
            Column(Modifier.horizontalScroll(rememberScrollState())){
                Row{Spacer(Modifier.width(170.dp));s.participants.forEach{Text(it.name,Modifier.width(72.dp),style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,maxLines=1,overflow=TextOverflow.Ellipsis)}}
                s.candidates.forEach{t->Row(Modifier.heightIn(min=36.dp),verticalAlignment=Alignment.CenterVertically){
                    Text(t.title,Modifier.width(170.dp),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                    s.participants.forEach{p->Box(Modifier.width(72.dp),contentAlignment=Alignment.Center){when(s.vote(p.id,t.subject)){
                        SwipeSession.LIKE->Icon(Icons.Default.Favorite,p.name+": leuk",Modifier.size(18.dp),tint=AvailableGreen)
                        SwipeSession.NOPE->Icon(Icons.Default.Close,p.name+": niet leuk",Modifier.size(18.dp),tint=MaterialTheme.colorScheme.error)
                        else->Text("–",Modifier.semantics{contentDescription=p.name+": overgeslagen"})
                    }}}
                }}
            }
        }
        OutlinedButton(onClick={c.nav.replace(DiscoveryRoute.SwipeSetup(emptyList()))},modifier=Modifier.fillMaxWidth()){Text("Nieuwe swipe")}
        SettingsNote("Beoordelingen horen bij deze swipe en blijven op dit toestel.")
        Spacer(Modifier.height(20.dp))
    }
}
private fun DiscoveryContext.openPick(candidate:SwipeCandidate,coroutine:CoroutineScope){
    vm.entryActions.cancel()
    coroutine.launch{
        val media=withContext(Dispatchers.IO){resolveCandidate(vm,vm.getApplication(),candidate).media}
        if(media!=null)openMedia(media,false) else candidate.ref?.let(openExternal)
    }
}
@Composable private fun ResultRow(c:DiscoveryContext,s:SwipeSession,candidate:SwipeCandidate,note:String?){
    val coroutine=rememberCoroutineScope()
    val view=rememberCandidate(c.vm,candidate);val media=view?.media
    val visual=media?.let{rememberMetadataVisual(it)}
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer).clickable{c.openPick(candidate,coroutine)}.padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        if(media!=null && (candidate.ref==null || visual?.poster!=null || media.logo.isNotBlank()))MetadataCardArtwork(media,c.vm.sources.find{it.id==media.source},visual,Modifier.width(52.dp).height(78.dp),ContentScale.Crop)
        else ExternalPoster(candidate.ref,candidate.title,Modifier.width(52.dp).height(78.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Text(candidate.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
            note?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=AvailableGreen)}
            if(view!=null)AvailabilityBadge(if(media!=null)Availability.AVAILABLE else view.info?.state?.takeIf{it!=Availability.AVAILABLE} ?: Availability.MISSING,filled=false)
        }
        if(media!=null)IconButton(onClick={c.vm.play(media)}){Icon(Icons.Default.PlayArrow,candidate.title+" afspelen",tint=MaterialTheme.colorScheme.primary)}
        else Icon(Icons.Default.ChevronRight,null)
    }
}
