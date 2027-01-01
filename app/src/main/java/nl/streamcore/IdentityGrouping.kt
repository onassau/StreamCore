package nl.streamcore

/** Pure, conservative equivalence policy. All opaque evidence tokens are keyed before this layer. */
internal data class IdentityEvidence(val key:String,val year:Int?,val approved:String?=null,
    val verified:String?=null,val approvedYear:Int?=null,val uncertain:Boolean=false,
    /** Identities that the user said this stream is not, as far as others with this title have them. */
    val refused:Set<String> = emptySet()){
    val compatible:Boolean get()=!uncertain && (year==null || approvedYear==null || year==approvedYear)
    val effectiveYear:Int? get()=year ?: approvedYear
}
internal data class IdentityGroup(val keys:List<String>,val confidence:String,val discriminator:String)
internal fun identityGroups(rows:List<IdentityEvidence>):List<IdentityGroup>{
    val eligible=rows.filter{it.compatible}
    val result=mutableListOf<IdentityGroup>()
    val assigned=mutableSetOf<String>()
    // Conflicting verified identities at the same title/year block provisional equivalence.
    for((year,all) in eligible.filter{it.year!=null}.groupBy{it.year}){
        // A stream that the user took out does not break up the others.
        val items=withoutRefusing(all)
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

/** Without the streams that the user said are not the title of one of the others. */
private fun withoutRefusing(rows:List<IdentityEvidence>):List<IdentityEvidence>{
    if(rows.all{it.refused.isEmpty()})return rows
    val known=rows.mapNotNull{it.approved}.toSet()
    return rows.filter{r->r.refused.none{it in known}}
}

internal data class ReviewEdge(val left:String,val right:String,val decision:String)
internal fun pairCompatible(a:IdentityEvidence,b:IdentityEvidence):Boolean =
    a.compatible && b.compatible && a.approved !in b.refused && b.approved !in a.refused &&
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
 * Possible poster evidence is sufficient when directly supported; a star with a strong edge may
 * extend across a shared reference. Arbitrary transitive chains and identity conflicts remain blocked. */
internal fun posterGroups(rows:List<IdentityEvidence>,edges:List<ReviewEdge>,posters:Map<String,PosterFingerprint>,
    existing:List<IdentityGroup>):List<IdentityGroup>{
    val byKey=rows.associateBy{it.key}
    val anchors=existing.filter{it.confidence!="PROVISIONAL"}
    val occupied=anchors.flatMap{it.keys}.toSet()
    val units=anchors.map{it.keys} + rows.filter{it.key !in occupied && it.compatible && it.key in posters}.map{listOf(it.key)}
    val blocked=edges.filter{it.decision!="CONFIRM"}.map{setOf(it.left,it.right)}.toSet()
    // At most MAX_BUCKET physical members; compute pair comparisons once.
    val visualCache=mutableMapOf<Pair<String,String>,Int>()
    fun visual(a:String,b:String):Int{
        val key=if(a<b)a to b else b to a
        return visualCache.getOrPut(key){
            val x=posters[a];val y=posters[b]
            when{ x==null || y==null->0;PosterMatching.strong(x,y)->2;PosterMatching.possible(x,y)->1;else->0 }
        }
    }
    fun safe(a:String,b:String)=pairCompatible(byKey.getValue(a),byKey.getValue(b)) && setOf(a,b) !in blocked
    fun connected(a:List<String>,b:List<String>)=a.any{x->b.any{y->visual(x,y)>0}}
    fun crossSafe(a:List<String>,b:List<String>)=a.all{x->b.all{y->safe(x,y) && visual(x,y)>0}}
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
        val kept=withoutRefusing(component.flatten().map(byKey::getValue)).map{it.key}.toSet()
        component.removeAll{unit->unit.any{it !in kept}}
        if(component.size<2)continue
        val keys=component.flatten().sorted()
        if(keys.indices.any{j->(j+1 until keys.size).any{k->!safe(keys[j],keys[k])}})continue
        val clique=component.indices.all{j->(j+1 until component.size).all{k->crossSafe(component[j],component[k])}}
        // A shared physical reference can directly support every other unit; no arbitrary chain.
        val star=component.any{unit->unit.any{hub->
            val outside=component.filter{it!=unit}.flatten()
            outside.all{visual(hub,it)>0} && outside.any{visual(hub,it)==2}
        }}
        // An independently confirmed multi-member identity can also serve as a distributed
        // reference: every outside stream must have direct evidence to that same identity,
        // even if its poster differs from another member's poster. Do not recurse through
        // possible-only links or treat a newly inferred poster group as a verified anchor.
        val anchoredBridge=component.any{unit->
            val outside=component.filter{it!=unit}.flatten()
            anchors.any{it.keys==unit && it.confidence in setOf("USER_CONFIRMED","CONFIRMED")} &&
                outside.all{other->unit.any{visual(it,other)>0}} &&
                outside.any{other->unit.any{visual(it,other)==2}}
        }
        if(!clique && !star && !anchoredBridge)continue
        result+=IdentityGroup(keys,"POSTER_CONFIRMED","poster:"+keys.first())
    }
    val used=result.flatMap{it.keys}.toSet()
    return existing.map{g->g.copy(keys=g.keys.filterNot{it in used})}.filter{it.keys.size>1}+result
}

/** Canonical identity is namespace + verified ID + known release year, never a translated title.
 * Existing explicit negative decisions disqualify the affected unit from global linking. */
internal fun canonicalIdentity(unit:List<IdentityEvidence>,edges:List<ReviewEdge>):String?{
    if(unit.isEmpty() || unit.any{!it.compatible})return null
    if(unit.indices.any{i->(i+1 until unit.size).any{j->!pairCompatible(unit[i],unit[j])}})return null
    val keys=unit.map{it.key}.toSet()
    if(edges.any{it.decision!="CONFIRM" && (it.left in keys || it.right in keys)})return null
    val verified=unit.mapNotNull{it.verified}.distinct().singleOrNull() ?: return null
    if(unit.none{it.verified==verified && it.approvedYear!=null})return null
    val year=unit.mapNotNull{it.effectiveYear}.distinct().singleOrNull() ?: return null
    return stableId("canonical-v2",verified,year.toString())
}

/**
 * The same stream through two accounts of one provider is the same title, also without a year. A bundle keeps every other
 * member it has; one that holds nothing but such copies is certain. A decision of the user and a conflict still go first.
 */
internal fun accountGroups(rows:List<IdentityEvidence>,edges:List<ReviewEdge>,copies:List<List<String>>,existing:List<IdentityGroup>):List<IdentityGroup>{
    if(copies.isEmpty())return existing
    val byKey=rows.associateBy{it.key}
    val blocked=edges.filter{it.decision!="CONFIRM"}.map{setOf(it.left,it.right)}.toSet()
    fun safe(keys:List<String>)=keys.indices.all{i->byKey.getValue(keys[i]).compatible && (i+1 until keys.size).all{j->
        setOf(keys[i],keys[j]) !in blocked && pairCompatible(byKey.getValue(keys[i]),byKey.getValue(keys[j]))}}
    val result=existing.toMutableList()
    for(copy in copies.map{it.distinct().sorted()}.filter{it.size>1}.sortedBy{it.first()}){
        val touched=result.filter{g->copy.any{it in g.keys}}
        if(touched.size>1)continue // Two bundles that were told apart stay apart.
        val old=touched.singleOrNull()
        val keys=(old?.keys.orEmpty()+copy).distinct().sorted()
        if(!safe(keys))continue
        val next=when{
            old==null->IdentityGroup(keys,"CONFIRMED","account:"+keys.first())
            old.confidence=="PROVISIONAL" && keys.toSet()==copy.toSet()->old.copy(keys=keys,confidence="CONFIRMED")
            else->old.copy(keys=keys)
        }
        if(old==null)result+=next else result[result.indexOf(old)]=next
    }
    return result
}
