package nl.streamcore

import androidx.room.*
import org.json.JSONObject

/** Phase one: default local profile. No cross-stream or remote identity is implied. */
internal const val DEFAULT_WATCH_PROFILE="local-default"
internal data class WatchProgress(
    val source:String,val id:String,val kind:MediaKind,val locator:String,
    val position:Long,val duration:Long?,val lastPlayed:Long,val title:String,
    val seriesId:String="",val season:Int=0,val episode:Int=0,
    val seen:Boolean=false,val deleted:Boolean=false,val recorded:Boolean=true,val revision:Long=lastPlayed,
    val seenDecisionAt:Long=0L
){
    fun matches(m:Media)=source==m.source && id==m.id && kind==m.kind && locator==watchLocator(m)
    fun resume():Long=if(deleted)0L else position.takeIf{duration==null || it<duration} ?: 0L
    fun fraction():Float?=if(deleted)null else duration?.takeIf{it>0}?.let{(position.toDouble()/it).coerceIn(0.0,1.0).toFloat()}
}

internal fun watchLocator(m:Media)=stableId("watch-locator-v1",m.source,m.kind.name,m.id,m.url,
    m.identity().key,m.identity().year?.toString().orEmpty(),m.seriesId,m.season.toString(),m.episode.toString())
internal fun watchKey(source:String,id:String)=stableId("watch-physical-v1",source,id)
internal fun watchKey(m:Media)=watchKey(m.source,m.id)
internal fun watchCheckpoint(m:Media,position:Long,duration:Long,now:Long):WatchProgress? {
    if(m.kind !in setOf(MediaKind.MOVIE,MediaKind.EPISODE) || position<0 || now<=0)return null
    val known=duration.takeIf{it>0}
    return WatchProgress(m.source,m.id,m.kind,watchLocator(m),if(known!=null)position.coerceAtMost(known) else position,
        known,now,m.displayTitle(),m.seriesId,m.season,m.episode)
}

@Entity(tableName="watch_progress",primaryKeys=["profile","physicalKey"])
data class WatchProgressRow(val profile:String,val physicalKey:String,val sealed:ByteArray)

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress WHERE profile=:profile") suspend fun read(profile:String):List<WatchProgressRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(row:WatchProgressRow)
}

internal fun WatchProgress.toRow(crypto:CatalogCrypto,profile:String=DEFAULT_WATCH_PROFILE):WatchProgressRow{
    val key=watchKey(source,id)
    val raw=JSONObject().put("source",source).put("id",id).put("kind",kind.name).put("locator",locator)
        .put("position",position).put("duration",duration ?: JSONObject.NULL).put("lastPlayed",lastPlayed)
        .put("schema",2).put("seen",seen).put("deleted",deleted).put("recorded",recorded).put("revision",revision).put("seenDecisionAt",seenDecisionAt)
        .put("title",title).put("series",seriesId).put("season",season).put("episode",episode)
    return WatchProgressRow(profile,key,crypto.seal("watch:$profile:$key",raw.toString()))
}
internal fun WatchProgressRow.decode(crypto:CatalogCrypto):WatchProgress{
    val j=JSONObject(crypto.open("watch:$profile:$physicalKey",sealed))
    val p=WatchProgress(j.getString("source"),j.getString("id"),MediaKind.valueOf(j.getString("kind")),
        j.getString("locator"),j.getLong("position"),if(j.isNull("duration"))null else j.getLong("duration"),
        j.getLong("lastPlayed"),j.getString("title"),j.getString("series"),j.getInt("season"),j.getInt("episode"),
        j.optBoolean("seen",false),j.optBoolean("deleted",false),j.optBoolean("recorded",true),j.optLong("revision",j.getLong("lastPlayed")),j.optLong("seenDecisionAt",0L))
    require(j.optInt("schema",1) in 1..2 && p.revision>0 && watchKey(p.source,p.id)==physicalKey && p.position>=0 && p.lastPlayed>0 &&
        p.kind in setOf(MediaKind.MOVIE,MediaKind.EPISODE) && p.seenDecisionAt in 0L..p.revision && (p.duration==null || p.duration>0 && p.position<=p.duration))
    return p
}

internal enum class WatchEdit { SEEN, UNSEEN, REMOVE }
internal fun watchEdit(old:WatchProgress,action:WatchEdit,now:Long):WatchProgress{
    val revision=maxOf(now,old.revision+1)
    return when(action){
        WatchEdit.SEEN->old.copy(seen=true,deleted=false,position=old.duration ?: 0L,revision=revision,seenDecisionAt=revision)
        WatchEdit.UNSEEN->old.copy(seen=false,deleted=false,position=0L,revision=revision,seenDecisionAt=revision)
        WatchEdit.REMOVE->old.copy(seen=false,deleted=true,recorded=false,position=0L,revision=revision,seenDecisionAt=0L)
    }
}
internal fun observedWatch(old:WatchProgress?,next:WatchProgress,history:Boolean):WatchProgress{
    val prior=old?.takeIf{it.locator==next.locator && !it.deleted}
    return next.copy(seen=prior?.seen==true,seenDecisionAt=prior?.seenDecisionAt ?: 0L,recorded=history || prior?.recorded==true,
        lastPlayed=if(history)next.lastPlayed else prior?.lastPlayed ?: next.lastPlayed,
        revision=maxOf(next.lastPlayed,(old?.revision ?: 0)+1))
}
/** A place from another device; null when this device has something at least as new. */
internal fun awayWatch(m:Media,place:AwayPlace,old:WatchProgress?):WatchProgress?{
    if(old!=null && !old.deleted && old.lastPlayed>=place.at)return null
    val next=watchCheckpoint(m,place.position,place.duration,place.at) ?: return null
    val prior=old?.takeIf{!it.deleted && it.matches(m)}
    val seen=place.seen || prior?.seen==true
    // An imported place is not a new local manual decision. Do not relabel an earlier opposite decision.
    return next.copy(seen=seen,seenDecisionAt=prior?.takeIf{it.seen==seen}?.seenDecisionAt ?: 0L,revision=maxOf(place.at,(old?.revision ?: 0)+1))
}
/** Explicit local status/actual completion has its own clock, independent from periodic playback checkpoints. */
internal fun completedWatch(old:WatchProgress,now:Long):WatchProgress{
    val revision=maxOf(now,old.revision+1)
    return old.copy(seen=true,revision=revision,seenDecisionAt=revision)
}
internal fun latestSeenDecision(entries:Iterable<WatchProgress>):WatchProgress?=entries.filter{!it.deleted && it.seenDecisionAt>0L}
    .maxWithOrNull(compareBy<WatchProgress>{it.seenDecisionAt}.thenBy{it.source}.thenBy{it.id})
/** The newest physical checkpoint stays intact; an older explicit status for the same validated locator can still be decisive. */
internal fun watchDisplaySeed(entries:List<WatchProgress>):WatchProgress?{
    val newest=entries.maxWithOrNull(compareBy<WatchProgress>{it.revision}.thenBy{it.source}.thenBy{it.id}) ?: return null
    if(newest.deleted)return null
    return latestSeenDecision(entries)?.let{newest.copy(seen=it.seen,seenDecisionAt=it.seenDecisionAt)} ?: newest
}
internal fun watchFilterToken(row:VisibleCatalog)=watchFilterToken(row.source,row.id,row.generation)
internal fun watchFilterToken(source:String,id:String,generation:String):String{
    fun hex(value:String)=value.toByteArray(Charsets.UTF_8).joinToString(""){"%02X".format(it.toInt() and 255)}
    return hex(source)+":"+hex(id)+":"+hex(generation)
}
