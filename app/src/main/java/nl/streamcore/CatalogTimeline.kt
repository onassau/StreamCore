package nl.streamcore

import android.content.Context
import androidx.room.*
import androidx.paging.PagingSource
import kotlinx.coroutines.flow.Flow

/** A successful generation checkpoint, not a second catalog or a playback authorization. */
@Entity(tableName="catalog_timeline_commits",primaryKeys=["source","kind","generation"],indices=[Index(value=["observedAt"])])
data class TimelineCommit(val source:String,val kind:String,val generation:String,val observedAt:Long,val portion:Boolean,
    val baseline:Boolean,val available:Int,val added:Int,val reappeared:Int,val changed:Int,val removed:Int)

@Entity(tableName="catalog_timeline_events",primaryKeys=["source","kind","generation","id"],indices=[Index(value=["observedAt"]),Index(value=["source","kind","action","observedAt"])])
data class TimelineEvent(val source:String,val kind:String,val generation:String,val id:String,val observedAt:Long,
    val action:String,val title:String,val category:String,val identityTitle:String,val providerAdded:Long?,val titleHint:Boolean)

@Entity(tableName="catalog_timeline_cursor",primaryKeys=["source","kind"])
data class TimelineCursor(val source:String,val kind:String,val fullAt:Long)

data class TimelineCount(val action:String,val count:Int)
data class TimelineCardRow(@Embedded val event:TimelineEvent,val presentationKey:String,val variantCount:Int)

/* SQL works on staged and prior active rows before pruning. Never compares randomized ciphertext. */
private const val OLD="catalog o INNER JOIN active_catalog a ON a.source=o.source AND a.kind=o.kind AND a.generation=o.generation"
// A stream that another account at the provider shows did not come or go here.
private const val OLD_OR_COPY="catalog o INNER JOIN active_catalog a ON a.source=o.source AND a.kind=o.kind AND o.generation IN (a.generation,a.copies)"
private const val OLD_MATCH="o.source=n.source AND o.kind=n.kind AND o.id=n.id"
private const val CHANGED="(n.title IS NOT o.title OR n.category IS NOT o.category OR n.epgId IS NOT o.epgId OR n.seriesId IS NOT o.seriesId OR n.season IS NOT o.season OR n.episode IS NOT o.episode OR n.hls IS NOT o.hls OR n.releaseDate IS NOT o.releaseDate OR n.identityTitle IS NOT o.identityTitle OR (n.changeToken IS NOT NULL AND o.changeToken IS NOT NULL AND n.changeToken!=o.changeToken))"
// A date that StreamCore did not read before is no change at the provider.
private const val DATE_DIFFERENT="(o.providerAdded IS NOT NULL AND n.providerAdded IS NOT o.providerAdded)"
private const val DATE_ONLY="("+DATE_DIFFERENT+" AND NOT "+CHANGED+" AND n.changeToken IS NOT NULL AND o.changeToken IS NOT NULL AND n.changeToken=o.changeToken)"
private const val RECORD_CHANGED="("+CHANGED+" OR ("+DATE_DIFFERENT+" AND NOT "+DATE_ONLY+"))"
private const val EVENT_FIELDS="(source,kind,generation,id,observedAt,action,title,category,identityTitle,providerAdded,titleHint)"
private const val ACTIVE_EVENT_FILTER=" AND (NOT EXISTS(SELECT 1 FROM visible_catalog v WHERE v.source=e.source AND v.kind=e.kind AND v.id=e.id) OR EXISTS(SELECT 1 FROM managed_catalog m WHERE m.source=e.source AND m.kind=e.kind AND m.id=e.id AND m.hidden=0 AND m.identityTitle=e.identityTitle)) AND NOT EXISTS(SELECT 1 FROM active_catalog k JOIN catalog c ON c.source=k.source AND c.generation=k.copies AND c.kind=k.kind WHERE k.source=e.source AND k.kind=e.kind AND c.id=e.id)"
private const val HISTORICAL_VISIBILITY=" AND COALESCE((SELECT hidden FROM visibility_rules WHERE source=e.source AND kind=e.kind AND scope='ITEM' AND target=e.id),(SELECT hidden FROM visibility_rules WHERE source=e.source AND kind=e.kind AND scope='GROUP' AND target=e.category),(SELECT hidden FROM visibility_rules WHERE source=e.source AND kind=e.kind AND scope='COUNTRY' AND target=COALESCE((SELECT country FROM country_overrides WHERE source=e.source AND kind=e.kind AND category=e.category),(SELECT country FROM group_regions WHERE source=e.source AND kind=e.kind AND category=e.category),'UNKNOWN')),(SELECT hidden FROM visibility_rules WHERE source=e.source AND kind=e.kind AND scope='TYPE' AND target=''),0)=0"

