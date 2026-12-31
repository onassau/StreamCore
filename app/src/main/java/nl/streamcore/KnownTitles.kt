package nl.streamcore

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.lang.ref.SoftReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What the engines use of one stored description when they look through all of them: filters, rails, recommendations and search.
 * No text, pictures or web addresses; those are read for the one title that is on screen.
 */
internal data class KnownTitle(val key:String,val identity:MetadataFilterIdentity?,val language:String?,val provider:String,val externalId:String,
    val title:String,val kind:String,val year:Int?,val rating:Double?,val votes:Int?,val genres:List<String>,val runtime:Int?,
    val originalLanguage:String?,val certification:String?,val certificationRegion:String?,
    /** Directors and creators; the rest of the crew is in [crew]. */
    val makers:List<String>,val crew:List<String>,val cast:List<String>){
    companion object{
        private val makerRoles=listOf("director","creator","regi","bedenker")
        fun of(key:String,entry:MetadataFilterEntry):KnownTitle?{
            val r=entry.record;if(!r.valid())return null
            val d=r.details;val x=r.extended
            val (makers,crew)=x?.crew.orEmpty().partition{c->makerRoles.any{it in c.role.lowercase()}}
            return KnownTitle(key,entry.identity,entry.language,r.provider,r.externalId,r.title,r.kind,r.year,r.rating,r.votes,d?.genres.orEmpty().distinct(),d?.runtime,
                d?.originalLanguage,d?.certification,d?.certificationRegion,makers.map{it.name}.distinct(),crew.map{it.name}.distinct(),x?.cast.orEmpty().map{it.name}.distinct())
        }
    }
}

/** A compact form without names of fields: it is read for every title after a start. An empty one says that a description cannot be used. */
internal object KnownTitleCodec{
    private const val VERSION=1
    val NOTHING=byteArrayOf(0)
    fun encode(t:KnownTitle):ByteArray{
        val bytes=ByteArrayOutputStream(512);val out=DataOutputStream(bytes)
        fun text(v:String?){val b=v?.toByteArray(Charsets.UTF_8);out.writeInt(b?.size ?: -1);if(b!=null)out.write(b)}
        fun texts(v:List<String>){out.writeByte(v.size);v.forEach(::text)}
        out.writeByte(VERSION)
        text(t.provider);text(t.externalId);text(t.title);text(t.kind);out.writeInt(t.year ?: -1);out.writeDouble(t.rating ?: -1.0);out.writeInt(t.votes ?: -1);out.writeInt(t.runtime ?: -1)
        text(t.originalLanguage);text(t.certification);text(t.certificationRegion);texts(t.genres);texts(t.makers);texts(t.crew);texts(t.cast)
        text(t.language);text(t.identity?.source)
        t.identity?.let{i->text(i.id);text(i.title);out.writeBoolean(i.releaseDate!=null);if(i.releaseDate!=null)out.writeLong(i.releaseDate)}
        return bytes.toByteArray()
    }
    /** [words]: names and genres come back in thousands of titles; one copy of each stays in memory. */
    fun decode(key:String,bytes:ByteArray,words:SharedWords):KnownTitle?{
        val input=DataInputStream(ByteArrayInputStream(bytes))
        when(input.readUnsignedByte()){0->return null;VERSION->Unit;else->error("Unknown form")}
        fun text():String?{val n=input.readInt();if(n<0)return null;require(n<=input.available());return ByteArray(n).also(input::readFully).toString(Charsets.UTF_8)}
        fun word()=text()?.let(words::word)
        fun list()=words.list(Array(input.readUnsignedByte()){requireNotNull(word())}.asList())
        fun number()=input.readInt().takeIf{it>=0}?.let(words::number)
        val provider=requireNotNull(word());val external=requireNotNull(text());val title=requireNotNull(text());val kind=requireNotNull(word())
        val year=number();val rating=input.readDouble().takeIf{it>=0.0}?.let(words::number);val votes=number();val runtime=number()
        val original=word();val certification=word();val region=word();val genres=list();val makers=list();val crew=list();val cast=list();val language=word()
        val identity=word()?.let{source->
            val id=requireNotNull(text());val name=requireNotNull(text())
            MetadataFilterIdentity(source,id,if(name==title)title else name,kind,if(input.readBoolean())input.readLong() else null)
        }
        return KnownTitle(key,identity,language,provider,external,title,kind,year,rating,votes,genres,runtime,original,certification,region,makers,crew,cast)
    }
}
internal class SharedWords{
    private val numbers=ConcurrentHashMap<Number,Number>()
    @Suppress("UNCHECKED_CAST") fun <N:Number> number(v:N):N=(numbers.putIfAbsent(v,v) ?: v) as N
    private val words=ConcurrentHashMap<String,String>();private val lists=ConcurrentHashMap<List<String>,List<String>>()
    fun word(v:String)=words.putIfAbsent(v,v) ?: v
    /** Combinations of genres repeat as well; a whole cast does not. */
    fun list(v:List<String>)=when{v.isEmpty()->emptyList();v.size>4->v;else->lists.putIfAbsent(v,v) ?: v}
}

