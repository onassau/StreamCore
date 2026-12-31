package nl.streamcore

import android.os.Bundle
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import nl.streamcore.ipc.ExternalListItem
import nl.streamcore.ipc.ExternalSeries
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import nl.streamcore.ipc.OfflineWire

/** Steps of the two-device workflow in tools/e2e. Each step runs in a new process, so every
 * assertion also proves durability. Skipped in ordinary device runs. Fixtures are synthetic. */
@OptIn(ExperimentalTestApi::class,ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class KnowledgeE2eTest{
    private companion object{const val crowdBatches=12}
    /** The default unconfined test dispatcher resumes the recomposer on whichever thread finishes background work,
     * so it can compose while the main thread disposes the Activity. This one only runs on the main thread, like the app. */
    @get:Rule(order=0) val ready=ReadyApp()
    @get:Rule(order=1) val compose=createEmptyComposeRule(StandardTestDispatcher())
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context=instrumentation.targetContext
    private val args=InstrumentationRegistry.getArguments()
    private fun step(name:String)=assumeTrue(args.getString("e2eStep")==name)
    private val source="e2e-source"
    /** Where the films are. Only a device with the real shelf gets a server that has them. */
    private val films=args.getString("films") ?: "https://stream.invalid"
    /** Many providers list films without a year; that must work exactly the same. */
    private val titles=if(args.getString("year")=="none")listOf("NL | Voorbeeldfilm","EN | Voorbeeldfilm","MULTI | Voorbeeldfilm")
        else listOf("NL | Voorbeeldfilm (2014)","EN | Voorbeeldfilm (2014)","MULTI | Voorbeeldfilm [2014]")
    private fun films()=titles.mapIndexed{i,t->Media("film-$i",source,t,MediaKind.MOVIE,url="$films/fixture/$i.mp4")}
    private fun cache()=MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto(),CatalogDb.open(context))
    private val language get()=MetadataPreferences(context).language()
    /** What the add-on asked of this device while a step ran, for the message when that step fails. */
    private val asked=java.util.concurrent.ConcurrentLinkedQueue<String>().also{q->val start=System.currentTimeMillis();KnowledgeHostService.answered={op,status->q+="${(System.currentTimeMillis()-start)/1000}s $op $status"}}
    private suspend fun stored(m:Media)=metadataLanguages.keys.mapNotNull{cache().match(MetadataFilterIdentity.from(m).key(it))}.singleOrNull()

    /** Closes the app and finishes its cancelled work on the main thread, before the rule cleans up on the test thread. */
    private inline fun app(block:()->Unit){
        try{ActivityScenario.launch(MainActivity::class.java).use{block()}}finally{compose.mainClock.advanceTimeBy(1_000)}
    }

    /** Synthetic screens only. On a timeout the visible texts explain what was on screen. */
    private fun until(ms:Long,condition:()->Boolean){
        try{compose.waitUntil(ms){condition()}}
        catch(e:ComposeTimeoutException){
            shot("failure")
            val texts=compose.onAllNodes(isRoot()).fetchSemanticsNodes().flatMap{root->
                fun walk(n:SemanticsNode):List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map{it.text}+
                    n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()+n.children.flatMap(::walk)
                walk(root)
            }
            throw AssertionError("Not reached. On screen: "+texts.joinToString(" | "),e)
        }
    }
    private fun shot(name:String){runCatching{
        val file=java.io.File(context.getExternalFilesDir(null),(args.getString("shot") ?: "step")+"-"+name+".png")
        file.outputStream().use{instrumentation.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
    }}
    /** The source card repeats the category name; the last node is the navigation item. */
    private fun openMovies()=compose.onAllNodesWithText("Films").onLast().performClick()

    /** provider, optional manual identity; explicitly trusts the installed capability once. */
    @Test fun seed(){
        step("seed")
        runBlocking{
            val store=Store(context);val crypto=store.catalogCrypto();val db=CatalogDb.open(context);val md=MetadataCacheDb.get(context)
            cache().clear();OfflineAway.clear(context);WatchOn.clear(context)
            md.openHelper.writableDatabase.let{sql->for(t in listOf("knowledge_request","knowledge_peer","knowledge_decision","knowledge_audit","knowledge_change"))sql.execSQL("DELETE FROM $t")}
            store.saveSources(listOf(Source(source,"E2E","https://"+requireNotNull(args.getString("provider"))+".invalid",SourceKind.M3U,allowHttp=films.startsWith("http:"))))
            db.catalog().insert(films().map{crypto.row(it,"e2e")});db.catalog().activate(ActiveCatalog(source,"MOVIE","e2e"));db.catalog().migrated(MigratedSource(source))
            // The receiving device is used with another local profile; profile data is not part of the exchange.
            args.getString("profile")?.let{name->
                val profiles=LocalProfiles(context)
                if(profiles.read().profiles.none{it.name==name})profiles.save(ProfileContext.LOCAL,null,name,false)
                val target=profiles.read().profiles.single{it.name==name}.context
                if(profiles.read().active!=target)profiles.select(profiles.read().active,target)
                assertEquals(target,profiles.read().active)
            }
            args.getString("manual")?.let{id->
                val m=films()[0];val l=MetadataFilterIdentity.from(m);val r=MetadataRecord("fixture",id,"Voorbeeldfilm","MOVIE",2014,"Beschrijving",null,null)
                val origin=args.getString("origin") ?: "MANUAL";val owner=if(origin=="MANUAL")RememberedMetadataMatch.PEER_COMPONENT else "fixture"
                val match=RememberedMetadataMatch(owner,owner,"fixture",id,"Voorbeeldfilm","MOVIE",2014,m.identity().year,origin)
                assertTrue(cache().save(l.key(language),r,identity=l,language=language,match=match))
            }
            args.getString("trust")?.let{pkg->
                val choice=discoverKnowledgeCapabilities(context).single{it.component.packageName==pkg}
                assertTrue(KnowledgeSelection(context).choose(choice))
            }
        }
    }
    /** The complete user action: open the bundle in Core and press synchronize. Mesh is never opened. */
    @Test fun sync(){
        step("sync")
        val expected=context.getString(peerStateText(PeerSyncState.valueOf(requireNotNull(args.getString("expect")))))
        app{
            until(30_000){compose.onAllNodesWithText("Films").fetchSemanticsNodes().isNotEmpty()}
            openMovies()
            until(30_000){compose.onAllNodesWithContentDescription("Media-opties").fetchSemanticsNodes().isNotEmpty()}
            compose.onAllNodesWithContentDescription("Media-opties").onFirst().performClick()
            val action=context.getString(R.string.knowledge_action)
            until(10_000){compose.onAllNodesWithText(action).fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithText(action).performClick()
            until(20_000){compose.onAllNodesWithTag("knowledge-sync-panel").fetchSemanticsNodes().isNotEmpty()}
            until(120_000){compose.onAllNodesWithText(expected).fetchSemanticsNodes().isNotEmpty()}
            shot("result")
            args.getString("label")?.let{compose.onNodeWithText(it).assertExists()}
            // Browsing stays available while a delivery is waiting.
            compose.onAllNodesWithText(context.getString(R.string.knowledge_close)).onFirst().performClick()
            compose.onNodeWithTag("knowledge-sync").performScrollTo()
            compose.waitForIdle();shot("detail")
        }
    }
    /** Without a new user action: the stored request completes once the other device is back. */
    @Test fun await(){
        step("await")
        val expected=requireNotNull(args.getString("expect"));val dao=MetadataCacheDb.get(context).knowledge()
        app{
            val end=System.currentTimeMillis()+150_000
            var states=emptyList<String>()
            while(System.currentTimeMillis()<end){
                states=runBlocking{dao.requests("MOVIE",listOf(source),films().map{it.id}).flatMap{dao.peers(it.ref)}.map{it.state}}
                if(states==listOf(expected))return
                // Effects of the visible screen only run while the test clock advances.
                repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}
            }
            fail("Expected $expected, found $states")
        }
    }
    /** Automatic distribution: no button at all, only the switch and an open StreamCore. */
    @Test fun automatic(){
        step("automatic")
        val dao=MetadataCacheDb.get(context).knowledge();KnowledgeAutoSync.set(context,true)
        try{app{
            val end=System.currentTimeMillis()+150_000;var seen=emptyList<String>()
            while(System.currentTimeMillis()<end){
                seen=runBlocking{dao.batches().flatMap{dao.peers(it.ref)}.map{it.state}}
                if(seen==listOf("APPLIED"))return
                repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}
            }
            fail("Automatic batch not applied: $seen")
        }}finally{KnowledgeAutoSync.set(context,false)}
    }
    /** Both devices list the same provider, but not the same titles: only the common ones may be offered. */
    private fun liveCatalog(){runBlocking{
        val crypto=Store(context).catalogCrypto();val db=CatalogDb.open(context);val amount=requireNotNull(args.getString("titles")).toInt()
        val extra=(1..amount).map{Media("live-$it",source,"NL | Avondfilm $it (${2000+it})",MediaKind.MOVIE,url="https://stream.invalid/live/$it")}
        db.catalog().insert((films()+extra).map{crypto.row(it,"live")});db.catalog().activate(ActiveCatalog(source,"MOVIE","live"))
    }}
    private fun shown(m:SemanticsMatcher)=compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    /** Every card with a like, or the first one with a no. Common: the example bundle and four films. */
    private fun swipeAll(refuseFirst:Boolean){
        for(i in 1..5){
            until(60_000){shown(hasText("$i van 5"))}
            if(i==2)shot("swipe")
            compose.onNodeWithContentDescription(if(i==1 && refuseFirst)"Niet leuk" else "Leuk").performClick()
        }
        // The last choices of the other device arrive by themselves.
        until(90_000){shown(hasText("4 gezamenlijke matches")) && shown(hasText("Alle beoordelingen"))}
        shot("result")
    }
    @Test fun liveHost(){
        step("liveHost");liveCatalog()
        app{
            until(30_000){compose.onAllNodesWithText("Films").fetchSemanticsNodes().isNotEmpty()};openMovies()
            until(30_000){shown(hasContentDescription("Ontdekken"))};compose.onNodeWithContentDescription("Ontdekken").performClick()
            until(30_000){shown(hasTestTag("discover-swipe"))};compose.onNodeWithTag("discover-swipe").performClick()
            until(60_000){shown(hasTestTag("live-device")) && shown(hasTestTag("start-swipe") and isEnabled())}
            compose.onNodeWithTag("live-device").performScrollTo().performClick()
            compose.onNodeWithTag("start-swipe").performScrollTo().assertTextEquals("Uitnodigen").performClick()
            until(120_000){shown(hasTestTag("live-start") and isEnabled())}
            compose.onNodeWithTag("live-common").assertTextContains("5 films",substring=true);shot("lobby")
            compose.onNodeWithTag("live-start").performClick()
            swipeAll(false)
        }
    }
    @Test fun liveGuest(){
        step("liveGuest");liveCatalog()
        app{
            until(150_000){shown(hasTestTag("live-join"))};shot("invitation");compose.onNodeWithTag("live-join").performClick()
            swipeAll(true)
        }
    }
    /** A film and a series that both devices have, with episodes in the catalogue. */
    private val show=Media("show-1",source,"NL | Reisserie (2020)",MediaKind.SERIES,seriesId="show-1")
    private fun awayCatalog(){runBlocking{
        val crypto=Store(context).catalogCrypto();val db=CatalogDb.open(context)
        val episodes=(1..3).map{Media("episode-$it",source,"Reisserie S01 E0$it",MediaKind.EPISODE,url="$films/show/$it.mp4",seriesId=show.id,season=1,episode=it)}
        db.catalog().insert((films()+show+episodes).map{crypto.row(it,"away")});for(kind in listOf("MOVIE","SERIES","EPISODE"))db.catalog().activate(ActiveCatalog(source,kind,"away"))
    }}
    /** The phone asks for a film and two episodes, one of which the tablet does not have, and hears what became of them. */
    @Test fun awayPhone(){
        step("awayPhone");awayCatalog()
        app{
            val device=runBlocking{KnowledgeSync.devices(context).devices.single()};val trip=OfflineTrip("Reis",System.currentTimeMillis()+86_400_000,240)
            runBlocking{
                assertEquals(SyncStart.PLANNED,OfflineAway.ask(context,device,films()[0],"Voorbeeldfilm",emptySet(),trip))
                assertEquals(SyncStart.PLANNED,OfflineAway.ask(context,device,show,"Reisserie",setOf(EpisodeKey(1,2),EpisodeKey(1,9)),trip))
            }
            val end=System.currentTimeMillis()+240_000;val want=setOf(mapOf("" to AwayState.READY),mapOf("1x2" to AwayState.READY,"1x9" to AwayState.MISSING))
            while(System.currentTimeMillis()<end){
                if(OfflineAway.state.value.shown.mapNotNull{it.current?.items}.toSet()==want)return
                repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}
            }
            fail("Answers: "+OfflineAway.state.value.shown.map{it.current?.items})
        }
    }
    private fun nodes(node:android.view.accessibility.AccessibilityNodeInfo?):List<android.view.accessibility.AccessibilityNodeInfo> =
        if(node==null)emptyList() else listOf(node)+(0 until node.childCount).flatMap{nodes(node.getChild(it))}
    /** The owner links the add-on that keeps films: its own screen names this app, and one tap allows it. */
    @Test fun linkOffline(){
        step("linkOffline")
        val choice=discoverOfflineAddons(context).single{it.component.packageName==requireNotNull(args.getString("trust"))}
        assertTrue(OfflineSelection(context).choose(choice))
        val setup=requireNotNull(addonSetupIntent(context,OfflineWire.SETUP,choice.component.packageName))
        ActivityScenario.launch(MainActivity::class.java).use{scenario->
            scenario.onActivity{@Suppress("DEPRECATION") it.startActivityForResult(setup,7)}
            val end=System.currentTimeMillis()+60_000;var tapped=false;var seen:String?=null
            while(System.currentTimeMillis()<end){
                val root=instrumentation.uiAutomation.rootInActiveWindow;seen=root?.packageName?.toString()
                val nodes=if(seen==choice.component.packageName)nodes(root) else emptyList()
                // Compose does not answer a search by text, so the tree is walked; what is below the fold is not in it yet.
                val label=nodes.firstOrNull{it.text?.toString() in setOf("Toestaan en terug","Allow and return")}
                if(label!=null){
                    val target=generateSequence(label){it.parent}.firstOrNull{it.isClickable} ?: label
                    tapped=target.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) || tapped
                }else nodes.firstOrNull{it.isScrollable}?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                val answered=runBlocking{OfflineShelf.refresh(context);OfflineShelf.state.value.answered}
                if(tapped && answered)return
                Thread.sleep(500)
            }
            fail("On screen: $seen, tapped: $tapped, answered: "+OfflineShelf.state.value.answered)
        }
    }
    /** The real add-on on the tablet: it asks StreamCore for the content, seals it, and gives exactly the same back. */
    @Test fun awayTabletReal(){
        step("awayTabletReal");awayCatalog()
        runBlocking{OfflineShelf.refresh(context);OfflineShelf.remove(context,OfflineShelf.state.value.items);OfflineShelf.rules(context,false,false)}
        val want=requireNotNull(args.getString("sha256"))
        try{app{
            val end=System.currentTimeMillis()+240_000;val dao=MetadataCacheDb.get(context).knowledge()
            while(System.currentTimeMillis()<end){
                val tasks=OfflineAway.state.value.tasks
                if(tasks.size==2 && tasks.all{it.closed} && runBlocking{tasks.all{t->dao.peers(AwayWire.reportRef(t.id)).any{it.state=="APPLIED" || it.state=="SAME"}}}){
                    val ready=OfflineShelf.state.value.ready
                    assertEquals(setOf(offlineId(films()[0]),offlineId(source,MediaKind.EPISODE,"episode-2")),ready.map{it.id}.toSet())
                    for(item in ready){
                        val sha=java.security.MessageDigest.getInstance("SHA-256")
                        runBlocking{requireNotNull(OfflineShelf.open(context,item))}.use{file->
                            val part=ByteArray(64*1024);var at=0L
                            while(at<file.size){val n=file.read(at,part,part.size);check(n>0);sha.update(part,0,n);at+=n}
                        }
                        assertEquals(want,sha.digest().joinToString(""){"%02x".format(it)})
                    }
                    return
                }
                repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}
            }
            fail("Tasks: "+OfflineAway.state.value.tasks.map{it.states to it.closed}+", shelf: "+OfflineShelf.state.value.items.map{it.state to it.reason})
        }}finally{runBlocking{OfflineTrips.plan(context,null)}}
    }
    /** The tablet has a shelf of its own here, so this also runs where the add-on that keeps films is not installed. */
    @Test fun awayTablet(){
        step("awayTablet");awayCatalog()
        val kept=java.util.concurrent.ConcurrentHashMap<String,Long>();val real=OfflineAway.shelf
        OfflineAway.shelf=object:AwayShelf{
            override suspend fun ready(context:android.content.Context)=true
            override suspend fun items(context:android.content.Context)=kept.mapValues{if(System.currentTimeMillis()-it.value>8_000)nl.streamcore.ipc.OfflineState.READY else nl.streamcore.ipc.OfflineState.LOADING}
            override suspend fun add(context:android.content.Context,media:Media,series:Media?,source:Source):Boolean{kept[offlineId(media)]=System.currentTimeMillis();return true}
            override suspend fun remove(context:android.content.Context,ids:Set<String>){ids.forEach(kept::remove)}
        }
        try{app{
            val end=System.currentTimeMillis()+240_000;val dao=MetadataCacheDb.get(context).knowledge()
            while(System.currentTimeMillis()<end){
                val tasks=OfflineAway.state.value.tasks
                // Closed means that the answer is with the add-on; it still has to leave.
                if(tasks.size==2 && tasks.all{it.closed} && runBlocking{tasks.all{t->dao.peers(AwayWire.reportRef(t.id)).any{it.state=="APPLIED" || it.state=="SAME"}}}){
                    assertEquals(2,kept.size);assertEquals("Reis",OfflineTrips.state.value.trip?.name);assertEquals(show.id,tasks.single{it.kind=="SERIES"}.media)
                    // No wish ever ends up as metadata.
                    assertTrue(runBlocking{films().all{stored(it)==null}});return
                }
                repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}
            }
            fail("Tasks: "+OfflineAway.state.value.tasks.map{it.states to it.closed})
        }}finally{OfflineAway.shelf=real;runBlocking{OfflineTrips.plan(context,null)}}
    }
    /** The phone sends a film from where it was, hears "yes", and later hears how far the tablet came. */
    @Test fun watchPhone(){
        step("watchPhone");awayCatalog()
        app{
            val device=runBlocking{KnowledgeSync.devices(context).devices.single()}
            assertEquals(SyncStart.PLANNED,runBlocking{WatchOn.send(context,device,films()[0],"Voorbeeldfilm",43*60_000L,7_200_000L)})
            val end=System.currentTimeMillis()+240_000
            while(System.currentTimeMillis()<end){
                val book=WatchOn.state.value
                if(book.sent.single().reply==WatchReply.WATCHING && book.far.singleOrNull()?.place?.spot?.position==3_600_000L)return
                repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}
            }
            val ref=WatchOn.state.value.sent.single().ask.id
            fail("Reply: "+WatchOn.state.value.sent.map{it.reply}+", places: "+WatchOn.state.value.far.size+", delivery: "+runBlocking{MetadataCacheDb.get(context).knowledge().peers(ref).map{it.state}}+", asked: "+asked.take(40))
        }
    }
    /** The tablet gets the question on its screen. Playing itself is left out, because these addresses lead nowhere. */
    @Test fun watchTablet(){
        step("watchTablet");awayCatalog()
        app{
            try{until(240_000){shown(hasTestTag("watch-call"))}}catch(e:AssertionError){throw AssertionError("Questions: "+WatchOn.state.value.calls.map{it.reply}+", kids: "+KidsMode.on+", allowed: "+WatchOn.allowed(context)+", asked: "+asked.take(40)+". "+e.message,e)}
            shot("watch-call")
            val call=WatchOn.state.value.calls.single();assertEquals(43*60_000L,call.ask.spot.position)
            runBlocking{WatchOn.reply(context,call.id,WatchReply.WATCHING)}
            val dao=MetadataCacheDb.get(context).knowledge();val end=System.currentTimeMillis()+240_000
            fun arrived(ref:String)=runBlocking{dao.peers(ref).any{it.state=="APPLIED" || it.state=="SAME"}}
            var told=false
            while(System.currentTimeMillis()<end){
                if(!told && arrived(WatchOnWire.answerRef(call.id))){
                    val film=runBlocking{Store(context).catalogCrypto().media(CatalogDb.open(context).catalog().playableRow(call.source,"MOVIE",call.media)!!)}
                    WatchOn.moved(film,watchCheckpoint(film,3_600_000,7_200_000,System.currentTimeMillis())!!);runBlocking{WatchOn.flush(context)};told=true
                }
                // No question ever ends up as metadata.
                if(told && arrived(WatchOnWire.placeRef("MOVIE",call.source,call.media,ProfileContext.LOCAL.id))){assertTrue(runBlocking{films().all{stored(it)==null}});return}
                repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}
            }
            fail("Told: $told")
        }
    }
    private val saga="f.saga"
    /** The phone shares its changes to a film series, which has one film that both devices have. */
    @Test fun sharePhone(){
        step("sharePhone");awayCatalog()
        app{
            val item={id:String,title:String,year:Int->ExternalListItem("synthetic",id,"MOVIE",title,null,year)}
            runBlocking{
                val library=SeriesSync.library(context);val film=Store(context).catalogCrypto().media(CatalogDb.open(context).catalog().playableRow(films()[0].source,"MOVIE",films()[0].id)!!)
                val key=library.store("e2e",ExternalSeries(saga,"Voorbeeldreeks","",listOf(item("1",film.displayTitle(),film.identity().year ?: 2014),item("2","Tweede film",2015),item("3","Derde film",2016)),emptyList(),"",true,"Bron"),"nl-NL")
                val refs=library.read().single{it.key==key}.films;assertTrue("The film that carries it: "+refs.map{it.entry.title to it.available},refs.first().available)
                library.edit(ProfileContext.LOCAL.id,key,refs[2].ref,false);library.add(ProfileContext.LOCAL.id,key,item("4","Vierde film",2017))
                SeriesShare.join(context,ProfileContext.LOCAL)
            }
            val ref=SeriesShareWire.ref(saga);val dao=MetadataCacheDb.get(context).knowledge();val end=System.currentTimeMillis()+240_000
            while(System.currentTimeMillis()<end){
                if(runBlocking{dao.peers(ref).any{it.state=="APPLIED" || it.state=="SAME"}})return
                repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}
            }
            fail("Delivery: "+runBlocking{dao.peers(ref).map{it.state}}+", asked: "+asked.take(40))
        }
    }
    @Test fun shareTablet(){
        step("shareTablet");awayCatalog()
        app{
            val end=System.currentTimeMillis()+240_000
            while(System.currentTimeMillis()<end){
                SeriesShare.state.value?.get(saga)?.let{e->
                    assertEquals(listOf("Vierde film"),e.state.added.map{it.title});assertEquals(listOf("synthetic/3"),e.state.removed.map{it.toString()});assertFalse(e.here)
                    // Nothing changes here before somebody agrees, and it never ends up as metadata.
                    assertFalse(SeriesShare.sharing(context,ProfileContext.LOCAL));assertTrue(runBlocking{films().all{stored(it)==null}})
                    // The answer still has to leave.
                    repeat(100){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)};return
                }
                repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}
            }
            fail("Nothing arrived")
        }
    }
    /** Many titles with an own match on the phone, all of them also on the tablet: enough for a long synchronization. */
    private val crowd=(1..crowdBatches*BundleWire.MAX_ITEMS).map{Media("crowd-$it",source,"NL | Drukke film $it (2014)",MediaKind.MOVIE,url="https://stream.invalid/crowd/$it")}
    private fun crowdCatalog(matched:Boolean){runBlocking{
        val crypto=Store(context).catalogCrypto();val db=CatalogDb.open(context)
        db.catalog().insert((films()+crowd).map{crypto.row(it,"crowd")});db.catalog().activate(ActiveCatalog(source,"MOVIE","crowd"))
        if(matched)for(m in crowd){
            val l=MetadataFilterIdentity.from(m);val r=MetadataRecord("fixture","id-"+m.id,m.title,"MOVIE",2014,"Beschrijving",null,null);val owner=RememberedMetadataMatch.PEER_COMPONENT
            assertTrue(cache().save(l.key(language),r,identity=l,language=language,match=RememberedMetadataMatch(owner,owner,"fixture","id-"+m.id,m.title,"MOVIE",2014,m.identity().year,"MANUAL")))
        }
    }}
    /** A question sent while a large synchronization runs: how long it took, and how much of the rest was still waiting. */
    @Test fun busyPhone(){
        step("busyPhone");crowdCatalog(true)
        // Automatic distribution forgets finished batches, and this step counts them. An earlier step may have left it on.
        val automatic=KnowledgeAutoSync.enabled(context);KnowledgeAutoSync.set(context,false)
        app{
            val dao=MetadataCacheDb.get(context).knowledge();val device=runBlocking{KnowledgeSync.devices(context).devices.single()}
            fun states(refs:List<String>)=runBlocking{refs.map{r->dao.peers(r).singleOrNull()?.state ?: if(dao.request(r)==null)"FORGOTTEN" else "NONE"}}
            fun done(state:String)=state=="APPLIED" || state=="SAME"
            fun wait(what:String,seen:()->Any,condition:()->Boolean){val end=System.currentTimeMillis()+240_000;while(!condition()){if(System.currentTimeMillis()>end)fail("Not reached: $what; ${seen()}");repeat(4){compose.mainClock.advanceTimeByFrame();Thread.sleep(25)}}}
            val batches=crowd.chunked(BundleWire.MAX_ITEMS).map{part->KnowledgeRequestRow(java.util.UUID.randomUUID().toString(),"MOVIE",source,KnowledgeBatch.id(part.map{it.id}),1,1,"PLANNED")}
            runBlocking{for(row in batches){dao.putRequest(row);assertEquals(SyncStart.PLANNED,KnowledgeSync.submit(context,row))}}
            wait("the synchronization runs",{states(batches.map{it.ref})}){states(batches.map{it.ref}).any{done(it) || it=="ACTIVE" || it=="SENT"}}
            val started=System.nanoTime();assertEquals(SyncStart.PLANNED,runBlocking{WatchOn.send(context,device,films()[0],"Voorbeeldfilm",43*60_000L,7_200_000L)})
            val ask=WatchOn.state.value.sent.single().ask.id
            wait("the question arrived",{states(listOf(ask)+batches.map{it.ref})}){done(states(listOf(ask)).single())}
            fun answers()=this@KnowledgeE2eTest.asked.toList().takeLast(30)
            val asked=(System.nanoTime()-started)/1_000_000;val left=states(batches.map{it.ref}).count{!done(it)}
            wait("the rest arrived",{"question after $asked ms, $left waited then, now "+states(batches.map{it.ref})+", automatic before: $automatic, last answers "+answers()}){states(batches.map{it.ref}).all(::done)}
            // Before this build the add-on delivered in the order of asking; the exchange itself must work with both.
            val addon=requireNotNull(KnowledgeSelection(context).read()).component.packageName
            if(context.packageManager.getPackageInfo(addon,0).longVersionCode>=23)assertTrue("Only $left of ${batches.size} still waited",left>=batches.size/2)
            instrumentation.sendStatus(0,Bundle().apply{putString("e2eTiming","question ${asked} ms, waiting after it $left of ${batches.size}, everything ${(System.nanoTime()-started)/1_000_000} ms, automatic before: $automatic")})
        }
    }
    @Test fun busyTablet(){
        step("busyTablet");crowdCatalog(false)
        app{
            until(300_000){shown(hasTestTag("watch-call"))}
            // Stay on screen until the rest has arrived as well.
            val end=System.currentTimeMillis()+240_000
            while(System.currentTimeMillis()<end){if(runBlocking{crowd.filterIndexed{i,_->i%BundleWire.MAX_ITEMS==0}.all{stored(it)!=null}})return;repeat(10){compose.mainClock.advanceTimeByFrame();Thread.sleep(50)}}
            fail("The synchronization did not finish")
        }
    }
    /** expect = identity on the confirmed item, or none. */
    @Test fun verify(){
        step("verify")
        runBlocking{
            val expected=requireNotNull(args.getString("expect"));val all=films().map{stored(it)}
            if(expected=="none"){assertTrue(all.all{it==null});return@runBlocking}
            val first=requireNotNull(all[0]);assertEquals(expected,first.externalId);assertEquals(args.getString("origin") ?: "PEER",first.origin)
            // Unconfirmed variants are not promoted, received knowledge is not manual evidence.
            assertTrue(all.drop(1).filterNotNull().none{it.origin in setOf("MANUAL","PEER")})
            if(first.origin=="PEER" || first.origin=="PEER_RELATED" && args.getString("content")!="none"){
                assertTrue(BundleKnowledge.open(context).export("MOVIE",source,"film-0",ByteArray(32)).none{it.basis==KnowledgeEntry.CONFIRMED})
                // The description travels too: this device has no metadata add-on.
                assertEquals("Beschrijving",cache().readState(MetadataFilterIdentity.from(films()[0]).key(language))?.record?.overview)
            }
            assertEquals(titles.size,CatalogDb.open(context).catalog().knowledgeRows(source,"MOVIE","",100).size)
            val audit=MetadataCacheDb.get(context).knowledge().audits(100)
            instrumentation.sendStatus(0,Bundle().apply{putString("e2eAudit",audit.joinToString(","){it.outcome+"="+it.amount})})
        }
    }
    /** An app with the package name of the chosen add-on but another certificate has replaced it. */
    @Test fun strangerMesh(){
        step("strangerMesh")
        val seen=discoverKnowledgeCapabilities(context).single{it.component.packageName==requireNotNull(args.getString("trust"))}
        val prefs=context.getSharedPreferences("knowledge_capability_v1",android.content.Context.MODE_PRIVATE)
        assertEquals(seen.component.flattenToString(),prefs.getString("component",null))
        val accepted=seen.copy(fingerprint=requireNotNull(prefs.getString("pin",null)))
        assertNotEquals(accepted.fingerprint,seen.fingerprint)
        assertNull(KnowledgeSelection(context).read());assertFalse(accepted.trusted(context));assertFalse(KnowledgeSelection(context).choose(accepted))
        assertTrue(runCatching{runBlocking{knowledgeCall(context,accepted,KnowledgeWire.STATUS)}}.isFailure)
        // Visible, but it has to be chosen again by the user first.
        runBlocking{assertEquals(KnowledgeAccess.SETUP,KnowledgeSync.devices(context).access)}
    }
    /** Core stays complete when the optional add-on has been removed. */
    @Test fun standalone(){
        step("standalone")
        runBlocking{assertEquals(KnowledgeAccess.ABSENT,KnowledgeSync.devices(context).access)}
        app{
            until(30_000){compose.onAllNodesWithText("Films").fetchSemanticsNodes().isNotEmpty()}
            openMovies()
            until(30_000){compose.onAllNodesWithContentDescription("Media-opties").fetchSemanticsNodes().isNotEmpty()}
            compose.onAllNodesWithContentDescription("Media-opties").onFirst().performClick()
            compose.waitForIdle()
            compose.onAllNodesWithText(context.getString(R.string.knowledge_action)).assertCountEquals(0)
        }
    }
}
