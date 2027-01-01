package nl.streamcore

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** In the order in which they are shown; see [searchGroups] for when another one goes first. */
internal enum class SearchKind{CHANNEL,PROGRAMME,MOVIE,SERIES,PERSON}

/** How well a name fits what somebody typed. Zero: not at all. */
internal object Fit{
    const val INSIDE=1
    const val WORD=2
    const val START=3
    const val EXACT=4
}
private val ARTICLES=listOf("de ","het ","een ","the ","a ","an ")

/** What somebody typed. An article at the start, punctuation and the space in "Spider Man" make no difference. */
internal class SearchQuestion(text:String){
    val terms=SearchNormalizer.terms(text)
    private val parts=terms.map{it.toByteArray(Charsets.UTF_8)}
    private val wholes:List<ByteArray>
    val valid get()=parts.isNotEmpty() && terms!=listOf("~")
    init{
        val words=SearchNormalizer.words(text)
        val short=ARTICLES.firstOrNull{words.startsWith(it)}?.let{words.substring(it.length)}
        wholes=listOfNotNull(words,short).map{it.replace(" ","").toByteArray(Charsets.UTF_8)}.filter{it.isNotEmpty()}
    }
    fun fit(name:String)=SearchNormalizer.words(name).toByteArray(Charsets.UTF_8).let{fit(it,0,it.size)}
    /** One name in [b]: words with one space in between. */
    fun fit(b:ByteArray,from:Int,to:Int):Int{
        val skip=afterArticle(b,from,to)
        var best=0
        for(whole in wholes){
            val end=at(b,from,to,whole).let{if(it<0 && skip>from)at(b,skip,to,whole) else it}
            if(end==to)return Fit.EXACT
            if(end>0)best=Fit.START
        }
        if(best>0)return best
        best=if(parts.size>1)parts.minOf{within(b,from,to,it)} else 0
        return if(best==Fit.WORD || wholes.isEmpty())best else maxOf(best,within(b,from,to,wholes[0]))
    }
    /** Where the match ends, or -1. Spaces in the name do not count. */
    private fun at(b:ByteArray,from:Int,to:Int,word:ByteArray):Int{
        var i=from
        for(c in word){
            if(i<to && b[i]==SPACE)i++
            if(i>=to || b[i]!=c)return -1
            i++
        }
        return i
    }
    private fun within(b:ByteArray,from:Int,to:Int,word:ByteArray):Int{
        val first=word[0];var found=0
        for(i in from..to-word.size)if(b[i]==first){
            val start=i==from || b[i-1]==SPACE
            if((start || found==0) && at(b,i,to,word)>0){if(start)return Fit.WORD;found=Fit.INSIDE}
        }
        return found
    }
    private fun afterArticle(b:ByteArray,from:Int,to:Int):Int{
        for(a in ARTICLE_BYTES)if(from+a.size<to && a.indices.all{b[from+it]==a[it]})return from+a.size
        return from
    }
    private companion object{
        const val SPACE=' '.code.toByte()
        val ARTICLE_BYTES=ARTICLES.map{it.toByteArray()}
    }
}

/**
 * All names of one kind, one after another in a single block: a catalog of 80,000 titles takes a few megabytes, and one pass
 * through it finds the good hits and the hits inside a word alike. [owner]: whose name it is; somebody can have several.
 */
internal class NameBook private constructor(private val bytes:ByteArray,private val starts:IntArray,private val owner:IntArray){
    val size get()=owner.size
    fun text(name:Int)=String(bytes,starts[name],starts[name+1]-starts[name],Charsets.UTF_8)
    fun owner(name:Int)=owner[name]
    /** The best fit per owner, and the name that it is about. */
    class Found(val fit:ByteArray,val name:IntArray)
    suspend fun find(question:SearchQuestion,owners:Int):Found{
        val fit=ByteArray(owners);val name=IntArray(owners){-1}
        if(!question.valid || size==0)return Found(fit,name)
        val step=maxOf(4096,(size+WORKERS-1)/WORKERS)
        // Each part only writes down what it found: one owner can have names in two of them.
        val parts=coroutineScope{(0 until size step step).map{from->async(Dispatchers.Default){
            val hits=IntList()
            for(i in from until minOf(size,from+step)){
                val f=question.fit(bytes,starts[i],starts[i+1])
                if(f>0){hits.add(i);hits.add(f)}
            }
            hits
        }}.awaitAll()}
        for(hits in parts)for(h in 0 until hits.size step 2){
            val n=hits[h];val f=hits[h+1];val o=owner[n]
            if(f>fit[o]){fit[o]=f.toByte();name[o]=n}
        }
        return Found(fit,name)
    }
    class Builder{
        private val out=java.io.ByteArrayOutputStream(1 shl 16);private val starts=IntList();private val owners=IntList()
        /** [words] as [SearchNormalizer.words] makes them. */
        fun add(words:String,owner:Int){
            if(words.isEmpty())return
            starts.add(out.size());owners.add(owner);out.write(words.toByteArray(Charsets.UTF_8))
        }
        fun build():NameBook{starts.add(out.size());return NameBook(out.toByteArray(),starts.array(),owners.array())}
    }
    private companion object{const val WORKERS=4}
}
internal class IntList(private var values:IntArray=IntArray(4)){
    var size=0;private set
    operator fun get(i:Int)=values[i]
    fun add(v:Int){if(size==values.size)values=values.copyOf(size*2);values[size++]=v}
    fun array()=values.copyOf(size)
}

