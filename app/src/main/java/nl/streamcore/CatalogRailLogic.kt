package nl.streamcore

import java.text.Normalizer
import java.util.Locale

internal enum class CatalogRailMode(private val nl:String){
    FLAT("Alles onder elkaar"), CHANNEL("Gegroepeerd per kanaal"), GENRE("Genres");
    val label get()=tr(nl)
}
internal data class GenreRailRule(val label:String,val aliases:List<String>)
internal val defaultGenreRulesText="""
Actie|action
Avontuur|adventure
Animatie|animation
Komedie|comedy,comedie
Documentaire|documentary
Drama|drama
Familie|family
Fantasy|fantasie
Geschiedenis|history
Horror|horror
Misdaad|crime
Muziek|music
Mysterie|mystery
Romantiek|romance
Sciencefiction|science fiction,sci fi,scifi
Thriller|thriller
Oorlog|war
Western|western
""".trim()
private val separators=Regex("[^\\p{L}\\p{N}]+")
internal fun railWords(value:String):String=separators.replace(Normalizer.normalize(value,Normalizer.Form.NFKC).lowercase(Locale.ROOT)," ").trim()
internal fun parseGenreRules(text:String):List<GenreRailRule>?{
    if(text.length>8192)return null
    val lines=text.lines().filter{it.isNotBlank()}
    if(lines.size !in 1..40)return null
    val rules=lines.map{line->
        val parts=line.split('|')
        if(parts.size>2)return null
        val label=parts.first().trim()
        val aliases=parts.getOrNull(1).orEmpty().split(',').map{it.trim()}.filter{it.isNotBlank()}
        if(label.length !in 1..60 || railWords(label).isBlank() || aliases.size>20 || aliases.any{it.length>60 || railWords(it).isBlank()})return null
        GenreRailRule(label,aliases)
    }
    return rules.takeIf{it.map{r->railWords(r.label)}.distinct().size==it.size}
}
internal fun formatGenreRules(rules:List<GenreRailRule>)=rules.joinToString("\n"){it.label+"|"+it.aliases.joinToString(",")}
internal data class ChannelRailRule(val label:String,val aliases:List<String>)
private val newReleaseAliases=setOf("new release","new releases","new released","new movies","bioscoop","cinema","cinemas","new arrivals","nieuw uitgebracht")
internal val defaultChannelRules=listOf(ChannelRailRule("New Releases",newReleaseAliases.toList()))
internal fun formatChannelRules(rules:List<ChannelRailRule>)=formatGenreRules(rules.map{GenreRailRule(it.label,it.aliases)})
internal fun parseChannelRules(text:String):List<ChannelRailRule>?{
    if(text.isBlank())return emptyList()
    if(text.length>8192)return null
    val lines=text.lines().filter{it.isNotBlank()}
    if(lines.size>40)return null
    val parsed=lines.map{line->
        val label=line.substringBefore('|').trim()
        val aliases=line.substringAfter('|',"").split(',').map{it.trim()}.filter{it.isNotBlank()}
        if(label.length !in 1..60 || railWords(label).isBlank() || aliases.size>20 ||
            aliases.any{it.length>120 || railWords(it).isBlank()})return null
        ChannelRailRule(label,aliases)
    }
    if(parsed.map{railWords(it.label)}.distinct().size!=parsed.size)return null
    val owners=mutableMapOf<String,String>()
    for(rule in parsed){
        for(alias in listOf(rule.label)+rule.aliases){
            val normalized=railWords(alias)
            val previous=owners.put(normalized,rule.label)
            if(previous!=null && previous!=rule.label)return null
        }
    }
    return parsed
}
private fun compactChannel(value:String):String{
    var words=railWords(value).split(' ').filter{it.isNotBlank()}
    // Only boundary tags; never strip language-like words inside a channel name.
    val tags=setOf("multi","multilingual","dual","english","nederlands","dutch","french","german","spanish","vostfr","nl","nld","dut","en","eng","de","deu","ger","fr","fra","fre","es","spa","it","ita","pt","por","tr","tur","pl","pol","ar","ara","uk","us","be","ru","rus")
    fun tag(s:String)=s in tags
    while(words.size>1 && tag(words.first()))words=words.drop(1)
    while(words.size>1 && tag(words.last()))words=words.dropLast(1)
    return words.joinToString(" ")
}
internal fun channelRail(value:String,rules:List<ChannelRailRule> = defaultChannelRules):String{
    val raw=railWords(value)
    val clean=compactChannel(value)
    // Exact provider group links win, then a language-neutral alias. Rule order breaks ties.
    rules.firstOrNull{r->(listOf(r.label)+r.aliases).any{railWords(it)==raw}}?.let{return it.label}
    rules.firstOrNull{r->(listOf(r.label)+r.aliases).any{compactChannel(it)==clean}}?.let{return it.label}
    rules.firstOrNull{r->r.label=="New Releases" && r.aliases.any{alias->" $clean ".contains(" "+railWords(alias)+" ")}}?.let{return it.label}
    return if(clean.isBlank())"Overig" else clean.split(' ').joinToString(" "){it.replaceFirstChar{c->c.titlecase(Locale.ROOT)}}
}

