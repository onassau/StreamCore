package nl.streamcore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.*
import org.json.JSONObject
import java.util.UUID
import nl.streamcore.ipc.MetadataWire as W

internal data class ExternalTitleInfo(val ref:String,val item:ExternalListItem,val state:Availability,val changedAt:Long)
internal data class PossibleLink(val row:VisibleCatalog,val confirmed:Boolean,val byUser:Boolean)
internal data class ListOrigin(val extension:String,val source:String,val id:String){
    fun json()=JSONObject().put("extension",extension).put("source",source).put("id",id).toString()
    companion object{fun decode(raw:String)=JSONObject(raw).let{ListOrigin(it.getString("extension"),it.getString("source"),it.getString("id"))}}
}
internal fun listProblem(e:Exception):String=when((e as? MetadataServiceError)?.status){
    W.UNPAIRED->tr("De add-on is nog niet gekoppeld. Open Instellingen › Add-ons › Metadata.")
    W.SETUP_REQUIRED->tr("Rond eerst de instellingen van de add-on af.")
    W.INCOMPATIBLE->tr("Werk de add-on bij om lijsten te gebruiken.")
    W.RATE_LIMIT->tr("De bron vraagt om even te wachten. Probeer het zo opnieuw.")
    W.REJECTED->tr("De bron weigert de aanvraag. Controleer de sleutel in de add-on.")
    W.INVALID->tr("Deze lijst bestaat niet of is niet openbaar.")
    else->if(e is TimeoutCancellationException)tr("De add-on reageert niet.") else tr("De lijst is nu niet bereikbaar.")
}

/**
 * Collections of all origins on top of the existing catalog. An external list only stores canonical titles and
 * their order; bundles, playback and watch state stay where they are. Refreshing a list and recomputing what is
 * available are separate steps: neither needs the other, and both survive the absence of the extension.
 */