/** One card of the catalog, with every name that it goes by. The first one is its own; [votes]: how well known it is. */
internal class SearchTitle(val kind:SearchKind,val row:CatalogRailRow,val name:String,val year:Int?,val names:List<String>,val votes:Int,val key:String?)
/** Somebody in the credits of [titles]. Who has the same name as somebody else is one entry here. */
internal class SearchPerson(val name:String,private val titles:IntList,private var jobs:Int){
    val works get()=titles.size
    fun titles()=titles.array()
    fun joined(title:Int,job:Int){jobs=jobs or job;if(titles.size==0 || titles[titles.size-1]!=title)titles.add(title)}
    val acts get()=jobs and ACTS!=0
    val makes get()=jobs and MAKES!=0
    val crew get()=jobs and CREW!=0
    companion object{const val ACTS=1;const val MAKES=2;const val CREW=4}
}
/** The names in the credits of one card. */
internal class SearchCredits(val title:Int,val makers:List<String>,val crew:List<String>,val cast:List<String>)

internal sealed interface SearchHit{
    val id:String
    val fit:Int
    /** [also]: another name of the title, when that one fits better. */
    data class Title(val kind:SearchKind,val row:CatalogRailRow,val name:String,val year:Int?,val also:String?,override val fit:Int):SearchHit{override val id get()="title:"+kind+":"+row.source+":"+row.id}
    data class Person(val person:SearchPerson,val films:Int,val series:Int,override val fit:Int):SearchHit{override val id get()="person:"+person.name}
    data class Programme(val found:FoundProgramme,override val fit:Int):SearchHit{override val id get()="programme:"+found.programme.source+":"+found.programme.id}
}
internal data class SearchGroup(val kind:SearchKind,val best:Int,val total:Int,val hits:List<SearchHit>,val pending:Boolean=false,val failed:Boolean=false)
internal data class SearchAnswer(val query:String,val groups:List<SearchGroup>)

/**
 * The tab that somebody is in goes first, unless the text is exactly the name of something else and of nothing in this tab.
 * A group with hits inside a word only comes after the ones that fit better.
 */
internal fun searchGroups(tab:SearchKind,found:List<SearchGroup>):List<SearchGroup>{
    val first=if(tab==SearchKind.CHANNEL)listOf(SearchKind.CHANNEL,SearchKind.PROGRAMME) else listOf(tab)
    val order=first+(SearchKind.entries-first.toSet())
    return found.filter{it.total>0 && (tab==SearchKind.CHANNEL || it.kind!=SearchKind.CHANNEL && it.kind!=SearchKind.PROGRAMME)}
        .sortedWith(compareBy({when{it.best>=Fit.EXACT->0;it.best>=Fit.WORD->1;else->2}},{order.indexOf(it.kind)}))
}

