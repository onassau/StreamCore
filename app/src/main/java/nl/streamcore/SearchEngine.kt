package nl.streamcore

import java.lang.ref.SoftReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The one search of the app: every screen asks it the same question and gets all kinds in one answer. It reads what the
 * catalog and the stored metadata have already, asks nothing online and writes nothing down.
 */
internal class SearchEngine(private val db:CatalogDb,private val cache:()->MetadataCache){
    /** What the index was made of. Another value of [scope] means that something may be in it that must not be shown. */
    private data class Scope(val sources:List<String>,val sourceScope:String,val session:String,val hidden:String)
    private class Built(val scope:Scope,val catalog:Long,val known:Long,val index:SearchIndex)
    private val lock=Mutex()
    private var held=SoftReference<Built>(null)
    /** The index of now, and a new one while somebody searches and something changes. Starts with the one that is there, when that may still be shown. */
    fun index(sources:List<Source>):Flow<SearchIndex> = flow{
        val ids=sources.map{it.id};val scopeOfSources=bundleScope(sources)
        var shown:SearchIndex?=null
        while(true){
            val mark=db.changes.mark()
            val built=lock.withLock{withContext(Dispatchers.IO){
                val scope=Scope(ids,scopeOfSources,IdentityPublication.session.value,db.catalog().visibilityStamp())
                val old=held.get()
                // Bundles of a new session differ little; they wait for the next round like all other changes.
                if(shown==null && old!=null && old.scope.copy(session="")==scope.copy(session=""))old else read(scope,mark,old)
            }}
            if(built.index!==shown){emit(built.index);shown=built.index}
            val fresh=withContext(Dispatchers.IO){built.catalog==mark && built.known==cache().known().revision}
            if(!fresh){delay(SETTLE);continue}
            merge(db.changes.after(mark).map{},cache().db.known.matchChanges().let(::later)).first()
            delay(SETTLE)
        }
    }
    /** The flow speaks at once for what is there already; only the next word is a change. */
    private fun later(all:Flow<Unit>):Flow<Unit> = flow{var first=true;all.collect{if(first)first=false else emit(Unit)}}

    private suspend fun read(scope:Scope,mark:Long,old:Built?):Built{
        val metadata=cache();val known=metadata.known()
        if(old!=null && old.scope==scope && old.catalog==mark && old.known==known.revision)return old
        val matches=metadata.db.known.matched(metadata).rows
        val names=old?.index?.titles.orEmpty().associateBy{it.row.title to it.row.releaseDate}
        val byStream=HashMap<PhysicalCatalogKey,Int>()
        class Card(val kind:SearchKind,val row:CatalogRailRow){val own=LinkedHashSet<String>();val other=LinkedHashSet<String>();var votes=0;var key:String?=null;var year:Int?=row.year}
        val cards=ArrayList<Card>()
        for((media,kind) in listOf(MediaKind.MOVIE to SearchKind.MOVIE,MediaKind.SERIES to SearchKind.SERIES,MediaKind.TV to SearchKind.CHANNEL)){
            if(scope.sources.isEmpty())break
            val rows=collapseRailProjection(db.readRailProjection(CatalogBrowseScope(scope.sources,media,BrowseChoice(),"",null,Long.MAX_VALUE,null),scope.session,scope.sourceScope,media!=MediaKind.TV))
            currentCoroutineContext().ensureActive()
            val first=HashMap<String,Int>()
            for(row in rows){
                val at=first.getOrPut(row.presentationKey){cards+=Card(kind,row);cards.lastIndex}
                byStream[PhysicalCatalogKey(row.source,row.id)]=at
                val card=cards[at]
                val clean=names[row.title to row.releaseDate]?.takeIf{it.kind==kind}?.name ?: if(kind==SearchKind.CHANNEL)stripMediaTitleTags(row.title).ifBlank{row.title} else mediaIdentity(media.name,row.title,row.releaseDate).title
                card.own+=clean;if(card.year==null)card.year=row.year
            }
        }
        val credits=HashMap<Int,MutableList<KnownTitle>>()
        val scores=TitleRatings.state.value
        for(t in known.rows.values){
            val id=t.identity ?: continue
            val at=byStream[PhysicalCatalogKey(id.source,id.id)] ?: continue
            val card=cards[at]
            if(card.kind.name!=t.kind)continue
            card.other+=t.title;matches[t.key]?.let{card.other+=it.title}
            scores.score(t.key,t.rating,t.votes).votes?.let{card.votes=maxOf(card.votes,it)}
            if(card.key==null)card.key=t.key
            credits.getOrPut(at){mutableListOf()}+=t
        }
        currentCoroutineContext().ensureActive()
        val titles=cards.map{c->val own=c.own.first();SearchTitle(c.kind,c.row,own,c.year,(c.own+c.other).toList(),c.votes,c.key)}
        val people=credits.entries.sortedBy{it.key}.map{(at,all)->SearchCredits(at,all.flatMap{it.makers},all.flatMap{it.crew},all.flatMap{it.cast})}
        return Built(scope,mark,known.revision,SearchIndex.of(titles,people)).also{held=SoftReference(it)}
    }
    /** All kinds in one answer, so that their order does not change while somebody looks. */
    suspend fun answer(index:SearchIndex,query:String,tab:SearchKind,sources:List<String>):SearchAnswer{
        val now=System.currentTimeMillis()
        val programmes=if(tab!=SearchKind.CHANNEL || sources.isEmpty() || SearchNormalizer.normalize(query).isEmpty())emptyList()
            else withContext(Dispatchers.IO){db.catalog().programmesNamed(sources,SearchNormalizer.normalize(query),SearchNormalizer.encodedTerms(query),now,now+GUIDE_DAYS*86_400_000L)}
        return withContext(Dispatchers.Default){index.answer(query,tab,programmes)}
    }
    /**
     * Somebody as the add-on knows them: number, photo and work, from the stored titles that they are in. The titles of an older
     * add-on have names only; then the number is missing. Namesakes: the one of most of these titles.
     */
    suspend fun person(index:SearchIndex,person:SearchPerson):CreditedPerson=withContext(Dispatchers.IO){
        val words=SearchNormalizer.words(person.name)
        val found=index.titlesOf(person).sortedByDescending{it.votes}.mapNotNull{it.key}.take(CREDITS).mapNotNull{cache().let{c->c.row(it)?.let(c::entry)}}
            .flatMap{e->val x=e.record.extended;creditedPeople(e.record.provider,x?.cast.orEmpty()+x?.crew.orEmpty())}.filter{SearchNormalizer.words(it.name)==words}
        val same=found.groupBy{it.namespace to it.id}.entries.sortedWith(compareByDescending<Map.Entry<Pair<String,String?>,List<CreditedPerson>>>{it.key.second!=null}.thenByDescending{it.value.size}).firstOrNull()?.value
        same?.first()?.copy(photo=same.firstNotNullOfOrNull{it.photo}) ?: CreditedPerson("",null,person.name,null,emptyList())
    }
    private companion object{
        /** Metadata comes in by the title; a new index for each of them would be of no use to anyone. */
        const val SETTLE=10_000L
        const val CREDITS=12
    }
}