internal class CollectionEngine(private val db:CatalogDb,private val md:MetadataCacheDb,private val crypto:CatalogCrypto,
    private val sources:()->List<String>,private val recommended:suspend (String)->List<PhysicalCatalogKey> ={emptyList()},private val clock:()->Long=System::currentTimeMillis){
    val dao=db.collections()
    val cards=CardEngine(db){crypto}

    // --- definitions -------------------------------------------------------------------------------------------
    suspend fun collections(profile:String):List<MediaCollection>{
        val rows=dao.collections(profile);if(rows.isEmpty())return emptyList()
        val parts=dao.sources(rows.map{it.id}).groupBy{it.collectionId}
        return rows.mapNotNull{r->runCatching{MediaCollection(r.id,r.name,parts[r.id].orEmpty().map{CollectionSource(CollectionSourceType.valueOf(it.type),it.value,it.label)},
            AvailabilityFilter.valueOf(r.filter),CollectionSort.valueOf(r.sort),r.hideSeen,r.refreshHours,r.visible,r.position)}.getOrNull()?.takeIf{it.valid()}}
    }
    suspend fun save(profile:String,value:MediaCollection):MediaCollection=db.withTransaction{
        val existing=dao.collections(profile)
        val fresh=value.id.isBlank()
        require(fresh || existing.any{it.id==value.id})
        require(!fresh || existing.size<MediaCollection.MAX_COLLECTIONS){tr("Maximaal {0} collecties",MediaCollection.MAX_COLLECTIONS)}
        val next=value.copy(id=value.id.ifBlank{UUID.randomUUID().toString()},name=value.name.trim(),position=if(fresh)(existing.maxOfOrNull{it.position} ?: -1)+1 else value.position)
        require(next.valid())
        dao.put(MediaCollectionRow(next.id,profile,next.name,next.filter.name,next.sort.name,next.hideSeen,next.refreshHours,next.visible,next.position,clock()))
        dao.clearSources(next.id)
        dao.putSources(next.sources.mapIndexed{i,s->MediaCollectionSourceRow(next.id,i,s.type.name,s.value,s.label)})
        next
    }
    suspend fun delete(profile:String,id:String)=db.withTransaction{
        if(dao.collections(profile).any{it.id==id}){dao.clearSources(id);dao.delete(id,profile)}
        prune()
    }
    suspend fun move(profile:String,ids:List<String>)=db.withTransaction{
        val rows=dao.collections(profile).associateBy{it.id}
        ids.mapNotNull(rows::get).forEachIndexed{i,row->if(row.position!=i)dao.put(row.copy(position=i))}
    }
    /** A list that was only looked at stays for a day, so opening it again costs nothing. */
    suspend fun prune()=db.withTransaction{
        dao.pruneLists(clock()-86_400_000L);dao.pruneItems();dao.pruneTitles();dao.pruneLinks()
    }

    // --- external lists ----------------------------------------------------------------------------------------
    fun listKey(extension:String,source:String,id:String)=crypto.identityToken("external-list-v1",extension,source,id)
    suspend fun remember(extension:String,info:ExternalListInfo,attribution:String,language:String):CollectionSource{
        require(info.valid())
        val key=listKey(extension,info.source,info.id);val old=dao.list(key)
        dao.putList(ExternalListRow(key,info.title,info.description,attribution,info.kind.name,info.items ?: old?.total ?: 0,language,old?.fetchedAt ?: 0L,old?.attemptedAt ?: 0L,old?.problem.orEmpty(),
            crypto.seal("external-list:$key",ListOrigin(extension,info.source,info.id).json())))
        return CollectionSource(CollectionSourceType.EXTERNAL,key,info.title)
    }
    suspend fun origin(key:String)=dao.list(key)?.let{runCatching{ListOrigin.decode(crypto.open("external-list:$key",it.sealed))}.getOrNull()}
    fun ref(item:ExternalListItem)=crypto.externalRef(item.namespace,item.kind,item.externalId)
    internal suspend fun putTitles(items:List<ExternalListItem>):List<String>{
        val now=clock();val refs=items.map(::ref);val old=refs.distinct().chunked(400).flatMap{dao.titles(it)}.associateBy{it.ref}
        dao.putTitles(items.zip(refs).distinctBy{it.second}.map{(item,ref)->
            val released=releaseMillis(item.released);val before=old[ref]
            val identity=mediaIdentity(item.kind,item.title,released,item.year)
            val original=item.originalTitle?.let{mediaIdentity(item.kind,it,released,item.year).key}.orEmpty()
            ExternalTitleRow(ref,crypto.externalSpace(item.namespace),item.kind,item.title,identity.key,original.takeIf{it!=identity.key}.orEmpty(),item.year,released,
                before?.state ?: externalState(emptyList(),false,released,now).name,before?.everAvailable ?: false,before?.changedAt ?: now,now,crypto.seal("external-title:$ref",ListsCodec.item(item).toString()))
        })
        return refs
    }
    /** The complete new contents replace the old in one step. Only a first load appears page by page. */
    suspend fun publish(key:String,items:List<ExternalListItem>,total:Int,complete:Boolean,append:Boolean=false):Boolean{
        val refs=mutableListOf<String>()
        db.withTransaction{
            val row=dao.list(key) ?: return@withTransaction
            refs+=putTitles(items).distinct()
            if(!append)dao.clearItems(key)
            val from=if(append)dao.nextPosition(key) else 0
            dao.putItems(refs.mapIndexed{i,ref->ExternalItemRow(key,ref,from+i)})
            val now=clock()
            dao.putList(row.copy(total=total,fetchedAt=if(complete)now else row.fetchedAt,attemptedAt=now,problem=""))
        }
        resolve(refs)
        return refs.isNotEmpty() || complete
    }
    suspend fun title(ref:String):ExternalTitleInfo?=dao.titles(listOf(ref)).singleOrNull()?.let{r->
        runCatching{ExternalTitleInfo(ref,ListsCodec.item(JSONObject(crypto.open("external-title:$ref",r.sealed))),Availability.valueOf(r.state),r.changedAt)}.getOrNull()
    }
    /** Keep a title that did not come from a list, for example one found by searching. */
    suspend fun keep(item:ExternalListItem):String=db.withTransaction{putTitles(listOf(item)).single()}

    // --- availability ------------------------------------------------------------------------------------------
    /** Everything known, in bounded and indexed batches. Only differences are written. */
    suspend fun resolveAll():Int{
        backfillLinks()
        var after="";var changed=0
        while(true){
            currentCoroutineContext().ensureActive()
            val page=dao.matchPage(after,BATCH)
            if(page.isNotEmpty())changed+=resolvePage(page)
            if(page.size<BATCH)return changed
            after=page.last().ref
            yield()
        }
    }
    suspend fun resolve(refs:List<String>):Int=refs.distinct().chunked(BATCH).sumOf{resolvePage(dao.matchRows(it))}
    private suspend fun resolvePage(rows:List<ExternalMatchRow>):Int{
        var changed=0
        val found=match(rows)
        val old=rows.map{it.ref}.chunked(400).flatMap{dao.linksOf(it)}.groupBy{it.ref}
        val now=clock()
        db.withTransaction{for((t,links) in found){
            val before=old[t.ref].orEmpty()
            val add=links.filter{it !in before}
            if(add.isNotEmpty())dao.putLinks(add)
            before.filter{o->links.none{it.source==o.source && it.id==o.id}}.forEach{dao.removeLink(it.ref,it.source,it.id)}
            val state=externalState(links.map{if(it.confirmed)LinkBasis.CONFIRMED else LinkBasis.POSSIBLE},t.everAvailable,t.releaseDate,now)
            val ever=t.everAvailable || state==Availability.AVAILABLE
            if(state.name!=t.state || ever!=t.everAvailable){dao.state(t.ref,state.name,ever,now);changed++}
        }}
        return changed
    }
    /** What the catalog has of these titles, without storing anything. [also]: titles that are ambiguous among themselves. */
    private suspend fun match(rows:List<ExternalMatchRow>,also:Set<AmbiguousTitle> = emptySet()):List<Pair<ExternalMatchRow,List<ExternalLinkRow>>>{
        val enabled=sources().take(200)
        return rows.groupBy{it.kind}.flatMap{(kind,titles)->
            val refs=titles.map{it.ref}
            val keys=titles.flatMap{listOf(it.titleKey,it.originalKey)}.filter{it.isNotBlank()}.distinct()
            val linked=refs.chunked(400).flatMap{md.links().byRef(it)}
            val byTitle=if(enabled.isEmpty())emptyList() else keys.chunked(400).flatMap{dao.candidatesByTitle(kind,enabled,it)}
            val decisions=refs.chunked(400).flatMap{dao.decisions(it)}
            val ids=(linked.map{it.id}+decisions.map{it.id}).distinct()
            val byId=if(enabled.isEmpty())emptyList() else ids.chunked(400).flatMap{dao.candidatesById(kind,enabled,it)}
            val all=(byTitle+byId).distinctBy{it.source to it.id}
            val identities=(linked+byTitle.map{it.id}.distinct().chunked(400).flatMap{md.links().byItem(it)}).distinctBy{it.key}.groupBy{PhysicalCatalogKey(it.source,it.id)}
            // A reused provider number does not inherit the identity of the title that had it before.
            val valid=all.associateWith{c->
                val item=MetadataFilterIdentity(c.source,c.id,c.title,c.kind,c.releaseDate);val own=lazy{metadataLanguages.keys.map{item.key(it)}}
                identities[PhysicalCatalogKey(c.source,c.id)].orEmpty().filter{it.kind==kind && it.key in own.value}
            }
            val titleIndex=all.groupBy{it.identityTitle}
            val linkIndex=HashMap<String,MutableList<CatalogCandidateRow>>()
            for((c,links) in valid)for(l in links)linkIndex.getOrPut(l.ref){mutableListOf()}+=c
            val itemIndex=all.associateBy{PhysicalCatalogKey(it.source,it.id)}
            val decided=decisions.groupBy{it.ref}
            val ambiguous=keys.chunked(400).flatMap{dao.ambiguous(kind,it)}.toSet()+also
            val rejected=titles.map{it.titleKey}.distinct().chunked(400).flatMap{dao.rejectedPairs(kind,it)}.flatMap{listOf(it.leftKey to it.rightKey,it.rightKey to it.leftKey)}.groupBy({it.first},{it.second})
            titles.map{t->
                val wanted=setOf(t.titleKey,t.originalKey).filter{it.isNotBlank()}.toSet()
                val candidates=(linkIndex[t.ref].orEmpty()+decided[t.ref].orEmpty().mapNotNull{itemIndex[PhysicalCatalogKey(it.source,it.id)]}+wanted.flatMap{titleIndex[it].orEmpty()}).distinctBy{it.source to it.id}
                val same=candidates.filter{c->valid[c].orEmpty().any{it.ref==t.ref}}
                val blocked=if(rejected.isEmpty())emptySet() else same.flatMap{rejected[memberKey(it)].orEmpty()}.toSet()
                val links=candidates.mapNotNull{c->
                    val known=valid[c].orEmpty()
                    val decision=decided[t.ref].orEmpty().firstOrNull{it.source==c.source && it.id==c.id && it.identityTitle==c.identityTitle}?.decision
                    val basis=externalLink(wanted,t.year,ExternalCandidate(c.source,c.id,c.identityTitle,c.releaseYear,same=known.any{it.ref==t.ref},
                        different=known.any{it.space==t.space && it.ref!=t.ref},decision=decision,rejectedPeer=memberKey(c) in blocked),AmbiguousTitle(t.titleKey,t.year) in ambiguous)
                    if(basis==LinkBasis.NONE)null else ExternalLinkRow(t.ref,c.source,c.id,basis==LinkBasis.CONFIRMED)
                }.sortedByDescending{it.confirmed}.take(MAX_LINKS)
                t to links
            }
        }
    }
    /** The work of a person beside the catalog, by the same rules as every list. Nothing is added to the lists or their titles. */
    suspend fun shelf(namespace:String,work:PersonWork):PersonShelf{
        val now=clock();val space=crypto.externalSpace(namespace)
        val rows=work.titles.map{t->
            val item=t.item(namespace);val released=releaseMillis(t.released);val key=mediaIdentity(t.kind,t.title,released,t.year).key
            t to ExternalMatchRow(ref(item),space,t.kind,key,t.originalTitle?.let{mediaIdentity(t.kind,it,released,t.year).key}?.takeIf{it!=key}.orEmpty(),t.year,released,"",false)
        }
        // Two titles of one person with the same name and year cannot both be the one in the catalog.
        val twice=rows.groupBy{(t,r)->Triple(t.kind,r.titleKey,r.year)}.filterValues{it.size>1}.keys
        val found=rows.map{it.second}.chunked(BATCH).flatMap{page->match(page,page.filter{Triple(it.kind,it.titleKey,it.year) in twice}.map{AmbiguousTitle(it.titleKey,it.year)}.toSet())}.associate{it.first.ref to it.second}
        return PersonShelf.of(rows.map{(t,r)->
            val links=found[r.ref].orEmpty()
            WorkEntry(t,r.ref,externalState(links.map{if(it.confirmed)LinkBasis.CONFIRMED else LinkBasis.POSSIBLE},false,r.releaseDate,now),r.releaseDate,links.firstOrNull{it.confirmed}?.let{PhysicalCatalogKey(it.source,it.id)})
        },work,now)
    }
    /** Remembers titles that are not from a list, so that they can be recognised. What no list, series or watchlist holds is pruned later. */
    suspend fun keepAll(items:List<ExternalListItem>)=db.withTransaction{
        val known=items.map(::ref).distinct().chunked(400).flatMap{dao.titles(it)}.map{it.ref}.toSet()
        items.filter{ref(it) !in known}.takeIf{it.isNotEmpty()}?.let{putTitles(it)}
    }
    /** Emits now and whenever a title is recognised or the user decides about one. */
    fun recognised()=db.invalidationTracker.createFlow("external_link","external_decision").conflate()
    /** A title that somebody opened from a person's page. */
    suspend fun openTitle(item:ExternalListItem):String{
        val ref=ref(item)
        if(dao.titles(listOf(ref)).isEmpty())keep(item)
        resolve(listOf(ref))
        return ref
    }
    /** Names a picture on disk without saying whose it is. */
    fun pictureRef(namespace:String,path:String)=crypto.identityToken("external-picture-v1",namespace,path)
    private fun memberKey(c:CatalogCandidateRow)=stableId("identity-member",c.source,c.kind,c.id)
    /** Once per match that predates this version. Matches of items that no longer exist simply stay unlinked. */
    private suspend fun backfillLinks(){
        val unlinked=md.links().unlinked().toHashSet()
        if(unlinked.isEmpty() || unlinked.hashCode()==backfilled)return
        val cache=MetadataCache(md,crypto)
        for(source in sources())for(kind in listOf("MOVIE","SERIES")){
            var after=""
            while(true){
                currentCoroutineContext().ensureActive()
                val page=db.catalog().knowledgeRows(source,kind,after,1000)
                cache.backfillLinks(page.map{MetadataFilterIdentity(it.source,it.id,it.title,it.kind,it.releaseDate)},unlinked)
                if(page.size<1000)break
                after=page.last().id;yield()
            }
        }
        backfilled=md.links().unlinked().toHashSet().hashCode()
    }
    private var backfilled=0
    suspend fun links(ref:String):List<PossibleLink>{
        val kind=dao.matchRows(listOf(ref)).singleOrNull()?.kind ?: return emptyList()
        val decided=dao.decisions(listOf(ref));val enabled=sources().toSet()
        return dao.linksOf(listOf(ref)).mapNotNull{l->
            cards.linkedRow(PhysicalCatalogKey(l.source,l.id),kind,enabled)?.let{PossibleLink(it,l.confirmed,decided.any{d->d.source==l.source && d.id==l.id && d.decision=="CONFIRM"})}
        }
    }
    /** The user's word is final in both directions, for this title and this physical item only. */
    suspend fun decide(ref:String,row:VisibleCatalog,confirm:Boolean){
        dao.decide(ExternalDecisionRow(ref,row.source,row.id,row.identityTitle,if(confirm)"CONFIRM" else "REJECT",clock()))
        resolve(listOf(ref))
    }

    // --- watchlist ---------------------------------------------------------------------------------------------
    suspend fun watch(profile:String,ref:String,add:Boolean){
        if(!add){dao.unwatch(profile,ref);return}
        val state=dao.matchRows(listOf(ref)).singleOrNull()?.state ?: return
        // Adding something that is already here is no news.
        dao.watch(ExternalWatchRow(profile,ref,clock(),if(state==Availability.AVAILABLE.name)clock() else null))
    }

    // --- one snapshot for the screens --------------------------------------------------------------------------
    private fun entry(r:ExternalEntryRow)=ExternalEntry(r.ref,r.kind,r.title,r.titleKey,r.year,r.releaseDate,runCatching{Availability.valueOf(r.state)}.getOrDefault(Availability.MISSING))
    private fun keys(rows:List<ExternalLinkRow>)=rows.groupBy({it.ref},{PhysicalCatalogKey(it.source,it.id)})
    suspend fun data(profile:String,definitions:List<MediaCollection>):List<CollectionData>{
        val entries=HashMap<String,List<ExternalEntry>>();val links=HashMap<String,Map<String,List<PhysicalCatalogKey>>>()
        val lists=definitions.flatMap{it.sources}.filter{it.type==CollectionSourceType.EXTERNAL}.map{it.value}.distinct()
        for(key in lists){entries[key]=dao.entries(key).map(::entry);links[key]=keys(dao.links(key))}
        val state=if(lists.isEmpty())emptyMap() else lists.chunked(400).flatMap{dao.lists(it)}.associateBy{it.key}
        val watch=definitions.any{d->d.sources.any{it.type==CollectionSourceType.WATCHLIST}}
        if(watch){entries[WATCHLIST_KEY]=dao.watchEntries(profile).map(::entry);links[WATCHLIST_KEY]=keys(dao.watchLinks(profile))}
        val personal=definitions.flatMap{it.sources}.map{it.type}.distinct().mapNotNull{type->
            if(type==CollectionSourceType.RECOMMENDED)return@mapNotNull type to recommended(profile)
            val name=when(type){CollectionSourceType.WATCHLIST->LibraryCollection.WATCHLIST;CollectionSourceType.FAVORITES->LibraryCollection.FAVORITE;else->return@mapNotNull null}
            type to db.personalLibrary().observe(profile,name.name).first().map{PhysicalCatalogKey(it.source,it.id)}
        }.toMap()
        return definitions.map{d->
            val used=d.sources.filter{it.type==CollectionSourceType.EXTERNAL}.map{it.value}+if(d.sources.any{it.type==CollectionSourceType.WATCHLIST})listOf(WATCHLIST_KEY) else emptyList()
            CollectionData(d,used.associateWith{entries[it].orEmpty()},buildMap{used.forEach{putAll(links[it].orEmpty())}},personal,
                pending=d.sources.any{it.type==CollectionSourceType.EXTERNAL && state[it.value]?.fetchedAt==0L},problem=d.sources.firstNotNullOfOrNull{state[it.value]?.problem?.takeIf{p->p.isNotBlank()}})
        }
    }
    private val poked=MutableStateFlow(0)
    fun poke(){poked.update{it+1}}
    private fun changes()=combine(db.invalidationTracker.createFlow("media_collection","media_collection_source","external_list","external_item","external_title","external_link","external_watch","personal_library_entries"),poked){_,_->}.conflate()
    fun observe(profile:String):Flow<List<CollectionData>> =changes().map{data(profile,collections(profile))}.onEach{delay(400)}
    /** The same view for one list or draft that is not stored as a collection. */
    fun observe(profile:String,definition:MediaCollection):Flow<CollectionData> =changes().map{data(profile,listOf(definition)).single()}.onEach{delay(400)}
    fun observeList(key:String):Flow<ExternalListRow?> =db.invalidationTracker.createFlow("external_list").conflate().map{dao.list(key)}
    companion object{
        private const val BATCH=200
        private const val MAX_LINKS=64
    }
}