private const val DAY_SCOPE="e.source IN (:sources) AND (:kind='' OR e.kind=:kind OR (:kind='SERIES' AND e.kind='EPISODE')) AND e.observedAt>=:start AND e.observedAt<:end AND (:generation='' OR e.generation=:generation)"
// A day is a view of retained facts. Keep one most recently inserted event per physical reference and action.
// Do not merge unrelated works on title alone, or infer a net change from incomplete history.
private const val DAY_PICK="WITH picked AS (SELECT MAX(e.rowid) AS rid FROM catalog_timeline_events e WHERE "+DAY_SCOPE+HISTORICAL_VISIBILITY+ACTIVE_EVENT_FILTER+" GROUP BY e.source,e.kind,e.id,e.action) "

/** Group only currently proven confirmed movie/series events, within the selected day/action/source scope. Removed and diagnostic facts stay physical. */
internal const val DAY_CARD_PICK=DAY_PICK+
    ", keyed AS (SELECT e.rowid AS rid,e.kind,e.action,CASE WHEN p.evidence IS NOT NULL THEN 'g:'||m.logicalId ELSE 's:'||hex(e.source)||':'||hex(e.kind)||':'||hex(e.id) END AS presentationKey FROM catalog_timeline_events e JOIN picked pick ON pick.rid=e.rowid LEFT JOIN managed_catalog v ON e.action IN ('ADDED','REAPPEARED') AND e.kind IN ('MOVIE','SERIES') AND v.source=e.source AND v.kind=e.kind AND v.id=e.id AND v.hidden=0 AND v.identityTitle=e.identityTitle LEFT JOIN logical_member m ON m.source=v.source AND m.kind=v.kind AND m.id=v.id AND m.identityTitle=v.identityTitle AND m.logicalId LIKE 'canonical:%' AND m.confidence IN ('CONFIRMED','USER_CONFIRMED','POSTER_CONFIRMED') LEFT JOIN logical_publication p ON p.kind=m.kind AND p.identityTitle=m.identityTitle AND p.evidence=m.evidence AND p.session=:session AND p.sourceScope=:sourceScope AND p.catalogStamp=("+ACTIVE_IDENTITY_STAMP+")), cards AS (SELECT kind,action,presentationKey,MAX(rid) AS rid,COUNT(*) AS variantCount FROM keyed GROUP BY kind,action,presentationKey) "

