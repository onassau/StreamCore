package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** The search on a real database: only what may be shown, with the other titles and the people of the stored metadata. */
@RunWith(AndroidJUnit4::class)
class SearchEngineDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val source=Source("s","Made up","http://127.0.0.1:9",SourceKind.M3U)
    private val other=source.copy(id="off")
    private fun row(id:String,title:String,kind:MediaKind=MediaKind.MOVIE,group:String="Films",from:Source=source,epg:String="")=
        crypto.row(Media(id,from.id,title,kind,"http://127.0.0.1:9/$id",group=group,epgId=epg),"g")
    private fun record(id:String,title:String,cast:List<MetadataCredit>,crew:List<MetadataCredit> = emptyList())=
        MetadataRecord("Example",id,title,"MOVIE",2024,"Text",8.0,100,extended=MetadataExtended(cast=cast,crew=crew))
    private fun SearchAnswer.names(kind:SearchKind)=groups.find{it.kind==kind}?.hits.orEmpty().map{when(it){is SearchHit.Title->it.name;is SearchHit.Person->it.person.name;is SearchHit.Programme->it.found.programme.title}}

    @Test fun oneAnswerForEverythingThatMayBeShown()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build();val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            val cache=MetadataCache(md,crypto);val engine=SearchEngine(db){cache};val dao=db.catalog()
            val quay=row("1","NL | De stille kade (2024) [1080P]");val wind=row("2","Kadewind",group="Verborgen")
            dao.insert(listOf(quay,wind,row("3","Kade 7",MediaKind.SERIES),row("4","Kade TV",MediaKind.TV,epg="kade"),row("5","Kade uit",from=other)))
            for(s in listOf("s","off"))for(k in listOf("MOVIE","SERIES","TV"))dao.activate(ActiveCatalog(s,k,"g"))
            suspend fun ask(text:String,tab:SearchKind=SearchKind.MOVIE,person:((SearchIndex)->Unit)?=null)=engine.index(listOf(source)).first().let{person?.invoke(it);engine.answer(it,text,tab,listOf("s"))}
            assertEquals(listOf("Kadewind","De stille kade"),ask("kade").names(SearchKind.MOVIE));assertEquals(listOf("Kade 7"),ask("kade").names(SearchKind.SERIES))
            assertTrue("Nobody is known yet",ask("noor").groups.isEmpty())

            // A description gives a title its other name, and its people.
            suspend fun known(r:CatalogRow,record:MetadataRecord)=MetadataFilterIdentity(r.source,r.id,r.title,r.kind,r.releaseDate).let{cache.save(it.key("nl-NL"),record,identity=it,language="nl-NL")}
            val noor=MetadataCredit("Noor Zand","Kapitein",person="77",photo="/noor.jpg")
            known(quay,record("10","The Quiet Quay",listOf(noor,MetadataCredit("Oud Record","Matroos")),listOf(MetadataCredit("Noor Zand","Director",person="77"))))
            known(wind,record("11","Kadewind",listOf(noor.copy(photo=null))))
            val fresh=SearchEngine(db){cache};val index=fresh.index(listOf(source)).first()
            assertEquals(listOf("De stille kade"),fresh.answer(index,"quiet",SearchKind.MOVIE,listOf("s")).names(SearchKind.MOVIE))
            val hit=fresh.answer(index,"noor zand",SearchKind.MOVIE,listOf("s")).groups.single().hits.single() as SearchHit.Person
            assertEquals(2 to 0,hit.films to hit.series)
            val person=fresh.person(index,hit.person);assertEquals("77",person.id);assertEquals("/noor.jpg",person.photo);assertEquals("Example",person.namespace);assertTrue("Director" in person.roles)
            val old=fresh.answer(index,"oud record",SearchKind.MOVIE,listOf("s")).groups.single().hits.single() as SearchHit.Person
            assertNull("Only a name",fresh.person(index,old.person).id);assertEquals(listOf("De stille kade"),index.titlesOf(old.person).map{it.name})

            // What is hidden is gone at the next question, also for the people in it.
            dao.setVisibility(VisibilityRule("s","MOVIE","GROUP","Verborgen",true))
            val after=fresh.index(listOf(source)).first();val answer=fresh.answer(after,"kade",SearchKind.MOVIE,listOf("s"))
            assertEquals(listOf("De stille kade"),answer.names(SearchKind.MOVIE));assertEquals(1,(fresh.answer(after,"noor zand",SearchKind.MOVIE,listOf("s")).groups.single().hits.single() as SearchHit.Person).films)

            // The guide: every name once, with the first time that it is on; not what is over.
            val now=System.currentTimeMillis();val hour=3_600_000L
            fun on(id:String,title:String,start:Long,channel:String="kade")=ProgrammeRow("s","p",id,channel,title,start,start+hour,ByteArray(0))
            dao.insertGuide(listOf(on("a","Het Kadenieuws",now-2*hour),on("b","Het Kadenieuws",now+5*hour),on("c","Het Kadenieuws",now+hour),on("d","Kadepraat",now-hour/2),on("e","Kade elders",now,"weg")))
            dao.activateGuide(ActiveGuide("s","p"))
            val tv=fresh.answer(after,"kade",SearchKind.CHANNEL,listOf("s"))
            assertEquals(listOf(SearchKind.CHANNEL,SearchKind.PROGRAMME),tv.groups.take(2).map{it.kind})
            assertEquals(listOf("Kadepraat","Het Kadenieuws"),tv.names(SearchKind.PROGRAMME))
            val news=tv.groups[1].hits[1] as SearchHit.Programme;assertEquals("c",news.found.programme.id);assertEquals("4",news.found.channelId)
        }finally{db.close();md.close()}
    }
}
