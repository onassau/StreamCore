package nl.streamcore

import android.content.Context
import android.os.SystemClock
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.*
import nl.streamcore.ipc.*
import nl.streamcore.ipc.MetadataWire as W

/**
 * The work of one person as text, apart from the catalog and from lists: opening somebody's page adds no title to either.
 * [key] says nothing about who it is; the contents are sealed like all other metadata.
 */
@Entity(tableName="metadata_person")
internal data class PersonRow(@PrimaryKey val key:String,val fetchedAt:Long,val usedAt:Long,val sealed:ByteArray)
@Dao internal interface PersonDao{
    @Query("SELECT * FROM metadata_person WHERE `key`=:key") suspend fun get(key:String):PersonRow?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(row:PersonRow)
    @Query("UPDATE metadata_person SET usedAt=:now WHERE `key`=:key") suspend fun used(key:String,now:Long)
    @Query("DELETE FROM metadata_person WHERE `key` IN (SELECT `key` FROM metadata_person ORDER BY usedAt DESC,`key` LIMIT -1 OFFSET :keep)") suspend fun trim(keep:Int)
    @Query("DELETE FROM metadata_person WHERE fetchedAt<:before") suspend fun prune(before:Long)
    @Query("SELECT COUNT(*) FROM metadata_person") suspend fun count():Int
    @Query("DELETE FROM metadata_person") suspend fun clear()
}
/** A table only: nothing existing is read, changed or removed. */
internal val PERSON_MIGRATION=object:Migration(7,8){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS metadata_person (`key` TEXT NOT NULL PRIMARY KEY, fetchedAt INTEGER NOT NULL, usedAt INTEGER NOT NULL, sealed BLOB NOT NULL)")
    }
}

/** Somebody in the credits, once per person: who both wrote and directed has two [roles]. Without [id] there is only a name. */
internal data class CreditedPerson(val namespace:String,val id:String?,val name:String,val photo:String?,val roles:List<String>)
internal fun creditedPeople(namespace:String,credits:List<MetadataCredit>):List<CreditedPerson> =
    credits.groupBy{it.person ?: "name:"+it.name}.values.map{rows->
        val first=rows.first();CreditedPerson(namespace,first.person,first.name,rows.firstNotNullOfOrNull{it.photo},rows.map{it.role}.filter{it.isNotBlank()}.distinct())
    }

internal data class WorkCount(val available:Int,val total:Int)
internal data class WorkEntry(val title:PersonTitle,val ref:String,val state:Availability,val released:Long?,val found:PhysicalCatalogKey?=null)
/**
 * A person's work beside the user's own catalog. Every title counts once, whatever the person did for it.
 * Not certainly the same title is not available; not out yet does not count at all.
 */
internal data class PersonShelf(val entries:List<WorkEntry>,val films:WorkCount,val series:WorkCount,val attribution:String){
    companion object{
        fun of(entries:List<WorkEntry>,work:PersonWork,now:Long):PersonShelf{
            fun count(kind:String,more:Int):WorkCount{
                val available=entries.count{it.title.kind==kind && it.state==Availability.AVAILABLE}
                return WorkCount(available,entries.count{it.title.kind==kind && (it.state==Availability.AVAILABLE || it.released!=null && it.released<=now)}+more)
            }
            return PersonShelf(entries,count("MOVIE",work.moreFilms),count("SERIES",work.moreSeries),work.attribution)
        }
    }
}
internal fun PersonTitle.item(namespace:String)=ExternalListItem(namespace,externalId,kind,title,originalTitle,year,released,poster=poster)

