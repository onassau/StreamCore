package nl.streamcore

import android.content.Context
import android.util.Base64
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.distinctUntilChanged
import org.json.JSONObject

@Entity(tableName="metadata_cache")
internal data class MetadataCacheRow(@PrimaryKey val key:String,val expiresAt:Long,val savedAt:Long,val sealed:ByteArray)

@Entity(tableName="metadata_check",indices=[Index(value=["expiresAt"])])
internal data class MetadataCheckRow(@PrimaryKey val key:String,val expiresAt:Long,val checkedAt:Long)

@Entity(tableName="metadata_match")
internal data class MetadataMatchRow(@PrimaryKey val key:String,val savedAt:Long,val sealed:ByteArray)

internal data class MetadataRowChange(val expiresAt:Long,val savedAt:Long,val bytes:Long,val matchSavedAt:Long?)
/** [poster] and [backdrop]: false when the title has one that made room for others. It comes back when the title is looked up again. */
internal data class CachedMetadata(val record:MetadataRecord,val stale:Boolean,val savedAt:Long,val poster:Boolean=true,val backdrop:Boolean=true){
    /** Nothing has to be fetched to show a card. */
    val complete get()=!stale && poster
}
internal data class MetadataFilterEntry(val record:MetadataRecord,val identity:MetadataFilterIdentity?,val language:String?)

/** How many descriptions stay (owner decision, 30 December 2026): a whole large catalog. Only text; the pictures are in [PictureStore]. */
internal const val METADATA_TITLES=50_000
/** A film of years ago hardly changes; what is new or still running does. */
internal fun metadataFresh(record:MetadataRecord,now:Long):Long{
    val year=java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneOffset.UTC).year
    return if(record.kind=="MOVIE" && record.year!=null && record.year<year-1)30*86_400_000L else MetadataProtocol.TTL
}

@Dao internal interface MetadataCacheDao {
    @Query("SELECT COUNT(*) FROM metadata_check WHERE `key` IN (:keys) AND expiresAt>:until AND checkedAt<=:now")
    suspend fun recentChecks(keys:List<String>,now:Long,until:Long):Int
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putChecks(rows:List<MetadataCheckRow>)
    @Query("DELETE FROM metadata_check WHERE expiresAt<=:now OR checkedAt>:now") suspend fun pruneChecks(now:Long)
    @Query("DELETE FROM metadata_check WHERE `key` IN (SELECT `key` FROM metadata_check ORDER BY checkedAt DESC LIMIT -1 OFFSET 100000)") suspend fun trimChecks()
    @Query("DELETE FROM metadata_check") suspend fun clearChecks()
    @Query("SELECT * FROM metadata_cache WHERE `key`=:key AND expiresAt>:now LIMIT 1")
    suspend fun get(key:String,now:Long):MetadataCacheRow?
    @Query("SELECT * FROM metadata_cache WHERE `key`=:key LIMIT 1") suspend fun retained(key:String):MetadataCacheRow?
    @Query("DELETE FROM metadata_cache WHERE `key` IN (:keys)") suspend fun removePayloads(keys:List<String>)
    @Query("SELECT c.expiresAt,c.savedAt,length(c.sealed) AS bytes,m.savedAt AS matchSavedAt FROM metadata_cache c LEFT JOIN metadata_match m ON m.`key`=c.`key` WHERE c.`key`=:key")
    fun changes(key:String):kotlinx.coroutines.flow.Flow<MetadataRowChange?>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(row:MetadataCacheRow)
    @Query("DELETE FROM metadata_cache WHERE `key`=:key") suspend fun remove(key:String)
    @Query("DELETE FROM metadata_cache WHERE expiresAt<=:now") suspend fun prune(now:Long)
    /** Every write gives a row the highest number, so the lowest ones were stored longest ago. */
    @Query("SELECT `key` FROM metadata_cache ORDER BY rowid DESC LIMIT -1 OFFSET :keep") suspend fun beyond(keep:Int):List<String>
    @Query("SELECT `key` FROM metadata_cache WHERE savedAt<:before") suspend fun olderThan(before:Long):List<String>
    @Query("DELETE FROM metadata_cache") suspend fun clear()
    @Query("SELECT * FROM metadata_match WHERE `key`=:key") suspend fun match(key:String):MetadataMatchRow?
    @Query("SELECT * FROM metadata_match WHERE `key` IN (:keys)") suspend fun matches(keys:List<String>):List<MetadataMatchRow>
    @Query("SELECT * FROM metadata_cache WHERE `key` IN (:keys)") suspend fun evidenceRecords(keys:List<String>):List<MetadataCacheRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putMatch(row:MetadataMatchRow)
    @Query("DELETE FROM metadata_match WHERE `key`=:key") suspend fun removeMatch(key:String)
    @Query("DELETE FROM metadata_match") suspend fun clearMatches()
    @Query("SELECT COUNT(*) FROM metadata_match") suspend fun matchCount():Int
    @Query("SELECT `key` FROM metadata_match") suspend fun matchKeys():List<String>
}
@Database(entities=[MetadataCacheRow::class,MetadataMatchRow::class,MetadataCheckRow::class,
    KnowledgeRequestRow::class,KnowledgePeerRow::class,KnowledgeDecisionRow::class,KnowledgeAuditRow::class,
    KnowledgeChangeRow::class,MetadataLinkRow::class,MetadataRatingRow::class,PersonRow::class,MetadataDigestRow::class],version=10,exportSchema=false)
