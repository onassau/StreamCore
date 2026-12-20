package nl.streamcore

import org.json.JSONArray
import org.json.JSONObject

internal const val MAX_SERIES_EPISODES=2000
internal const val MAX_SERIES_OBSERVATIONS=128
internal const val MAX_SERIES_LOCATORS=20000

/** All identity is scoped to an exact physical parent and an exact version of an episode. */
internal data class ObservedEpisode(val key:String,val locator:String,val season:Int?,val number:Int?)
internal data class SeriesObservation(val parent:String,val locator:String,val checked:Long,
    val current:List<ObservedEpisode>,val known:Set<String>,val fresh:Set<String>)
internal data class SeriesSummary(val total:Int,val seen:Int,val started:Int,val fresh:Int,val equivalent:Float=seen.toFloat()){
    val fraction:Float get()=if(total==0)0f else (equivalent/total).coerceIn(0f,1f)
}
internal fun physicalEpisodes(parent:Media,items:List<Media>):List<Media>{
    if(parent.kind!=MediaKind.SERIES)return emptyList()
    val eligible=items.filter{it.kind==MediaKind.EPISODE && it.source==parent.source && it.seriesId==parent.id && it.url.isNotBlank()}
    return orderedEpisodes(eligible.groupBy{watchKey(it)}.values.mapNotNull{duplicates->
        duplicates.first().takeIf{duplicates.map(::watchLocator).distinct().size==1}
    })
}
internal fun episodeObservation(m:Media):ObservedEpisode{
    val n=episodeNumber(m)
    return ObservedEpisode(watchKey(m),watchLocator(m),n.season,n.episode)
}
internal fun observeSeries(parent:Media,items:List<Media>,prior:SeriesObservation?,now:Long):SeriesObservation?{
    val list=physicalEpisodes(parent,items).map(::episodeObservation)
    if(list.isEmpty() || list.size>MAX_SERIES_EPISODES || now<=0)return null
    val key=watchKey(parent);val locator=watchLocator(parent)
    val old=prior?.takeIf{it.parent==key && it.locator==locator}
    val current=list.map{it.locator}.toSet()
    val known=old?.known.orEmpty()+current
    if(known.size>MAX_SERIES_LOCATORS)return null
    val fresh=if(old==null)emptySet() else (old.fresh+ (current-old.known)).intersect(current)
    return SeriesObservation(key,locator,now,list,known,fresh)
}
internal fun retainSeriesObservations(all:Map<String,SeriesObservation>,next:SeriesObservation):Map<String,SeriesObservation>{
    var count=0
    return (all+ (next.parent to next)).values.sortedByDescending{it.checked}.take(MAX_SERIES_OBSERVATIONS)
        .filter{if(count+it.known.size>MAX_SERIES_LOCATORS)false else{count+=it.known.size;true}}
        .associateBy{it.parent}
}
internal fun episodeWatch(entry:ObservedEpisode,watch:Map<String,WatchProgress>):WatchProgress?=
    watch[entry.key]?.takeIf{it.locator==entry.locator && !it.deleted && it.kind==MediaKind.EPISODE}
internal fun summarizeSeries(items:List<ObservedEpisode>,watch:Map<String,WatchProgress>,fresh:Set<String>,continuity:Boolean=true):SeriesSummary{
    val states=items.map{episodeWatch(it,watch)}
    return SeriesSummary(items.size,states.count{it?.seen==true},
        states.count{continuity && it!=null && !it.seen && it.resume()>0},
        items.count{it.locator in fresh && episodeWatch(it,watch)?.seen!=true},
        states.sumOf{state->if(state?.seen==true)1.0 else if(continuity && state!=null)(state.fraction() ?: 0f).toDouble() else 0.0}.toFloat())
}
internal fun episodeIsSeen(m:Media,watch:Map<String,WatchProgress>)=episodeWatch(episodeObservation(m),watch)?.seen==true
/** Only unambiguous numbered episodes in the same source and parent are recommended automatically. */
internal fun nextUnseenEpisode(parent:Media,items:List<Media>,watch:Map<String,WatchProgress>,after:Media?=null):Media?{
    val all=physicalEpisodes(parent,items)
    val numbered=all.filter{val n=episodeNumber(it);(n.season ?: 0)>0 && (n.episode ?: 0)>0}
    val groups=numbered.groupBy{episodeNumber(it)}.values.toList()
    val index=if(after==null)-1 else groups.indexOfFirst{group->group.size==1 && watchLocator(group.single())==watchLocator(after)}
    if(after!=null && index<0)return null
    for(group in groups.drop(index+1)){
        if(group.all{episodeIsSeen(it,watch)})continue
        return group.singleOrNull()
    }
    return null
}

internal fun encodeSeriesObservations(entries:Map<String,SeriesObservation>):String=JSONObject().put("schema",1)
    .put("series",JSONArray(entries.values.map{entry->
        JSONObject().put("parent",entry.parent).put("locator",entry.locator).put("checked",entry.checked)
            .put("known",JSONArray(entry.known.toList())).put("fresh",JSONArray(entry.fresh.toList()))
            .put("current",JSONArray(entry.current.map{e->JSONObject().put("key",e.key).put("locator",e.locator)
                .put("season",e.season ?: JSONObject.NULL).put("number",e.number ?: JSONObject.NULL)}))
    })).toString()
internal fun decodeSeriesObservations(raw:String):Map<String,SeriesObservation>{
    val root=JSONObject(raw);require(root.getInt("schema")==1)
    val array=root.getJSONArray("series");require(array.length()<=MAX_SERIES_OBSERVATIONS)
    fun strings(a:JSONArray):Set<String>{require(a.length()<=MAX_SERIES_LOCATORS);return (0 until a.length()).map{a.getString(it)}.toSet()}
    val result=(0 until array.length()).map{i->
        val j=array.getJSONObject(i);val known=strings(j.getJSONArray("known"));val fresh=strings(j.getJSONArray("fresh"))
        val items=j.getJSONArray("current");require(items.length() in 1..MAX_SERIES_EPISODES)
        val current=(0 until items.length()).map{n->val e=items.getJSONObject(n)
            ObservedEpisode(e.getString("key"),e.getString("locator"),if(e.isNull("season"))null else e.getInt("season"),if(e.isNull("number"))null else e.getInt("number"))}
        require(current.all{it.locator in known} && fresh.all{f->current.any{it.locator==f}})
        SeriesObservation(j.getString("parent"),j.getString("locator"),j.getLong("checked"),current,known,fresh).also{require(it.checked>0)}
    }
    require(result.sumOf{it.known.size}<=MAX_SERIES_LOCATORS && result.distinctBy{it.parent}.size==result.size)
    return result.associateBy{it.parent}
}
