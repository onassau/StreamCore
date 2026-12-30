package nl.streamcore

import android.content.ComponentName
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import javax.crypto.spec.SecretKeySpec

/** Sender and receiver with separate databases and keys; all data is synthetic. */
@RunWith(AndroidJUnit4::class)
class BundleKnowledgeDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val session=ByteArray(32){7}
    private val pinned=ExtensionChoice(ComponentName("fixture","fixture.Service"),"pin","fixture")
    private val nodes=mutableListOf<Node>()
    private inner class Node(seed:Int,var url:String,val choice:ExtensionChoice?=null,val source:String="source-$seed"){
        val files=listOf("bk-cat-","bk-md-").map{it+UUID.randomUUID()+".db"}
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+seed).toByte()},"AES"))
        lateinit var db:CatalogDb;lateinit var md:MetadataCacheDb;lateinit var cache:MetadataCache;lateinit var knowledge:BundleKnowledge
        init{open();nodes+=this}
        fun open(){
            db=Room.databaseBuilder(context,CatalogDb::class.java,files[0]).build();md=Room.databaseBuilder(context,MetadataCacheDb::class.java,files[1]).build()
            cache=MetadataCache(md,crypto,db)
            knowledge=BundleKnowledge(db,md,crypto,{listOf(Source(source,"Fixture",url,user="user-secret",password="pass-secret"))},{"nl-NL"},{choice})
        }
        fun restart(){db.close();md.close();open()}
        fun film(id:String,title:String)=Media(id,source,title,MediaKind.MOVIE,url="https://stream.invalid/secret/$id")
        suspend fun catalog(vararg films:Media,generation:String="g1"){
            db.catalog().insert(films.map{crypto.row(it,generation)});db.catalog().activate(ActiveCatalog(source,"MOVIE",generation))
        }
        suspend fun match(m:Media,origin:String,id:String="id-1",language:String="nl-NL",year:Int=2014){
            val record=MetadataRecord("fixture",id,"Voorbeeldfilm","MOVIE",year,"",null,null);val l=MetadataFilterIdentity.from(m)
            assertTrue(cache.save(l.key(language),record,identity=l,language=language,match=RememberedMetadataMatch.from(pinned,record,year,origin)))
        }
        suspend fun stored(m:Media,language:String="nl-NL")=cache.match(MetadataFilterIdentity.from(m).key(language))
        suspend fun export(m:Media)=knowledge.export("MOVIE",source,m.id,session)
    }
    @After fun close(){nodes.forEach{runCatching{it.db.close();it.md.close()};it.files.forEach(context::deleteDatabase)}}
    private val titles=listOf("NL | Voorbeeldfilm (2014)","EN | Voorbeeldfilm (2014)","MULTI | Voorbeeldfilm [2014]")
    private suspend fun sender(url:String="https://provider-a.invalid"):Pair<Node,List<Media>>{
        val n=Node(1,url,pinned);val films=titles.mapIndexed{i,t->n.film("s$i",t)};n.catalog(*films.toTypedArray());n.match(films[0],"MANUAL");n.match(films[1],"DERIVED");n.match(films[2],"AUTO_TITLE",language="en-US");return n to films
    }
    private suspend fun receiver(url:String="https://provider-a.invalid:8080/other"):Pair<Node,List<Media>>{
        val n=Node(50,url);val films=titles.mapIndexed{i,t->n.film("r$i",t)};n.catalog(*films.toTypedArray());return n to films
    }

    /** Only which title: no identity from the metadata, and the version that was chosen first. */
    @Test fun wishForAnotherDeviceFindsTheSameTitleAndNoMetadata()=runBlocking{
        val (a,films)=sender();val (b,own)=receiver()
        val entries=a.knowledge.exportAway("MOVIE",a.source,films[1].id,AwayWire.WISH,session)
        assertEquals(setOf(AwayWire.NAMESPACE to AwayWire.WISH),entries.map{it.namespace to it.externalId}.toSet());assertEquals(3,entries.size)
        assertEquals("The answer names one title",1,a.knowledge.exportAway("MOVIE",a.source,films[1].id,AwayWire.REPORT,session).size)
        assertEquals(entries.map{it.providerToken}.toSet(),b.knowledge.commonProviders(entries.map{it.providerToken}.toSet(),session))
        assertEquals(entries.map{it.itemToken}.toSet(),b.knowledge.overlap(entries.map{it.providerToken to it.itemToken}.toSet(),session))
        assertEquals(own[1].id,b.knowledge.locateAway(entries,session).first().id);assertTrue(own.all{b.stored(it)==null})
        val (c,_)=receiver("https://provider-b.invalid");assertTrue(c.knowledge.commonProviders(entries.map{it.providerToken}.toSet(),session).isEmpty())
    }

    /** The film goes on the same way, but an earlier StreamCore, which only knows the other keys, finds nothing of it. */
    @Test fun aFilmForAnotherDeviceSpeaksItsOwnLanguage()=runBlocking{
        val (a,films)=sender();val (b,own)=receiver()
        val entries=a.knowledge.exportAway("MOVIE",a.source,films[1].id,WatchOnWire.ASK,session,WatchOnWire.NAMESPACE,true)
        assertEquals(setOf(WatchOnWire.NAMESPACE to WatchOnWire.ASK),entries.map{it.namespace to it.externalId}.toSet());assertEquals(3,entries.size)
        assertEquals(own[1].id,b.knowledge.locateAway(entries,session).first().id);assertTrue(own.all{b.stored(it)==null})
        assertEquals(entries.map{it.providerToken}.toSet(),b.knowledge.commonProviders(entries.map{it.providerToken}.toSet(),session))
        val before=setOf(session,AwayWire.key(session)).map{ProviderIntersection.providerToken("https://provider-a.invalid",it)}
        assertTrue(entries.none{it.providerToken in before});assertFalse(entries.joinToString{it.encode()}.contains("Voorbeeld"))
    }
    @Test fun wholeBundleAppliesWithoutCompanionSurvivesRestartAndIsIdempotent()=runBlocking{
        val (a,films)=sender();val (b,own)=receiver()
        val entries=a.export(films[1]) // the menu may be opened on another variant than the confirmed one
        assertEquals(3,entries.size);assertEquals(1,entries.count{it.basis==KnowledgeEntry.CONFIRMED})
        assertEquals(entries.map{it.itemToken}.toSet(),b.knowledge.overlap(entries.map{it.providerToken to it.itemToken}.toSet(),session))
        assertEquals(PeerApplied(3,0,0,0,0),b.knowledge.apply(entries,session))
        b.restart()
        assertEquals("PEER",b.stored(own[0])!!.origin);assertEquals("PEER_RELATED",b.stored(own[1])!!.origin)
        assertEquals("id-1",b.stored(own[2])!!.externalId)
        assertEquals(PeerApplied(0,3,0,0,0),b.knowledge.apply(entries,session))
        // Received knowledge is never local manual evidence and is not forwarded as such.
        assertTrue(b.export(own[0]).isNotEmpty());assertTrue(b.export(own[0]).none{it.basis==KnowledgeEntry.CONFIRMED})
        val audit=b.md.knowledge().audits(20);assertEquals(3,audit.single{it.outcome=="APPLIED"}.amount);assertFalse(audit.toString().contains("Voorbeeld"))
        val members=ProgressiveIdentityIndex(b.db,b.md,b.crypto,{null}).candidatesFor(own[0],listOf(b.source))
        assertTrue(members.toString(),members.filter{it.confidence==LocalVersionConfidence.CONFIRMED}.map{it.media.id}.toSet().size>=2)
    }
    @Test fun exportContainsNoTitleLocatorCredentialOrProfile()=runBlocking{
        val (a,films)=sender();val raw=a.export(films[0]).joinToString{it.encode()}
        for(secret in listOf("secret","invalid","oorbeeld","source-","s0"))assertFalse(secret,raw.contains(secret,true))
        assertNotEquals(raw,a.knowledge.export("MOVIE",a.source,films[0].id,ByteArray(32){8}).joinToString{it.encode()})
    }
    @Test fun everyMatchIsSharedButOnlyAManualOneAsConfirmation()=runBlocking{
        val n=Node(1,"https://provider-a.invalid",pinned);val films=titles.mapIndexed{i,t->n.film("s$i",t)};n.catalog(*films.toTypedArray())
        assertEquals(BundleEvidenceState.NO_METADATA,n.knowledge.evidence("MOVIE",n.source,"s0").state)
        for(origin in listOf("AUTO_TITLE","AUTO_VISUAL","DERIVED")){n.match(films[0],origin);assertEquals(origin,setOf(KnowledgeEntry.RELATED),n.export(films[0]).map{it.basis}.toSet())}
        n.match(films[1],"MANUAL",language="en-US")
        assertEquals(BundleEvidenceState.READY,n.knowledge.evidence("MOVIE",n.source,"s1").state)
        n.restart();assertEquals(BundleEvidenceState.READY,n.knowledge.evidence("MOVIE",n.source,"s1").state)
        assertEquals("id-1",n.export(films[1]).first{it.basis==KnowledgeEntry.CONFIRMED}.externalId)
    }
    @Test fun otherProviderNoOverlapAndRemovedItemsChangeNothing()=runBlocking{
        val (a,films)=sender();val entries=a.export(films[0]);val tokens=entries.map{it.providerToken}.toSet()
        val (other,_)=receiver("https://provider-b.invalid")
        assertTrue(other.knowledge.commonProviders(tokens,session).isEmpty());assertEquals(PeerApplied(0,0,0,0,3),other.knowledge.apply(entries,session))
        val (b,own)=receiver();assertEquals(tokens,b.knowledge.commonProviders(tokens,session))
        b.catalog(b.film("x","Iets anders (2014)"),generation="g2")
        assertTrue(b.knowledge.overlap(entries.map{it.providerToken to it.itemToken}.toSet(),session).isEmpty())
        assertEquals(PeerApplied(0,0,0,0,3),b.knowledge.apply(entries,session));assertNull(b.stored(own[0]));assertEquals(0,b.md.cache().matchCount())
        // A token from another session has no meaning here.
        assertEquals(3,receiver().first.knowledge.apply(entries,ByteArray(32){9}).unavailable)
    }
    @Test fun confirmationIsFoundFromTheWholeBundleButUncertainMembersStayOut()=runBlocking{
        val n=Node(1,"https://provider-a.invalid",pinned);val films=titles.mapIndexed{i,t->n.film("s$i",t)}
        val unknown=n.film("u","Voorbeeldfilm");val sequel=n.film("q","Voorbeeldfilm 2 (2014)");n.catalog(*films.toTypedArray(),unknown,sequel);n.match(films[0],"MANUAL")
        for(opened in films)assertEquals(listOf("CONFIRMED"),n.export(opened).map{it.basis})
        assertTrue(n.export(sequel).isEmpty())
        // Two different choices in one bundle: the opened item is what the user shares.
        n.match(films[1],"MANUAL","id-2")
        assertEquals(setOf("id-2"),n.export(films[1]).map{it.externalId}.toSet());assertEquals(setOf("id-1"),n.export(films[0]).map{it.externalId}.toSet())
    }
    @Test fun sameTitleFromAnotherYearIsNeverIncluded()=runBlocking{
        val a=Node(1,"https://provider-a.invalid",pinned);val film=a.film("new","Voorbeeldfilm (2014)");val old=a.film("old","Voorbeeldfilm (1972)")
        a.catalog(film,old);a.match(film,"MANUAL");assertEquals(1,a.export(film).size);assertTrue(a.export(old).isEmpty())
        val b=Node(50,"https://provider-a.invalid");val mine=b.film("new","Voorbeeldfilm (2014)");val b72=b.film("old","Voorbeeldfilm (1972)");b.catalog(mine,b72)
        assertEquals(1,b.knowledge.apply(a.export(film),session).applied);assertNull(b.stored(b72))
    }
    @Test fun localConfirmationAndRejectionAreProtectedAndReviewIsDurable()=runBlocking{
        val (a,films)=sender();val entries=a.export(films[0]).filter{it.basis==KnowledgeEntry.CONFIRMED};val (b,own)=receiver()
        b.match(own[0],"MANUAL","mine")
        assertEquals(1,b.knowledge.apply(entries,session).conflict);assertEquals("mine",b.stored(own[0])!!.externalId)
        val key=b.knowledge.itemKey(MetadataFilterIdentity.from(own[0]))
        val pending=b.knowledge.conflict(b.md.knowledge().watchConflicts(listOf(key)).first().single())!!
        b.knowledge.keepLocal(pending);b.restart()
        assertTrue(b.md.knowledge().watchConflicts(listOf(key)).first().isEmpty())
        assertEquals(1,b.knowledge.apply(entries,session).rejected);assertEquals("mine",b.stored(own[0])!!.externalId)
        // Choosing the received identity is a new explicit local decision.
        assertTrue(b.knowledge.useReceived(pending));assertEquals("MANUAL",b.stored(own[0])!!.origin);assertEquals("id-1",b.stored(own[0])!!.externalId)
        assertEquals(BundleEvidenceState.READY,b.knowledge.evidence("MOVIE",b.source,own[0].id).state)
    }
    @Test fun equalManualIsNotDowngradedAndAutomaticMatchIsUpgraded()=runBlocking{
        val (a,films)=sender();val entries=a.export(films[0]);val (b,own)=receiver()
        b.match(own[0],"MANUAL");b.match(own[1],"AUTO_TITLE")
        val r=b.knowledge.apply(entries,session);assertEquals(0,r.conflict);assertEquals("MANUAL",b.stored(own[0])!!.origin);assertEquals("AUTO_TITLE",b.stored(own[1])!!.origin)
        val (c,mine)=receiver();c.match(mine[0],"AUTO_TITLE");c.knowledge.apply(entries,session);assertEquals("PEER",c.stored(mine[0])!!.origin)
    }
    @Test fun backgroundMatchingCannotUndoReceivedKnowledge()=runBlocking{
        val (a,films)=sender();val (b,own)=receiver();b.knowledge.apply(a.export(films[0]),session)
        val index=ProgressiveIdentityIndex(b.db,b.md,b.crypto,{null})
        val title=b.db.catalog().playableRow(b.source,"MOVIE",own[0].id)!!.identityTitle
        repeat(2){index.process(PendingIdentity("MOVIE",title,1,1L),listOf(b.source))}
        val l=MetadataFilterIdentity.from(own[0]);val wrong=MetadataRecord("fixture","wrong","Voorbeeldfilm","MOVIE",2014,"",null,null)
        assertFalse(b.cache.save(l.key("nl-NL"),wrong,identity=l,language="nl-NL",match=RememberedMetadataMatch.from(pinned,wrong,2014,"AUTO_TITLE"),expectedMatch=null,requireUnchanged=true))
        assertEquals("PEER",b.stored(own[0])!!.origin);assertEquals("id-1",b.stored(own[0])!!.externalId)
    }
    @Test fun chooserConfirmationNeedsProofAndNeverErasesAnEarlierOne()=runBlocking{
        val n=Node(1,"https://provider-a.invalid",pinned);val m=n.film("s0",titles[0]);n.catalog(m)
        val record=MetadataRecord("fixture","id-1","Voorbeeldfilm","MOVIE",2014,"",null,null);val other=record.copy(externalId="id-2")
        suspend fun save(r:MetadataRecord,c:ExtensionChoice?=pinned,proof:Boolean)=saveChooserResult(context,n.cache,m,"nl-NL",r,c){_,_->proof}
        assertEquals(ChooserSave.DESCRIPTION_ONLY,save(record,proof=false));assertNull(n.stored(m))
        // A chosen description without proof is shown on this device, so it can be shared, but not as a confirmation.
        assertEquals(listOf(KnowledgeEntry.RELATED),n.export(m).map{it.basis})
        assertEquals(ChooserSave.CONFIRMED,save(record,proof=true));assertEquals("MANUAL",n.stored(m)!!.origin)
        assertEquals(ChooserSave.DESCRIPTION_ONLY,save(record,null,false));assertEquals("MANUAL",n.stored(m)!!.origin)
        assertEquals(ChooserSave.KEPT,save(other,null,false));assertEquals("id-1",n.stored(m)!!.externalId)
        n.restart();assertEquals(BundleEvidenceState.READY,n.knowledge.evidence("MOVIE",n.source,"s0").state)
        assertEquals(ChooserSave.CONFIRMED,save(other,proof=true));assertEquals("id-2",n.stored(m)!!.externalId)
    }
    @Test fun knowledgeTablesMigrateWithoutLosingMatches()=runBlocking{
        val name="bk-migrate-"+UUID.randomUUID()+".db"
        try{
            context.openOrCreateDatabase(name,0,null).use{sql->
                sql.execSQL("CREATE TABLE metadata_cache (`key` TEXT NOT NULL PRIMARY KEY, expiresAt INTEGER NOT NULL, savedAt INTEGER NOT NULL, sealed BLOB NOT NULL)")
                sql.execSQL("CREATE TABLE metadata_match (`key` TEXT NOT NULL PRIMARY KEY, savedAt INTEGER NOT NULL, sealed BLOB NOT NULL)")
                Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build().also{fresh->
                    fresh.openHelper.writableDatabase.query("SELECT sql FROM sqlite_master WHERE tbl_name='metadata_check' AND sql IS NOT NULL").use{c->while(c.moveToNext())sql.execSQL(c.getString(0))}
                    fresh.openHelper.writableDatabase.query("SELECT sql FROM sqlite_master WHERE tbl_name='metadata_cache' AND type='index' AND sql IS NOT NULL").use{c->while(c.moveToNext())sql.execSQL(c.getString(0))}
                    fresh.close()
                }
                sql.execSQL("INSERT INTO metadata_match VALUES('kept',1,x'0102')");sql.version=3
            }
            val md=Room.databaseBuilder(context,MetadataCacheDb::class.java,name).addMigrations(MetadataCacheDb.MIGRATION_3_4,MetadataCacheDb.MIGRATION_4_5,MetadataCacheDb.MIGRATION_5_6,MetadataCacheDb.MIGRATION_6_7,MetadataCacheDb.MIGRATION_7_8,MetadataCacheDb.MIGRATION_8_9,MetadataCacheDb.MIGRATION_9_10).build()
            try{assertEquals(1,md.cache().matchCount());assertEquals(listOf("kept"),md.links().unlinked());md.knowledge().putRequest(KnowledgeRequestRow("r","MOVIE","s","i",1,1,"PLANNED"));assertEquals("r",md.knowledge().unsubmitted().single().ref)}finally{md.close()}
        }finally{context.deleteDatabase(name)}
    }
    /** The reported case: the provider lists the film without a year, several times, and the match is automatic. */
    @Test fun filmWithoutYearAndWithEqualListingsArrivesCompletely()=runBlocking{
        val a=Node(1,"https://provider-a.invalid",pinned);val film=a.film("s0","Voorbeeldfilm");val copy=a.film("s1","Voorbeeldfilm");a.catalog(film,copy)
        assertNull(a.db.catalog().playableRow(a.source,"MOVIE","s0")!!.releaseYear)
        val record=MetadataRecord("fixture","id-1","Voorbeeldfilm","MOVIE",2014,"Beschrijving",7.0,5,"AAAA");val l=MetadataFilterIdentity.from(film)
        assertTrue(a.cache.save(l.key("nl-NL"),record,identity=l,language="nl-NL",match=RememberedMetadataMatch.from(pinned,record,null,"AUTO_TITLE")))
        val entries=a.export(film);assertEquals(1,entries.size);val content=KnowledgeContent.decode(a.knowledge.content("MOVIE",a.source,"s0")!!.encode()!!)
        val b=Node(50,"https://provider-a.invalid");val mine=b.film("r0","Voorbeeldfilm");val second=b.film("r1","Voorbeeldfilm");b.catalog(mine,second)
        b.match(mine,"AUTO_TITLE","wrong") // an automatic match on the receiver gives way to the push
        assertEquals(1,b.knowledge.overlap(entries.map{it.providerToken to it.itemToken}.toSet(),session).size)
        assertEquals(PeerApplied(1,0,0,0,0),b.knowledge.apply(entries,session,true,content))
        for(m in listOf(mine,second)){
            assertEquals("id-1",b.stored(m)!!.externalId);assertEquals("PEER_RELATED",b.stored(m)!!.origin)
            assertEquals("Beschrijving",b.cache.readState(MetadataFilterIdentity.from(m).key("nl-NL"))!!.record.overview)
        }
    }
    @Test fun automaticBatchesCoverOldAndNewMatchesOnceAndKeepDifferentOnes()=runBlocking{
        val a=Node(1,"https://provider-a.invalid",pinned);val films=List(70){a.film("s$it","Film nummer $it (2014)")};a.catalog(*films.toTypedArray())
        films.forEachIndexed{i,m->a.match(m,"AUTO_TITLE","id-$i")}
        val dao=a.md.knowledge();assertEquals(70,dao.watchChangeCount().first())
        dao.removeChanges("MOVIE",a.source,films.map{it.id});KnowledgeAutoSync.collect(a.md,a.db,listOf(a.source));assertEquals(70,dao.watchChangeCount().first())
        val one=KnowledgeAutoSync.plan(dao,2,1)!!;val two=KnowledgeAutoSync.plan(dao,2,2)!!;assertNull(KnowledgeAutoSync.plan(dao,2,3))
        assertEquals(64,KnowledgeBatch.ids(one.id)!!.size);assertEquals(6,KnowledgeBatch.ids(two.id)!!.size);assertEquals(0,dao.watchChangeCount().first())
        val entries=a.knowledge.export(one.kind,one.source,one.id,session);assertEquals(64,entries.size)
        val b=Node(50,"https://provider-a.invalid",pinned);val own=List(70){b.film("r$it","Film nummer $it (2014)")};b.catalog(*own.toTypedArray());b.match(own[0],"AUTO_TITLE","different")
        assertEquals(PeerApplied(63,0,0,1,0),b.knowledge.apply(entries,session,push=false));assertEquals("different",b.stored(own[0])!!.externalId)
        assertEquals(1,b.md.knowledge().watchChangeCount().first()) // received matches are not sent back
        dao.putPeers(listOf(KnowledgePeerRow(one.ref,"0123456789abcdef","B","APPLIED",5)));KnowledgeAutoSync.plan(dao,2,6)
        assertNull(dao.request(one.ref));assertNotNull(dao.request(two.ref))
    }
    @Test fun batchReferenceIsBoundedAndNeverConfusedWithAnItem(){
        val ids=listOf("1","a\"b","x,y");assertEquals(ids,KnowledgeBatch.ids(KnowledgeBatch.id(ids)))
        for(raw in listOf("1","batch:","batch:[]","batch:x"))assertNull(raw,KnowledgeBatch.ids(raw))
        assertTrue(runCatching{KnowledgeBatch.id(List(BundleWire.MAX_ITEMS+1){"$it"})}.isFailure)
    }
    @Test fun contentIsBoundedAndRoundTrips(){
        val big="A".repeat(128*1024)
        val record=MetadataRecord("fixture","id-1","Film","MOVIE",2014,"Tekst",7.5,10,big,MetadataDetails(genres=listOf("Drama"),backdropBase64=big))
        val bytes=KnowledgeContent("nl-NL",record).encode()!!
        assertTrue(bytes.size<=BundleWire.MAX_CONTENT);assertEquals(record,KnowledgeContent.decode(bytes)!!.record)
        assertNull(KnowledgeContent.decode(ByteArray(BundleWire.MAX_CONTENT+1)));assertNull(KnowledgeContent.decode("{}".toByteArray()))
    }
    @Test fun withoutAddOnNothingIsOfferedAndNothingFails()=runBlocking{
        if(discoverKnowledgeCapabilities(context).isEmpty())assertEquals(KnowledgeDevices(KnowledgeAccess.ABSENT),KnowledgeSync.devices(context))
        assertEquals(SyncStart.UNAVAILABLE,KnowledgeSync.start(context,"MOVIE","missing","missing"))
        KnowledgeSync.resubmit(context)
    }
}