internal data class SealedRow(val key:String,val place:Long,val sealed:ByteArray)
/** All rows at one moment. The same [revision] means the same content, so a calculation over it need not be done again. */
internal class Known<T>(val revision:Long,val rows:Map<String,T>)

/**
 * One table of small sealed rows, held in memory as long as the process has room for it. A write gives a row the highest
 * number, so only what was written since the last look is read and opened; the number of rows tells whether one was removed.
 */
internal class RowBook<T:Any>(private val since:suspend (Long,Int)->List<SealedRow>,private val count:suspend ()->Int,
    private val keys:suspend ()->List<String>,private val some:suspend (List<String>)->List<SealedRow>,private val open:(SealedRow,SharedWords)->T?){
    private class Held<T>{
        val rows=LinkedHashMap<String,T?>();val words=SharedWords();var last=0L;var newest:SealedRow?=null;var changed=true;var shown:Known<T>?=null
    }
    private val lock=Mutex()
    private var held=SoftReference<Held<T>>(null)
    private val revisions=AtomicLong()
    private val dropped=ConcurrentHashMap.newKeySet<String>()
    @Volatile private var reset=false
    /** A row that is removed and written again can get its old number back; saying so here makes sure that it is read again. */
    fun forget(key:String){dropped.add(key)}
    fun clear(){reset=true}
    suspend fun read():Known<T> =lock.withLock{
        if(reset){reset=false;held=SoftReference(null)}
        val h=held.get() ?: Held<T>().also{held=SoftReference(it)}
        for(key in dropped.toList()){dropped.remove(key);if(h.rows.containsKey(key)){h.rows.remove(key);h.changed=true}}
        var from=h.last
        while(true){
            currentCoroutineContext().ensureActive()
            val page=since(from,PAGE)
            // The last one that was seen comes along each time, because rewriting that one does not change its number.
            put(h,page.filter{r->h.newest.let{it==null || r.place!=it.place || r.key!=it.key || !r.sealed.contentEquals(it.sealed) || !h.rows.containsKey(r.key)}})
            page.lastOrNull()?.let{h.last=it.place;h.newest=it}
            if(page.size<PAGE)break
            from=h.last+1
        }
        if(h.rows.size!=count()){
            val present=keys().toHashSet()
            if(h.rows.keys.retainAll(present))h.changed=true
            for(part in present.filter{!h.rows.containsKey(it)}.chunked(500))put(h,some(part))
        }
        if(h.changed || h.shown==null){
            val rows=LinkedHashMap<String,T>(h.rows.size*4/3+1);for((k,v) in h.rows)if(v!=null)rows[k]=v
            h.shown=Known(revisions.incrementAndGet(),rows);h.changed=false
        }
        requireNotNull(h.shown)
    }
    /** Opening is nearly all of the work after a start; it is divided over a few cores. */
    private suspend fun put(h:Held<T>,rows:List<SealedRow>){
        if(rows.isEmpty())return
        val opened=if(rows.size<64)rows.map{open(it,h.words)} else coroutineScope{
            rows.chunked((rows.size+WORKERS-1)/WORKERS).map{part->async(Dispatchers.Default){part.map{open(it,h.words)}}}.awaitAll().flatten()
        }
        rows.forEachIndexed{i,r->h.rows[r.key]=opened[i]};h.changed=true
    }
    private companion object{const val PAGE=1000;const val WORKERS=4}
}

