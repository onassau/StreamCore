package nl.streamcore

import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How much people watch the titles of which this device knows it, from 0 to 1. Read from descriptions that are stored
 * already; a lookup is never started for it. Kept in memory, so the next list has it at once.
 */
internal object CatalogPopularity{
    private const val PATIENCE=1_500L
    private val known=MutableStateFlow<Map<MediaKind,Map<PhysicalCatalogKey,Double>>>(emptyMap())
    fun publish(kind:MediaKind,values:Map<PhysicalCatalogKey,Double>){known.update{it+(kind to values)}}
    /** The first read after a start may take a moment. A list does not wait long for it and then goes without. */
    suspend fun of(kind:MediaKind):Map<PhysicalCatalogKey,Double> =
        withTimeoutOrNull(PATIENCE){known.first{kind in it}.getValue(kind)}.orEmpty()
}
/** One title with the number of [votes] that [source] counted. */
internal data class VoteCount(val key:PhysicalCatalogKey,val source:String,val votes:Int)
/** Sources count very different numbers of votes, so a title is compared only with others of the same source. */
internal fun popularity(votes:List<VoteCount>):Map<PhysicalCatalogKey,Double> = buildMap{
    for(same in votes.groupBy{it.source}.values){
        val sorted=same.map{it.votes}.sorted()
        val places=HashMap<Int,Double>()
        sorted.forEachIndexed{i,v->places.putIfAbsent(v,i.toDouble())}
        for(v in same)put(v.key,if(sorted.size<2).5 else places.getValue(v.votes)/(sorted.size-1))
    }
}

/**
 * New and popular first. Everything a place depends on is fixed when a list opens: the moment, what is popular, and the
 * score of every title once it was seen. Descriptions, scores and bundles that arrive later therefore move nothing.
 * Only a source that is synchronized brings other titles or dates, and with those another order.
 */
internal class CatalogRanking(private val now:Long,private val popular:Map<PhysicalCatalogKey,Double> = emptyMap()){
    private class Scored(val added:Long?,val year:Int?,val score:Double)
    private class Places(val generations:Set<String>){val scores=ConcurrentHashMap<String,Double>()}
    private val thisYear=Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).year
    private val titles=ConcurrentHashMap<PhysicalCatalogKey,Scored>()
    @Volatile private var rails=Places(emptySet())

    private fun score(row:CatalogRailRow,popularity:Double):Double{
        // This year and next year count in full; every three years halve it.
        val release=row.year?.let{.5.pow((thisYear-it).coerceAtLeast(0)/3.0)} ?: .15
        // A source without dates is judged by the year alone.
        val added=row.added?.let{.5.pow((now-it).coerceAtLeast(0L)/86_400_000.0/45)} ?: release
        return .4*added+.35*release+.25*popularity
    }
    /** All rows of the list, before anything is asked about them. */
    fun learn(rows:List<CatalogRailRow>){
        val generations=rows.mapTo(HashSet()){it.source+":"+it.generation}
        if(generations!=rails.generations)rails=Places(generations)
        val fresh=rows.filter{r->titles[r.physicalKey].let{it==null || it.added!=r.added || it.year!=r.year}}
        if(fresh.isEmpty())return
        // One version with a description speaks for its whole bundle.
        val bundles=HashMap<String,Double>()
        for(row in rows)popular[row.physicalKey]?.let{bundles.merge(row.presentationKey,it,::maxOf)}
        for(row in fresh)titles[row.physicalKey]=Scored(row.added,row.year,score(row,bundles[row.presentationKey] ?: UNKNOWN))
    }
    fun of(row:CatalogRailRow):Double=titles[row.physicalKey]?.score ?: score(row,UNKNOWN)
    /** What the first screens of a rail hold. More good titles count for more, and any number of old ones for little. */
    fun rail(key:String,best:List<Double>):Double=rails.scores.getOrPut(key){best.take(RAIL_TOP).sumOf{it*it}}
    private companion object{
        /** Just below the middle: known and popular goes first, known and unpopular last. */
        const val UNKNOWN=.4
        const val RAIL_TOP=10
    }
}
