package nl.streamcore

/** A portion only admits unseen physical IDs. M3U emits an episode immediately before its parent. */
internal class PortionMediaLimiter(private val existing:Map<String,MutableSet<String>>,private val limit:Int=SyncSelection.PORTION_SIZE){
    private val counts=mutableMapOf<String,Int>()
    private val parents=mutableSetOf<String>()
    fun accept(m:Media):Boolean {
        val kind=m.kind.name
        val ids=existing[kind] ?: return false
        if(m.id in ids || counts.getOrDefault(kind,0)>=limit)return false
        if(m.kind==MediaKind.EPISODE){
            val series=existing[MediaKind.SERIES.name] ?: return false
            if(m.seriesId !in series && m.seriesId !in parents && counts.getOrDefault(MediaKind.SERIES.name,0)>=limit)return false
            parents+=m.seriesId
        }
        // Xtream series lists have no episode records; M3U only supplies parent records after episodes.
        if(m.kind==MediaKind.SERIES && parents.isNotEmpty() && m.id !in parents)return false
        ids.add(m.id)
        counts[kind]=counts.getOrDefault(kind,0)+1
        return true
    }
}
