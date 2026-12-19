package nl.streamcore

import androidx.room.*
import org.json.JSONObject

/** Phase one: default local profile. No cross-stream or remote identity is implied. */
internal const val DEFAULT_WATCH_PROFILE="local-default"
internal data class WatchProgress(
    val source:String,val id:String,val kind:MediaKind,val locator:String,
    val position:Long,val duration:Long?,val lastPlayed:Long,val title:String,
    val seriesId:String="",val season:Int=0,val episode:Int=0
){
    fun matches(m:Media)=source==m.source && id==m.id && kind==m.kind && locator==watchLocator(m)
    fun resume():Long=position.takeIf{duration==null || it<duration} ?: 0L
    fun fraction():Float?=duration?.takeIf{it>0}?.let{(position.toDouble()/it).coerceIn(0.0,1.0).toFloat()}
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
        .put("title",title).put("series",seriesId).put("season",season).put("episode",episode)
    return WatchProgressRow(profile,key,crypto.seal("watch:$profile:$key",raw.toString()))
}
internal fun WatchProgressRow.decode(crypto:CatalogCrypto):WatchProgress{
    val j=JSONObject(crypto.open("watch:$profile:$physicalKey",sealed))
    val p=WatchProgress(j.getString("source"),j.getString("id"),MediaKind.valueOf(j.getString("kind")),
        j.getString("locator"),j.getLong("position"),if(j.isNull("duration"))null else j.getLong("duration"),
        j.getLong("lastPlayed"),j.getString("title"),j.getString("series"),j.getInt("season"),j.getInt("episode"))
    require(watchKey(p.source,p.id)==physicalKey && p.position>=0 && p.lastPlayed>0 &&
        p.kind in setOf(MediaKind.MOVIE,MediaKind.EPISODE) && (p.duration==null || p.duration>0 && p.position<=p.duration))
    return p
}
