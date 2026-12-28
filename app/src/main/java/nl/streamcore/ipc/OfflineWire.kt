package nl.streamcore.ipc

import android.os.Bundle
import org.json.JSONObject

/**
 * Offline IPC 1. An add-on keeps titles on this device; StreamCore opens the stream and passes on the content alone.
 *
 * The add-on never receives an address, a server name or an account: it asks for a title by the id that StreamCore gave
 * it, and gets a pipe. This file and IOfflineCall.aidl are identical in both apps.
 */
object OfflineWire{
    const val VERSION=1
    /** Service of the add-on, for the calls of StreamCore. */
    const val SHELF_SERVICE="nl.streamcore.action.OFFLINE_SERVICE"
    /** Setup screen of the add-on; RESULT_OK means that the owner allowed this StreamCore. */
    const val SETUP="nl.streamcore.action.OFFLINE_SETUP"
    /** Screen of the add-on that writes stored titles as ordinary files, for the ids in [IDS]. */
    const val SAVE="nl.streamcore.action.OFFLINE_SAVE"
    /** Service of StreamCore, for the calls of the add-on. */
    const val SOURCE_SERVICE="nl.streamcore.action.OFFLINE_SOURCE"
    const val IDS="nl.streamcore.extra.OFFLINE_IDS"

    // StreamCore to the add-on
    /** [KNOWN] revision in; items, space and rules out, or only the revision when nothing changed. */
    const val LIST=1
    /** [ID], [CARD] and optional [POSTER]. The same id again starts a failed or paused title anew. */
    const val ADD=2
    const val REMOVE=3
    const val PAUSE=4
    const val RESUME=5
    /** A seekable, read-only [FILE] of a title that is ready. Nothing is unsealed on disk. */
    const val OPEN=6
    const val POSTER_OF=7
    /** [WIFI_ONLY] and [CHARGING_ONLY]. */
    const val RULES=8

    // The add-on to StreamCore
    /** [ID] and [OFFSET] in; a pipe in [FILE], the whole size in [TOTAL] and [RESUMABLE] out. */
    const val FETCH=50

    const val STATUS="status"
    const val OK="OK"
    /** The caller is not the app that the owner chose, or the versions differ. */
    const val REFUSED="REFUSED"
    const val INVALID="INVALID"
    const val FAILED="FAILED"
    const val REASON="reason"
    const val ID="id"
    const val CARD="card"
    const val POSTER="poster"
    const val FILE="file"
    const val OFFSET="offset"
    const val TOTAL="total"
    const val RESUMABLE="resumable"
    const val KNOWN="known"
    const val REVISION="revision"
    const val ITEMS="items"
    /** Where the next part of a long list begins; absent when it is complete. */
    const val FROM="from"
    const val NEXT="next"
    const val FREE="free"
    const val USED="used"
    const val WIFI_ONLY="wifiOnly"
    const val CHARGING_ONLY="chargingOnly"
    const val PAGE=60
    const val MAX_CARD=6_000
    const val MAX_POSTER=120_000

    private val syntax=Regex("[0-9a-f]{64}")
    fun validId(value:String?)=value!=null && syntax.matches(value)
    fun request()=Bundle().apply{putInt("version",VERSION)}
    fun compatible(data:Bundle)=data.getInt("version")==VERSION
    fun answer(status:String=OK,reason:OfflineReason?=null)=request().apply{putString(STATUS,status);reason?.let{putString(REASON,it.name)}}
    fun ok(data:Bundle)=compatible(data) && data.getString(STATUS)==OK
}
/** [WAITING]: goes on by itself. [FAILED]: only after the user tries again. */
enum class OfflineState{QUEUED,LOADING,WAITING,PAUSED,READY,FAILED;
    companion object{fun of(name:String?)=entries.firstOrNull{it.name==name} ?: FAILED}
}
enum class OfflineReason(val again:Boolean){
    /** Somebody is watching through the same account; watching always comes first. */
    WATCHING(true),
    /** No connection, or none that the rules allow. */
    NETWORK(true),CHARGING(true),SERVER(true),
    /** The provider allows no more connections at this moment. */
    LIMIT(true),
    /** StreamCore did not answer or is being updated. */
    HOST(true),
    SPACE(false),
    /** The provider refuses the account or this title. */
    DENIED(false),GONE(false),
    /** StreamCore does not know the title any more, or its source was removed or switched off. */
    UNKNOWN(false),
    /** A live or segmented stream, protected content, or a server that does not tell the size. */
    UNSUPPORTED(false),
    DAMAGED(false);
    companion object{fun of(name:String?)=entries.firstOrNull{it.name==name}}
}
/**
 * What StreamCore tells about a title. The add-on shows and names files with [title], [series], [season], [episode] and
 * [extension]; [own] belongs to StreamCore, holds no address, and comes back unchanged.
 */
data class OfflineCard(val title:String,val series:String="",val season:Int=0,val episode:Int=0,val year:Int=0,val extension:String="",val own:String=""){
    fun encode()=JSONObject().put("title",title).put("series",series).put("season",season).put("episode",episode).put("year",year).put("ext",extension).put("own",own).toString()
    companion object{
        fun decode(raw:String):OfflineCard{
            require(raw.length<=OfflineWire.MAX_CARD)
            val o=JSONObject(raw)
            return OfflineCard(o.getString("title").take(300).also{require(it.isNotBlank())},o.optString("series").take(300),o.optInt("season").coerceIn(0,99_999),o.optInt("episode").coerceIn(0,99_999),
                o.optInt("year").coerceIn(0,9_999),o.optString("ext").lowercase().takeIf{it.matches(Regex("[a-z0-9]{1,8}"))}.orEmpty(),o.optString("own"))
        }
    }
}
data class OfflineItem(val id:String,val card:OfflineCard,val state:OfflineState,val reason:OfflineReason?=null,val have:Long=0,val total:Long=-1,val added:Long=0){
    val ready get()=state==OfflineState.READY
    val fraction get()=if(total>0)(have.toDouble()/total).coerceIn(0.0,1.0).toFloat() else 0f
    fun bundle()=Bundle().apply{
        putString(OfflineWire.ID,id);putString(OfflineWire.CARD,card.encode());putString("state",state.name);reason?.let{putString(OfflineWire.REASON,it.name)}
        putLong("have",have);putLong(OfflineWire.TOTAL,total);putLong("added",added)
    }
    companion object{
        fun from(b:Bundle):OfflineItem?=runCatching{
            OfflineItem(b.getString(OfflineWire.ID)!!.also{require(OfflineWire.validId(it))},OfflineCard.decode(b.getString(OfflineWire.CARD)!!),OfflineState.of(b.getString("state")),
                OfflineReason.of(b.getString(OfflineWire.REASON)),b.getLong("have"),b.getLong(OfflineWire.TOTAL,-1),b.getLong("added"))
        }.getOrNull()
    }
}
