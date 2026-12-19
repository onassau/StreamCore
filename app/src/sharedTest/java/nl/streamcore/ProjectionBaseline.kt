package nl.streamcore

/** Historical comparison for bounded membership regression tests. */
internal fun projectLoaded(rows:List<Media>,published:List<PublishedMember>):List<PresentedCard>{
    val logical=published.associateBy{it.source to it.id}
    val groups=linkedMapOf<String,MutableList<Pair<Int,Media>>>()
    rows.forEachIndexed{i,m->
        val link=logical[m.source to m.id]
        val key=link?.let{"g:"+it.logicalId} ?: "s:"+stableId(m.source,m.id,m.kind.name)
        groups.getOrPut(key){mutableListOf()}.add(i to m)
    }
    return groups.map{(key,items)->
        val (i,m)=items.first()
        PresentedCard(m.copy(presentationKey=key,variantCount=items.size),i,items.last().first)
    }
}