internal abstract class MetadataCacheDb:RoomDatabase(){
    abstract fun cache():MetadataCacheDao
    abstract fun knowledge():KnowledgeDao
    abstract fun links():MetadataLinkDao
    abstract fun ratings():MetadataRatingDao
    abstract fun people():PersonDao
    abstract fun digests():MetadataDigestDao
    /** What is known about all titles at once; see [KnownTitles]. */
    internal val known by lazy{KnownTitles(this)}
    /** Without a place for pictures they stay inside the description, as before build 161. */
    internal var pictures:(()->PictureStore)?=null
    internal val writes=java.util.concurrent.atomic.AtomicInteger()
    companion object {
        val MIGRATION_1_2=object:Migration(1,2){
            override fun migrate(db:SupportSQLiteDatabase){db.execSQL("CREATE TABLE IF NOT EXISTS metadata_match (`key` TEXT NOT NULL PRIMARY KEY, savedAt INTEGER NOT NULL, sealed BLOB NOT NULL)")}
        }
        val MIGRATION_2_3=object:Migration(2,3){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS metadata_check (`key` TEXT NOT NULL PRIMARY KEY, expiresAt INTEGER NOT NULL, checkedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_metadata_check_expiresAt ON metadata_check(expiresAt)")
            }
        }
        val MIGRATION_3_4=object:Migration(3,4){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_request (`ref` TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, source TEXT NOT NULL, id TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, state TEXT NOT NULL, targets TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_request_kind_source_id ON knowledge_request(kind,source,id)")
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_peer (`ref` TEXT NOT NULL, peer TEXT NOT NULL, label TEXT NOT NULL, state TEXT NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(`ref`,peer))")
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_decision (`key` TEXT NOT NULL PRIMARY KEY, item TEXT NOT NULL, status TEXT NOT NULL, updatedAt INTEGER NOT NULL, sealed BLOB NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_decision_item ON knowledge_decision(item)")
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_audit (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `at` INTEGER NOT NULL, `action` TEXT NOT NULL, outcome TEXT NOT NULL, amount INTEGER NOT NULL)")
            }
        }
        val MIGRATION_4_5=object:Migration(4,5){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_change (kind TEXT NOT NULL, source TEXT NOT NULL, id TEXT NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(kind,source,id))")
            }
        }
        val MIGRATION_5_6=METADATA_LINK_MIGRATION
        val MIGRATION_6_7=RATING_MIGRATION
        val MIGRATION_7_8=PERSON_MIGRATION
        val MIGRATION_8_9=DIGEST_MIGRATION
        val MIGRATION_9_10=KNOWN_TITLES_MIGRATION
        @Volatile private var instance:MetadataCacheDb?=null
        fun get(context:Context):MetadataCacheDb=instance ?: synchronized(this){
            instance ?: Room.databaseBuilder(context.applicationContext,MetadataCacheDb::class.java,"metadata-cache.db").addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6,MIGRATION_6_7,MIGRATION_7_8,MIGRATION_8_9,MIGRATION_9_10).build().also{db->val app=context.applicationContext;db.pictures={PictureStore.get(app)};instance=db}
        }
    }
}

