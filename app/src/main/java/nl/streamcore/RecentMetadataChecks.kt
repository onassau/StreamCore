package nl.streamcore

import android.content.Context
import androidx.room.withTransaction

/**
 * The one place that says whether something was already looked up or compared, for every screen and for background work.
 * An answer holds for as long as the question is the same: another title, poster, rule or add-on, or a stream that was added
 * to or removed from this title, gives another key. Only a question that could not be asked is repeated soon.
 */
internal object RecentMetadataChecks{
    const val RETRY=60*60*1000L
    /** The owner's choice (30 December 2026): a week. */
    const val TTL=7*24*RETRY
    private var cleanupAt=0L
    /** [until]: how much longer the answer must hold. */
    suspend fun recent(db:MetadataCacheDb,keys:List<String>,now:Long=System.currentTimeMillis(),until:Long=0L):Boolean =
        keys.isNotEmpty() && db.cache().recentChecks(keys,now,now+until)>0
    /** There were candidates, but none was certain. Holds for work that starts by itself; an opened title is still looked up, so its user can choose. */
    private fun unsure(keys:List<String>)=keys.map{stableId("unsure",it)}
    suspend fun recentAutomatic(db:MetadataCacheDb,keys:List<String>,now:Long=System.currentTimeMillis())=recent(db,keys+unsure(keys),now)
    /** [settled]: everything that could decide was there. Otherwise the connection failed halfway. */
    suspend fun undecided(db:MetadataCacheDb,keys:List<String>,settled:Boolean,now:Long=System.currentTimeMillis())=
        completed(db,unsure(keys),now,if(settled)TTL else RETRY)
    /** The picture of a stream that could not be compared. [locator] changes with the picture. */
    fun posterKey(locator:String)=stableId("poster-unusable",locator,PosterMatching.VERSION.toString())
    suspend fun completed(db:MetadataCacheDb,keys:List<String>,now:Long=System.currentTimeMillis(),wait:Long=TTL){
        db.withTransaction{
            db.cache().putChecks(keys.distinct().map{MetadataCheckRow(it,now+wait,now)})
            if(now-cleanupAt>=60_000 || now<cleanupAt){
                db.cache().pruneChecks(now);db.cache().trimChecks();cleanupAt=now
            }
        }
    }
    /** The streams that carry this title now. */
    suspend fun company(context:Context,kind:String,title:String)=stableId("company",*CatalogDb.open(context).catalog().titleStreams(kind,title).toTypedArray())
    /** [company]: from [company], for a caller that asks about many streams of one title. */
    suspend fun keys(context:Context,media:Media,choice:ExtensionChoice,language:String,learned:Set<String>,company:String?=null):List<String>{
        val query=presentationMetadataQuery(media,language,learned)
        // A newer version of the add-on may know better.
        val version=runCatching{context.packageManager.getPackageInfo(choice.component.packageName,0).longVersionCode}.getOrDefault(0L)
        val evidence=stableId("evaluation-v4",choice.component.flattenToString(),choice.fingerprint,version.toString(),language,
            SearchNormalizer.normalize(query.title),query.year.toString(),media.kind.name,
            ResourcePreferences(context).posterMode().toString(),PosterMatching.VERSION.toString(),learned.sorted().joinToString("|"))
        val physical=stableId("stream-evaluation",evidence,metadataCacheKey(media,language),company ?: company(context,media.kind.name,media.identity().key),media.url,media.logo,*media.artworkAlternatives.toTypedArray())
        // A missing physical match cannot be satisfied by a marker from a different stream.
        return listOf(physical)
    }
}