@Dao
interface CatalogTimelineDao {
    @Query("SELECT EXISTS(SELECT 1 FROM catalog_timeline_commits WHERE source=:source AND kind=:kind AND generation=:gen)") suspend fun committed(source:String,kind:String,gen:String):Boolean
    @Query("SELECT COUNT(*) FROM visible_catalog WHERE source=:source AND kind=:kind") suspend fun priorCount(source:String,kind:String):Int
    @Query("SELECT EXISTS(SELECT 1 FROM catalog_timeline_commits WHERE source=:source AND kind=:kind) OR EXISTS(SELECT 1 FROM catalog_timeline_cursor WHERE source=:source AND kind=:kind)") suspend fun hasBaseline(source:String,kind:String):Boolean
    @Query("INSERT OR IGNORE INTO catalog_timeline_events "+EVENT_FIELDS+" SELECT n.source,n.kind,n.generation,n.id,:at,CASE WHEN EXISTS(SELECT 1 FROM catalog_seen s WHERE s.source=n.source AND s.id=n.id) THEN 'REAPPEARED' ELSE 'ADDED' END,n.title,n.category,n.identityTitle,n.providerAdded,CASE WHEN n.kind IN ('MOVIE','SERIES') AND n.identityTitle!='' AND NOT EXISTS(SELECT 1 FROM visible_catalog v WHERE v.kind=n.kind AND v.identityTitle=n.identityTitle) THEN 1 ELSE 0 END FROM catalog n WHERE n.source=:source AND n.kind=:kind AND n.generation=:gen AND NOT EXISTS(SELECT 1 FROM "+OLD_OR_COPY+" WHERE "+OLD_MATCH+")")
    suspend fun additions(source:String,kind:String,gen:String,at:Long)
    @Query("INSERT OR IGNORE INTO catalog_timeline_events "+EVENT_FIELDS+" SELECT n.source,n.kind,n.generation,n.id,:at,'CHANGED',n.title,n.category,n.identityTitle,n.providerAdded,0 FROM catalog n INNER JOIN catalog o ON "+OLD_MATCH+" INNER JOIN active_catalog a ON a.source=o.source AND a.kind=o.kind AND a.generation=o.generation WHERE n.source=:source AND n.kind=:kind AND n.generation=:gen AND "+RECORD_CHANGED)
    suspend fun changes(source:String,kind:String,gen:String,at:Long)
    @Query("INSERT OR IGNORE INTO catalog_timeline_events "+EVENT_FIELDS+" SELECT n.source,n.kind,n.generation,n.id,:at,'DATE_ONLY',n.title,n.category,n.identityTitle,n.providerAdded,0 FROM catalog n INNER JOIN catalog o ON "+OLD_MATCH+" INNER JOIN active_catalog a ON a.source=o.source AND a.kind=o.kind AND a.generation=o.generation WHERE n.source=:source AND n.kind=:kind AND n.generation=:gen AND "+DATE_ONLY)
    suspend fun dateOnly(source:String,kind:String,gen:String,at:Long)
    @Query("INSERT OR IGNORE INTO catalog_timeline_events "+EVENT_FIELDS+" SELECT o.source,o.kind,:gen,o.id,:at,'REMOVED',o.title,o.category,o.identityTitle,o.providerAdded,0 FROM "+OLD+" WHERE o.source=:source AND o.kind=:kind AND NOT EXISTS(SELECT 1 FROM catalog n WHERE n.source=o.source AND n.kind=o.kind AND n.id=o.id AND n.generation IN (:gen,:gen||'|copy'))")
    suspend fun removals(source:String,kind:String,gen:String,at:Long)
    @Query("SELECT action,COUNT(*) AS count FROM catalog_timeline_events WHERE source=:source AND kind=:kind AND generation=:gen GROUP BY action")
    suspend fun totals(source:String,kind:String,gen:String):List<TimelineCount>
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun commit(row:TimelineCommit)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun cursor(row:TimelineCursor)
    @Query("SELECT * FROM catalog_timeline_cursor WHERE source=:source") suspend fun cursors(source:String):List<TimelineCursor>
    @Query("SELECT * FROM catalog_timeline_cursor WHERE source IN (:sources) ORDER BY source,kind") fun observeCursors(sources:List<String>):Flow<List<TimelineCursor>>
    @Query("SELECT * FROM catalog_timeline_commits WHERE source IN (:sources) AND (:kind='' OR kind=:kind OR (:kind='SERIES' AND kind='EPISODE')) ORDER BY observedAt DESC,source,kind LIMIT 1000")
    fun observeCommits(sources:List<String>,kind:String):Flow<List<TimelineCommit>>
    @Query(DAY_PICK+"SELECT e.* FROM catalog_timeline_events e JOIN picked p ON p.rid=e.rowid WHERE e.action=:action ORDER BY e.observedAt DESC,e.title COLLATE NOCASE,e.source,e.kind,e.id")
    fun page(sources:List<String>,kind:String,start:Long,end:Long,generation:String,action:String):PagingSource<Int,TimelineEvent>
    @Query(DAY_CARD_PICK+"SELECT e.*,c.presentationKey,c.variantCount FROM cards c JOIN catalog_timeline_events e ON e.rowid=c.rid WHERE c.action=:action ORDER BY e.observedAt DESC,e.title COLLATE NOCASE,e.source,e.kind,e.id")
    fun groupedDayPage(sources:List<String>,kind:String,start:Long,end:Long,generation:String,action:String,session:String,sourceScope:String):PagingSource<Int,TimelineCardRow>
    @Query(DAY_CARD_PICK+"SELECT action,COUNT(*) AS count FROM cards GROUP BY action")
    fun observeGroupedDayCounts(sources:List<String>,kind:String,start:Long,end:Long,generation:String,session:String,sourceScope:String):Flow<List<TimelineCount>>
    @Query(DAY_PICK+"SELECT e.action,COUNT(*) AS count FROM catalog_timeline_events e JOIN picked p ON p.rid=e.rowid GROUP BY e.action")
    fun observeDayCounts(sources:List<String>,kind:String,start:Long,end:Long,generation:String):Flow<List<TimelineCount>>
    @Query("DELETE FROM catalog_timeline_events WHERE observedAt<:cutoff") suspend fun expireEvents(cutoff:Long)
    @Query("DELETE FROM catalog_timeline_commits WHERE observedAt<:cutoff") suspend fun expireCommits(cutoff:Long)
    @Query("DELETE FROM catalog_timeline_events WHERE rowid IN (SELECT rowid FROM catalog_timeline_events ORDER BY observedAt DESC,rowid DESC LIMIT -1 OFFSET :limit)") suspend fun capEvents(limit:Int)
    @Query("DELETE FROM catalog_timeline_commits WHERE rowid IN (SELECT rowid FROM catalog_timeline_commits ORDER BY observedAt DESC,rowid DESC LIMIT -1 OFFSET 1000)") suspend fun capCommits()
    @Query("DELETE FROM catalog_timeline_events") suspend fun clearEvents()
    @Query("DELETE FROM catalog_timeline_commits") suspend fun clearCommits()
    @Query("DELETE FROM catalog_timeline_events WHERE source=:source") suspend fun deleteSourceEvents(source:String)
    @Query("DELETE FROM catalog_timeline_commits WHERE source=:source") suspend fun deleteSourceCommits(source:String)
    @Query("DELETE FROM catalog_timeline_cursor WHERE source=:source") suspend fun deleteSourceCursor(source:String)
}

