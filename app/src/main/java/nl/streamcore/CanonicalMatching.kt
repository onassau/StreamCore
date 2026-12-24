package nl.streamcore

/** Independent evidence only; materialized copies can never vote for their own identity. */
internal data class CanonicalVote(val member:String,val source:String,val id:String,val origin:String){
    val rank:Int get()=when(origin){"MANUAL","LEGACY"->LOCAL_CONFIRMED;"PEER"->3;"PEER_RELATED","AUTO_VISUAL"->2;"AUTO_TITLE"->1;else->0}
    companion object{const val LOCAL_CONFIRMED=4}
}
internal fun canonicalWinner(votes:List<CanonicalVote>):String?{
    val independent=votes.filter{it.rank>0}
    val protectedIds=independent.filter{it.rank==CanonicalVote.LOCAL_CONFIRMED}.map{it.id}.distinct()
    if(protectedIds.size>1)return null
    if(protectedIds.size==1)return protectedIds.single()
    val scores=independent.groupBy{it.id}.mapValues{(_,items)->
        val rank=items.maxOf{it.rank}
        rank to items.filter{it.rank==rank}.map{it.source}.distinct().size
    }
    val best=scores.values.maxWithOrNull(compareBy<Pair<Int,Int>>{it.first}.thenBy{it.second}) ?: return null
    return scores.filterValues{it==best}.keys.singleOrNull()
}