/** Process-wide access. Requests are paced by the extension and visible in the process overview. */
internal object Collections{
    @Volatile private var instance:CollectionEngine?=null
    private val refreshing=MutableStateFlow(emptySet<String>())
    val active=refreshing.asStateFlow()
    private val availability=Mutex()
    private const val RETRY=30*60_000L
    /** Large enough for the longest public lists that people browse, small enough for every phone. */
    const val MAX_TITLES=2000
    fun engine(context:Context):CollectionEngine=instance ?: synchronized(this){instance ?: context.applicationContext.let{app->
        CollectionEngine(CatalogDb.open(app),MetadataCacheDb.get(app),Store(app).catalogCrypto(),{Store(app).sources().filter{it.enabled}.map{it.id}},{Recommendations.keys(app,it)}).also{instance=it}}}
    fun extension(context:Context)=ExtensionPreference(context).read()
    fun language(context:Context)=metadataLanguage(MetadataPreferences(context).language())
    suspend fun <T> request(context:Context,block:suspend (MetadataServiceClient)->T):T{
        val choice=withContext(Dispatchers.IO){extension(context)} ?: throw MetadataServiceError(W.UNPAIRED)
        val client=MetadataServiceClient(context,choice)
        return try{client.connect();block(client)}finally{withContext(NonCancellable+Dispatchers.Main.immediate){client.close()}}
    }
    /** Reads every page before replacing what is known. A failure keeps the previous contents. */
    suspend fun refresh(context:Context,key:String,priority:Int=1):String?{
        // The same list is never read twice at once.
        while(true){
            val now=refreshing.value
            if(key in now){refreshing.first{key !in it};return withContext(Dispatchers.IO){engine(context).dao.list(key)?.problem?.takeIf{it.isNotBlank()}}}
            if(refreshing.compareAndSet(now,now+key))break
        }
        return try{load(context,key,priority)}finally{refreshing.update{it-key}}
    }
    private suspend fun load(context:Context,key:String,priority:Int):String?{
        val engine=engine(context)
        val row=withContext(Dispatchers.IO){engine.dao.list(key)} ?: return tr("Deze lijst bestaat niet meer.")
        val origin=withContext(Dispatchers.IO){engine.origin(key)} ?: return tr("Deze lijst kan niet worden gelezen.")
        var postponed=false
        val problem=try{
            val chosen=withContext(Dispatchers.IO){extension(context)} ?: throw MetadataServiceError(W.UNPAIRED)
            if(chosen.component.packageName!=origin.extension)throw MetadataServiceError(W.UNPAIRED)
            var done=false
            ProcessTrace.awaitExecution()
            PriorityExecution.run(priority){ProcessTrace.run(TraceTask("list:$key","P$priority",TraceType.METADATA,row.title),tr("Lijst ophalen"),{ok:Boolean->(if(ok)TraceResult.SUCCESS else TraceResult.FAILED) to if(ok)tr("Lijst bijgewerkt") else tr("Lijst niet bijgewerkt")}){
                request(context){client->
                    val language=language(context)
                    val info=client.list(origin.source,origin.id,language)
                    val items=mutableListOf<ExternalListItem>();val seen=HashSet<Triple<String,String,String>>()
                    val first=row.fetchedAt==0L
                    var page=1
                    while(true){
                        val next=client.listItems(origin.source,origin.id,page,language)
                        val fresh=next.items.filter{seen.add(Triple(it.namespace,it.kind,it.externalId))}.take(MAX_TITLES-items.size)
                        items+=fresh
                        val last=page>=next.pages || items.size>=MAX_TITLES || next.items.isEmpty()
                        withContext(Dispatchers.IO){
                            if(first)engine.publish(key,fresh,maxOf(items.size,next.total.coerceAtMost(MAX_TITLES)),last,append=page>1)
                            else if(last)engine.publish(key,items,maxOf(items.size,next.total.coerceAtMost(MAX_TITLES)),true)
                        }
                        if(last)break
                        page++
                    }
                    withContext(Dispatchers.IO){engine.remember(origin.extension,info,row.attribution,language)}
                }
                done=true;true
            }}
            if(done)null else{postponed=priority>=2;tr("Vernieuwen is uitgesteld.")}
        }catch(e:TimeoutCancellationException){listProblem(e)}catch(e:CancellationException){throw e}catch(e:Exception){listProblem(e)}
        // Stepping aside for what is on screen is no failure: the list stays due.
        if(problem!=null && !postponed)withContext(Dispatchers.IO){engine.dao.attempted(key,System.currentTimeMillis(),problem)}
        return problem
    }
    /** After an import or an accepted match. Local work only; external lists are not fetched again. */
    suspend fun updateAvailability(context:Context,force:Boolean=false)=availability.withLock{withContext(Dispatchers.IO){
        val engine=engine(context)
        val titles=engine.dao.titleCount();if(titles==0)return@withContext
        val prefs=context.getSharedPreferences("collections_v1",Context.MODE_PRIVATE)
        val stamp=stamp(context)
        if(force || prefs.getString("stamp",null)!=stamp){
            ProcessTrace.run(TraceTask("availability","P2",TraceType.MATCHING,tr("Beschikbaarheid van collecties")),tr("Lokale catalogus vergelijken"),{n:Int->TraceResult.SUCCESS to if(n==0)tr("Geen wijzigingen") else tr("{0} titels gewijzigd",n)}){engine.resolveAll()}
            prefs.edit().putString("stamp",stamp).apply()
        }
        WatchlistNews.publish(context,engine)
    }}
    /** What availability depends on. The day is included because a future release becomes a past one. */
    private suspend fun stamp(context:Context):String{
        val db=CatalogDb.open(context);val md=MetadataCacheDb.get(context)
        val sources=Store(context).sources().filter{it.enabled}.map{it.id}.sorted()
        val matches=md.openHelper.readableDatabase.query("SELECT COUNT(*),COALESCE(MAX(savedAt),0) FROM metadata_match").use{it.moveToFirst();"${it.getLong(0)}:${it.getLong(1)}"}
        val rules=db.openHelper.readableDatabase.query("SELECT (SELECT COUNT(*) FROM visibility_rules),(SELECT COUNT(*) FROM logical_review)").use{it.moveToFirst();"${it.getLong(0)}:${it.getLong(1)}"}
        return stableId(*(sources+db.catalog().identityGenerations().first().map{"${it.source}/${it.kind}/${it.generation}/${it.revision}"}+matches+rules+(System.currentTimeMillis()/86_400_000L).toString()).toTypedArray())
    }
    /** While StreamCore is on screen: local changes first, then at most one list that is due. */
    suspend fun run(context:Context)=coroutineScope{
        launch{try{SeriesSync.run(context)}catch(e:CancellationException){throw e}catch(_:Exception){}}
        launch{MetadataRetention.run(context)}
        launch{try{TitleRatings.run(context)}catch(e:CancellationException){throw e}catch(_:Exception){}}
        launch{try{Schedules.run(context)}catch(e:CancellationException){throw e}catch(_:Exception){}}
        launch{
            val catalog=CatalogDb.open(context).invalidationTracker.createFlow("active_catalog","visibility_rules","logical_review")
            val matches=MetadataCacheDb.get(context).invalidationTracker.createFlow("metadata_match")
            merge(catalog,matches).conflate().collect{
                delay(3000)
                try{updateAvailability(context)}catch(e:CancellationException){throw e}catch(_:Exception){}
                delay(12_000)
            }
        }
        launch{
            try{withContext(Dispatchers.IO){engine(context).prune()}}catch(e:CancellationException){throw e}catch(_:Exception){}
            while(isActive){
                delay(8000)
                try{
                    if(!PriorityExecution.allowed(2) || ProcessTrace.executionPaused.value || withContext(Dispatchers.IO){extension(context)}==null)continue
                    val due=withContext(Dispatchers.IO){engine(context).dao.due(System.currentTimeMillis(),RETRY)} ?: continue
                    refresh(context,due.key,2)
                }catch(e:CancellationException){throw e}catch(_:Exception){}
            }
        }
    }
}

