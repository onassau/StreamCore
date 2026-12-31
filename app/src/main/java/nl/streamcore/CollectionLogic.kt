package nl.streamcore

import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** What this device can say about one title. SOON and REMOVED describe why nothing can be played. */
internal enum class Availability(private val nl:String){
    AVAILABLE("Beschikbaar"),POSSIBLE("Mogelijk beschikbaar"),SOON("Binnenkort"),REMOVED("Verwijderd"),MISSING("Niet beschikbaar");
    val label get()=tr(nl)
}
internal enum class AvailabilityFilter(private val nl:String){ALL("Alles"),AVAILABLE("Alleen beschikbaar"),UNAVAILABLE("Alleen niet beschikbaar");val label get()=tr(nl)}
internal enum class CollectionSort(private val nl:String){SOURCE("Volgorde van de bron"),TITLE("Titel A–Z"),YEAR_NEW("Nieuwste eerst"),YEAR_OLD("Oudste eerst");val label get()=tr(nl)}
/** Every way to fill a collection. EXTERNAL covers people's lists, franchises and dynamic selections alike. */
internal enum class CollectionSourceType(private val nl:String){
    EXTERNAL("Externe lijst"),CHANNEL("Kanaal"),GENRE("Genre"),GROUP("Providercategorie"),WATCHLIST("Watchlist"),FAVORITES("Favorieten"),RECOMMENDED("Voor jou");
    val label get()=tr(nl)
    /** Filled from the profile itself, so there is nothing to choose. */
    val personal get()=this==WATCHLIST || this==FAVORITES || this==RECOMMENDED
}
internal data class CollectionSource(val type:CollectionSourceType,val value:String,val label:String){
    fun valid()=label.isNotBlank() && label.length<=160 && value.length<=400 && (value.isNotBlank() || type.personal)
}
internal data class MediaCollection(val id:String,val name:String,val sources:List<CollectionSource>,
    val filter:AvailabilityFilter=AvailabilityFilter.ALL,val sort:CollectionSort=CollectionSort.SOURCE,val hideSeen:Boolean=false,
    val refreshHours:Int=24,val visible:Boolean=true,val position:Int=0){
    fun valid()=name.isNotBlank() && name.length<=60 && name.none{it.isISOControl()} && sources.size in 1..MAX_SOURCES && sources.all{it.valid()} &&
        sources.distinctBy{it.type to it.value}.size==sources.size && refreshHours in REFRESH_HOURS
    companion object{
        const val MAX_SOURCES=20
        const val MAX_COLLECTIONS=60
        val REFRESH_HOURS=listOf(0,24,72,168)
    }
}
/** One title of an external list. [ref] is a local token of its namespaced identity, never the identifier itself. */
internal data class ExternalEntry(val ref:String,val kind:String,val title:String,val titleKey:String,val year:Int?,val releaseDate:Long?,val state:Availability)
internal data class CollectionData(val definition:MediaCollection,val external:Map<String,List<ExternalEntry>> = emptyMap(),
    val links:Map<String,List<PhysicalCatalogKey>> = emptyMap(),val personal:Map<CollectionSourceType,List<PhysicalCatalogKey>> = emptyMap(),val pending:Boolean=false,
    val problem:String?=null)
/** A playable bundle ([row]), a title that is only known ([title]), or a bundle found through a list (both). */
internal data class CollectionEntry(val row:CatalogRailRow?,val title:ExternalEntry?){
    val key:String get()=row?.presentationKey ?: "x:"+title!!.ref
    val state:Availability get()=if(row!=null)Availability.AVAILABLE else title!!.state
    fun name()=title?.title ?: displayMediaTitle("MOVIE",row!!.title,row.releaseDate)
    fun year()=title?.year ?: row?.let{mediaIdentity("MOVIE",it.title,it.releaseDate).year}
}
internal data class CollectionCount(val total:Int,val available:Int,val possible:Int,val external:Boolean){
    val missing get()=total-available-possible
    fun label(series:Boolean=false)=when{
        !external->"$total "+if(series)"series" else if(total==1)"film" else "films"
        else->tr("{0} van {1} beschikbaar",available,total)
    }
}

