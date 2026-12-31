package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class ProgressiveIdentityIndexTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    @Test fun durableQueueAndRelationsSurviveRestartAndRevalidateOnEvidenceChange()=runBlocking{
        val name="identity-"+java.util.UUID.randomUUID()+".db"
        var db=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val a=Media("a","one","NL | Bunt (2026)",MediaKind.SERIES,group="NL | Series")
        val b=a.copy(id="b",source="two",title="MULTI | Bunt [2026]",group="MULTI | Series")
        val old=a.copy(id="old",title="Bunt (2012)")
        val unknown=a.copy(id="unknown",title="Bunt")
        val task=PendingIdentity("SERIES","bunt",2,1L)
        val sources=listOf("one","two")
        try{
            db.catalog().insert(listOf(a,b,old,unknown).map{crypto.row(it,"a")}+crypto.row(a.copy(id="staged"),"pending"))
            db.catalog().activate(ActiveCatalog("one","SERIES","a"));db.catalog().activate(ActiveCatalog("two","SERIES","a"))
            db.identityIndex().putPending(listOf(task))
            db.close();db=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
            assertEquals(task,db.identityIndex().next(1).single())
            var index=ProgressiveIdentityIndex(db,md,crypto)
            assertTrue(index.process(task,sources))
            assertEquals(0,db.identityIndex().pendingCount())
            val before=index.validatedMembers("SERIES","bunt",sources)
            assertEquals(setOf("a","b"),before.map{it.id}.toSet())
            assertEquals("PROVISIONAL",before.first().confidence)
            assertEquals(1,before.map{it.logicalId}.distinct().size)
            assertEquals(4,db.identityIndex().checkpoint("SERIES","bunt")!!.examined)
            assertTrue(index.validatedMembers("SERIES","bunt",listOf("one")).isEmpty())
            db.close();db=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
            index=ProgressiveIdentityIndex(db,md,crypto)
            assertEquals(before,index.validatedMembers("SERIES","bunt",sources))
            val saved=db.identityIndex().checkpoint("SERIES","bunt")!!
            db.catalog().insert(listOf(a,old,unknown).map{crypto.row(it,"b")})
            db.catalog().activate(ActiveCatalog("one","SERIES","b"))
            db.catalog().prune("one","SERIES","b")
            assertTrue(index.process(task,sources))
            assertEquals(saved,db.identityIndex().checkpoint("SERIES","bunt"))
            // Different approved identities in different languages must still conflict.
            val cache=MetadataCache(md,crypto)
            suspend fun approve(m:Media,id:String,lang:String){
                val record=MetadataRecord("Example",id,"Bunt","SERIES",2026,"",8.0,100)
                val match=RememberedMetadataMatch("example/.Service","pin","Example",id,"Bunt","SERIES",2026,2026)
                cache.save(metadataCacheKey(m,lang),record,1000L,match=match)
            }
            approve(a,"external-one","nl-NL");approve(b,"external-two","en-US")
            assertTrue(index.validatedMembers("SERIES","bunt",sources).isEmpty())
            assertTrue(index.process(task,sources))
            assertTrue(index.validatedMembers("SERIES","bunt",sources).isEmpty())
            approve(b,"external-one","en-US")
            assertTrue(index.process(task,sources))
            val confirmed=index.validatedMembers("SERIES","bunt",sources)
            assertEquals(setOf("a","b"),confirmed.map{it.id}.toSet())
            assertEquals("CONFIRMED",confirmed.first().confidence)
            assertFalse(confirmed.toString().contains("external-one"))
            md.cache().prune(1000L+MetadataProtocol.TTL)
            assertEquals(confirmed,index.validatedMembers("SERIES","bunt",sources))
            db.catalog().deleteCatalog("two");db.catalog().deleteActive("two")
            assertTrue(index.validatedMembers("SERIES","bunt",sources).isEmpty())
            index.prune()
            assertTrue(db.identityIndex().members("SERIES","bunt").none{it.source=="two"})
            assertEquals(3,db.catalog().counts().first().sumOf{it.count})
        }finally{db.close();md.close();context.deleteDatabase(name)}
    }
    @Test fun posterEvidenceIsOptInEncryptedAndLocatorBound()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            val a=Media("a","one","Example",MediaKind.MOVIE,"https://example.test/a")
            val b=a.copy(id="b",source="two",url="https://example.test/b")
            val sources=listOf("one","two")
            val dao=db.identityIndex()
            for(m in listOf(a,b)){
                db.catalog().insert(listOf(crypto.row(m,"g1")))
                db.catalog().activate(ActiveCatalog(m.source,"MOVIE","g1"))
                val base=PosterEvidenceRow(m.source,"MOVIE",m.id,"g1",posterLocator(crypto,m),PosterMatching.VERSION,byteArrayOf())
                val fp=PosterFingerprint(List(6){123456789L},67)
                dao.putPoster(base.copy(sealed=crypto.seal(posterAad(base),fp.encode())))
            }
            var mode=PosterMatching.SHADOW
            val index=ProgressiveIdentityIndex(db,md,crypto){mode}
            val task=PendingIdentity("MOVIE","example",2,1L)
            assertTrue(index.process(task,sources))
            assertTrue(index.validatedMembers("MOVIE","example",sources).isEmpty())
            assertEquals(LocalVersionConfidence.POSSIBLE,index.candidatesFor(a,sources).single().confidence)
            assertNotNull(index.candidatesFor(a,sources).single().posterHint)
            mode=PosterMatching.AUTO
            assertTrue(index.process(task,sources))
            assertEquals(LocalVersionConfidence.POSTER_CONFIRMED,index.candidatesFor(a,sources).single().confidence)
            assertEquals(2,index.validatedMembers("MOVIE","example",sources).size)
            mode=PosterMatching.OFF
            assertTrue(index.validatedMembers("MOVIE","example",sources).isEmpty())
            mode=PosterMatching.AUTO
            db.catalog().insert(listOf(crypto.row(b,"g2")))
            db.catalog().activate(ActiveCatalog("two","MOVIE","g2"))
            assertEquals(2,index.validatedMembers("MOVIE","example",sources).size)
            assertEquals(LocalVersionConfidence.POSTER_CONFIRMED,index.candidatesFor(a,sources).single().confidence)
            index.prune();assertEquals(2,dao.posterCount())
            // The same physical stream with changed artwork cannot reuse old proof.
            db.catalog().insert(listOf(crypto.row(b.copy(logo="https://example.test/changed.jpg"),"g3")))
            db.catalog().activate(ActiveCatalog("two","MOVIE","g3"))
            assertTrue(index.validatedMembers("MOVIE","example",sources).isEmpty())
            assertEquals(LocalVersionConfidence.POSSIBLE,index.candidatesFor(a,sources).single().confidence)
            db.catalog().deleteActive("two")
            index.prune();assertEquals(1,dao.posterCount())
        }finally{db.close();md.close()}
    }
    @Test fun guardedMetadataReuseCannotOverwriteOrIgnoreRejectedPeer()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            val a=Media("a","one","Example",MediaKind.MOVIE,"https://example.test/a")
            val b=a.copy(id="b",url="https://example.test/b")
            val sources=listOf("one")
            db.catalog().insert(listOf(a,b).map{crypto.row(it,"g1")})
            db.catalog().activate(ActiveCatalog("one","MOVIE","g1"))
            for(m in listOf(a,b)){
                val base=PosterEvidenceRow(m.source,"MOVIE",m.id,"g1",posterLocator(crypto,m),PosterMatching.VERSION,byteArrayOf())
                val fp=PosterFingerprint(List(6){if(m.id=="a")0L else 255L},67)
                db.identityIndex().putPoster(base.copy(sealed=crypto.seal(posterAad(base),fp.encode())))
            }
            val index=ProgressiveIdentityIndex(db,md,crypto){PosterMatching.AUTO}
            val cache=MetadataCache(md,crypto,db)
            val record=MetadataRecord("Example","synthetic-a","Example","MOVIE",2025,"",8.0,100)
            val match=RememberedMetadataMatch("example/.Service","pin","Example","synthetic-a","Example","MOVIE",2025,null)
            val ka=metadataCacheKey(a,"nl-NL");val kb=metadataCacheKey(b,"nl-NL")
            cache.save(ka,record,identity=MetadataFilterIdentity.from(a),language="nl-NL",match=match)
            suspend fun inherit(){cache.save(kb,record,identity=MetadataFilterIdentity.from(b),language="nl-NL",match=match,requireUnchanged=true,guard={
                index.canInheritMetadataLocked(a,b,sources)
            })}
            assertEquals(LocalVersionConfidence.POSTER_CONFIRMED,index.candidatesFor(a,sources).single().confidence)
            inherit();assertEquals(match,cache.match(kb))
            val replacement=record.copy(externalId="synthetic-b")
            cache.save(kb,replacement,identity=MetadataFilterIdentity.from(b),language="nl-NL",match=match.copy(externalId="synthetic-b"))
            inherit();assertEquals("synthetic-b",cache.match(kb)?.externalId)
            cache.remove(kb,MetadataFilterIdentity.from(b),"nl-NL")
            index.review(a,b,sources,"REJECT")
            inherit();assertNull(cache.match(kb))
        }finally{db.close();md.close()}
    }
    @Test fun manualReviewCrossChecksWholeBucketFromEitherReference()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            val a=Media("a","one","Example (2025)",MediaKind.MOVIE,"https://example.test/a")
            val b=a.copy(id="b",title="Example",url="https://example.test/b")
            val c=b.copy(id="c",url="https://example.test/c")
            val d=a.copy(id="d",title="Example (2016)",url="https://example.test/d")
            val dao=db.identityIndex()
            for(m in listOf(a,b,c,d)){
                db.catalog().insert(listOf(crypto.row(m,"g1")))
                val base=PosterEvidenceRow(m.source,"MOVIE",m.id,"g1",posterLocator(crypto,m),PosterMatching.VERSION,byteArrayOf())
                val fp=PosterFingerprint(List(6){if(m==d)123456789L.inv() else 123456789L},67)
                dao.putPoster(base.copy(sealed=crypto.seal(posterAad(base),fp.encode())))
            }
            db.catalog().activate(ActiveCatalog("one","MOVIE","g1"))
            var mode=PosterMatching.SHADOW
            val index=ProgressiveIdentityIndex(db,md,crypto){mode}
            val sources=listOf("one")
            val task=PendingIdentity("MOVIE","example",2,1L)
            index.review(a,b,sources,"CONFIRM")
            assertEquals(setOf("a","b"),index.validatedMembers("MOVIE","example",sources).map{it.id}.toSet())
            mode=PosterMatching.AUTO
            assertTrue(index.process(task,sources))
            assertEquals(setOf("a","b","c"),index.validatedMembers("MOVIE","example",sources).map{it.id}.toSet())
            assertEquals(LocalVersionConfidence.USER_CONFIRMED,index.candidatesFor(a,sources).first{it.media.id=="b"}.confidence)
            assertEquals(LocalVersionConfidence.POSTER_CONFIRMED,index.candidatesFor(c,sources).first{it.media.id=="a"}.confidence)
            index.review(b,c,sources,"REJECT")
            assertEquals(setOf("a","b"),index.validatedMembers("MOVIE","example",sources).map{it.id}.toSet())
            assertEquals(LocalVersionConfidence.REJECTED,index.candidatesFor(c,sources).first{it.media.id=="b"}.confidence)
        }finally{db.close();md.close()}
    }
    @Test fun canonicalWorkerReconcilesAcrossProvidersWithoutOpeningDetails()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            val a=Media("a","one","Example",MediaKind.MOVIE,"https://example.test/a")
            val b=a.copy(id="b",source="two",url="https://example.test/b")
            val c=a.copy(id="c",source="three",url="https://example.test/c")
            val sources=listOf("one","two","three")
            val dao=db.identityIndex()
            for((i,m) in listOf(a,b,c).withIndex()){
                db.catalog().insert(listOf(crypto.row(m,"g1")))
                db.catalog().activate(ActiveCatalog(m.source,"MOVIE","g1"))
                val base=PosterEvidenceRow(m.source,"MOVIE",m.id,"g1",posterLocator(crypto,m),PosterMatching.VERSION,byteArrayOf())
                val fp=PosterFingerprint(List(6){listOf(0L,15L,255L)[i]},67)
                dao.putPoster(base.copy(sealed=crypto.seal(posterAad(base),fp.encode())))
            }
            val choice=ExtensionChoice(android.content.ComponentName("example","example.Service"),"pin","Example")
            val cache=MetadataCache(md,crypto,db)
            suspend fun save(m:Media,id:String,origin:String,language:String="nl-NL"){
                val record=MetadataRecord("Example",id,"Example","MOVIE",2025,"",8.0,100)
                cache.save(metadataCacheKey(m,language),record,identity=MetadataFilterIdentity.from(m),
                    language=language,match=RememberedMetadataMatch.from(choice,record,null,origin))
            }
            save(a,"right","AUTO_VISUAL");save(b,"wrong","AUTO_TITLE");save(b,"wrong","AUTO_TITLE","en-US")
            var mode=PosterMatching.SHADOW
            val index=ProgressiveIdentityIndex(db,md,crypto,{choice}){mode}
            val task=dao.catalogBuckets(sources,"","",8).single()
            index.process(task,sources)
            assertEquals("wrong",cache.match(metadataCacheKey(b,"nl-NL"))?.externalId)
            assertNull(cache.match(metadataCacheKey(c,"nl-NL")))
            mode=PosterMatching.AUTO
            assertTrue(index.process(task,sources))
            assertEquals(setOf("a","b","c"),index.validatedMembers("MOVIE","example",sources).map{it.id}.toSet())
            for(m in listOf(b,c)){
                assertEquals("right",cache.match(metadataCacheKey(m,"nl-NL"))?.externalId)
                assertEquals("DERIVED",cache.match(metadataCacheKey(m,"nl-NL"))?.origin)
            }
            assertEquals("right",cache.match(metadataCacheKey(b,"en-US"))?.externalId)
            assertNull(cache.readState(metadataCacheKey(b,"en-US"))) // never copy NL descriptions into EN
            index.review(a,c,sources,"REJECT")
            assertNull(cache.match(metadataCacheKey(c,"nl-NL")))
            assertEquals("right",cache.match(metadataCacheKey(a,"nl-NL"))?.externalId)
            save(c,"other","MANUAL")
            index.process(task,sources)
            assertEquals("other",cache.match(metadataCacheKey(c,"nl-NL"))?.externalId)
        }finally{db.close();md.close()}
    }
    @Test fun translatedTitlesShareCanonicalCardAndConfirmedOptionsWithoutRewritingLocators()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val a=Media("a","one","EN | Cup of Fire (2005)",MediaKind.MOVIE,"https://example.test/a")
        val b=a.copy(id="b",source="two",title="NL-AUDIO | Vuurbeker (2005)",url="https://example.test/b")
        val c=a.copy(id="c",title="Other Film (2005)",url="https://example.test/c")
        val ids=listOf("one","two")
        val cache=MetadataCache(md,crypto,db)
        val index=ProgressiveIdentityIndex(db,md,crypto)
        try{
            db.catalog().insert(listOf(a,b,c).map{crypto.row(it,"g")})
            ids.forEach{db.catalog().activate(ActiveCatalog(it,"MOVIE","g"))}
            suspend fun approve(m:Media,id:String){
                val record=MetadataRecord("Example",id,"Vuurbeker","MOVIE",2005,"",8.0,100)
                val match=RememberedMetadataMatch("example/.Service","pin","Example",id,"Vuurbeker","MOVIE",2005,2005,"MANUAL")
                cache.save(metadataCacheKey(m,"nl-NL"),record,identity=MetadataFilterIdentity.from(m),language="nl-NL",match=match)
                assertTrue(index.process(PendingIdentity("MOVIE",m.identity().key,2,1L),ids))
            }
            approve(a,"same");approve(b,"same");approve(c,"different")
            val scope=identitySourceScope(ids);val session=IdentityPublication.session.value
            val dao=db.catalog()
            assertEquals(2,dao.groupedCount(ids,"MOVIE","","",false,session=session,sourceScope=scope).first())
            for(query in listOf("cup of fire","vuurbeker")){
                assertEquals(1,dao.groupedCount(ids,"MOVIE","",query,false,session=session,sourceScope=scope).first())
                val loaded=if(query=="vuurbeker")b else a
                val members=dao.seamlessMembers(ids,"MOVIE","",query,false,session=session,sourceScope=scope,
                    titles=listOf(loaded.identity().key),loadedIds=listOf(loaded.id)).first()
                assertEquals(2,members.single().variantCount)
            }
            val candidate=index.candidatesFor(a,ids).single()
            assertEquals(b.id,candidate.media.id);assertTrue(candidate.canonicalPeer)
            assertEquals(LocalVersionConfidence.CONFIRMED,candidate.confidence)
            dao.setVisibility(VisibilityRule("two","MOVIE","ITEM","b",true))
            assertTrue(index.candidatesFor(a,ids).isEmpty())
            dao.setVisibility(VisibilityRule("two","MOVIE","ITEM","b",false))
            approve(b,"changed")
            assertTrue(index.candidatesFor(a,ids).isEmpty())
            assertEquals(3,dao.groupedCount(ids,"MOVIE","","",false,session=IdentityPublication.session.value,sourceScope=scope).first())
        }finally{db.close();md.close()}
    }
    /** The same title and identifier is one card, whichever version of the extension or paired device it came from. */
    @Test fun oneIdentifierIsOneCardWhoeverVouchedForIt()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val release=Media("release","one","EN | Harbor Lights (2005)",MediaKind.MOVIE,"https://example.test/a",group="Adventure")
        val test=release.copy(id="test",title="MULTI | Harbor Lights (2005)",url="https://example.test/b")
        val translated=release.copy(id="translated",title="NL | Havenlicht (2005)",url="https://example.test/c")
        val received=release.copy(id="received",title="DE | Hafenlicht (2005)",url="https://example.test/d")
        val unmatched=release.copy(id="unmatched",title="FR | Havenlicht (2005)",url="https://example.test/e")
        val other=release.copy(id="other",title="Other Film (2005)",url="https://example.test/f")
        val all=listOf(release,test,translated,received,unmatched,other)
        val ids=listOf("one");val cache=MetadataCache(md,crypto,db);val index=ProgressiveIdentityIndex(db,md,crypto)
        try{
            db.catalog().insert(all.map{crypto.row(it,"g")});db.catalog().activate(ActiveCatalog("one","MOVIE","g"))
            suspend fun match(m:Media,component:String,pin:String,id:String="same",origin:String="AUTO_TITLE"):RememberedMetadataMatch{
                val match=RememberedMetadataMatch(component,pin,"Example",id,"Havenlicht","MOVIE",2005,2005,origin)
                cache.save(metadataCacheKey(m,"nl-NL"),MetadataRecord("Example",id,"Havenlicht","MOVIE",2005,"",8.0,100),identity=MetadataFilterIdentity.from(m),language="nl-NL",match=match)
                return match
            }
            val first=match(release,"example/.Service","pin")
            match(test,"example.uat/.Service","other-pin");match(translated,"example.uat/.Service","other-pin")
            match(received,RememberedMetadataMatch.PEER_COMPONENT,RememberedMetadataMatch.PEER_COMPONENT,origin=RememberedMetadataMatch.PEER)
            match(other,"example/.Service","pin","different")
            for(m in all)assertTrue(index.process(PendingIdentity("MOVIE",m.identity().key,2,1L),ids))
            val session=IdentityPublication.session.value;val scope=identitySourceScope(ids)
            val rows=collapseRailProjection(db.readRailProjection(CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(),"",null,Long.MAX_VALUE,null),session,scope,true))
            assertEquals(listOf(1,5),rows.groupBy{it.presentationKey}.values.map{it.size}.sorted())
            val rails=buildCatalogRails(rows,parseGenreRules(defaultGenreRulesText)!!,emptyMap(),"MOVIE").genres.single()
            assertEquals("One card for five versions, and the other film",2,rails.cards.size)
            assertEquals(2,db.catalog().groupedCount(ids,"MOVIE","","",false,session=session,sourceScope=scope).first())
            // A stream without a match stands on the card, but is not one to switch to.
            val versions=index.candidatesFor(release,ids).associateBy{it.media.id}
            assertEquals(setOf("test","translated","received","unmatched"),versions.keys)
            for(id in listOf("test","translated","received"))assertEquals(id,LocalVersionConfidence.CONFIRMED,versions.getValue(id).confidence)
            assertEquals(LocalVersionConfidence.POSSIBLE,versions.getValue("unmatched").confidence);assertFalse(versions.getValue("unmatched").canonicalPeer)
            assertTrue(index.candidatesFor(unmatched,ids).none{it.confidence==LocalVersionConfidence.CONFIRMED || it.canonicalPeer})
            // The name that the card had while the extension was part of it.
            val before="canonical:"+stableId("canonical-v2",crypto.identityToken("verified","example/.Service","pin","Example","same"),"2005")
            assertEquals(before,ProgressiveIdentityIndex.earlierLogicalId(crypto,first))
        }finally{db.close();md.close()}
    }
    /** An update that compares in another way: the title that opens takes the others on its card along, and not the rest of the catalog. */
    @Test fun afterAnUpdateTheOtherTitlesOnACardComeAlong()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val open=Media("open","one","NL | Havenlicht (2005)",MediaKind.MOVIE,"https://example.test/a")
        val subtitled=open.copy(id="subtitled",title="NL SUBS | Havenlicht (2005)",url="https://example.test/b")
        val other=open.copy(id="other",title="Other Film (2005)",url="https://example.test/c")
        val all=listOf(open,subtitled,other);val ids=listOf("one")
        val cache=MetadataCache(md,crypto,db);val index=ProgressiveIdentityIndex(db,md,crypto);val dao=db.identityIndex()
        try{
            db.catalog().insert(all.map{crypto.row(it,"g")});db.catalog().activate(ActiveCatalog("one","MOVIE","g"))
            for(m in all){
                val id=if(m===other)"different" else "same"
                cache.save(metadataCacheKey(m,"nl-NL"),MetadataRecord("Example",id,"Havenlicht","MOVIE",2005,"",8.0,100),identity=MetadataFilterIdentity.from(m),language="nl-NL",
                    match=RememberedMetadataMatch("example/.Service","pin","Example",id,"Havenlicht","MOVIE",2005,2005,"AUTO_TITLE"))
                assertTrue(index.process(PendingIdentity("MOVIE",m.identity().key,2,1L),ids))
            }
            assertEquals(listOf("subtitled"),index.candidatesFor(open,ids).map{it.media.id})
            // As the version before stored it: another way of comparing, and other names for the cards.
            for(m in all){
                val title=m.identity().key
                dao.saveCheckpoint(dao.checkpoint("MOVIE",title)!!.copy(algorithm=ProgressiveIdentityIndex.ALGORITHM-1))
                dao.putMembers(dao.members("MOVIE",title).map{it.copy(logicalId="canonical:before-"+(if(m===other)"different" else "same"))})
                dao.complete("MOVIE",title)
            }
            assertTrue(index.process(PendingIdentity("MOVIE",open.identity().key,2,1L),ids))
            assertEquals(listOf(subtitled.identity().key to 2),dao.next(8).map{it.identityTitle to it.priority})
            assertTrue(index.process(dao.next(1).single(),ids))
            assertEquals("Each title once",0,dao.pendingCount())
            assertEquals(listOf("subtitled"),index.candidatesFor(open,ids).map{it.media.id})
        }finally{db.close();md.close()}
    }
    @Test fun aLinkedTrailerMovesAlongOnce(){
        val prefs=profilePrefs(context,"extras_local",ProfileContext.LOCAL);val trailers=TrailerLocalPreferences(context,ProfileContext.LOCAL)
        try{
            prefs.edit().putString("test-old","content://example/trailer").commit()
            trailers.adopt("test-new",listOf("test-none","test-old"))
            assertEquals("content://example/trailer",trailers.read("test-new").toString());assertFalse(prefs.contains("test-old"))
            prefs.edit().putString("test-old","content://example/another").commit()
            trailers.adopt("test-new",listOf("test-old"))
            assertEquals("The own choice stays","content://example/trailer",trailers.read("test-new").toString())
        }finally{prefs.edit().remove("test-old").remove("test-new").commit()}
    }
    @Test fun queueBoundAndOversizedBucketsFailClosed()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        try{
            val q=db.identityIndex()
            q.putPending((0..600).map{PendingIdentity("MOVIE","title"+it,if(it==0)2 else 1,it.toLong())})
            q.trimQueue();assertEquals(512,q.pendingCount());assertEquals("title0",q.next(1).single().identityTitle)
            val a=Media("a","source","Same (2026)",MediaKind.MOVIE,"https://example.test/stream")
            db.catalog().insert((0..256).map{crypto.row(a.copy(id="id-"+it),"gen")})
            db.catalog().activate(ActiveCatalog("source","MOVIE","gen"))
            val index=ProgressiveIdentityIndex(db,md,crypto)
            assertTrue(index.process(PendingIdentity("MOVIE","same",2,1L),listOf("source")))
            assertTrue(q.checkpoint("MOVIE","same")!!.oversized)
            assertTrue(index.validatedMembers("MOVIE","same",listOf("source")).isEmpty())
        }finally{db.close();md.close()}
    }
    @Test fun refreshRebindsOnlyUnchangedPublicationBuckets()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        try{
            val d=db.catalog();val identity=db.identityIndex()
            val keep=Media("a","one","Keep (2025)",MediaKind.MOVIE,logo="https://example.test/a")
            val change=keep.copy(id="b",title="Change (2025)")
            val removed=keep.copy(id="c",title="Removed (2025)")
            d.insert(listOf(keep,change,removed).map{crypto.row(it,"old")})
            d.activate(ActiveCatalog("one","MOVIE","old"))
            val before=identity.activeStamp()
            for(m in listOf(keep,change,removed))identity.publish(LogicalPublication("MOVIE",m.identity().key,"proof","lease",before,"scope"))
            d.insert(listOf(keep,change.copy(logo="https://example.test/b")).map{crypto.row(it,"new")})
            identity.invalidateChangedPublications("one","MOVIE","old","new")
            d.activate(ActiveCatalog("one","MOVIE","new"))
            identity.rebindUnchangedPublications(before,identity.activeStamp())
            assertEquals(identity.activeStamp(),identity.publication("MOVIE",keep.identity().key)?.catalogStamp)
            assertNull(identity.publication("MOVIE",change.identity().key))
            assertNull(identity.publication("MOVIE",removed.identity().key))
        }finally{db.close()}
    }
}
