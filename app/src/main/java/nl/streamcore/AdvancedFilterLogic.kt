package nl.streamcore

import java.time.Instant
import java.time.ZoneOffset

private val bracketYear=Regex("[\\[(]((?:18|19|20|21)\\d{2})[\\])]")
private val trailingYear=Regex("\\s[-–—]\\s*((?:18|19|20|21)\\d{2})\\s*$")

internal fun catalogReleaseYear(kind:String,title:String,releaseDate:Long?):Int? {
    if(kind!="MOVIE"&&kind!="SERIES")return null
    if(releaseDate!=null)return runCatching{Instant.ofEpochMilli(releaseDate).atZone(ZoneOffset.UTC).year}
        .getOrNull()?.takeIf{it in 1800..2199}
    val years=(bracketYear.findAll(title).mapNotNull{it.groupValues[1].toIntOrNull()}.toList()+
        listOfNotNull(trailingYear.find(title)?.groupValues?.get(1)?.toIntOrNull())).distinct()
    return years.singleOrNull()
}
enum class AddedPeriod(val label:String,val days:Int){
    ALL("Alle periodes",0), DAY("Afgelopen 24 uur",1), WEEK("Afgelopen 7 dagen",7),
    MONTH("Afgelopen 30 dagen",30), QUARTER("Afgelopen 90 dagen",90)
}
internal fun AddedPeriod.cutoff(now:Long):Long?=if(days==0)null else now-days*86_400_000L
internal fun BrowseChoice.resetFilters():BrowseChoice=BrowseChoice(layout=layout,density=density)
