package nl.streamcore

/** Exact physical browse predicates are passed into details, not reconstructed from title tags. */
data class CatalogBrowseScope(val sources:List<String>,val kind:MediaKind,val choice:BrowseChoice,
    val search:String,val after:Long?,val before:Long,val metadataKeys:KeyList?,val watchMode:Int=0,val watchTokens:String="",val profile:ProfileContext=ProfileContext.LOCAL,val searchAliasKeys:KeyList=KeyList.NONE){
    private val yearFrom=choice.yearFrom.takeIf{kind!=MediaKind.TV}
    private val yearTo=choice.yearTo.takeIf{kind!=MediaKind.TV}
    suspend fun canonicalEligible(dao:CatalogDao,media:Media):Boolean =
        PhysicalCatalogKey(media.source,media.id) in copy(search="",searchAliasKeys=KeyList.NONE).eligible(dao,media.identity().key)
    suspend fun eligible(dao:CatalogDao,title:String):Set<PhysicalCatalogKey> =
        if(sources.isEmpty())emptySet() else dao.detailEligible(sources,kind.name,choice.group,search,choice.favorites,
            choice.excludedRegions.sorted(),choice.groupRegion,yearFrom,yearTo,after,before,metadataKeys=metadataKeys,title=title,watchMode=watchMode,watchTokens=watchTokens,profile=profile.id,searchAliasKeys=searchAliasKeys).toSet()
}