/** Local news about the user's own watchlist. Nothing leaves the device. */
internal object WatchlistNews{
    private const val CHANNEL="watchlist-available"
    private const val EXTRA_REF="nl.streamcore.extra.WATCHLIST_REF"
    private const val EXTRA_PROFILE="nl.streamcore.extra.WATCHLIST_PROFILE"
    /** The title behind a tapped notification, until the screen about it has been closed. */
    data class Arrival(val ref:String,val profile:String)
    val arrival=kotlinx.coroutines.flow.MutableStateFlow<Arrival?>(null)
    fun opened(intent:Intent?){
        val ref=runCatching{intent?.getStringExtra(EXTRA_REF)}.getOrNull()?.takeIf{it.length in 1..200} ?: return
        arrival.value=Arrival(ref,intent?.getStringExtra(EXTRA_PROFILE).orEmpty().take(64))
    }
    fun enabled(context:Context,profile:ProfileContext)=profilePrefs(context,"discovery",profile).getBoolean("notify",true)
    fun set(context:Context,profile:ProfileContext,value:Boolean){profilePrefs(context,"discovery",profile).edit().putBoolean("notify",value).apply()}
    fun permitted(context:Context)=Build.VERSION.SDK_INT<33 || context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
    suspend fun publish(context:Context,engine:CollectionEngine){
        engine.dao.rearm()
        for(row in engine.dao.newlyAvailable()){
            // Handled once, also when notifications are off: switching them on later does not report old news.
            engine.dao.notified(row.profile,row.ref,System.currentTimeMillis())
            val profile=runCatching{LocalProfiles(context).read().profiles.firstOrNull{it.context.id==row.profile}?.context}.getOrNull() ?: continue
            if(!enabled(context,profile) || !permitted(context))continue
            val title=engine.title(row.ref) ?: continue
            val count=engine.dao.linksOf(listOf(row.ref)).count{it.confirmed}
            val manager=context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL,tr("Watchlist beschikbaar"),NotificationManager.IMPORTANCE_DEFAULT))
            val open=PendingIntent.getActivity(context,row.ref.hashCode(),Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_REF,row.ref).putExtra(EXTRA_PROFILE,row.profile),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val series=title.item.kind=="SERIES"
            manager.notify(row.ref.hashCode(),Notification.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(if(series)tr("Een serie van je watchlist is nu beschikbaar") else tr("Een film van je watchlist is nu beschikbaar"))
                .setContentText(title.item.title+(title.item.year?.let{" ($it)"} ?: "")+" · "+if(count==1)tr("1 streamversie gevonden") else tr("{0} streamversies gevonden",count))
                .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open).build())
        }
    }
}
