package nl.streamcore

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal data class EpisodeKey(val season:Int,val number:Int)
internal data class PlannedEpisode(val key:EpisodeKey,val title:String,val date:LocalDate?)
/** Release dates are calendar days without a time; they are stored as midnight UTC. */
internal fun releaseDay(millis:Long):LocalDate=Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
internal fun dayMillis(day:LocalDate)=day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** What the user's sources offer of one series. [unchecked]: sources whose episode list was never read here. */
internal data class EpisodeInventory(val found:Map<EpisodeKey,List<PhysicalCatalogKey>> = emptyMap(),val checked:Set<PhysicalCatalogKey> = emptySet(),val unchecked:Set<PhysicalCatalogKey> = emptySet()){
    val known get()=checked.isNotEmpty()
}
internal data class SeasonStatus(val season:Int,val released:Int,val available:Int,val missing:List<Int>,val upcoming:List<PlannedEpisode>){
    val complete get()=released>0 && missing.isEmpty()
}
internal data class SeriesStatus(val seasons:List<SeasonStatus>,val next:PlannedEpisode?){
    val released get()=seasons.sumOf{it.released}
    val available get()=seasons.sumOf{it.available}
    val complete get()=released>0 && available==released
}
/** Compares season and episode numbers only. An episode without a date counts as released when the source already has it. */
internal fun seriesStatus(plan:List<PlannedEpisode>,found:Set<EpisodeKey>,today:LocalDate):SeriesStatus{
    val seasons=plan.groupBy{it.key.season}.toSortedMap().map{(season,rows)->
        val (released,upcoming)=rows.sortedBy{it.key.number}.partition{it.key in found || it.date!=null && !it.date.isAfter(today)}
        val missing=released.filter{it.key !in found}
        SeasonStatus(season,released.size,released.size-missing.size,missing.map{it.key.number},upcoming)
    }
    return SeriesStatus(seasons,plan.filter{it.date!=null && it.date.isAfter(today) && it.key !in found}.minWithOrNull(compareBy({it.date},{it.key.season},{it.key.number})))
}
/** 1, 2, 3, 5 becomes "A1–A3, A5". */
internal fun episodeRanges(numbers:Collection<Int>):String{
    val out=mutableListOf<IntRange>()
    for(n in numbers.distinct().sorted()){val last=out.lastOrNull();if(last!=null && last.last+1==n)out[out.lastIndex]=last.first..n else out+=n..n}
    return out.joinToString(", "){if(it.first==it.last)"A${it.first}" else if(it.last==it.first+1)"A${it.first}, A${it.last}" else "A${it.first}–A${it.last}"}
}

internal enum class CalendarState(private val nl:String){
    AVAILABLE("Beschikbaar"),PARTLY("Deels beschikbaar"),POSSIBLE("Mogelijk beschikbaar"),UPCOMING("Nog niet uit"),UNKNOWN("Nog niet gecontroleerd"),MISSING("Niet beschikbaar");
    val label get()=tr(nl)
}
internal data class CalendarEntry(val date:LocalDate,val ref:String,val title:String,val kind:String,val detail:String,val state:CalendarState){val key get()="$date:$ref"}
internal data class CalendarEpisode(val ref:String,val series:String,val key:EpisodeKey,val title:String,val date:LocalDate)
/** One line per title and day; several episodes on one day belong together. Unknown is never shown as missing. */
internal fun calendarEntries(titles:List<ExternalEntry>,episodes:List<CalendarEpisode>,inventory:Map<String,EpisodeInventory>,today:LocalDate):List<CalendarEntry>{
    val days=episodes.map{it.ref to it.date}.toSet()
    // The first episode says more than the premiere of the series on the same day.
    val premieres=titles.filter{it.releaseDate!=null}.map{it to releaseDay(it.releaseDate!!)}.filter{(t,d)->(t.ref to d) !in days}.map{(t,date)->
        CalendarEntry(date,t.ref,t.title,t.kind,if(t.kind=="SERIES")tr("Start van de serie") else tr("Film"),when(t.state){
            Availability.AVAILABLE->CalendarState.AVAILABLE;Availability.POSSIBLE->CalendarState.POSSIBLE
            else->if(date.isAfter(today))CalendarState.UPCOMING else CalendarState.MISSING})
    }
    val rows=episodes.groupBy{it.ref to it.date}.map{(id,list)->
        val stock=inventory[id.first] ?: EpisodeInventory()
        val have=list.count{it.key in stock.found}
        val state=when{have==list.size->CalendarState.AVAILABLE;have>0->CalendarState.PARTLY;id.second.isAfter(today)->CalendarState.UPCOMING
            stock.unchecked.isNotEmpty()->CalendarState.UNKNOWN;else->CalendarState.MISSING}
        val name=if(list.size==1)list.single().title.takeIf{it.isNotBlank()}?.let{" · $it"}.orEmpty() else ""
        CalendarEntry(id.second,id.first,list.first().series,"SERIES",list.groupBy{it.key.season}.toSortedMap().map{(s,e)->"S$s "+episodeRanges(e.map{it.key.number})}.joinToString(" · ")+name,state)
    }
    return (premieres+rows).sortedWith(compareBy<CalendarEntry>{it.date}.thenBy{it.title.lowercase()})
}