internal data class ExternalCandidate(val source:String,val id:String,val identityTitle:String,val year:Int?,
    /** An accepted metadata identity of this physical item: the same title, or a different one. */
    val same:Boolean=false,val different:Boolean=false,val decision:String?=null,val rejectedPeer:Boolean=false)
internal enum class LinkBasis{NONE,POSSIBLE,CONFIRMED}

/**
 * External lists use the identities that the catalog already has; this is not a second matcher.
 * Order: the user's decision, the identity accepted by the existing matching, then the same normalized
 * title and year that the existing index uses. Anything weaker is shown as possible and never played.
 */
internal fun externalLink(keys:Set<String>,year:Int?,c:ExternalCandidate,ambiguous:Boolean=false):LinkBasis=when{
    c.decision=="REJECT"->LinkBasis.NONE
    c.decision=="CONFIRM" || c.same->LinkBasis.CONFIRMED
    c.different || c.rejectedPeer || c.identityTitle.isBlank() || c.identityTitle !in keys->LinkBasis.NONE
    year==null || c.year==null->LinkBasis.POSSIBLE
    c.year==year->if(ambiguous)LinkBasis.POSSIBLE else LinkBasis.CONFIRMED
    kotlin.math.abs(c.year-year)==1->LinkBasis.POSSIBLE
    else->LinkBasis.NONE
}
internal fun externalState(links:Collection<LinkBasis>,everAvailable:Boolean,releaseDate:Long?,now:Long):Availability=when{
    LinkBasis.CONFIRMED in links->Availability.AVAILABLE
    LinkBasis.POSSIBLE in links->Availability.POSSIBLE
    everAvailable->Availability.REMOVED
    releaseDate!=null && releaseDate>now->Availability.SOON
    else->Availability.MISSING
}
internal fun releaseMillis(date:String?):Long?=date?.let{runCatching{LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()}.getOrNull()}

