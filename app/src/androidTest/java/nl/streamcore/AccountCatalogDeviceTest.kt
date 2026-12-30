package nl.streamcore

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

/** Three accounts at one made-up provider and one source elsewhere. */
@RunWith(AndroidJUnit4::class)
class AccountCatalogDeviceTest{
    private val context:Context=InstrumentationRegistry.getInstrumentation().targetContext
    private val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
    private val dao=db.catalog()
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val catalog=AccountCatalog(context,db){crypto}
    private fun source(id:String,host:String="provider.example.test")=Source(id,id,"http://$host",SourceKind.XTREAM,"user$id","p",allowHttp=true)
    private val a=source("a");private val b=source("b");private val c=source("c");private val other=source("other","images.example.test")
    private val all=listOf(a,b,other,c)
    @Before fun fresh(){context.getSharedPreferences("account_catalog",Context.MODE_PRIVATE).edit().clear().commit()}
    @After fun close()=db.close()

    private fun media(s:Source,kind:MediaKind,n:Int):Media{
        val x=xtream(s)!!
        val url=when(kind){MediaKind.MOVIE->x.stream("movie","$n","mkv");MediaKind.TV->x.stream("live","$n","ts");else->""}
        return Media(stableId(s.id,kind.name,"$n"),s.id,"$kind $n (2001)",kind,url,"Group",epgId=if(kind==MediaKind.TV)"channel$n" else "",seriesId=if(kind==MediaKind.SERIES)"$n" else "")
    }
    private suspend fun fill(s:Source,kind:MediaKind,numbers:Iterable<Int>,generation:String="one"){
        dao.insert(numbers.map{crypto.row(media(s,kind,it),generation)});dao.activate(ActiveCatalog(s.id,kind.name,generation))
    }
    private suspend fun align(sources:List<Source> =all)=catalog.align(sources).also{catalog.align(sources)}
    private suspend fun shown(kind:MediaKind,sources:List<Source> =all)=sources.filter{it.enabled}.flatMap{s->db.openHelper.readableDatabase.query("SELECT id FROM visible_catalog WHERE source=? AND kind=?",arrayOf<Any>(s.id,kind.name)).use{r->buildList{while(r.moveToNext())add(s.id to r.getString(0))}}}
        .groupBy({it.first},{it.second}).mapValues{it.value.size}

    @Test fun everyKindIsShownOnceAndTheRestOfAnAccountStays()=runBlocking{
        for(kind in listOf(MediaKind.MOVIE,MediaKind.SERIES,MediaKind.TV)){fill(a,kind,1..6);fill(b,kind,3..8);fill(c,kind,1..9);fill(other,kind,1..6)}
        assertTrue(align())
        for(kind in listOf(MediaKind.MOVIE,MediaKind.SERIES,MediaKind.TV))assertEquals(kind.name,mapOf("a" to 6,"b" to 2,"c" to 1,"other" to 6),shown(kind))
        assertEquals(mapOf("b" to 4,"c" to 8),dao.copyCounts().filter{it.kind=="MOVIE"}.associate{it.source to it.count})
        assertFalse("Nothing to do again",align())
        // Its guide keeps coming in, so that the account can take over at once.
        assertEquals(6,dao.channelIds("b").size)
        // The player finds the stream at every account, and a copy leads to the row that is shown.
        val film=media(b,MediaKind.MOVIE,4)
        assertEquals(listOf("a"),dao.shownTwins("b","MOVIE",film.id).map{it.source})
        assertEquals(film.url,crypto.media(dao.playableRow("b","MOVIE",film.id)!!).url)
        assertEquals(media(c,MediaKind.MOVIE,4).url,crypto.media(dao.twinAt("a","MOVIE",media(a,MediaKind.MOVIE,4).id,"c")!!).url)
        assertNull(dao.twinAt("a","MOVIE",media(a,MediaKind.MOVIE,1).id,"b"))
        // What is hidden stays out of reach through the other account as well.
        dao.setVisibility(VisibilityRule("a","MOVIE","ITEM",media(a,MediaKind.MOVIE,4).id,true))
        assertNull(dao.playableRow("b","MOVIE",film.id))
    }
    @Test fun switchingTheFirstAccountOffAndOnMovesTheStreamsAndTheLibrary()=runBlocking{
        fill(a,MediaKind.MOVIE,1..50);fill(b,MediaKind.MOVIE,1..52)
        val library=db.personalLibrary()
        library.put(LibraryEntryRow("p","FAVORITE","b","MOVIE",media(b,MediaKind.MOVIE,7).id));library.put(LibraryEntryRow("p","WATCHLIST","b","MOVIE",media(b,MediaKind.MOVIE,51).id))
        align()
        assertEquals(mapOf("a" to 50,"b" to 2),shown(MediaKind.MOVIE))
        assertEquals(listOf(LibraryMediaRef("a","MOVIE",media(a,MediaKind.MOVIE,7).id)),library.observe("p","FAVORITE").first().map{it.ref()})
        assertEquals("b",library.observe("p","WATCHLIST").first().single().source)
        val off=all.map{if(it==a)it.copy(enabled=false) else it}
        align(off);assertEquals(mapOf("b" to 52),shown(MediaKind.MOVIE,off))
        assertTrue(library.observe("p","FAVORITE").first().any{it.source=="b"})
        align();assertEquals(mapOf("a" to 50,"b" to 2),shown(MediaKind.MOVIE))
        assertEquals(listOf("a"),library.observe("p","FAVORITE").first().map{it.source})
        // The first account loses a film that the second one still has.
        dao.insert((2..50).map{crypto.row(media(a,MediaKind.MOVIE,it),"two")});dao.activate(ActiveCatalog("a","MOVIE","two"));dao.prune("a","MOVIE","two")
        align();assertEquals(mapOf("a" to 49,"b" to 3),shown(MediaKind.MOVIE))
        // Leftovers of an import that broke off go; the copies do not.
        dao.insert(listOf(crypto.row(media(b,MediaKind.MOVIE,99),"broken")));dao.purgeAbandoned("b")
        assertEquals(49,dao.copyCounts().single().count);assertEquals(52,dao.activeIds("b","MOVIE").size)
    }
    @Test fun theTimeMachineTellsOfAStreamOnce()=runBlocking{
        val timeline=db.timeline()
        fill(a,MediaKind.MOVIE,1..3);fill(b,MediaKind.MOVIE,1..3);align()
        suspend fun import(s:Source,numbers:Iterable<Int>,generation:String,copies:Set<Int>){
            dao.insert(numbers.map{n->crypto.row(media(s,MediaKind.MOVIE,n),generation+if(n in copies)COPY_LABEL else "",streamKey(MediaKind.MOVIE,media(s,MediaKind.MOVIE,n).url,"",s))})
            db.withTransaction{publishTimeline(timeline,s.id,"MOVIE",generation,1_000L,false,3);dao.activate(ActiveCatalog(s.id,"MOVIE",generation,generation+COPY_LABEL));dao.prune(s.id,"MOVIE",generation)}
        }
        import(a,1..4,"two",emptySet());import(b,1..4,"two",(1..4).toSet());align()
        val counts=timeline.observeDayCounts(listOf("a","b"),"MOVIE",0L,2_000L,"").first()
        assertEquals("One new film, and nothing went away",listOf("ADDED" to 1),counts.map{it.action to it.count})
    }
}
