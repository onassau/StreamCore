package nl.streamcore

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SearchIndexTest{
    private val titles=mutableListOf<SearchTitle>();private val credits=mutableListOf<SearchCredits>()
    private fun title(kind:SearchKind,name:String,votes:Int=0,year:Int?=2024,other:List<String> = emptyList(),cast:List<String> = emptyList(),makers:List<String> = emptyList(),crew:List<String> = emptyList()){
        val i=titles.size
        titles+=SearchTitle(kind,CatalogRailRow("s","g","$i",name,"c",null,"s:$i",1),name,year,listOf(name)+other,votes,"k$i")
        credits+=SearchCredits(i,makers,crew,cast)
    }
    private fun film(name:String,votes:Int=0,year:Int?=2024,other:List<String> = emptyList(),cast:List<String> = emptyList(),makers:List<String> = emptyList())=title(SearchKind.MOVIE,name,votes,year,other,cast,makers)
    private fun ask(text:String,tab:SearchKind=SearchKind.MOVIE,programmes:List<FoundProgramme> = emptyList(),limit:Int=SearchIndex.LIMIT)=runBlocking{SearchIndex.of(titles,credits).answer(text,tab,programmes,limit)}
    private fun SearchAnswer.kinds()=groups.map{it.kind}
    private fun SearchAnswer.names(kind:SearchKind)=groups.find{it.kind==kind}?.hits.orEmpty().map{when(it){is SearchHit.Title->it.name;is SearchHit.Person->it.person.name;is SearchHit.Programme->it.found.programme.title}}

    @Test fun howWellANameFits(){
        fun fit(name:String,text:String)=SearchQuestion(text).fit(name)
        assertEquals(Fit.EXACT,fit("De stille kade","de stille kade"))
        assertEquals("An article may be left out",Fit.EXACT,fit("De stille kade","Stille Kade"))
        assertEquals("or typed without need",Fit.EXACT,fit("Stille kade","de stille kade"))
        assertEquals(Fit.EXACT,fit("Été à Genève","ete a geneve"))
        assertEquals(Fit.EXACT,fit("Spider-Man","spiderman"));assertEquals(Fit.EXACT,fit("Spiderman","spider man"))
        assertEquals(Fit.EXACT,fit("Ocean’s Eleven","oceans eleven"))
        assertEquals(Fit.START,fit("De stille kade","sti"));assertEquals(Fit.START,fit("De stille kade","de st"))
        assertEquals(Fit.WORD,fit("De stille kade","kade"));assertEquals("In any order",Fit.WORD,fit("De stille kade","kade stil"))
        assertEquals(Fit.INSIDE,fit("De stille kade","tille"));assertEquals(Fit.INSIDE,fit("De stille kade","kade till"))
        assertEquals(0,fit("De stille kade","kade zee"));assertEquals(0,fit("De stille kade","  "));assertEquals(0,fit("","a"))
        assertEquals("Another script",Fit.START,fit("Война и мир","вой"));assertEquals(Fit.EXACT,fit("A","a"));assertEquals(Fit.START,fit("De stille kade","de"))
    }
    @Test fun wordsAreTheSameOnBothRoutes(){
        for(t in listOf("Tom & Jerry","  A--B  ","&","Rock&Roll 2","","...","X"))assertEquals(t,SearchNormalizer.wordsOfAny(t),SearchNormalizer.words(t))
    }
    @Test fun theTabGoesFirstUnlessSomethingElseIsExactlyThat(){
        film("Nachtvlucht");title(SearchKind.SERIES,"Nachtdienst");film("Zandzee",cast=listOf("Noor Zandmeester","Ilse Nachtegaal"))
        assertEquals(listOf(SearchKind.MOVIE,SearchKind.SERIES,SearchKind.PERSON),ask("nacht").kinds())
        assertEquals(listOf(SearchKind.SERIES,SearchKind.MOVIE,SearchKind.PERSON),ask("nacht",SearchKind.SERIES).kinds())
        assertEquals(SearchKind.SERIES,ask("nachtdienst").kinds().first())
        film("Nachtdienst")
        assertEquals("Exact in the tab as well",SearchKind.MOVIE,ask("nachtdienst").kinds().first())
        assertEquals(SearchKind.PERSON,ask("noor zandmeester").kinds().first())
        assertEquals("Hits inside a word come last",listOf(SearchKind.PERSON,SearchKind.MOVIE),run{film("Oude",cast=listOf("Odette Zeewind"));ask("zee").kinds()})
    }
    @Test fun withinAGroupTheBestFitThenTheBestKnown(){
        film("De Brug bij Nacht",votes=9000);film("Nachtzicht",votes=10);film("Nachtvlucht",votes=500);film("Nacht");film("Middernacht",votes=99999)
        assertEquals(listOf("Nacht","Nachtvlucht","Nachtzicht","De Brug bij Nacht","Middernacht"),ask("nacht").names(SearchKind.MOVIE))
        val few=ask("nacht",limit=1).groups.single();assertEquals(5,few.total);assertEquals(listOf("Nacht"),few.hits.map{(it as SearchHit.Title).name})
    }
    @Test fun anotherTitleCountsAndIsNamed(){
        film("De stille kade",other=listOf("The Quiet Quay"))
        val hit=ask("quiet").groups.single().hits.single() as SearchHit.Title
        assertEquals("De stille kade",hit.name);assertEquals("The Quiet Quay",hit.also)
        assertNull((ask("stille").groups.single().hits.single() as SearchHit.Title).also)
    }
    @Test fun aPersonIsOneHitWithTheWorkInTheCatalog(){
        film("A1",cast=listOf("Noor Zand","Noor Zand"),makers=listOf("Noor Zand"));film("A2",cast=listOf("NOOR ZAND"));title(SearchKind.SERIES,"B1",cast=listOf("Noor Zand"));film("A3",cast=listOf("Noor Zandstra"))
        val hits=ask("noor zand").groups.single().hits.map{it as SearchHit.Person}
        assertEquals(listOf("Noor Zand","Noor Zandstra"),hits.map{it.person.name})
        assertEquals(2 to 1,hits[0].films to hits[0].series);assertTrue(hits[0].person.acts && hits[0].person.makes && !hits[0].person.crew)
    }
    @Test fun channelsAndProgrammesOnlyBelongToTv(){
        title(SearchKind.CHANNEL,"Nieuws 24");film("Nieuws uit het dorp")
        val p=FoundProgramme(VisibleProgramme("s","g","p","c","Het nieuws",5,9,ByteArray(0)),"c1","Kanaal 1")
        assertEquals(listOf(SearchKind.MOVIE),ask("nieuws",programmes=listOf(p)).kinds())
        assertEquals("The programme is exactly that",listOf(SearchKind.PROGRAMME,SearchKind.CHANNEL,SearchKind.MOVIE),ask("nieuws",SearchKind.CHANNEL,listOf(p)).kinds())
    }
    @Test fun theLettersStandOutWhereTheyAre(){
        assertEquals(listOf(3..5),foundLetters("De stille kade","sti"));assertEquals(listOf(0..2),foundLetters("Été","ete"))
        assertEquals(listOf(10..13,3..6),foundLetters("De stille kade","kade stil"))
        assertEquals("The start of a word before the middle of one",listOf(8..10),foundLetters("Zandzee zee","zee"))
        assertTrue(foundLetters("De stille kade","").isEmpty())
    }
    /** As large as a real one. Only says that nothing is quadratic; the times are in docs/technical/speed.md. */
    @Test fun aLargeCatalogIsNoProblem()=runBlocking{
        val r=java.util.Random(1);val part="ba be bi bo da de di do ka ke ki ko la le li lo ma me mi mo na ne ni no ra re ri ro sa se si so ta te ti to va ve vi vo za ze zi zo".split(' ')
        fun word()=(0..1+r.nextInt(3)).joinToString(""){part[r.nextInt(part.size)]}.replaceFirstChar{it.uppercase()}
        val people=List(200_000){word()+" "+word()+it.toString(26)}
        repeat(80_000){i->title(if(i%4==0)SearchKind.SERIES else SearchKind.MOVIE,(0..r.nextInt(4)).joinToString(" "){word()},r.nextInt(9999),cast=if(i<50_000)List(20){people[r.nextInt(people.size)]} else emptyList())}
        val start=System.nanoTime();val index=SearchIndex.of(titles,credits);val built=(System.nanoTime()-start)/1_000_000
        for(q in listOf("de","ba","bad","bade","ba de","zozezi kabo")){
            var ms=0L;var n=0
            repeat(6){val t=System.nanoTime();n=index.answer(q,SearchKind.MOVIE).groups.sumOf{it.total};ms=(System.nanoTime()-t)/1_000_000}
            println("search '$q': $ms ms, $n hits");assertTrue(ms<2_000)
        }
        println("index of ${titles.size} titles and ${index.people.size} people: $built ms");assertTrue(built<30_000)
    }
    @Test fun anotherNameIsOnlyNamedWhenTheTitleDoesNotShowTheWords(){
        assertTrue(saysItself("The Long Orbit","or"));assertTrue(saysItself("Spider-Man","spiderman"));assertTrue(saysItself("The Long Orbit","orbit long"))
        assertFalse(saysItself("De Wachter van Kaap Noord","keeper"))
    }
}