/** Everything that can be found, in memory only: the names of people are nowhere on the device in a readable form. */
internal class SearchIndex(val titles:List<SearchTitle>,val people:List<SearchPerson>,private val titleNames:NameBook,private val peopleNames:NameBook){
    fun titlesOf(person:SearchPerson)=person.titles().map(titles::get)
    suspend fun answer(query:String,tab:SearchKind,programmes:List<FoundProgramme> = emptyList(),limit:Int=LIMIT):SearchAnswer{
        val question=SearchQuestion(query)
        if(!question.valid)return SearchAnswer(query,emptyList())
        val found=titleNames.find(question,titles.size)
        val groups=mutableListOf<SearchGroup>()
        for(kind in listOf(SearchKind.CHANNEL,SearchKind.MOVIE,SearchKind.SERIES)){
            if(kind==SearchKind.CHANNEL && tab!=SearchKind.CHANNEL)continue
            val hits=titles.indices.filter{found.fit[it]>0 && titles[it].kind==kind}
            val best=top(hits,limit,compareByDescending<Int>{found.fit[it]}.thenByDescending{titles[it].votes}.thenBy{titles[it].name.length}.thenBy{titles[it].name}.thenByDescending{titles[it].year ?: 0}.thenBy{it})
            groups+=SearchGroup(kind,hits.maxOfOrNull{found.fit[it].toInt()} ?: 0,hits.size,best.map{i->
                val t=titles[i];val fit=found.fit[i].toInt();val name=titleNames.text(found.name[i])
                SearchHit.Title(kind,t.row,t.name,t.year,t.names.drop(1).firstOrNull{SearchNormalizer.words(it)==name}?.takeIf{question.fit(t.name)<fit},fit)
            })
        }
        val met=peopleNames.find(question,people.size)
        val hits=people.indices.filter{met.fit[it]>0}
        val best=top(hits,limit,compareByDescending<Int>{met.fit[it]}.thenByDescending{people[it].works}.thenBy{people[it].name}.thenBy{it})
        groups+=SearchGroup(SearchKind.PERSON,hits.maxOfOrNull{met.fit[it].toInt()} ?: 0,hits.size,best.map{i->
            val p=people[i];val films=p.titles().count{titles[it].kind==SearchKind.MOVIE}
            SearchHit.Person(p,films,p.works-films,met.fit[i].toInt())
        })
        if(tab==SearchKind.CHANNEL){
            val shows=programmes.map{SearchHit.Programme(it,question.fit(it.programme.title))}.filter{it.fit>0}
            groups+=SearchGroup(SearchKind.PROGRAMME,shows.maxOfOrNull{it.fit} ?: 0,shows.size,shows.sortedWith(compareByDescending<SearchHit.Programme>{it.fit}.thenBy{it.found.programme.start}).take(limit))
        }
        return SearchAnswer(query,searchGroups(tab,groups))
    }
    companion object{
        /** As many as a row or list shows before it refers to the whole list. */
        const val LIMIT=60
        fun of(titles:List<SearchTitle>,credits:List<SearchCredits>):SearchIndex{
            val names=NameBook.Builder()
            titles.forEachIndexed{i,t->t.names.map(SearchNormalizer::words).distinct().forEach{names.add(it,i)}}
            val people=ArrayList<SearchPerson>();val byName=HashMap<String,SearchPerson>();val byWords=HashMap<String,SearchPerson>();val book=NameBook.Builder()
            fun met(name:String,title:Int,job:Int){
                val person=byName.getOrPut(name){
                    val words=SearchNormalizer.words(name)
                    if(words.isEmpty())return
                    byWords.getOrPut(words){SearchPerson(name,IntList(),0).also{book.add(words,people.size);people+=it}}
                }
                person.joined(title,job)
            }
            for(c in credits){
                c.cast.forEach{met(it,c.title,SearchPerson.ACTS)}
                c.makers.forEach{met(it,c.title,SearchPerson.MAKES)}
                c.crew.forEach{met(it,c.title,SearchPerson.CREW)}
            }
            return SearchIndex(titles,people,names.build(),book.build())
        }
        /** The first [count] in this order, without sorting everything that two letters find. */
        private fun top(all:List<Int>,count:Int,order:Comparator<Int>):List<Int>{
            if(all.size<=count*4)return all.sortedWith(order).take(count)
            val heap=java.util.PriorityQueue(count+1,order.reversed())
            for(i in all){if(heap.size<count)heap.add(i) else if(order.compare(i,heap.peek())<0){heap.poll();heap.add(i)}}
            return heap.sortedWith(order)
        }
    }
}
/** Where the letters that somebody typed are in a name as it is shown, to make them stand out. */
internal fun foundLetters(name:String,query:String):List<IntRange>{
    val terms=SearchNormalizer.terms(query).takeIf{it!=listOf("~")} ?: return emptyList()
    // Letter by letter, so that an accent or a ligature still points at the right place.
    val plain=StringBuilder();val at=ArrayList<Int>()
    name.forEachIndexed{i,c->val n=SearchNormalizer.normalize(c.toString()).takeIf{it.isNotEmpty()} ?: " ";n.forEach{plain.append(it);at+=i}}
    val text=plain.toString()
    return terms.mapNotNull{t->
        val start=generateSequence(text.indexOf(t)){text.indexOf(t,it+1)}.takeWhile{it>=0}.let{all->all.firstOrNull{it==0 || text[it-1]==' '} ?: all.firstOrNull()}
        start?.let{at[it]..at[it+t.length-1]}
    }
}