private const val POSTER="posterRef"
private const val BACKDROP="backdropRef"
/** Text gets much smaller before it is sealed; afterwards nothing can be gained. What was stored before build 161 starts with a brace. */
internal fun sealMetadata(crypto:CatalogCrypto,key:String,json:String)=crypto.sealBytes("metadata:"+key,packText(json))
internal fun openMetadata(crypto:CatalogCrypto,key:String,sealed:ByteArray)=unpackText(crypto.openBytes("metadata:"+key,sealed))
internal fun packText(text:String):ByteArray{
    val out=java.io.ByteArrayOutputStream()
    val deflater=java.util.zip.Deflater(java.util.zip.Deflater.BEST_COMPRESSION)
    try{java.util.zip.DeflaterOutputStream(out,deflater).use{it.write(text.toByteArray(Charsets.UTF_8))}}finally{deflater.end()}
    return out.toByteArray()
}
internal fun unpackText(bytes:ByteArray):String=(if(bytes.firstOrNull()=='{'.code.toByte())bytes else java.util.zip.InflaterInputStream(bytes.inputStream()).use{it.readBytes()}).toString(Charsets.UTF_8)

internal class MetadataCache(internal val db:MetadataCacheDb,internal val crypto:CatalogCrypto,private val catalog:CatalogDb?=null){
    /** Unpublish only the exact active bucket, before changing its evidence. Unknown locator fails closed. */
    private suspend fun invalidateLocator(identity:MetadataFilterIdentity?,invalidateAll:()->Unit){
        val cat=catalog
        if(cat==null || identity==null){invalidateAll();return}
        cat.withTransaction{
            val title=cat.catalog().identityBucketForLocator(identity.source,identity.id,identity.kind,identity.title,identity.releaseDate)
            if(title.isNullOrBlank())invalidateAll()
            else{
                val dao=cat.identityIndex()
                dao.unpublish(identity.kind,title)
                // In front of what else is on screen, but not before it: the lookups of the other cards go on meanwhile.
                // The 0 marks a title that was just matched: ProgressiveIdentityRunner compares it without waiting for posters.
                dao.putPending(listOf(PendingIdentity(identity.kind,title,1,0L)))
                dao.trimQueue()
            }
        }
    }
    private suspend fun link(key:String,identity:MetadataFilterIdentity?,match:RememberedMetadataMatch){
        if(identity==null)db.links().remove(key)
        else db.links().put(MetadataLinkRow(key,crypto.externalRef(match.provider,match.kind,match.externalId),crypto.externalSpace(match.provider),identity.source,identity.kind,identity.id))
    }
    /** Matches from before the link table. A match has no locator; its item is found through the visible catalog. */
    suspend fun backfillLinks(rows:List<MetadataFilterIdentity>,unlinked:Set<String>){
        for(identity in rows)for(language in metadataLanguages.keys){
            val key=identity.key(language)
            if(key in unlinked)match(key)?.let{link(key,identity,it)}
        }
    }
    suspend fun read(key:String,now:Long=System.currentTimeMillis()):MetadataRecord?{
        return readState(key,now)?.record
    }
    suspend fun readState(key:String,now:Long=System.currentTimeMillis()):CachedMetadata?{
        val row=db.cache().retained(key) ?: return null
        val json=json(row) ?: return null;val record=record(json) ?: return null
        return CachedMetadata(record,row.expiresAt<=now,row.savedAt,!json.has(POSTER) || record.posterBase64!=null,!json.has(BACKDROP) || record.details?.backdropBase64!=null)
    }
    /** Speaks only when this title itself was stored, replaced or removed. */
    fun changes(key:String)=db.cache().changes(key).distinctUntilChanged()
    suspend fun row(key:String)=db.cache().retained(key)
    /** Whether a card of this title needs nothing, without opening its pictures. */
    suspend fun complete(key:String,now:Long=System.currentTimeMillis()):Boolean{
        val row=db.cache().retained(key)?.takeIf{it.expiresAt>now} ?: return false
        val json=json(row) ?: return false
        return !json.has(POSTER) || db.pictures?.invoke()?.has(json.getString(POSTER))==true
    }
    fun decode(row:MetadataCacheRow):MetadataRecord?=json(row)?.let(::record)
    private fun json(row:MetadataCacheRow)=runCatching{JSONObject(openMetadata(crypto,row.key,row.sealed))}.getOrNull()
    /** The description with the pictures that are still here. */
    private fun record(json:JSONObject):MetadataRecord?=runCatching{
        for((ref,field) in listOf(POSTER to "poster",BACKDROP to "backdrop"))json.optString(ref).takeIf{it.isNotEmpty()}
            ?.let{db.pictures?.invoke()?.read(it)}?.let{json.put(field,Base64.encodeToString(it.bytes,Base64.NO_WRAP))}
        decodeJson(json)
    }.getOrNull()
    /** Named after its content: versions and languages with the same picture share one file. */
    private fun keepPicture(encoded:String,kind:String):String?=runCatching{
        val store=requireNotNull(db.pictures).invoke();val bytes=Base64.decode(encoded,Base64.NO_WRAP)
        val ref=kind+java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
        ref.takeIf{store.has(it) || store.write(it,bytes)}
    }.getOrNull()
    suspend fun filterEntry(key:String,now:Long):MetadataFilterEntry?{
        return db.cache().retained(key)?.let(::entry)
    }
    /** Without its pictures. */
    internal fun entry(row:MetadataCacheRow)=json(row)?.let{j->j.remove("poster");j.remove("backdrop");runCatching{filterEntry(row.key,j)}.getOrNull()}
    private fun filterEntry(key:String,j:JSONObject):MetadataFilterEntry?{
        val record=decodeJson(j) ?: return null
        val l=j.optJSONObject("locator")
        val lang=l?.optString("language")
        val identity=l?.let{MetadataFilterIdentity(it.getString("source"),it.getString("id"),it.getString("title"),
            it.getString("kind"),if(it.isNull("releaseDate"))null else it.getLong("releaseDate"))}
        if(identity!=null && (lang==null || identity.key(lang)!=key || identity.kind!=record.kind))return null
        return MetadataFilterEntry(record,identity,lang)
    }
    suspend fun save(key:String,record:MetadataRecord,now:Long=System.currentTimeMillis(),
        identity:MetadataFilterIdentity?=null,language:String?=null,match:RememberedMetadataMatch?=null,
        refreshOf:CachedMetadata?=null,expectedMatch:RememberedMetadataMatch?=null,requireUnchanged:Boolean=false,guard:(suspend ()->Boolean)?=null,lease:(()->Unit)?=null):Boolean{
        require(match==null || match.valid() && match.externalId==record.externalId && match.provider==record.provider && match.kind==record.kind)
        require(identity==null || language!=null && identity.key(language)==key && identity.kind==record.kind)
        require(record.valid())
        val j=encodeJson(record)
        if(db.pictures!=null)for((ref,field) in listOf(POSTER to "poster",BACKDROP to "backdrop")){
            // One that cannot be kept is left out: a reference to nothing would ask for it again and again.
            j.optString(field).takeIf{it.isNotEmpty()}?.let{keepPicture(it,if(ref==BACKDROP)PictureStore.WIDE else "metadata:")}?.let{j.put(ref,it)}
            j.remove(field)
        }
        if(identity!=null)j.put("locator",JSONObject().put("source",identity.source).put("id",identity.id)
            .put("title",identity.title).put("kind",identity.kind).put("releaseDate",identity.releaseDate ?: JSONObject.NULL).put("language",language))
        var committed=false
        val write:suspend (()->Unit)->Unit = write@{ invalidateAll ->
            if(guard!=null && !guard())return@write
            // The user said that this stream is another title. Only the user can come back on that.
            if(identity!=null && match!=null){
                val ref=crypto.externalRef(match.provider,match.kind,match.externalId)
                if(ref in refused(identity)){if(match.origin=="MANUAL")catalog!!.collections().undecide(ref,identity.source,identity.id) else return@write}
            }
            // All production cache mutations share this lease; do not invalidate on failed CAS.
            if(requireUnchanged || refreshOf!=null){
                val current=db.cache().retained(key)
                if(this@MetadataCache.match(key)!=expectedMatch || (refreshOf==null && current!=null) ||
                    (refreshOf!=null && (current==null || current.savedAt!=refreshOf.savedAt || decode(current)!=refreshOf.record)))return@write
            }
            invalidateLocator(identity,invalidateAll)
        db.withTransaction {
            val before=if(match==null)null else this@MetadataCache.match(key)
            if(match!=null && db.cache().match(key)==null)require(db.cache().matchCount()<100_000){tr("Limiet opgeslagen matches bereikt")}
            db.cache().put(MetadataCacheRow(key,now+metadataFresh(record,now),now,sealMetadata(crypto,key,j.toString())))
            db.known.put(this@MetadataCache,key,MetadataFilterEntry(record,identity,language.takeIf{identity!=null}))
            // Counting is for now and then, not for every title.
            if(db.writes.getAndIncrement()%64==0){
                for(batch in db.cache().beyond(METADATA_TITLES).filter{it!=key}.chunked(128)){
                    // Removing a description without a match can remove identity evidence. Durable matches survive.
                    if(db.cache().matches(batch).size<batch.size)invalidateAll()
                    db.cache().removePayloads(batch);batch.forEach(db.known::forget)
                }
            }
            if(match==null)db.cache().removeMatch(key)
            else {
                db.cache().putMatch(MetadataMatchRow(key,now,crypto.seal("metadata-match:"+key,match.json())))
                link(key,identity,match)
                if(identity!=null && match.origin in OWN_ORIGINS && (before==null || !before.sameIdentity(match) || before.origin!=match.origin))
                    db.knowledge().putChange(KnowledgeChangeRow(identity.kind,identity.source,identity.id,now))
            }
        }
        committed=true
        }
        if(lease==null)IdentityPublication.mutateScoped(write) else write(lease)
        return committed
    }
    suspend fun match(key:String):RememberedMetadataMatch?=db.cache().match(key)?.let{row->
        runCatching{RememberedMetadataMatch.decode(crypto.open("metadata-match:"+key,row.sealed))}.getOrNull()
    }
    /** All-or-nothing commit of received identities. Payloads are only removed when a different
     * automatic identity is replaced; a received description follows separately. False means local evidence changed; the caller must re-evaluate. */
    suspend fun commitPeers(writes:List<PeerWrite>,observed:Map<String,RememberedMetadataMatch?>,
        decisions:List<KnowledgeDecisionRow>,audit:List<KnowledgeAuditRow>,guard:suspend ()->Boolean):Boolean{
        require(writes.size<=BundleWire.MAX_WRITES && decisions.size<=BundleWire.MAX_WRITES)
        require(writes.all{it.match.valid() && it.match.peer && it.match.kind==it.identity.kind})
        var committed=false
        IdentityPublication.mutateScoped{invalidateAll->
            if(!guard() || observed.any{(key,value)->match(key)!=value})return@mutateScoped
            for(w in writes)invalidateLocator(w.identity,invalidateAll)
            val now=System.currentTimeMillis()
            db.withTransaction{
                require(db.cache().matchCount()+writes.size<=100_000){tr("Limiet opgeslagen matches bereikt")}
                for(w in writes.filter{it.replace})for(l in metadataLanguages.keys){
                    db.cache().remove(w.identity.key(l));db.cache().removeMatch(w.identity.key(l));db.known.forget(w.identity.key(l))
                }
                for(w in writes){
                    val key=w.identity.key(w.language)
                    db.cache().putMatch(MetadataMatchRow(key,now,crypto.seal("metadata-match:"+key,w.match.json())))
                    link(key,w.identity,w.match)
                }
                decisions.forEach{db.knowledge().putDecision(it)}
                audit.forEach{db.knowledge().audit(it)}
                db.knowledge().trimDecisions();db.knowledge().trimAudit()
            }
            committed=true
        }
        return committed
    }
    /** Explicit local decision over a received conflict: old identities and their descriptions are
     * replaced in every language, so no contradicting evidence remains for this physical item. */
    suspend fun replaceByUser(identity:MetadataFilterIdentity,language:String,match:RememberedMetadataMatch,decision:KnowledgeDecisionRow)=
        IdentityPublication.mutateScoped{invalidateAll->
            require(match.valid() && match.origin=="MANUAL" && match.kind==identity.kind && language in metadataLanguages)
            invalidateLocator(identity,invalidateAll)
            val key=identity.key(language)
            db.withTransaction{
                for(l in metadataLanguages.keys){db.cache().remove(identity.key(l));db.cache().removeMatch(identity.key(l));db.known.forget(identity.key(l))}
                db.cache().putMatch(MetadataMatchRow(key,System.currentTimeMillis(),crypto.seal("metadata-match:"+key,match.json())))
                link(key,identity,match)
                db.knowledge().putDecision(decision)
                db.knowledge().audit(KnowledgeAuditRow(at=System.currentTimeMillis(),action="REVIEW",outcome="ACCEPTED",amount=1))
            }
        }
    private suspend fun bucket(i:MetadataFilterIdentity)=catalog?.catalog()?.identityBucketForLocator(i.source,i.id,i.kind,i.title,i.releaseDate)?.takeIf{it.isNotBlank()}
        ?: mediaIdentity(i.kind,i.title,i.releaseDate).key
    /** The titles that the user said this stream is not. A provider number that was given to another title starts anew. */
    suspend fun refused(identity:MetadataFilterIdentity):Set<String>{
        val rows=catalog?.collections()?.refusals(listOf(identity.source),listOf(identity.id)).orEmpty();if(rows.isEmpty())return emptySet()
        val title=bucket(identity)
        return rows.filter{it.identityTitle==title}.map{it.ref}.toSet()
    }
    /** The user says that this stream is not this title: what was stored because it seemed so goes, in every language, and it does not come back by itself. */
    suspend fun refuse(identity:MetadataFilterIdentity,provider:String,externalId:String)=IdentityPublication.mutateScoped{invalidateAll->
        invalidateLocator(identity,invalidateAll)
        requireNotNull(catalog).collections().decide(ExternalDecisionRow(crypto.externalRef(provider,identity.kind,externalId),identity.source,identity.id,
            bucket(identity),"REJECT",System.currentTimeMillis()))
        for(language in metadataLanguages.keys){
            val key=identity.key(language);val match=match(key)
            val same=if(match!=null)match.provider==provider && match.externalId==externalId
                else readState(key)?.record?.let{it.provider==provider && it.externalId==externalId}==true
            if(same)forget(key)
        }
    }
    /** The user says that this stream is this title after all. */
    suspend fun accept(identity:MetadataFilterIdentity,language:String,record:MetadataRecord,match:RememberedMetadataMatch,sourceYear:Int?):Boolean{
        IdentityPublication.mutateScoped{invalidateAll->invalidateLocator(identity,invalidateAll);for(l in metadataLanguages.keys)forget(identity.key(l))}
        return save(identity.key(language),record,identity=identity,language=language,match=match.copy(sourceYear=sourceYear,origin="MANUAL"))
    }
    private suspend fun forget(key:String){
        db.withTransaction{db.cache().remove(key);db.cache().removeMatch(key);db.links().remove(key)}
        db.known.forget(key)
    }
    suspend fun remove(key:String,identity:MetadataFilterIdentity?=null,language:String?=null)=IdentityPublication.mutateScoped{invalidateAll->
        require(identity==null || language!=null && identity.key(language)==key)
        invalidateLocator(identity,invalidateAll)
        db.withTransaction{db.cache().remove(key);db.cache().removeMatch(key)}
        db.known.forget(key)
    }
    /** Removes descriptions that were delivered before [before]. The match stays, so the title is fetched again when it is shown. */
    suspend fun expire(before:Long):Int{
        val old=db.cache().olderThan(before);if(old.isEmpty())return 0
        IdentityPublication.mutateScoped{invalidateAll->db.withTransaction{
            for(batch in old.chunked(128)){
                // A description without a match can be the only identity evidence of a title.
                if(db.cache().matches(batch).size<batch.size)invalidateAll()
                db.cache().removePayloads(batch);batch.forEach(db.known::forget)
            }
        }}
        return old.size
    }
    suspend fun clear()=IdentityPublication.mutate{db.pictures?.invoke()?.clear();db.withTransaction{db.cache().clear();db.cache().clearMatches();db.cache().clearChecks();db.ratings().clear();db.people().clear()};db.known.clear()}
    companion object{
        /** Record only: no locator, provider item, account or profile. */
        fun encodeJson(record:MetadataRecord)=JSONObject().put("provider",record.provider).put("externalId",record.externalId)
            .put("title",record.title).put("kind",record.kind).put("year",record.year ?: JSONObject.NULL)
            .put("overview",record.overview).put("rating",record.rating ?: JSONObject.NULL).put("votes",record.votes ?: JSONObject.NULL)
            .apply{
                record.posterBase64?.let{put("poster",it)}
                record.extended?.let{put("extended",MetadataExtendedCodec.encode(it))}
                record.details?.let{d->put("details",MetadataDetailCodec.encode(d));d.backdropBase64?.let{put("backdrop",it)}}
            }
        fun decodeJson(j:JSONObject):MetadataRecord? =
                MetadataRecord(j.getString("provider"),j.getString("externalId"),j.getString("title"),j.getString("kind"),
                    j.optInt("year").takeIf{it!=0},j.getString("overview"),
                    if(j.isNull("rating"))null else j.getDouble("rating"),
                    if(j.isNull("votes"))null else j.getInt("votes"),
                    j.optString("poster","").takeUnless{it.isBlank() || it=="null"},
                    MetadataDetailCodec.parse(j.optString("details","").takeIf{it.isNotBlank()},j.getString("kind"),j.optString("backdrop","").takeIf{it.isNotBlank()}),
                    MetadataExtendedCodec.parse(j.optString("extended","").takeIf{it.isNotBlank()})).takeIf{it.valid()}
        /** Identities found or chosen here; received knowledge is never passed on by itself. */
        val OWN_ORIGINS=setOf("MANUAL","AUTO_TITLE","AUTO_VISUAL")
    }
}