/** Rails of one catalog view, reused by every collection: no extra catalog scan per list. */
internal class CollectionRows(rows:List<CatalogRailRow>,val index:CatalogRailIndex,val kind:String,seen:Set<PhysicalCatalogKey> = emptySet()){
    /** Every stream version of a bundle leads to the same card. */
    val byItem:Map<PhysicalCatalogKey,CatalogRailRow> = HashMap<PhysicalCatalogKey,CatalogRailRow>(rows.size*2).also{result->
        val first=HashMap<String,CatalogRailRow>()
        for(row in rows)result[PhysicalCatalogKey(row.source,row.id)]=first.getOrPut(row.presentationKey){row}
    }
    private val groups:Map<String,List<CatalogRailRow>> by lazy(LazyThreadSafetyMode.NONE){rows.groupBy{it.category}}
    val seenKeys:Set<String> = if(seen.isEmpty())emptySet() else seen.mapNotNullTo(HashSet()){byItem[it]?.presentationKey}
    fun local(source:CollectionSource):List<CatalogRailRow> =when(source.type){
        CollectionSourceType.CHANNEL->index.channels.firstOrNull{it.label==source.value}?.cards.orEmpty()
        CollectionSourceType.GENRE->index.genres.firstOrNull{it.label==source.value}?.cards.orEmpty()
        CollectionSourceType.GROUP->groups[source.value].orEmpty()
        else->emptyList()
    }
}
/** Combine, filter, sort and deduplicate once. A bundle or title appears one time, at its first position. */
internal fun collectionEntries(data:CollectionData,rows:CollectionRows,filter:AvailabilityFilter=data.definition.filter):List<CollectionEntry>{
    val definition=data.definition
    val found=LinkedHashMap<String,CollectionEntry>()
    val titles=HashSet<String>()
    fun add(row:CatalogRailRow?,title:ExternalEntry?){
        if(title!=null && !titles.add(title.ref))return
        val entry=CollectionEntry(row,title)
        val old=found[entry.key]
        if(old==null)found[entry.key]=entry else if(old.title==null && title!=null)found[entry.key]=old.copy(title=title)
    }
    for(source in definition.sources)when(source.type){
        CollectionSourceType.EXTERNAL->data.external[source.value].orEmpty().forEach{title->
            if(title.kind!=rows.kind)return@forEach
            val row=if(title.state==Availability.AVAILABLE)data.links[title.ref].orEmpty().firstNotNullOfOrNull{rows.byItem[it]} else null
            // Available, but outside the active catalog filters: absent here, never called unavailable.
            if(row!=null || title.state!=Availability.AVAILABLE)add(row,title)
        }
        CollectionSourceType.WATCHLIST,CollectionSourceType.FAVORITES,CollectionSourceType.RECOMMENDED->{
            data.personal[source.type].orEmpty().forEach{key->rows.byItem[key]?.let{add(it,null)}}
            if(source.type==CollectionSourceType.WATCHLIST)data.external[WATCHLIST_KEY].orEmpty().forEach{title->
                if(title.kind==rows.kind && title.state!=Availability.AVAILABLE)add(null,title)
                else if(title.kind==rows.kind)data.links[title.ref].orEmpty().firstNotNullOfOrNull{rows.byItem[it]}?.let{add(it,title)}
            }
        }
        else->rows.local(source).forEach{add(it,null)}
    }
    val kept=found.values.filter{e->
        (filter==AvailabilityFilter.ALL || (e.row!=null)==(filter==AvailabilityFilter.AVAILABLE)) &&
            !(definition.hideSeen && e.row!=null && e.row.presentationKey in rows.seenKeys)
    }
    return sortEntries(kept,definition.sort)
}
internal const val WATCHLIST_KEY="watchlist"
internal fun sortEntries(entries:List<CollectionEntry>,sort:CollectionSort):List<CollectionEntry> =when(sort){
    CollectionSort.SOURCE->entries
    CollectionSort.TITLE->entries.map{it to it.name().lowercase(Locale.ROOT)}.sortedBy{it.second}.map{it.first}
    CollectionSort.YEAR_NEW->entries.map{it to (it.year() ?: Int.MIN_VALUE)}.sortedByDescending{it.second}.map{it.first}
    CollectionSort.YEAR_OLD->entries.map{it to (it.year() ?: Int.MAX_VALUE)}.sortedBy{it.second}.map{it.first}
}
internal fun collectionCount(entries:List<CollectionEntry>,external:Boolean)=CollectionCount(entries.size,entries.count{it.row!=null},entries.count{it.state==Availability.POSSIBLE},external)

/** The order and visibility of all rails in one view, whatever their origin. */
internal data class RailLayout(val order:List<String> = emptyList(),val hidden:Set<String> = emptySet())
internal fun formatRailLayout(layout:RailLayout)=(layout.order+layout.hidden.filter{it !in layout.order}).joinToString("\n"){(if(it in layout.hidden)"-" else "+")+it}
internal fun parseRailLayout(text:String):RailLayout{
    if(text.length>200_000)return RailLayout()
    val rows=text.lines().filter{it.length in 2..500 && it[0] in "+-"}.distinctBy{it.drop(1)}
    return RailLayout(rows.map{it.drop(1)},rows.filter{it[0]=='-'}.map{it.drop(1)}.toSet())
}
/**
 * Placed rails keep their place. A new collection starts on top; a new provider category at the end.
 * Hiding a rail or placing a collection also stored where all others stood. While those still stand in their [usual] order
 * nobody moved them, so they follow the order of [rails] in the places that they have.
 */
internal fun arrangeRails(rails:List<CatalogRail>,layout:RailLayout,includeHidden:Boolean=false,usual:List<String> = emptyList()):List<CatalogRail>{
    val shown=if(includeHidden)rails else rails.filter{it.key !in layout.hidden}
    if(layout.order.isEmpty())return shown.sortedBy{if(it.added)0 else 1}
    val stored=layout.order.toHashSet();val standard=usual.filter{it in stored};val free=standard.toHashSet()
    val order=if(layout.order.filter{it in free}!=standard)layout.order else{
        val next=rails.map{it.key}.filter{it in free}.iterator()
        layout.order.map{if(it in free && next.hasNext())next.next() else it}
    }
    val rank=order.withIndex().associate{it.value to it.index}
    return shown.sortedBy{rank[it.key] ?: if(it.added)-1 else Int.MAX_VALUE}
}
