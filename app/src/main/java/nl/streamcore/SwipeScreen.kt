package nl.streamcore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    val options=remember{SwipePreferences(context,vm.profile).options()}
    var picker by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var problem by remember{mutableStateOf<String?>(null)}
    // Devices of the household that swipe along, each on its own screen; one person per device.
    val access by LiveSwipe.access.collectAsState()
    var devices by remember{mutableStateOf(emptyList<SyncDevice>())}
    var joining by rememberSaveable{mutableStateOf(emptyList<String>())}
    // With the demo provider switched on, its simulated household members can join too.
    val demo=vm.sources.any{it.enabled && DemoProvider.matches(it)}
    LaunchedEffect(access,demo){
        val shown=if(demo)withContext(Dispatchers.IO){DemoProvider.companions}.map{SyncDevice(it.id,PeerSyncState.IDLE,0L,it.label+" (demo)")} else emptyList()
        devices=shown;if(access==LiveAccess.READY)devices=KnowledgeSync.devices(context).devices+shown
    }
    val invited=devices.filter{it.id in joining};val live=invited.isNotEmpty()
    val rails=c.rails
    val selected=chosen.mapNotNull{key->rails.firstOrNull{it.key==key}}
    val participants=profiles.map{SwipeParticipant("p:"+it.context.id,it.name)}.filter{it.id in people}+guests.map{SwipeParticipant("g:"+SearchNormalizer.normalize(it),it)}
    val none=if(options.maxAge!=null)tr("Geen titels waarvan de leeftijd bekend en geschikt is. Koppel eerst metadata of haal de leeftijdsgrens weg bij de instellingen.") else tr("Geen titels voor deze keuze.")
    fun start(){
        busy=true;problem=null
        coroutine.launch{
            try{
                suspend fun pile(options:SwipeOptions,raters:List<String>):List<SwipeCandidate>{
                    val rows=c.index?.let{collectionRows(it,c.kind,vm.watchProgress,vm.historyEnabled)}
                    // Without a choice: everything in the current view, spread over the rails by the shuffle.
                    val sources=if(selected.isEmpty())listOf(c.index?.rows.orEmpty().distinctBy{it.presentationKey}.map{CollectionEntry(it,null)}) else selected.map{r->
                        if(r.collection==null || rows==null)r.entries else Collections.engine(context).data(vm.profile.id,listOf(r.collection)).flatMap{collectionEntries(it,rows,AvailabilityFilter.ALL)}}
                    val cache=MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto);val language=MetadataPreferences(context).language()
                    val rated=if(options.hideRated)store.rated(vm.profile.id,raters,options.returnMonths) else emptySet()
                    return swipeCandidates(sources,c.kind.name,options,rows?.seenKeys.orEmpty(),rated,vm.engine.crypto){e->
                        e.row?.let{r->certificationAge(cache.known(MetadataFilterIdentity(r.source,r.id,r.title,c.kind.name,r.releaseDate).key(language))?.certification)}
                    }
                }
                val name=selected.joinToString(" + "){it.label}.ifBlank{if(c.series)tr("Alle series") else tr("Alle films")}
                if(live){
                    // More than fits in the pile: only what everybody can play remains.
                    val made=withContext(Dispatchers.IO){
                        val pool=pile(options.copy(filter=AvailabilityFilter.AVAILABLE,maximum=LiveSwipeWire.MAX_POOL),listOf("p:"+vm.profile.id)+invited.map{"d:"+it.id})
                        val bundles=c.index?.rows.orEmpty().groupBy({it.presentationKey},{PhysicalCatalogKey(it.source,it.id)});val keys=HashMap<PhysicalCatalogKey,String>();bundles.forEach{(k,v)->v.forEach{keys[it]=k}}
                        if(pool.isEmpty())null else pool to LiveCatalog.open(context).offer(c.kind.name,pool.map{p->p.row?.let{r->(listOf(r)+bundles[keys[r]].orEmpty()).distinct()}.orEmpty()})
                    }
                    if(made==null)problem=none
                    else if(made.second.codes.isEmpty())problem=tr("Samen swipen werkt alleen met titels van een provider met een webadres.")
                    else{LiveSwipe.engine(context).host(name,c.series,made.first,made.second,options.maximum,invited.map{it.id to it.label});c.nav.replace(DiscoveryRoute.Live)}
                    return@launch
                }
                val session=withContext(Dispatchers.IO){pile(options,participants.map{it.id}).takeIf{it.isNotEmpty()}?.let{store.create(vm.profile.id,name,participants,it)}}
                if(session==null)problem=none
                else c.nav.replace(DiscoveryRoute.Swipe(session.id))
            }catch(e:CancellationException){throw e}catch(_:Exception){problem=tr("De swipe kon niet worden gestart.")}finally{busy=false}
        }
    }
    Column(Modifier.widthIn(max=720.dp).fillMaxSize()){
        SettingsBar(tr("Swipe en kies"),c.nav::back,c.nav::close){SwipeSettingsButton(c)}
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            KindSwitch(c.kind,c.nav::select)
            Text(tr("Waaruit kiezen jullie?"),Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                if(chosen.isEmpty())AssistChip(onClick={picker=true},label={Text(if(c.series)tr("Alle series") else tr("Alle films"))})
                chosen.filter{key->rails.none{it.key==key}}.forEach{key->InputChip(true,{chosen=chosen-key},label={Text(if(c.index==null)tr("Laden…") else if(key.startsWith("x:"))tr("Collectie niet gevonden") else key.drop(2)+tr(" · geen titels"))},trailingIcon={Icon(Icons.Default.Close,tr("Verwijderen"),Modifier.size(16.dp))})}
                selected.forEach{r->InputChip(true,{chosen=chosen-r.key},label={Text(r.label)},trailingIcon={Icon(Icons.Default.Close,tr("Verwijderen"),Modifier.size(16.dp))})}
                AssistChip(onClick={picker=true},label={Text(tr("Kiezen"))},leadingIcon={Icon(Icons.Default.Add,null,Modifier.size(18.dp))})
            }
            Text(tr("Wie doen er mee?"),Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium)
            if(devices.isNotEmpty())FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                devices.forEach{d->FilterChip(d.id in joining,{joining=if(d.id in joining)joining-d.id else joining+d.id},label={Text(d.label)},leadingIcon={Icon(Icons.Default.PhoneAndroid,null,Modifier.size(18.dp))},
                    enabled=d.id in joining || invited.size<LiveSwipeWire.MAX_PEOPLE-1,modifier=Modifier.testTag("live-device"))}
            }
            else if(vm.ownsDevice && (access==LiveAccess.CONSENT || access==LiveAccess.UPDATE))AssistChip(onClick={c.openSettings(SettingsPageId.ADDON_DEVICES)},leadingIcon={Icon(Icons.Default.PhoneAndroid,null,Modifier.size(18.dp))},
                label={Text(if(access==LiveAccess.CONSENT)tr("Op eigen toestellen: toegang bevestigen") else tr("Op eigen toestellen: Synced Devices bijwerken"))})
            if(!live)FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                profiles.forEach{p->val id="p:"+p.context.id;FilterChip(id in people,{people=if(id in people)people-id else people+id},label={Text(p.name)})}
                guests.forEach{g->InputChip(true,{guests=guests-g},label={Text(g)},trailingIcon={Icon(Icons.Default.Close,tr("{0} verwijderen",g),Modifier.size(16.dp))})}
            }
            if(!live)Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(guest,{guest=it.take(24)},Modifier.weight(1f),label={Text(tr("Gast toevoegen"))},singleLine=true)
                val name=guest.trim()
                IconButton(enabled=SearchNormalizer.normalize(name).isNotBlank() && participants.size<12 && guests.none{SearchNormalizer.normalize(it)==SearchNormalizer.normalize(name)},onClick={guests=guests+name;guest=""}){Icon(Icons.Default.PersonAdd,tr("Gast toevoegen"))}
            }
            if(live)SettingsNote(tr("Jij en {0} swipen tegelijk, ieder op een eigen toestel. De stapel bevat alleen titels die jullie allemaal kunnen afspelen.",invited.joinToString(tr(" en ")){it.label}))
            else if(participants.size>1)SettingsNote(tr("Ieder swipet zelf op dit toestel, om de beurt. Pas daarna zien jullie elkaars keuzes."))
            problem?.let{Text(it,color=MaterialTheme.colorScheme.error)}
            Button(onClick=::start,enabled=!busy && (live || participants.isNotEmpty()) && c.index!=null && selected.size==chosen.size,modifier=Modifier.fillMaxWidth().testTag("start-swipe")){Text(if(busy || c.index==null)tr("Even geduld…") else if(live)tr("Uitnodigen") else tr("Start"))}
            Text(options.summary(),Modifier.fillMaxWidth(),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,textAlign=TextAlign.Center)
            Spacer(Modifier.height(20.dp))
        }
    }
    if(picker){
        var query by remember{mutableStateOf("")}
        AlertDialog(onDismissRequest={picker=false},title={Text(tr("Collecties en categorieën"))},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text(tr("Zoeken"))},singleLine=true)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max=360.dp)){
                    val shown=rails.filter{it.entries.isNotEmpty() && it.label.contains(query,true)}
                    items(shown.size,key={shown[it].key}){i->val r=shown[i]
                        Row(Modifier.fillMaxWidth().clickable{chosen=if(r.key in chosen)chosen-r.key else chosen+r.key},verticalAlignment=Alignment.CenterVertically){
                            Checkbox(r.key in chosen,{chosen=if(r.key in chosen)chosen-r.key else chosen+r.key})
                            Column{Text(r.label,maxLines=1,overflow=TextOverflow.Ellipsis);Text((if(r.collection!=null)tr("Collectie") else if(r.key.startsWith("g:"))tr("Genre") else tr("Kanaal"))+" · "+r.entries.size,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                        }
                    }
                }
            }
        },confirmButton={TextButton(onClick={picker=false}){Text(tr("Gereed"))}})
    }
}

