package nl.streamcore

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import nl.streamcore.ipc.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Two profiles of this device and one invented other device. The real stores, synthetic films, no network. */
@RunWith(AndroidJUnit4::class)
class SeriesShareDeviceTest{
    private val context:Context=InstrumentationRegistry.getInstrumentation().targetContext
    private val source="share-source";private val sam=ProfileContext("share-sam");private val kim=ProfileContext("share-kim")
    private val library get()=SeriesSync.library(context)
    private val posted=mutableListOf<KnowledgeRequestRow>()
    private val devices=SeriesShare.devices;private val post=SeriesShare.post;private val extension=SeriesShare.extension;private var before=emptyList<Source>()
    private val tablet=SyncDevice("0123456789abcdef",PeerSyncState.IDLE,0,"Tablet");private var linked=listOf(tablet)
    private fun item(id:String,title:String,year:Int)=ExternalListItem("synthetic",id,"MOVIE",title,null,year,"$year-05-01")
    private val saga=ExternalSeries("share.saga","Voorbeeldreeks","",listOf(item("901","Voorbeeldfilm",2000),item("902","Tweede film",2001),item("903","Derde film",2002)),emptyList(),"",true,"Bron")
    private var key="";private lateinit var refs:List<String>

    @Before fun fill()=runBlocking{
        val store=Store(context);before=store.sources();store.saveSources(listOf(Source(source,"Bron","https://provider-a.invalid",SourceKind.M3U)))
        val db=CatalogDb.open(context);db.catalog().insert(listOf(store.catalogCrypto().row(Media("film",source,"Voorbeeldfilm (2000)",MediaKind.MOVIE,url="https://stream.invalid/film",group="NL | Films"),"share")));db.catalog().activate(ActiveCatalog(source,"MOVIE","share"))
        SeriesShare.clear(context);SeriesShare.devices={linked};SeriesShare.extension={"ext"}
        SeriesShare.post={c,row->posted+=row;MetadataCacheDb.get(c).knowledge().putPeers(listOf(KnowledgePeerRow(row.ref,tablet.id,"Tablet",PeerSyncState.APPLIED.name,row.updatedAt)));SyncStart.PLANNED}
        key=library.store("ext",saga,"nl-NL");refs=films(null).map{it.ref}
    }
    @After fun restore()=runBlocking{
        SeriesShare.clear(context);SeriesShare.devices=devices;SeriesShare.post=post;SeriesShare.extension=extension
        for(p in listOf(sam,kim,SeriesShare.SCOPE)){library.dao.clearEdits(p.id,key);profilePrefs(context,"series-own",p).edit().clear().commit()}
        library.dao.clearItems(key);library.dao.remove(key);MetadataCacheDb.get(context).knowledge().removeRequest(SeriesShareWire.ref(saga.id))
        CatalogDb.open(context).catalog().run{deleteCatalog(source);deleteActive(source)};Store(context).saveSources(before)
    }
    private suspend fun films(profile:ProfileContext?)=library.read(profile?.let{SeriesShare.scope(context,it).id}).single{it.key==key}.films
    private fun titles(profile:ProfileContext)=runBlocking{films(profile).map{it.entry.title}}
    private fun offer(profile:ProfileContext)=SeriesShare.offer(SeriesShare.state.value,SeriesShare.choice(context,profile),key)
    private fun orders(profile:ProfileContext)=SeriesOwnOrders(context,profile)
    private fun sent()=runBlocking{SharedSeries.decode(SeriesShare.parcel(context,SeriesShareWire.row(saga.id))!!.content)}