/** What is known of people, and the one way to ask for more. */
internal class PeopleStore(private val md:MetadataCacheDb,private val crypto:CatalogCrypto,private val clock:()->Long=System::currentTimeMillis){
    data class Known(val work:PersonWork,val stale:Boolean)
    fun key(namespace:String,id:String,language:String)=crypto.identityToken("external-person-v1",namespace,id,language)
    suspend fun read(key:String):Known?{
        val row=md.people().get(key) ?: return null
        val work=runCatching{PeopleCodec.work(crypto.open("person:$key",row.sealed))}.getOrNull() ?: return null
        val now=clock();if(now-row.usedAt !in 0L..MetadataRetention.DAY)md.people().used(key,now)
        return Known(work,now-row.fetchedAt !in 0L..FRESH)
    }
    suspend fun save(key:String,work:PersonWork){
        val now=clock()
        md.people().put(PersonRow(key,now,now,crypto.seal("person:$key",PeopleCodec.work(work))))
        md.people().trim(MAX_PEOPLE)
    }
    companion object{
        /** Text only, about 10 KB for a long career. Whoever was looked at longest ago makes room. */
        const val MAX_PEOPLE=300
        const val FRESH=30*MetadataRetention.DAY
    }
}
internal object People{
    /** One person at a time; the first one that was on screen goes first. */
    private val gate=PriorityGate()
    private const val MAX_WAIT=60L
    private const val PAUSE=60_000L
    fun store(context:Context)=PeopleStore(MetadataCacheDb.get(context),Store(context).catalogCrypto())
    fun problem(e:Exception)=if((e as? MetadataServiceError)?.status==W.INCOMPATIBLE)tr("Werk de add-on bij om dit te zien.") else extensionError(e)
    private suspend fun ask(client:MetadataServiceClient,namespace:String,id:String,language:String):PersonWork{
        var tries=0
        while(true){
            try{return client.personWork(namespace,id,language)}
            catch(e:MetadataServiceError){
                if(e.status!=W.RATE_LIMIT || e.retrySeconds>MAX_WAIT || ++tries>2)throw e
                delay(e.retrySeconds.coerceAtLeast(1L)*1000)
            }
        }
    }
    private data class Failure(val at:Long,val e:Exception,val count:Int)
    /** What went wrong last. A row of people does not ask an add-on that is away once for each of them; one person who fails does not stop the rest. */
    @Volatile private var failure:Failure?=null
    private fun failed(e:Exception):Exception{
        val status=(e as? MetadataServiceError)?.status
        failure=Failure(SystemClock.elapsedRealtime(),e,if(status!=null && status!=W.FAILED)2 else (failure?.count ?: 0)+1);return e
    }
    /** Null when fetching is paused. What was asked for is also stored when the user has already moved on. */
    suspend fun fetch(context:Context,person:CreditedPerson,language:String,page:Boolean):PersonWork?{
        val id=requireNotNull(person.id);val store=withContext(Dispatchers.IO){store(context)}
        val key=withContext(Dispatchers.IO){store.key(person.namespace,id,language)}
        return gate.withLock(if(page)0 else 1){
            // Another card with the same person may have been first.
            withContext(Dispatchers.IO){store.read(key)}?.takeIf{!it.stale}?.let{return@withLock it.work}
            if(!page)failure?.let{if(it.count>=2 && SystemClock.elapsedRealtime()-it.at in 0L..PAUSE)throw it.e}
            ProcessTrace.awaitExecution()
            try{withContext(NonCancellable){
                PriorityExecution.run(0){
                    ProcessTrace.run(TraceTask("person:$key","P0",TraceType.METADATA,person.name),tr("Films en series ophalen"),{w:PersonWork->TraceResult.SUCCESS to tr("{0} titels ontvangen",w.titles.size)}){
                        val work=Collections.request(context){ask(it,person.namespace,id,language)}
                        withContext(Dispatchers.IO){store.save(key,work)}
                        work
                    }
                }
            }.also{failure=null}}
            catch(e:TimeoutCancellationException){throw failed(e)}
            catch(e:CancellationException){throw e}
            catch(e:Exception){throw failed(e)}
        }
    }
    /**
     * Titles that were stored by an older add-on have names without people behind them. True once such a title can be
     * completed: the add-on of now knows people, and was installed after the title was stored. So each title is asked at most once.
     */
    suspend fun canComplete(context:Context,choice:ExtensionChoice,cached:CachedMetadata):Boolean{
        val credits=cached.record.extended?.let{it.cast+it.crew}.orEmpty()
        if(credits.isEmpty() || credits.any{it.person!=null})return false
        val since=withContext(Dispatchers.IO){runCatching{context.packageManager.getPackageInfo(choice.component.packageName,0).lastUpdateTime}.getOrNull()} ?: return false
        if(cached.savedAt>=since)return false
        val prefs=context.getSharedPreferences("metadata_people",Context.MODE_PRIVATE);val version=choice.component.packageName+":"+since
        if(prefs.getString("asked",null)!=version){
            val able=try{Collections.request(context){it.status();it.offers(PeopleWire.CAPABILITY)}}
                catch(e:TimeoutCancellationException){return false}catch(e:CancellationException){throw e}catch(_:Exception){return false}
            prefs.edit().putString("asked",version).putBoolean("able",able).apply()
        }
        return prefs.getBoolean("able",false)
    }
}
