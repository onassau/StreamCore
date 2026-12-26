package nl.streamcore

internal fun catalogReleaseYear(kind:String,title:String,releaseDate:Long?,providerYear:Int?=null):Int? =
    mediaIdentity(kind,title,releaseDate,providerYear).year

enum class AddedPeriod(private val nl:String,val days:Int){
    ALL("Alle periodes",0), DAY("Afgelopen 24 uur",1), WEEK("Afgelopen 7 dagen",7),
    MONTH("Afgelopen 30 dagen",30), QUARTER("Afgelopen 90 dagen",90);
    val label get()=tr(nl)
}
internal fun AddedPeriod.cutoff(now:Long):Long?=if(days==0)null else now-days*86_400_000L
internal fun BrowseChoice.resetFilters():BrowseChoice=BrowseChoice(layout=layout,density=density)