internal const val TIMELINE_EVENT_LIMIT=50000
internal const val DAY_MILLIS=86400000L

/** Called exclusively in the generation activation transaction, before recordSeen and prune. */
internal suspend fun publishTimeline(d:CatalogTimelineDao,source:String,kind:String,gen:String,at:Long,portion:Boolean,available:Int){
    if(d.committed(source,kind,gen))return
    val baseline=d.priorCount(source,kind)==0 && !d.hasBaseline(source,kind)
    if(!baseline){
        d.additions(source,kind,gen,at)
        if(!portion){d.changes(source,kind,gen,at);d.dateOnly(source,kind,gen,at);d.removals(source,kind,gen,at)}
    }
    val counts=d.totals(source,kind,gen).associate{it.action to it.count}
    d.commit(TimelineCommit(source,kind,gen,at,portion,baseline,available,counts["ADDED"]?:0,counts["REAPPEARED"]?:0,(counts["CHANGED"]?:0)+(counts["DATE_ONLY"]?:0),counts["REMOVED"]?:0))
    if(!portion)d.cursor(TimelineCursor(source,kind,at))
}
internal suspend fun pruneTimeline(d:CatalogTimelineDao,now:Long,days:Int){
    val cutoff=now-days*DAY_MILLIS
    d.expireEvents(cutoff);d.expireCommits(cutoff);d.capEvents(TIMELINE_EVENT_LIMIT);d.capCommits()
}