/** Preserve search-matched representatives; canonical non-searching peers contribute only to counts. */
internal fun collapseRailProjection(rows:List<RailProjectionRow>):List<CatalogRailRow>{
    val counts=rows.asSequence().filter{it.matched || it.presentationKey.startsWith("g:canonical:")}
        .groupingBy{it.presentationKey}.eachCount()
    return rows.filter{it.matched}.map{r->CatalogRailRow(r.source,r.generation,r.id,r.title,r.category,r.releaseDate,
        r.presentationKey,counts[r.presentationKey] ?: 1,r.added,r.year)}
}
/** [entries] may also contain titles that are not in the catalog; [cards] never does. */
internal data class CatalogRail(val label:String,val cards:List<CatalogRailRow>,val key:String="l:"+label,val collection:MediaCollection?=null,
    val entries:List<CollectionEntry> = cards.map{CollectionEntry(it,null)},val count:CollectionCount?=null,val note:String?=null,
    /** Whole film series instead of single titles. */
    val series:List<FilmSeries> = emptyList()){
    /** Not from the provider: a new one starts on top. */
    val added get()=collection!=null || series.isNotEmpty()
}
private const val UNKNOWN_GENRE="Overig / onbekend genre"
private val ownRailNames by lazy{parseGenreRules(defaultGenreRulesText).orEmpty().map{it.label}.toSet()+"Overig"+UNKNOWN_GENRE}
/** The names of the app itself are translated; what the provider or the user wrote stays as it is. */
internal fun railName(label:String)=if(label in ownRailNames)tr(label) else label
internal data class CatalogRailIndex(val channels:List<CatalogRail>,val genres:List<CatalogRail>,val rows:List<CatalogRailRow> = emptyList(),
    /** With [ranking], new and popular rails come first; [usual] is the order in which they stand without it. */
    val ranking:CatalogRanking?=null,val usual:List<String> = emptyList())

/** Words around a genre that do not make it another category. */
private val genreFiller=setOf("en","and","et","und","film","films","movie","movies","serie","series","tv","vod")
/** The genres in a name that says nothing else: "Action & Adventure" has two, "Studio Family" none. */
internal class GenreNames(rules:List<GenreRailRule>){
    private val names=(rules+parseGenreRules(defaultGenreRulesText).orEmpty()).flatMap{r->(listOf(r.label)+r.aliases).map{railWords(it).split(' ') to r.label}}
        .distinctBy{it.first}.sortedByDescending{it.first.size}
    fun of(value:String):List<String>{
        var words=compactChannel(value).split(' ').filter{it.isNotBlank()}
        val found=linkedSetOf<String>()
        while(words.isNotEmpty()){
            val name=names.firstOrNull{words.take(it.first.size)==it.first}
            if(name!=null){found+=name.second;words=words.drop(name.first.size)}
            else if(words.first() in genreFiller)words=words.drop(1)
            else return emptyList()
        }
        return found.toList()
    }
}
/** The rail of the main genre: the order of the metadata decides, then the rail that holds most versions. */
internal fun mainGenreRail(rails:Map<String,List<String>>,known:List<String>,versions:Map<String,Int>):String?{
    for(genre in known)rails.filterValues{genre in it}.keys.minByOrNull{rails.getValue(it).size}?.let{return it}
    return rails.keys.maxByOrNull{versions[it] ?: 0}
}

/** One card per confirmed presentation key per rail; membership can come from any eligible variant.
 * With [mainGenreOnly], for search results, a title stands in one genre at most; channels and other categories still repeat it. */
