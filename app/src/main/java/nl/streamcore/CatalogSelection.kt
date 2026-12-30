package nl.streamcore

/**
 * The rows and the order of [PHYSICAL_WINDOW_SQL], [MANUAL_WINDOW_SQL] and [RAIL_PROJECTION_SQL], asked with only the joins,
 * conditions and sort columns that this request uses. SQLite works out every part of a fixed query for every title, also the
 * parts that a request leaves empty; on a large catalog that was most of the time. The fixed queries stay the definition:
 * CatalogSelectionTest compares every filter and every order with them.
 */
internal class CatalogSelection(private val scope:CatalogBrowseScope,private val navCountry:String?=null,private val navCategory:String?=null){
    private val c=scope.choice
    private val sort=c.sort.query
    private val manual=c.sort==BrowseSort.MANUAL
    private val yearFrom=c.yearFrom.takeIf{scope.kind!=MediaKind.TV}
    private val yearTo=c.yearTo.takeIf{scope.kind!=MediaKind.TV}
    private val words=if(SearchNormalizer.normalize(scope.search).isEmpty())emptyList() else SearchNormalizer.terms(scope.search)
    private val whole=SearchNormalizer.normalize(scope.search)
    private val searching=scope.search.isNotEmpty() && whole.isNotEmpty()
    private val aliases=searching && scope.searchAliasKeys.isNotEmpty()

    /** Which levels of hiding exist here at all; most catalogs use none or one. */
    val rulesSql="SELECT DISTINCT scope FROM visibility_rules WHERE source IN (:sources) AND kind=:kind"
    val args:Map<String,Any?> =buildMap{
        put("sources",scope.sources);put("kind",scope.kind.name);put("groupName",c.group);put("groupRegion",c.groupRegion)
        put("excludedRegions",c.excludedRegions.sorted());put("navCountry",navCountry);put("navCategory",navCategory)
        put("yearFrom",yearFrom);put("yearTo",yearTo);put("addedAfter",scope.after);put("addedBefore",scope.before)
        put("profile",scope.profile.id);put("whole",whole);words.forEachIndexed{i,w->put("word$i",w)}
        put("searchAliasKeys",scope.searchAliasKeys);put("metadataKeys",scope.metadataKeys);put("watchTokens",scope.watchTokens)
    }

    private fun tokens(name:String,value:String)="$name(token,rest) AS (SELECT '',:$value UNION ALL SELECT substr(rest,1,instr(rest,',')-1),substr(rest,instr(rest,',')+1) FROM $name WHERE rest!='' AND instr(rest,',')>0)"
    private val lists=buildList{
        if(aliases)add(tokens("search_alias_tokens","searchAliasKeys"))
        if(scope.metadataKeys!=null)add(tokens("approved_tokens","metadataKeys"))
        if(scope.watchMode!=0)add(tokens("watch_tokens","watchTokens"))
    }
    private val with=if(lists.isEmpty())"" else "WITH RECURSIVE "+lists.joinToString(",")+" "