internal class TimelinePreferences(context:Context){
    private val prefs=context.applicationContext.getSharedPreferences("catalog_timeline",Context.MODE_PRIVATE)
    fun recording()=prefs.getBoolean("recording",true)
    fun setRecording(value:Boolean){prefs.edit().putBoolean("recording",value).apply()}
    fun days()=prefs.getInt("days",30).takeIf{it in listOf(7,30,90)}?:30
    fun setDays(days:Int){require(days in listOf(7,30,90));prefs.edit().putInt("days",days).apply()}
    fun interval()=prefs.getInt("interval",12).takeIf{it in listOf(3,6,12,24)}?:12
    fun setInterval(hours:Int){require(hours in listOf(3,6,12,24));prefs.edit().putInt("interval",hours).apply()}
    fun startupMask(source:String)=prefs.getInt("startup:"+source,0) and 15
    fun setStartupMask(source:String,mask:Int){require(mask in 0..15);prefs.edit().putInt("startup:"+source,mask).apply()}
    /** What a new source refreshes when the app starts; every source keeps its own choice afterwards. */
    fun newSourceMask()=prefs.getInt("startup_new",0) and 15
    fun setNewSourceMask(mask:Int){require(mask in 0..15);prefs.edit().putInt("startup_new",mask).apply()}
    /** Per source, because some providers limit how often a guide may be fetched. */
    fun guideAfterTv(source:String)=prefs.getBoolean("guide_after_tv:"+source,true)
    fun setGuideAfterTv(source:String,value:Boolean){prefs.edit().putBoolean("guide_after_tv:"+source,value).apply()}
    fun hasStartupMask(source:String)=prefs.contains("startup:"+source)
    fun unmetered()=prefs.getBoolean("unmetered",true)
    fun setUnmetered(value:Boolean){prefs.edit().putBoolean("unmetered",value).apply()}
    fun charging()=prefs.getBoolean("charging",false)
    fun setCharging(value:Boolean){prefs.edit().putBoolean("charging",value).apply()}
}
internal fun dueTimelineMask(configured:Int,cursors:List<TimelineCursor>,now:Long,hours:Int):Int{
    val map=cursors.associate{it.kind to it.fullAt}
    fun due(kind:String)=map[kind]?.let{it>now || now-it>=hours*3600000L}?:true
    return listOf(SyncSelection.TV to "TV",SyncSelection.MOVIES to "MOVIE",SyncSelection.SERIES to "SERIES",SyncSelection.EPG to "EPG")
        .filter{(bit,kind)->configured and bit!=0 && (due(kind) || kind=="SERIES" && due("EPISODE"))}.fold(0){mask,pair->mask or pair.first}
}

/** A newly observed physical version may carry a relevant provider claim, never a proven track. */
internal fun timelinePreferredClaims(title:String,category:String,audio:List<String>,subtitles:List<String>):List<String>{
    fun codes(values:List<String>)=values.mapNotNull{value->
        providerTitle("Example | "+value).claims.singleOrNull()?.takeIf{it.kind==ProviderLanguageKind.LABEL}?.language
    }.toSet()
    val a=codes(audio);val sub=codes(subtitles)
    return providerTitle(title,category).claims.filter{
        when(it.kind){
            ProviderLanguageKind.AUDIO->it.language in a
            ProviderLanguageKind.SUBTITLE,ProviderLanguageKind.BURNED_IN->it.language in sub
            else->false
        }
    }.map{it.label()}.distinct()
}