/** A candidate as it is now: the availability may have changed since the session started. */
internal data class CandidateView(val media:Media?,val info:ExternalTitleInfo?)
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
    val prefs=remember(context){SwipePreferences(context,vm.profile)}
    val engine=remember(context){LiveSwipe.engine(context)};val room by engine.state.collectAsState()
    LaunchedEffect(id){
        if(engine.state.value.session?.id==id)return@LaunchedEffect
        session=withContext(Dispatchers.IO){store.session(vm.profile.id,id)};missing=session==null
        session?.takeIf{it.live!=null && !it.finished}?.let(engine::resume)
    }
    // The room has done its work once everybody has seen the result.
    DisposableEffect(id){onDispose{engine.state.value.session?.takeIf{it.id==id && it.finished}?.let{engine.leave()}}}
    val shared=room.session?.takeIf{it.id==id}?.also{SideEffect{session=it}}
    fun vote(participant:String,subject:String,value:Int?){
        val now=session ?: return
        session=now.copy(votes=now.votes.filterNot{it.participant==participant && it.subject==subject}+listOfNotNull(value?.let{SwipeVote(participant,subject,it)}))
        coroutine.launch(Dispatchers.IO){withContext(NonCancellable){store.vote(id,participant,subject,value)}}
    }
    Column(Modifier.widthIn(max=720.dp).fillMaxSize()){
        SettingsBar(if(shared!=null && !shared.finished)tr("Samen") else (shared ?: session)?.name ?: tr("Swipe"),c.nav::back,c.nav::close){
            if(shared!=null && !shared.finished)TextButton(onClick={engine.leave();c.nav.back()}){Text(tr("Stoppen"))}
            else if(session?.votes?.isNotEmpty()==true && session?.finished==false && session?.participants?.size==1)TextButton(onClick={results=!results}){Text(if(results)tr("Verder") else tr("Klaar"))}
            SwipeSettingsButton(c)
        }
        val s=shared ?: session
        if(s==null){if(missing)Empty(tr("Niet gevonden"),tr("Deze swipe bestaat niet meer.")) else LinearProgressIndicator(Modifier.fillMaxWidth());return@Column}
        if(s.live!=null){
            val me=s.participants[s.live.me];val send=remember(engine){{subject:String,value:Int?->engine.vote(subject,value)}}
            LiveStrip(s,room.online,room.ended && shared!=null)
            Box(Modifier.weight(1f)){
                // Without the room, for example in the list of earlier swipes, there is nothing left to wait for.
                if(s.done(me.id) || shared==null)SwipeResults(c,s,!s.finished) else{
                    Column(Modifier.fillMaxSize()){SwipeStage(c,s,me,prefs,send)}
                    LiveMatch(s,Modifier.align(Alignment.TopCenter).padding(top=64.dp))
                }
            }
            return@Column
        }
        val person=s.participants.firstOrNull{!s.done(it.id)}
        when{
            person==null || results->SwipeResults(c,s)
            s.participants.size>1 && ready!=person.id->Column(Modifier.fillMaxSize().padding(32.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(18.dp,Alignment.CenterVertically)){
                Icon(Icons.Default.Person,null,Modifier.size(64.dp),tint=MaterialTheme.colorScheme.primary)
                Text(person.name+tr(" is aan de beurt"),style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
                Text(tr("{0} titels. De keuzes van de anderen zie je pas aan het eind.",s.candidates.size),textAlign=TextAlign.Center)
                Button(onClick={ready=person.id}){Text(if(s.rated(person.id)>0)tr("Verdergaan") else tr("Beginnen"))}
            }
            else->{
                SwipeStage(c,s,person,prefs){subject,value->vote(person.id,subject,value)}
            }
        }
    }
}
/** The pile of one person with its progress; everything here answers from memory first. */
@Composable private fun ColumnScope.SwipeStage(c:DiscoveryContext,s:SwipeSession,person:SwipeParticipant,prefs:SwipePreferences,vote:(String,Int?)->Unit){
    val vm=c.vm
    val context=LocalContext.current.applicationContext
    // Choices of the others arrive while a card is moving; only the own ones change the pile.
    val own=s.votes.filter{it.participant==person.id}
    val window=remember(s.id,own){s.candidates.filter{s.vote(person.id,it.subject)==null}.take(4)}
    val top=window.firstOrNull() ?: return
    val views=remember(s.id){mutableStateMapOf<String,CandidateView>()}
    // Known before they are needed; one block of titles at a time keeps running lookups alive while swiping.
    val block=s.candidates.indexOf(top)/4*4
    LaunchedEffect(s.id,block){
        for(card in s.candidates.drop(block).take(12))if(card.subject !in views)
            views[card.subject]=try{withContext(Dispatchers.IO){resolveCandidate(vm,context,card)}}catch(e:CancellationException){throw e}catch(_:Exception){CandidateView(null,null)}
    }
    LaunchedEffect(top.subject){for(card in window)if(card.subject !in views)
        views[card.subject]=try{withContext(Dispatchers.IO){resolveCandidate(vm,context,card)}}catch(e:CancellationException){throw e}catch(_:Exception){CandidateView(null,null)}}
    VisibleCardEnrichment(active=!c.covered && !vm.busy && !vm.importing,media=null,projection=null,grid=rememberLazyGridState(),
        sources=vm.sources.filter{it.enabled}.map{it.id},railCandidates={s.candidates.drop(block).take(8).mapNotNull{views[it.subject]?.media}})
    val trailers=remember(s.id){SwipeTrailers(context,vm.profile,prefs.sound())}
    DisposableEffect(trailers){onDispose{trailers.close()}}
    var autoplay by remember{mutableStateOf(prefs.autoplay())}
    val resumed=LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    val playing=autoplay && resumed && !c.covered
    val view=views[top.subject]
    val record by rememberUpdatedState(view?.media?.let{rememberMetadataVisual(it)}?.record)
    LaunchedEffect(top.subject){trailers.clear()}
    LaunchedEffect(top.subject,playing,view!=null){
        trailers.playing(playing)
        if(!playing || view==null || trailers.loaded==top.subject)return@LaunchedEffect
        // Only a card that stays gets a trailer; the picture and the text never wait for it.
        delay(700)
        try{
            trailers.play(vm,top,view,record)
            window.getOrNull(1)?.let{next->views[next.subject]?.let{delay(1500);trailers.prepare(next,it,null)}}
        }catch(e:TimeoutCancellationException){}catch(e:CancellationException){throw e}catch(_:Exception){}
    }
    LinearProgressIndicator(progress={s.rated(person.id)/s.candidates.size.toFloat()},modifier=Modifier.fillMaxWidth().padding(horizontal=20.dp).height(3.dp),drawStopIndicator={},gapSize=0.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Text((if(s.participants.size>1 && s.live==null)person.name+" · " else "")+tr("{0} van {1}",s.rated(person.id)+1,s.candidates.size),Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
        if(autoplay && trailers.unavailable)TextButton(onClick={c.openSettings(SettingsPageId.TRAILERS)}){Text(tr("Trailerbron kiezen"))}
        else Text(tr("Trailers"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        TrailerSlider(autoplay){autoplay=it;prefs.autoplay(it)}
    }
    SwipeDeck(c,window,views,trailers,Modifier.weight(1f)){card,value->vote(card.subject,value)}
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically){
        val last=own.lastOrNull()
        if(last!=null)TextButton(onClick={vote(last.subject,null)}){Icon(Icons.Default.Undo,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(tr("Vorige herstellen"))}
        Spacer(Modifier.weight(1f))
        Text(s.likes(person.id).let{if(it==1)"1 like" else "$it likes"},style=MaterialTheme.typography.labelLarge)
    }
}
@Composable internal fun SwipeSettingsButton(c:DiscoveryContext){IconButton(onClick={c.openSettings(SettingsPageId.SWIPE)},modifier=Modifier.testTag("swipe-settings")){Icon(Icons.Default.Settings,tr("Swipe-instellingen"))}}
@Composable private fun SwipeResults(c:DiscoveryContext,s:SwipeSession,open:Boolean=false){
    val coroutine=rememberCoroutineScope()
    val group=s.participants.size>1
    val matches=s.matches();val almost=if(group && !open)s.almost() else emptyList()
    OnScreenPosters(c.vm,!c.covered){Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Icon(if(matches.isEmpty())Icons.Default.SentimentNeutral else Icons.Default.Favorite,null,Modifier.size(48.dp).align(Alignment.CenterHorizontally),tint=if(matches.isEmpty())MaterialTheme.colorScheme.onSurfaceVariant else AvailableGreen)
        Text(when{
            open && matches.isEmpty()->tr("Nog geen match")
            matches.isEmpty()->if(group)tr("Geen titel die iedereen wil") else tr("Geen likes")
            group->if(matches.size==1)tr("1 gezamenlijke match") else tr("{0} gezamenlijke matches",matches.size)
            else->if(matches.size==1)"1 like" else "${matches.size} likes"
        },Modifier.fillMaxWidth().semantics{heading()},style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
        if(open)Text(tr("Nog bezig: ")+s.participants.filter{!s.done(it.id)}.joinToString(tr(" en ")){it.name}+tr(". Nieuwe matches verschijnen hier vanzelf."),Modifier.fillMaxWidth(),textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(matches.isNotEmpty())Button(onClick={c.openPick(matches.random(),coroutine)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Casino,null);Spacer(Modifier.width(8.dp));Text(tr("Kies er een voor ons").takeIf{group} ?: tr("Kies er een voor mij"))}
        matches.forEach{ResultRow(c,s,it,if(group)tr("{0} van {1} · unaniem",s.participants.size,s.participants.size) else null)}
        if(almost.isNotEmpty()){
            Text(tr("Bijna"),Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium)
            almost.take(10).forEach{ResultRow(c,s,it,tr("{0} van {1}, niemand tegen",s.likesFor(it.subject),s.participants.size))}
        }
        if(group && !open)DetailSection(tr("Alle beoordelingen")){
            Column(Modifier.horizontalScroll(rememberScrollState())){
                Row{Spacer(Modifier.width(170.dp));s.participants.forEach{Text(it.name,Modifier.width(72.dp),style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,maxLines=1,overflow=TextOverflow.Ellipsis)}}
                s.candidates.forEach{t->Row(Modifier.heightIn(min=36.dp),verticalAlignment=Alignment.CenterVertically){
                    Text(t.title,Modifier.width(170.dp),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                    s.participants.forEach{p->Box(Modifier.width(72.dp),contentAlignment=Alignment.Center){when(s.vote(p.id,t.subject)){
                        SwipeSession.LIKE->Icon(Icons.Default.Favorite,p.name+tr(": leuk"),Modifier.size(18.dp),tint=AvailableGreen)
                        SwipeSession.NOPE->Icon(Icons.Default.Close,p.name+tr(": niet leuk"),Modifier.size(18.dp),tint=MaterialTheme.colorScheme.error)
                        else->Text("–",Modifier.semantics{contentDescription=p.name+tr(": overgeslagen")})
                    }}}
                }}
            }
        }
        OutlinedButton(onClick={c.nav.replace(DiscoveryRoute.SwipeSetup(emptyList()))},modifier=Modifier.fillMaxWidth()){Text(tr("Nieuwe swipe"))}
        SettingsNote(if(s.live==null)tr("Beoordelingen horen bij deze swipe en blijven op dit toestel.") else tr("Beoordelingen horen bij deze swipe en staan alleen op de toestellen die meededen."))
        Spacer(Modifier.height(20.dp))
    }}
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
            if(view!=null){
                val date=releaseMillis(view.info?.item?.released)
                val state=if(media!=null)Availability.AVAILABLE else currentState(view.info?.state?.takeIf{it!=Availability.AVAILABLE} ?: Availability.MISSING,date)
                AvailabilityBadge(state,filled=false,label=availabilityLabel(state,date))
            }
        }
        if(media!=null)IconButton(onClick={c.vm.play(media)}){Icon(Icons.Default.PlayArrow,candidate.title+tr(" afspelen"),tint=MaterialTheme.colorScheme.primary)}
        else Icon(Icons.Default.ChevronRight,null)
    }
}
