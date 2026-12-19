package nl.streamcore

/** Pure, conservative equivalence policy. All opaque evidence tokens are keyed before this layer. */
internal data class IdentityEvidence(val key:String,val year:Int?,val approved:String?=null,
    val verified:String?=null,val approvedYear:Int?=null,val uncertain:Boolean=false){
    val compatible:Boolean get()=!uncertain && (year==null || approvedYear==null || year==approvedYear)
    val effectiveYear:Int? get()=year ?: approvedYear
}
internal data class IdentityGroup(val keys:List<String>,val confidence:String,val discriminator:String)
internal fun identityGroups(rows:List<IdentityEvidence>):List<IdentityGroup>{
    val eligible=rows.filter{it.compatible}
    val result=mutableListOf<IdentityGroup>()
    val assigned=mutableSetOf<String>()
    // Conflicting verified identities at the same title/year block provisional equivalence.
    for((year,items) in eligible.filter{it.year!=null}.groupBy{it.year}){
        val tokens=items.mapNotNull{it.approved}.distinct()
        val namespaces=items.mapNotNull{it.verified}.distinct()
        val blocked=rows.any{!it.compatible && (it.year==null || it.year==year)}
        if(!blocked && tokens.size<=1 && namespaces.size<=1 && items.size>1 &&
            items.any{it.verified==null}){
            val keys=items.map{it.key}.sorted()
            result+=IdentityGroup(keys,"PROVISIONAL","year:"+year);assigned.addAll(keys)
        }
    }
    // Unknown-year members can only join by a verified opaque ID and compatible effective year.
    for((id,items) in eligible.filter{it.key !in assigned && it.verified!=null}
        .groupBy{it.verified!! to it.effectiveYear}){
        if(items.size>1){
            val keys=items.map{it.key}.sorted()
            result+=IdentityGroup(keys,"CONFIRMED","verified:"+id.first+":"+id.second)
        }
    }
    return result
}

internal data class ReviewEdge(val left:String,val right:String,val decision:String)
internal fun pairCompatible(a:IdentityEvidence,b:IdentityEvidence):Boolean =
    a.compatible && b.compatible &&
    listOfNotNull(a.effectiveYear,b.effectiveYear).distinct().size<=1 &&
    listOfNotNull(a.approved,b.approved).distinct().size<=1 &&
    listOfNotNull(a.verified,b.verified).distinct().size<=1
internal fun reviewedGroups(rows:List<IdentityEvidence>,edges:List<ReviewEdge>):List<IdentityGroup>{
    val byKey=rows.associateBy{it.key}
    val blocked=edges.filter{it.decision!="CONFIRM"}.map{setOf(it.left,it.right)}.toSet()
    fun safe(keys:List<String>):Boolean=keys.indices.all{i->
        (i+1 until keys.size).all{j->setOf(keys[i],keys[j]) !in blocked &&
            pairCompatible(byKey.getValue(keys[i]),byKey.getValue(keys[j]))}
    }
    val manual=mutableListOf<List<String>>()
    for(e in edges.filter{it.decision=="CONFIRM"}.sortedWith(compareBy<ReviewEdge>{it.left}.thenBy{it.right})){
        if(e.left !in byKey || e.right !in byKey)continue
        val touched=manual.filter{e.left in it || e.right in it}
        val union=(touched.flatten()+listOf(e.left,e.right)).distinct().sorted()
        if(safe(union)){manual.removeAll(touched.toSet());manual.add(union)}
    }
    // A conflicting manual edge cannot be bypassed via a third member or a provisional group.
    val used=manual.flatten().toSet()
    val automatic=identityGroups(rows).map{it.copy(keys=it.keys.filterNot{key->key in used})}.filter{it.keys.size>1 && safe(it.keys)}
    return manual.map{keys->IdentityGroup(keys,"USER_CONFIRMED","manual:"+keys.first())}+automatic
}

/** Poster matching cross-checks whole confirmed groups as atomic units.
 * Manual/verified internal edges need no visual proof; every new cross-group pair does.
 * An ambiguous non-clique component is left unchanged, never resolved by traversal order. */
internal fun posterGroups(rows:List<IdentityEvidence>,edges:List<ReviewEdge>,posters:Map<String,PosterFingerprint>,
    existing:List<IdentityGroup>):List<IdentityGroup>{
    val byKey=rows.associateBy{it.key}
    val anchors=existing.filter{it.confidence!="PROVISIONAL"}
    val occupied=anchors.flatMap{it.keys}.toSet()
    val units=anchors.map{it.keys} + rows.filter{it.key !in occupied && it.compatible && it.key in posters}.map{listOf(it.key)}
    val blocked=edges.filter{it.decision!="CONFIRM"}.map{setOf(it.left,it.right)}.toSet()
    // At most MAX_BUCKET physical members; compute pair comparisons once.
    val visualCache=mutableMapOf<Pair<String,String>,Boolean>()
    fun visual(a:String,b:String):Boolean{
        val key=if(a<b)a to b else b to a
        return visualCache.getOrPut(key){
            val x=posters[a];val y=posters[b]
            x!=null && y!=null && PosterMatching.strong(x,y)
        }
    }
    fun safe(a:String,b:String)=pairCompatible(byKey.getValue(a),byKey.getValue(b)) && setOf(a,b) !in blocked
    fun connected(a:List<String>,b:List<String>)=a.any{x->b.any{y->visual(x,y)}}
    fun crossSafe(a:List<String>,b:List<String>)=a.all{x->b.all{y->safe(x,y) && visual(x,y)}}
    val pool=units.toMutableList()
    val result=mutableListOf<IdentityGroup>()
    while(pool.isNotEmpty()){
        val component=mutableListOf(pool.removeAt(0))
        var i=0
        while(i<component.size){
            val a=component[i++]
            val found=pool.filter{connected(a,it)}
            component.addAll(found);pool.removeAll(found.toSet())
        }
        if(component.size<2)continue
        if(component.indices.any{j->(j+1 until component.size).any{k->!crossSafe(component[j],component[k])}})continue
        val keys=component.flatten().sorted()
        result+=IdentityGroup(keys,"POSTER_CONFIRMED","poster:"+keys.first())
    }
    val used=result.flatMap{it.keys}.toSet()
    return existing.map{g->g.copy(keys=g.keys.filterNot{it in used})}.filter{it.keys.size>1}+result
}