/** The one place through which everything looks at all stored descriptions. Nothing here has a limit of its own. */
internal class KnownTitles(private val db:MetadataCacheDb){
    @Volatile private var titles:RowBook<KnownTitle>?=null
    @Volatile private var matches:RowBook<RememberedMetadataMatch>?=null
    internal val aliases=SearchAliasBook()
    private fun titles(cache:MetadataCache)=titles ?: synchronized(this){titles ?: RowBook(
        {from,limit->db.digests().since(from,limit)},{db.digests().count()},{db.digests().keys()},{db.digests().some(it)},
        {row,words->runCatching{KnownTitleCodec.decode(row.key,cache.crypto.openBytes(LABEL+row.key,row.sealed),words)}.getOrNull()}).also{titles=it}}
    private fun matches(cache:MetadataCache)=matches ?: synchronized(this){matches ?: RowBook(
        {from,limit->db.digests().matchesSince(from,limit)},{db.cache().matchCount()},{db.cache().matchKeys()},{db.digests().someMatches(it)},
        {row,words->runCatching{RememberedMetadataMatch.decode(cache.crypto.open("metadata-match:"+row.key,row.sealed))}.getOrNull()
            ?.let{it.copy(component=words.word(it.component),fingerprint=words.word(it.fingerprint),provider=words.word(it.provider),kind=words.word(it.kind),origin=words.word(it.origin))}}).also{matches=it}}
    fun forget(key:String){titles?.forget(key);matches?.forget(key)}
    fun clear(){titles?.clear();matches?.clear()}
    suspend fun all(cache:MetadataCache):Known<KnownTitle>{complete(cache);return titles(cache).read()}
    suspend fun matched(cache:MetadataCache)=matches(cache).read()
    /** Together with the description itself, in the same transaction. */
    suspend fun put(cache:MetadataCache,key:String,entry:MetadataFilterEntry?)=db.digests().put(listOf(row(cache,key,entry)))
    private fun row(cache:MetadataCache,key:String,entry:MetadataFilterEntry?)=
        MetadataDigestRow(key,0L,cache.crypto.sealBytes(LABEL+key,entry?.let{KnownTitle.of(key,it)}?.let(KnownTitleCodec::encode) ?: KnownTitleCodec.NOTHING))
    /** Descriptions from before build 163 are read once. */
    private suspend fun complete(cache:MetadataCache){
        while(db.digests().descriptions()!=db.digests().count()){
            val missing=db.digests().missing(100);if(missing.isEmpty())return
            currentCoroutineContext().ensureActive()
            val rows=missing.map{key->db.cache().retained(key) to key}.mapNotNull{(row,key)->row?.let{it.savedAt to row(cache,key,cache.entry(it))}}
            // Another screen may replace or remove a description in the meantime; then this one is of no use.
            db.digests().fill(rows)
        }
    }
    /** The first look at once, later ones at most every second: titles that come in one after another belong together. */
    fun changes(cache:MetadataCache):Flow<Known<KnownTitle>> = flow{
        db.invalidationTracker.createFlow("metadata_cache").conflate().collect{emit(all(cache));delay(1000)}
    }.distinctUntilChanged{a,b->a.revision==b.revision}
    fun matchChanges():Flow<Unit> = flow{db.invalidationTracker.createFlow("metadata_cache","metadata_match").conflate().collect{emit(Unit);delay(1000)}}
    suspend fun one(cache:MetadataCache,key:String):KnownTitle?=db.cache().retained(key)?.let(cache::entry)?.let{KnownTitle.of(key,it)}
    private companion object{const val LABEL="known-title:"}
}
internal suspend fun MetadataCache.known()=db.known.all(this)
internal suspend fun MetadataCache.known(key:String)=db.known.one(this,key)
internal fun MetadataCache.knownChanges()=db.known.changes(this)