    @Test fun profilesThatShareSeeAndEditTheSame()=runBlocking{
        library.edit(sam.id,key,refs[2],false);library.add(sam.id,key,item("904","Vierde film",2003));orders(sam).save(key,listOf(refs[1],refs[0]))
        assertEquals("Not shared yet",3,titles(kim).size);assertNull(offer(kim))
        SeriesShare.join(context,sam)
        assertEquals("What was changed before goes along",listOf("Voorbeeldfilm","Tweede film","Vierde film"),titles(sam));assertEquals(listOf(refs[1],refs[0]),orders(sam).own(key))
        assertEquals("Nothing without a tap",3,titles(kim).size);assertNotNull(offer(kim));assertNull("The one who shares is not asked",offer(sam))
        SeriesShare.join(context,kim);assertEquals(titles(sam),titles(kim));assertTrue("The shared order shows itself",orders(kim).active(key))
        orders(kim).activate(key,false);assertTrue("Which order is on screen is up to each",orders(sam).active(key))
        library.edit(SeriesShare.scope(context,kim).id,key,refs[1],false);SeriesShare.changed(context,key);assertEquals(listOf("Voorbeeldfilm","Vierde film"),titles(sam))
        SeriesShare.leave(context,kim);assertEquals("Goes on with what was there",titles(sam),titles(kim));assertNull("Asked once",offer(kim))
        library.edit(kim.id,key,refs[1],true);assertEquals(3,titles(kim).size);assertEquals("Alone again",2,titles(sam).size)
    }
    @Test fun linkedDevicesHearTheNewestState()=runBlocking{
        linked=emptyList();library.edit(sam.id,key,refs[2],false);SeriesShare.join(context,sam);assertTrue("No device, nothing to send",posted.isEmpty())
        assertTrue("The film that carries it: "+films(sam).map{it.links},films(sam)[0].available)
        linked=listOf(tablet);SeriesShare.catchUp(context);assertEquals(SeriesShareWire.row(saga.id),posted.single().id)
        val first=sent();assertEquals(listOf("synthetic/903"),first.removed.map{it.toString()});assertTrue(first.order.isEmpty())
        SeriesShare.catchUp(context);assertEquals("Known there",1,posted.size)
        linked=linked+SyncDevice("fedcba9876543210",PeerSyncState.IDLE,0,"Later");SeriesShare.catchUp(context);assertEquals("Linked later",2,posted.size)
        orders(sam).save(key,listOf(refs[1],refs[0]));SeriesShare.changed(context,key);assertEquals(listOf("synthetic/902","synthetic/901"),sent().order.map{it.toString()});assertTrue(sent().newerThan(first))
    }
    @Test fun theNewestChangeOfAnotherDeviceCounts()=runBlocking{
        val at=System.currentTimeMillis();fun state(at:Long,vararg removed:String,added:List<ExternalListItem> = emptyList(),order:List<String> = emptyList())=
            SharedSeries(saga.id,at,"0123456789abcdef","Tablet",added,removed.map{SharedFilm.parse(it)},order.map{SharedFilm.parse(it)}).encode()
        SeriesShare.extension={null}
        assertEquals(1,SeriesShare.receive(context,SeriesShareWire.EDIT,state(at,"synthetic/901",added=listOf(item("905","Vijfde film",2004)),order=listOf("synthetic/905","synthetic/902"))).applied)
        assertNull("No extension yet that knows the series",offer(sam))
        SeriesShare.extension={"ext"};SeriesShare.settle(context);assertEquals("Tablet",offer(sam)!!.state.from);assertEquals(3,titles(sam).size)
        SeriesShare.join(context,sam);assertEquals(listOf("Tweede film","Derde film","Vijfde film"),titles(sam))
        assertEquals(listOf("Vijfde film","Tweede film","Derde film"),ownOrder(films(sam),orders(sam).own(key)!!).map{it.entry.title}.let{l->listOf(l[0],l[1],l[2])})
        assertEquals("An older one changes nothing",1,SeriesShare.receive(context,SeriesShareWire.EDIT,state(at-1,"synthetic/902")).same);assertEquals(3,titles(sam).size)
        assertEquals("Put back as it was",1,SeriesShare.receive(context,SeriesShareWire.EDIT,state(at+1)).applied);assertEquals(listOf("Voorbeeldfilm","Tweede film","Derde film"),titles(sam));assertNull(orders(sam).own(key))
        assertTrue("A clock that is far ahead",runCatching{SeriesShare.receive(context,SeriesShareWire.EDIT,state(at+3*SeriesLibrary.DAY))}.isFailure)
    }
}