internal fun buildCatalogRails(rows:List<CatalogRailRow>,rules:List<GenreRailRule>,genres:Map<MetadataFilterIdentity,List<String>>,kind:String,channelRules:List<ChannelRailRule> = defaultChannelRules,mainGenreOnly:Boolean=false,ranking:CatalogRanking?=null):CatalogRailIndex{
    ranking?.learn(rows)
    val channels=linkedMapOf<String,LinkedHashMap<String,CatalogRailRow>>()
    val genreRows=linkedMapOf<String,LinkedHashMap<String,CatalogRailRow>>()
    val genreMatchers=rules.map{r->r.label to (listOf(r.label)+r.aliases).map(::railWords).distinct()}
    val channelCache=mutableMapOf<String,String>()
    // Thousands of titles share one provider category: evaluate its words once.
    val categoryGenres=mutableMapOf<String,List<String>>()
    val names=if(mainGenreOnly)GenreNames(rules) else null
    val nameCache=mutableMapOf<String,List<String>>()
    val grouped=rows.groupBy{it.presentationKey}
    // Few of all titles have a description; only those are worth a comparison of everything that identifies a title.
    val describedIds=genres.keys.mapTo(HashSet()){it.id}
    for(variants in grouped.values){
        val genresForBundle=linkedSetOf<String>()
        val representative=variants.first()
        val described=linkedSetOf<String>()
        val inChannel=linkedMapOf<String,Int>();val inGenre=mutableMapOf<String,Int>()
        for(row in variants){
            val channel=channelCache.getOrPut(row.category){channelRail(row.category,channelRules)}
            channels.getOrPut(channel){linkedMapOf()}.putIfAbsent(row.presentationKey,row)
            inChannel[channel]=(inChannel[channel] ?: 0)+1
            val known=if(row.id !in describedIds)emptyList() else genres[MetadataFilterIdentity(row.source,row.id,row.title,kind,row.releaseDate)].orEmpty().map(::railWords)
            names?.let{n->known.forEach{described+=nameCache.getOrPut(it){n.of(it)}}}
            val fromCategory=categoryGenres.getOrPut(row.category){
                val category=" "+railWords(row.category)+" "
                genreMatchers.filter{(_,aliases)->aliases.any{category.contains(" $it ")}}.map{it.first}
            }
            genresForBundle+=fromCategory
            fromCategory.forEach{inGenre[it]=(inGenre[it] ?: 0)+1}
            if(known.isNotEmpty())genreMatchers.forEach{(label,aliases)->if(aliases.any{it in known})genresForBundle.add(label)}
        }
        if(names!=null){
            val genreChannels=inChannel.keys.associateWith{c->nameCache.getOrPut(c){names.of(c)}}.filterValues{it.isNotEmpty()}
            if(genreChannels.size>1){
                val main=mainGenreRail(genreChannels,described.toList(),inChannel)
                for(c in genreChannels.keys)if(c!=main){channels[c]?.remove(representative.presentationKey);if(channels[c]?.isEmpty()==true)channels.remove(c)}
            }
            if(genresForBundle.size>1)mainGenreRail(genresForBundle.associateWith{listOf(it)},described.toList(),inGenre)?.let{main->genresForBundle.retainAll{it==main}}
        }
        if(genresForBundle.isEmpty())genreRows.getOrPut(UNKNOWN_GENRE){linkedMapOf()}[representative.presentationKey]=representative
        else genresForBundle.forEach{label->genreRows.getOrPut(label){linkedMapOf()}[representative.presentationKey]=representative}
    }
    // The versions of a title within one rail, so its place does not depend on what is found elsewhere.
    fun best(kept:Map<String,LinkedHashMap<String,CatalogRailRow>>,of:(CatalogRailRow)->Collection<String>):Map<String,Map<String,Double>>{
        val scores=HashMap<String,HashMap<String,Double>>()
        if(ranking!=null)for(row in rows)for(label in of(row))if(kept[label]?.containsKey(row.presentationKey)==true)
            scores.getOrPut(label){HashMap()}.merge(row.presentationKey,ranking.of(row),::maxOf)
        return scores
    }
    val inGenres=HashMap<String,MutableList<String>>()
    if(ranking!=null)genreRows.forEach{(label,cards)->cards.keys.forEach{inGenres.getOrPut(it){mutableListOf()}+=label}}
    val channelScores=best(channels){listOf(channelCache.getValue(it.category))}
    val genreScores=best(genreRows){inGenres[it.presentationKey].orEmpty()}
    fun rail(label:String,values:Map<String,CatalogRailRow>,prefix:String,scores:Map<String,Double>?)=
        CatalogRail(label,if(scores==null)values.values.toList() else values.values.map{it to (scores[it.presentationKey] ?: 0.0)}.sortedByDescending{it.second}.map{it.first},prefix+label)
    fun ranked(rails:List<CatalogRail>,scores:Map<String,Map<String,Double>>,movable:(CatalogRail)->Boolean):List<CatalogRail>{
        if(ranking==null)return rails
        val moving=rails.filter(movable).sortedByDescending{r->ranking.rail(r.key,r.cards.take(10).map{scores[r.label]?.get(it.presentationKey) ?: 0.0})}.iterator()
        return rails.map{if(movable(it))moving.next() else it}
    }
    val channelRails=channels.entries.sortedWith(compareBy({channelRules.indexOfFirst{rule->rule.label==it.key}.let{rank->if(rank>=0)rank else if(it.key=="Overig")Int.MAX_VALUE else channelRules.size}},{it.key.lowercase(Locale.ROOT)})).map{rail(it.key,it.value,"c:",channelScores[it.key])}
    val genreRails=(rules.map{it.label}+UNKNOWN_GENRE).distinct().mapNotNull{label->genreRows[label]?.let{rail(label,it,"g:",genreScores[label])}}
    val linked=channelRules.mapTo(HashSet()){it.label}
    // Somebody who wrote the genres down chose their order as well.
    val ownGenres=rules!=parseGenreRules(defaultGenreRulesText)
    return CatalogRailIndex(ranked(channelRails,channelScores){it.label !in linked && it.label!="Overig"},
        ranked(genreRails,genreScores){!ownGenres && it.label!=UNKNOWN_GENRE},rows,ranking,if(ranking==null)emptyList() else (channelRails+genreRails).map{it.key})
}
