package nl.streamcore

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.sync.withLock

internal class ResourcePreferences(context:Context){
    private val prefs=context.applicationContext.getSharedPreferences("logical_catalog",Context.MODE_PRIVATE)
    fun budgetMiB()=prefs.getInt("budget_mib",50).takeIf{it in setOf(25,50,100)} ?: 50
    fun setBudget(value:Int){require(value in setOf(25,50,100));prefs.edit().putInt("budget_mib",value).apply()}
    fun pictureMiB()=prefs.getInt("picture_mib",512).takeIf{it in PICTURE_SIZES} ?: 512
    fun setPictureMiB(value:Int){require(value in PICTURE_SIZES);prefs.edit().putInt("picture_mib",value).apply()}
    fun background()=prefs.getBoolean("background",true)
    fun charging()=prefs.getBoolean("charging_only",true)
    fun setBackground(value:Boolean){prefs.edit().putBoolean("background",value).apply()}
    fun setCharging(value:Boolean){prefs.edit().putBoolean("charging_only",value).apply()}
    fun posterSetting()=prefs.getInt("poster_matching",2).coerceIn(0,2)
    fun posterMode()=if(enabled())posterSetting() else 0
    fun setPosterMode(mode:Int){require(mode in 0..2);prefs.edit().putInt("poster_matching",mode).apply()}
    fun enabled()=prefs.getBoolean("progressive_matching",true)
}
internal val PICTURE_SIZES=setOf(256,512,1024,2048)
internal const val MIB=1024L*1024L
internal class IndexBudget(val limit:Long,initial:Long){
    var used=initial;private set
    fun allows(growth:Long)=growth>=0 && used<=limit-growth
    fun charge(growth:Long){used+=growth.coerceAtLeast(0)}
}
internal fun estimatedBucketGrowth(task:PendingIdentity,members:List<LogicalMember>,stamp:String):Long{
    fun len(s:String)=s.toByteArray(Charsets.UTF_8).size.toLong()
    return 1024L+8*len(task.identityTitle)+len(stamp)+members.sumOf{
        512L+3*len(it.source)+3*len(it.id)+3*len(it.identityTitle)+2*len(it.logicalId)+len(it.evidence)
    }
}
internal data class PmiiStats(val buckets:Int,val examined:Long,val members:Int,val groups:Int,val pending:Int,
    val reviews:Int,val published:Int,val confidence:List<PmiiConfidenceCount>,val estimate:Long,val allocated:Long,val wal:Long,
    val measuredIndex:Long?,val posters:Int)
internal suspend fun pmiiStats(context:Context,db:CatalogDb):PmiiStats=CatalogEngine.gate.withLock{
    val d=db.identityIndex()
    val file=context.getDatabasePath("streamcore-catalog.db")
    // dbstat is not available on all Android SQLite builds. Never label an estimate as measured.
    val measured=runCatching{db.openHelper.readableDatabase.query(
        "SELECT COALESCE(SUM(pgsize),0) FROM dbstat WHERE name LIKE 'logical_%' OR name LIKE 'index_logical_%' OR name='pending_identity' OR name LIKE 'sqlite_autoindex_logical_%' OR name LIKE 'sqlite_autoindex_pending_identity%'").use{c->if(c.moveToFirst())c.getLong(0) else 0L}}.getOrNull()
    PmiiStats(d.bucketCount(),d.examinedCount(),d.memberCount(),d.logicalCount(),d.pendingCount(),d.reviewCount(),
        d.publicationCount(),d.confidenceCounts(),d.estimatedBytes(),file.length(),java.io.File(file.path+"-wal").length(),measured,d.posterCount())
}
internal suspend fun resetDerivedIndex(db:CatalogDb)=CatalogEngine.gate.withLock{
    IdentityPublication.mutate{db.withTransaction{
        val d=db.identityIndex()
        d.clearPublications();d.clearMembers();d.clearBuckets();d.clearQueue();d.clearPosters()
        // Explicit reviews, metadata, physical rows and history are not deleted.
    }}
}
