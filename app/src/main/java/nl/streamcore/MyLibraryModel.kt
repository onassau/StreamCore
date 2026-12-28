package nl.streamcore

internal enum class LibrarySection(private val nl:String){
    CONTINUE("Verder kijken"), WATCHLIST("Watchlist"), FAVORITES("Favorieten"),
    RECENT("Recent bekeken"), WATCHED("Bekeken"), RECOVER("Oude favorieten"), OFFLINE("Offline");
    val label get()=tr(nl)
}
internal fun libraryWatchSelection(entries:Collection<WatchProgress>,section:LibrarySection,kind:String,search:String):List<WatchProgress>{
    return entries.filter{entry->
        !entry.deleted && (kind.isEmpty() || entry.kind.name==kind || (kind=="SERIES" && entry.kind==MediaKind.EPISODE)) &&
            SearchNormalizer.matches(search,entry.title) &&
            when(section){
                LibrarySection.CONTINUE->entry.resume()>0
                LibrarySection.RECENT->entry.recorded
                LibrarySection.WATCHED->entry.seen
                else->false
            }
    }.sortedWith(compareByDescending<WatchProgress>{if(section==LibrarySection.WATCHED)it.revision else it.lastPlayed}
        .thenBy{it.source}.thenBy{it.id})
}
