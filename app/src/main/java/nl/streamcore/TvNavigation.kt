package nl.streamcore

/** Navigation is an additional intersection, not a mutation of existing browse filters. */
data class TvNavigation(val country:String?=null,val category:String?=null,
    val expanded:Set<String> = emptySet(),val anchorKey:String?=null,val anchorIndex:Int=0,val anchorOffset:Int=0){
    fun reconcile(groups:List<BrowseGroup>):TvNavigation{
        val codes=groups.map{it.country}.toSet()
        val next=when{
            country==null->copy(category=null)
            country !in codes->copy(country=null,category=null)
            category!=null && groups.none{it.country==country && it.category==category}->copy(category=null)
            else->this
        }
        return next.copy(expanded=expanded.intersect(codes))
    }
}
internal fun allowedTvGroups(groups:List<BrowseGroup>,choice:BrowseChoice)=groups.filter{
    it.country !in choice.excludedRegions &&
        (choice.groupRegion.isBlank() || choice.groupRegion==it.country) &&
        ((choice.group.isBlank() && choice.groupRegion.isBlank()) || choice.group==it.category)
}
internal fun tvRegionKey(code:String)="r:"+code
internal fun tvGroupKey(code:String,category:String)="g:"+code+":"+category
internal fun tvMenuKeys(groups:List<BrowseGroup>,expanded:Set<String>)=buildList{
    add("all")
    groups.groupBy{it.country}.forEach{(code,children)->
        add(tvRegionKey(code))
        if(code in expanded)children.forEach{add(tvGroupKey(code,it.category))}
    }
}
internal fun tvGroupLabel(category:String)=stripMediaTitleTags(category).ifBlank{tr("Zonder groep")}