    /** All active rows of these sources, with a constant for everything this request does not look at. */
    private fun rows(rules:Set<String>):String{
        val hiding=listOf("ITEM" to "c.id","GROUP" to "c.category","COUNTRY" to COUNTRY,"TYPE" to "''").filter{it.first in rules}
        val country=manual || c.excludedRegions.isNotEmpty() || c.groupRegion.isNotEmpty() || navCountry!=null || "COUNTRY" in rules
        val seen=sort.startsWith("SEEN")
        return buildString{
            append("SELECT c.rowid AS place,c.source,c.generation,c.id,c.kind,c.title,c.category,c.providerOrder,c.providerAdded,c.releaseDate,c.normalizedTitle,c.releaseYear,c.identityTitle,")
            append(if(seen)"s.firstSeen" else "NULL").append(" AS firstSeen,").append(if(country)COUNTRY else "''").append(" AS country,")
            append(if(hiding.isEmpty())"0" else hiding.joinToString(",","COALESCE(",",0)"){"h"+it.first+".hidden"}).append(" AS hidden")
            if(manual)append(",COALESCE(n.position,n.seq) AS countryRank,COALESCE(g.position,g.seq) AS groupRank,COALESCE(i.position,i.seq) AS itemRank")
            append(" FROM catalog c INNER JOIN active_catalog a ON a.source=c.source AND a.kind=c.kind AND a.generation=c.generation")
            if(seen)append(" LEFT JOIN catalog_seen s ON s.source=c.source AND s.id=c.id")
            if(country)append(" LEFT JOIN group_regions r ON r.source=c.source AND r.kind=c.kind AND r.category=c.category LEFT JOIN country_overrides o ON o.source=c.source AND o.kind=c.kind AND o.category=c.category")
            for((level,target) in hiding)append(" LEFT JOIN visibility_rules h$level ON h$level.source=c.source AND h$level.kind=c.kind AND h$level.scope='$level' AND h$level.target=$target")
            if(manual)append(" LEFT JOIN manual_order n ON n.source=c.source AND n.kind=c.kind AND n.scope='COUNTRY' AND n.category='' AND n.target=$COUNTRY LEFT JOIN manual_order g ON g.source=c.source AND g.kind=c.kind AND g.scope='GROUP' AND g.category='' AND g.target=c.category LEFT JOIN manual_order i ON i.source=c.source AND i.kind=c.kind AND i.scope='ITEM' AND i.category=c.category AND i.target=c.id")
        }
    }
    private val filters=buildList{
        add("x.hidden=0");add("x.source IN (:sources)");add("x.kind=:kind")
        if(c.group.isNotEmpty() || c.groupRegion.isNotEmpty())add("x.category=:groupName")
        if(c.groupRegion.isNotEmpty())add("x.country=:groupRegion")
        if(c.excludedRegions.isNotEmpty())add("x.country NOT IN (:excludedRegions)")
        if(navCountry!=null)add("x.country=:navCountry")
        if(navCategory!=null)add("x.category=:navCategory")
        if(yearFrom!=null)add("x.releaseYear>=:yearFrom")
        if(yearTo!=null)add("x.releaseYear<=:yearTo")
        if(scope.after!=null)add("x.providerAdded>=:addedAfter AND x.providerAdded<=:addedBefore")
        if(c.favorites)add("EXISTS(SELECT 1 FROM personal_library_entries f WHERE f.profile=:profile AND f.collection='FAVORITE' AND f.source=x.source AND f.kind=x.kind AND f.id=x.id)")
        if(scope.metadataKeys!=null)add("(hex(x.source)||':'||hex(x.id)||':'||hex(x.title)||':'||COALESCE(CAST(x.releaseDate AS TEXT),'null')) IN (SELECT token FROM approved_tokens WHERE token!='')")
        if(scope.watchMode!=0)add("(hex(x.source)||':'||hex(x.id)||':'||hex(x.generation)) "+(if(scope.watchMode==1)"" else "NOT ")+"IN (SELECT token FROM watch_tokens WHERE token!='')")
    }.joinToString(" AND ")
    private val match=if(!searching)null else buildString{
        append("(instr(x.normalizedTitle,:whole)>0 OR instr(x.identityTitle,:whole)>0 OR ")
        append(if(words.isEmpty())"1" else words.indices.joinToString(" AND ","(",")"){"(instr(x.normalizedTitle,:word$it)>0 OR instr(x.identityTitle,:word$it)>0)"})
        if(aliases)append(" OR (x.kind||':'||hex(x.source)||':'||hex(x.id)||':'||hex(x.title)||':'||COALESCE(CAST(x.releaseDate AS TEXT),'null')||':'||hex(x.generation)) IN (SELECT token FROM search_alias_tokens WHERE token!='')")
        append(")")
    }
    private val order=(if((manual || sort=="PROVIDER_ORDER") && scope.sources.size>1)"+x.source," else "")+when(sort){
        "MANUAL"->"x.countryRank IS NULL,x.countryRank,x.country,x.groupRank IS NULL,x.groupRank,x.category COLLATE NOCASE,x.category,x.itemRank IS NULL,x.itemRank,x.providerOrder IS NULL,x.providerOrder,"
        "PROVIDER_ORDER"->"x.providerOrder IS NULL,x.providerOrder,"
        // Without a date of the provider, or with the same one for everything, the year says what is new.
        "ADDED_NEW"->"x.providerAdded IS NULL,x.providerAdded DESC,x.releaseYear DESC,"
        "ADDED_OLD"->"x.providerAdded IS NULL,x.providerAdded,"
        "RELEASE_NEW"->"x.releaseDate IS NULL,x.releaseDate DESC,"
        "RELEASE_OLD"->"x.releaseDate IS NULL,x.releaseDate,"
        "SEEN_NEW"->"x.firstSeen IS NULL,x.firstSeen DESC,"
        "SEEN_OLD"->"x.firstSeen IS NULL,x.firstSeen,"
        "TITLE_DESC"->"x.title COLLATE NOCASE DESC,"
        "TITLE_ASC"->""
        else->error("Unknown order")
    }+"x.title COLLATE NOCASE,x.source,x.id"

    /** Only the places of the titles, in order; the titles themselves are read for the part that is on screen. */
    fun placesSql(rules:Set<String>,limited:Boolean)=with+"SELECT x.place FROM ("+rows(rules)+") x WHERE "+filters+(match?.let{" AND $it"} ?: "")+" ORDER BY "+order+(if(limited)" LIMIT :limit" else "")

    /** Columns: source,generation,id,title,category,releaseDate,logicalId of a published bundle or NULL,matched,providerAdded,releaseYear. */
    fun railsSql(rules:Set<String>,bundled:Boolean)=with+"SELECT x.source,x.generation,x.id,x.title,x.category,x.releaseDate,"+
        (if(bundled)"CASE WHEN p.evidence IS NOT NULL THEN m.logicalId END" else "NULL")+","+(match ?: "1")+",x.providerAdded,x.releaseYear FROM ("+rows(rules)+") x"+
        (if(bundled)" LEFT JOIN logical_member m ON m.source=x.source AND m.id=x.id AND m.kind=x.kind AND m.identityTitle=x.identityTitle LEFT JOIN logical_publication p ON p.kind=m.kind AND p.identityTitle=m.identityTitle AND p.evidence=m.evidence AND p.session=:session AND p.sourceScope=:sourceScope AND p.catalogStamp=($ACTIVE_IDENTITY_STAMP)" else "")+
        " WHERE "+filters+(match?.let{" AND ("+it+(if(bundled)" OR EXISTS(SELECT 1 FROM logical_member q WHERE q.source=x.source AND q.id=x.id AND q.kind=x.kind AND q.logicalId LIKE 'canonical:%')" else "")+")"} ?: "")+" ORDER BY "+order

    private companion object{const val COUNTRY="COALESCE(o.country,r.country,'UNKNOWN')"}
}
