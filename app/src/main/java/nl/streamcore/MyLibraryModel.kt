package nl.streamcore

internal enum class LibrarySection(val label:String){
    CONTINUE("Verder kijken"), WATCHLIST("Watchlist"), FAVORITES("Favorieten"),
    RECENT("Recent bekeken"), WATCHED("Bekeken"), RECOVER("Oude favorieten")
}
internal fun libraryWatchSelection(entries:Collection<WatchProgress>,section:LibrarySection,kind:String,search:String):List<WatchProgress>{
    val needle=SearchNormalizer.normalize(search)
    return entries.filter{entry->
        !entry.deleted && (kind.isEmpty() || entry.kind.name==kind || (kind=="SERIES" && entry.kind==MediaKind.EPISODE)) &&
            (needle.isEmpty() || SearchNormalizer.normalize(entry.title).contains(needle)) &&
            when(section){
                LibrarySection.CONTINUE->!entry.seen && entry.resume()>0
                LibrarySection.RECENT->entry.recorded
                LibrarySection.WATCHED->entry.seen
                else->false
            }
    }.sortedWith(compareByDescending<WatchProgress>{if(section==LibrarySection.WATCHED)it.revision else it.lastPlayed}
        .thenBy{it.source}.thenBy{it.id})
}
