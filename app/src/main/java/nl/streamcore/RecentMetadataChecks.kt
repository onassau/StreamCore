package nl.streamcore

import android.content.Context
import androidx.room.withTransaction

/** Separate from positive cache: completed evaluations only; no failure/cancellation marker. */
internal object RecentMetadataChecks{
    const val TTL=24*60*60*1000L
    private var cleanupAt=0L
    suspend fun recent(db:MetadataCacheDb,keys:List<String>,now:Long=System.currentTimeMillis()):Boolean =
        keys.isNotEmpty() && db.cache().recentChecks(keys,now)>0
    suspend fun completed(db:MetadataCacheDb,keys:List<String>,now:Long=System.currentTimeMillis()){
        db.withTransaction{
            db.cache().putChecks(keys.distinct().map{MetadataCheckRow(it,now+TTL,now)})
            if(now-cleanupAt>=60_000 || now<cleanupAt){
                db.cache().pruneChecks(now);db.cache().trimChecks();cleanupAt=now
            }
        }
    }
    suspend fun keys(context:Context,media:Media,choice:ExtensionChoice,language:String,sources:List<String>,learned:Set<String>):List<String>{
        val query=presentationMetadataQuery(media,language,learned)
        val evidence=stableId("evaluation-v3",choice.component.flattenToString(),choice.fingerprint,language,
            SearchNormalizer.normalize(query.title),query.year.toString(),media.kind.name,
            ResourcePreferences(context).posterMode().toString(),PosterMatching.VERSION.toString(),learned.sorted().joinToString("|"))
        val physical=stableId("stream-evaluation",evidence,metadataCacheKey(media,language),media.url,media.logo,*media.artworkAlternatives.toTypedArray())
        // A missing physical match cannot be satisfied by a marker from a different stream.
        return listOf(physical)
    }
}
