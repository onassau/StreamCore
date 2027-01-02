package nl.streamcore

import androidx.room.Room
import androidx.room.withTransaction
import androidx.paging.PagingSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class CatalogIntegrationTest {
    private lateinit var db:CatalogDb
    private lateinit var dao:CatalogDao
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    @Before fun setup() {
        db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,CatalogDb::class.java).build()
        dao=db.catalog()
    }
    @After fun close(){db.close()}
    private fun media(i:Int):Media=Media("id-$i","demo","Movie "+i.toString().padStart(6,'0'),MediaKind.MOVIE,"https://example.test/movie/u/p/$i.mp4","Films")
    @Test fun watchedFilterIsPhysicalAndCombinesWithPagingAndGrouping()=runBlocking{
        val gen="watch-gen"
        dao.insert(listOf(crypto.row(media(1),gen),crypto.row(media(2),gen)))
        dao.activate(ActiveCatalog("demo","MOVIE",gen))
        val row=dao.playableRow("demo","MOVIE","id-1")!!
        val token=watchFilterToken(row)+","
        val ids=listOf("demo")
        assertEquals(1,dao.resultCount(ids,"MOVIE","","",false,watchMode=1,watchTokens=token).first())
        assertEquals(1,dao.resultCount(ids,"MOVIE","","",false,watchMode=2,watchTokens=token).first())
        val page=dao.page(ids,"MOVIE","","",false,watchMode=2,watchTokens=token)
            .load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,VisibleCatalog>
        assertEquals("id-2",page.data.single().id)
        assertEquals(1,dao.groupedCount(ids,"MOVIE","","",false,session=IdentityPublication.session.value,
            sourceScope=identitySourceScope(ids),watchMode=1,watchTokens=token).first())
        assertTrue(dao.detailEligible(ids,"MOVIE","","",false,title=media(1).identity().key,
            watchMode=2,watchTokens=token).isEmpty())
    }
    @Test fun tokenAndApprovedAliasSearchSharePhysicalCountPagingAndEligibility()=runBlocking {
        val gen="search-gen"
        val first=media(1).copy(title="Harry Potter and the Goblet of Fire (2005)")
        val other=media(2).copy(title="Harry Potter and the Chamber of Secrets (2002)")
        val untrusted=media(3).copy(title="Other Movie (2005)")
        dao.insert(listOf(first,other,untrusted).map{crypto.row(it,gen)})
        dao.activate(ActiveCatalog("demo","MOVIE",gen))
        val ids=listOf("demo")
        assertEquals(1,dao.resultCount(ids,"MOVIE","","goblet harry",false).first())
        assertEquals(0,dao.resultCount(ids,"MOVIE","","goblet secrets",false).first())
        val cacheDb=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,MetadataCacheDb::class.java).build()
        try{
            val cache=MetadataCache(cacheDb,crypto)
            val locator=MetadataFilterIdentity.from(first)
            val record=MetadataRecord("generic","work-1","Harry Potter en de Vuurbeker","MOVIE",2005,"",null,null)
            val remembered=RememberedMetadataMatch("test/component","test-fingerprint","generic","work-1",record.title,"MOVIE",2005,2005)
            cache.save(locator.key("nl-NL"),record,identity=locator,language="nl-NL",match=remembered)
            val unrelated=MetadataFilterIdentity.from(untrusted)
            cache.save(unrelated.key("nl-NL"),record,identity=unrelated,language="nl-NL")
            suspend fun keys(query:String)=searchAliasKeys(query,resolveSearchAliases(cache,ids.toSet(),"MOVIE"))
            val query="goblet vuurbeker"
            val aliases=keys(query)
            assertEquals(KeyList.of(locator.searchAliasToken(2005)),aliases)
            assertEquals(1,dao.resultCount(ids,"MOVIE","",query,false,searchAliasKeys=aliases).first())
            val page=dao.page(ids,"MOVIE","",query,false,searchAliasKeys=aliases)
                .load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,VisibleCatalog>
            assertEquals(first.id,page.data.single().id)
            assertEquals(1,dao.groupedCount(ids,"MOVIE","",query,false,session=IdentityPublication.session.value,
                sourceScope=identitySourceScope(ids),searchAliasKeys=aliases).first())
            assertEquals(listOf(PhysicalCatalogKey("demo",first.id)),dao.detailEligible(ids,"MOVIE","",query,false,
                title=first.identity().key,searchAliasKeys=aliases))
            assertEquals(0,dao.resultCount(ids,"MOVIE","",query,false,yearFrom=2002,yearTo=2002,searchAliasKeys=aliases).first())
            assertEquals(0,dao.resultCount(ids,"MOVIE","",query,true,searchAliasKeys=aliases).first())
            dao.setVisibility(VisibilityRule("demo","MOVIE","ITEM",first.id,true))
            assertEquals(0,dao.resultCount(ids,"MOVIE","",query,false,searchAliasKeys=aliases).first())
            dao.setVisibility(VisibilityRule("demo","MOVIE","ITEM",first.id,false))
            dao.insert(listOf(crypto.row(first.copy(title="Changed Movie (2005)"),"next")))
            dao.activate(ActiveCatalog("demo","MOVIE","next"))
            assertEquals(0,dao.resultCount(ids,"MOVIE","",query,false,searchAliasKeys=aliases).first())
            // The same title with another year of the provider is not what was matched.
            dao.insert(listOf(crypto.row(first.copy(providerYear=null),"year").copy(releaseYear=2006)))
            dao.activate(ActiveCatalog("demo","MOVIE","year"))
            assertEquals(0,dao.resultCount(ids,"MOVIE","",query,false,searchAliasKeys=keys(query)).first())
            // A match that is taken back takes its other title along.
            cache.remove(locator.key("nl-NL"),locator,"nl-NL")
            assertEquals(KeyList.NONE,keys(query))
        }finally{cacheDb.close()}
    }
    @Test fun portionActivationRetainsPreviousRowsAndFirstSeen()=runBlocking {
        dao.insert(listOf(crypto.row(media(1),"first")))
        dao.recordSeen("demo","first","MOVIE",10L)
        dao.activate(ActiveCatalog("demo","MOVIE","first"))
        dao.insert(listOf(crypto.row(media(2),"next")))
        assertEquals(listOf("id-1"),dao.activeIds("demo","MOVIE"))
        db.withTransaction {
            dao.retainActive("demo","next","MOVIE")
            dao.recordSeen("demo","next","MOVIE",20L)
            dao.activate(ActiveCatalog("demo","MOVIE","next"))
            dao.prune("demo","MOVIE","next")
        }
        assertEquals(setOf("id-1","id-2"),dao.activeIds("demo","MOVIE").toSet())
        val page=dao.page(listOf("demo"),"MOVIE","","",false)
            .load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,VisibleCatalog>
        assertEquals(10L,page.data.first{it.id=="id-1"}.firstSeen)
        assertEquals(20L,page.data.first{it.id=="id-2"}.firstSeen)
        assertEquals(media(1).url,crypto.media(page.data.first{it.id=="id-1"}).url)
        dao.insert(listOf(crypto.row(media(3),"cancelled")))
        dao.discard("demo","cancelled")
        assertEquals(setOf("id-1","id-2"),dao.activeIds("demo","MOVIE").toSet())
    }
    @Test fun movieEndpointEvidenceAcrossCommittedPortions()=runBlocking{
        val original=media(1)
        dao.insert(listOf(crypto.row(original,"first")))
        dao.recordSeen("demo","first","MOVIE",10L)
        dao.activate(ActiveCatalog("demo","MOVIE","first"))
        fun key(m:Media)=movieImportKey(m){crypto.identityToken(*it)}
        fun seeded(rows:List<VisibleCatalog>)=MovieImportIntegrity().apply{
            rows.forEach{seed(key(crypto.media(it)))}
        }
        val guard=seeded(dao.movieIntegrityPage("demo",null))
        val alias=original.copy(id="new-provider-id",title="Changed label")
        assertFalse(guard.isNew(key(alias)))
        val variant=original.copy(id="different-endpoint",url=original.url+"?edition=2")
        assertTrue(guard.isNew(key(variant)))
        guard.admitted(key(variant))
        db.withTransaction {
            dao.insert(listOf(crypto.row(variant,"second")))
            dao.retainActive("demo","second","MOVIE")
            dao.recordSeen("demo","second","MOVIE",20L)
            dao.activate(ActiveCatalog("demo","MOVIE","second"))
            dao.prune("demo","MOVIE","second")
        }
        val current=dao.movieIntegrityPage("demo",null)
        assertEquals(setOf(original.id,variant.id),current.map{it.id}.toSet())
        assertEquals(10L,current.first{it.id==original.id}.firstSeen)
        val reopened=seeded(current)
        assertFalse(reopened.isNew(key(alias.copy(id="yet-another-id"))))
        assertEquals(1,reopened.differentEndpoints)
        assertEquals(0,reopened.existingAliases)
    }
    @Test fun movieAuditReadsCommittedRowsWithoutModifyingCatalog()=runBlocking{
        val original=media(1)
        val alias=original.copy(id="legacy-alias",title="New label")
        val variant=original.copy(id="variant",url=original.url+"?edition=2")
        dao.insert(listOf(original,alias,variant).map{crypto.row(it,"committed")})
        dao.activate(ActiveCatalog("demo","MOVIE","committed"))
        dao.insert(listOf(crypto.row(original.copy(id="not-active"),"staged")))
        val index=MovieAuditIndex()
        val rows=dao.movieIntegrityPage("demo",null)
        rows.forEach{index.observe(movieImportKey(crypto.media(it)){crypto.identityToken(*it)},true)}
        assertEquals("committed",dao.auditMovieGeneration("demo"))
        assertEquals(3,index.scanned)
        assertEquals(1,index.exact)
        assertEquals(1,index.candidates)
        assertNull(dao.auditMovieRow("demo","not-active"))
        index.pairs.forEach{pair->
            assertNotNull(dao.auditMovieRow("demo",pair.firstId))
            assertNotNull(dao.auditMovieRow("demo",pair.secondId))
        }
        assertEquals(setOf(original.id,alias.id,variant.id),dao.activeIds("demo","MOVIE").toSet())
    }
    @Test fun hundredThousandRecordsRemainPagedAndPrivate()=runBlocking {
        val gen="large"
        for(start in 0 until 100000 step CatalogEngine.BATCH){
            val rows=(start until minOf(start+CatalogEngine.BATCH,100000)).map{crypto.row(media(it),gen)}
            db.withTransaction { dao.insert(rows) }
        }
        assertEquals(100000,dao.stagedCount("demo",gen,"MOVIE"))
        assertTrue(dao.counts().first().isEmpty())
        db.withTransaction { dao.activate(ActiveCatalog("demo","MOVIE",gen));dao.prune("demo","MOVIE",gen) }
        assertEquals(100000,dao.counts().first().single().count)
        val page=dao.page(listOf("demo"),"MOVIE","","",false).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertTrue(page is PagingSource.LoadResult.Page)
        val rows=(page as PagingSource.LoadResult.Page).data
        assertEquals(40,rows.size)
        assertFalse(String(rows.first().sealed,Charsets.ISO_8859_1).contains("example.test"))
        assertEquals(media(0),crypto.media(rows.first()))
        assertEquals(1,dao.resultCount(listOf("demo"),"MOVIE","","Movie 099999",false).first())
        assertEquals(1,dao.resultCount(listOf("demo"),"MOVIE","","099999 movie",false).first())
        val match=dao.page(listOf("demo"),"MOVIE","","movie-099999",false).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals("id-99999",(match as PagingSource.LoadResult.Page).data.single().id)
        // A pending index sweep must not hide physical pages, including after a category switch.
        for(kind in listOf(MediaKind.SERIES,MediaKind.TV)){
            dao.insert((0 until 80).map{crypto.row(media(it).copy(id=kind.name+"-"+it,kind=kind),gen)})
            dao.activate(ActiveCatalog("demo",kind.name,gen))
        }
        db.identityIndex().putPending(listOf(PendingIdentity("MOVIE","movie 000000",0,1L)))
        for(kind in listOf("MOVIE","SERIES","TV","MOVIE")){
            val physical=dao.physicalPage(listOf("demo"),kind,"","",false,"ADDED_NEW")
                .load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,VisibleCatalog>
            assertEquals(40,physical.data.size)
            assertTrue(physical.data.all{it.kind==kind})
            val start=System.nanoTime()
            val source=CatalogWindowPagingSource(db,false,false){offset,limit->
                db.readPhysicalWindow(CatalogBrowseScope(listOf("demo"),MediaKind.valueOf(kind),BrowseChoice(sort=BrowseSort.ADDED_NEW),"",null,Long.MAX_VALUE,null),null,null,offset,limit).map(crypto::media)
            }
            val fast=source.load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,Media>
            assertEquals(physical.data.map{it.id},fast.data.map{it.id})
            assertEquals(40,fast.nextKey)
            val append=source.load(PagingSource.LoadParams.Append(40,40,false)) as PagingSource.LoadResult.Page<Int,Media>
            assertEquals(40,append.data.size)
            assertTrue(fast.data.map{it.id}.intersect(append.data.map{it.id}.toSet()).isEmpty())
            println("Count-free $kind first and next page: "+(System.nanoTime()-start)/1_000_000+" ms")
            source.invalidate()
        }
        val firstBucket=db.identityIndex().categoryBuckets(listOf("demo"),"MOVIE","",8,true)
        val nextBucket=db.identityIndex().categoryBuckets(listOf("demo"),"MOVIE",firstBucket.last().identityTitle,8,true)
        assertEquals(8,firstBucket.size);assertEquals(8,nextBucket.size)
        assertTrue(nextBucket.first().identityTitle>firstBucket.last().identityTitle)
        db.identityIndex().complete("MOVIE","movie 000000")
        // Exercise the new relation index against the existing 100k fixture, not a second bulk import.
        val md=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,MetadataCacheDb::class.java).build()
        try{
            val a=media(100001).copy(title="NL | Shared film (2026)")
            val b=media(100002).copy(title="MULTI | Shared film (2026)")
            dao.insert(listOf(a,b).map{crypto.row(it,gen)})
            fun pragma(sql:String):Long=db.openHelper.readableDatabase.query(sql).use{c->check(c.moveToFirst());c.getLong(0)}
            val startPages=pragma("PRAGMA page_count")
            val start=System.nanoTime()
            val index=ProgressiveIdentityIndex(db,md,crypto)
            for(i in 0 until 64){
                val key=media(i).identity().key
                assertTrue(index.process(PendingIdentity("MOVIE",key,1,i.toLong()),listOf("demo")))
            }
            assertTrue(index.process(PendingIdentity("MOVIE","sharedfilm",2,100L),listOf("demo")))
            assertEquals(2,index.validatedMembers("MOVIE","sharedfilm",listOf("demo")).size)
            assertEquals(65,db.identityIndex().bucketCount())
            assertEquals(2,db.identityIndex().memberCount())
            assertEquals(100002,dao.resultCount(listOf("demo"),"MOVIE","","",false).first())
            val pmiiElapsed=System.nanoTime()-start
            val bytes=(pragma("PRAGMA page_count")-startPages).coerceAtLeast(0)*pragma("PRAGMA page_size")
            val groupedAt=System.nanoTime()
            val session=IdentityPublication.session.value;val scope=identitySourceScope(listOf("demo"))
            assertEquals(100001,dao.groupedCount(listOf("demo"),"MOVIE","","",false,session=session,sourceScope=scope).first())
            val grouped=dao.groupedPage(listOf("demo"),"MOVIE","","Shared film",false,session=session,sourceScope=scope)
                .load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,GroupedCatalogRow>
            assertEquals(2,grouped.data.single().variantCount)
            println("Grouped count and search on 100002 rows: "+(System.nanoTime()-groupedAt)/1_000_000+" ms")

            // Same already-seeded catalog, same query, bounded initial load, no extra import.
            // These are DAO/decode/projection timings, not rendered UI, network or end-to-end startup.
            val cutoff=android.os.SystemClock.elapsedRealtimeNanos()
            val sourceIds=listOf("demo")
            val modes=listOf("LIVE_SQL","LIVE_UI","DEFERRED")
            val samples=mutableMapOf<String,MutableList<Long>>()
            suspend fun measure(mode:String,search:String,expectedPhysical:Int,expectedLogical:Int):Long{
                val started=System.nanoTime()
                if(mode=="LIVE_UI"){
                    assertEquals(expectedPhysical,dao.resultCount(sourceIds,"MOVIE","",search,false).first())
                    val physical=dao.page(sourceIds,"MOVIE","",search,false)
                        .load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,VisibleCatalog>
                    val loaded=physical.data.map{crypto.media(it)}
                    val links=db.identityIndex().publishedMembers("MOVIE",sourceIds,loaded.map{it.id}.distinct(),session,scope).first()
                    val projected=projectLoaded(loaded,links)
                    assertEquals(projected.size,projected.map{it.media.catalogKey()}.distinct().size)
                    assertEquals(loaded.size,projected.sumOf{it.media.variantCount})
                    if(expectedPhysical<=40)assertEquals(expectedLogical,projected.size)
                }else{
                    val at=if(mode=="DEFERRED")cutoff else Long.MAX_VALUE
                    assertEquals(expectedLogical,dao.groupedCount(sourceIds,"MOVIE","",search,false,session=session,sourceScope=scope,cutoff=at).first())
                    val page=dao.groupedPage(sourceIds,"MOVIE","",search,false,session=session,sourceScope=scope,cutoff=at)
                        .load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,GroupedCatalogRow>
                    assertEquals(minOf(40,expectedLogical),page.data.size)
                    assertEquals(page.data.size,page.data.map{it.presentationKey}.distinct().size)
                    page.data.forEach{crypto.media(it.row)}
                    if(expectedPhysical==2)assertEquals(2,page.data.single().variantCount)
                }
                return System.nanoTime()-started
            }
            // Warm-up once, then rotate order to reduce systematic first/last bias.
            for(mode in modes)measure(mode,"",100002,100001)
            for(round in 0 until 5){
                for(offset in modes.indices){
                    val mode=modes[(round+offset)%modes.size]
                    val elapsed=measure(mode,"",100002,100001)
                    samples.getOrPut(mode){mutableListOf()}.add(elapsed)
                    measure(mode,"Shared film",2,1)
                }
            }
            for(mode in modes){
                val values=samples.getValue(mode).sorted()
                println("SC_ACCEPTANCE mode=$mode rows=100002 operation=count_initial_page samples_ns=${values.joinToString(",")} median_ns=${values[values.size/2]} max_ns=${values.last()}")
            }
            println("PMII 65 buckets in 100002-row catalog: "+pmiiElapsed/1_000_000+" ms; allocated page delta "+bytes+" bytes")
            assertTrue("Unexpected index allocation: "+bytes,bytes<4L*1024*1024)
        }finally{md.close()}
    }
    @Test fun movieArtworkAlternativesRemainEncryptedAndBackwardCompatible()=runBlocking {
        val original=media(1).copy(logo="https://images.example.test/main.jpg",artworkAlternatives=listOf("https://images.example.test/second.jpg?token=synthetic","https://images.example.test/third.jpg"))
        dao.insert(listOf(crypto.row(original,"a"),crypto.row(media(2),"a")))
        dao.activate(ActiveCatalog("demo","MOVIE","a"))
        val page=dao.page(listOf("demo"),"MOVIE","","",false).load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page
        val rows=page.data.associateBy{it.id}
        assertEquals(original,crypto.media(rows.getValue(original.id)))
        assertFalse(String(rows.getValue(original.id).sealed,Charsets.ISO_8859_1).contains("synthetic"))
        assertTrue(crypto.media(rows.getValue("id-2")).artworkAlternatives.isEmpty())
    }
    @Test fun detailCandidatesOnlyUseActiveEnabledRequestedSourcesAndExactTitle()=runBlocking {
        val same=media(1).copy(title="EN │ Example (2026)")
        val other=same.copy(id="other",source="second",title="NL | Example [2026]")
        dao.insert(listOf(crypto.row(same,"active"),crypto.row(other,"active"),crypto.row(same.copy(id="staged"),"pending"),
            crypto.row(same.copy(id="similar",title="Example 2"),"active")))
        dao.activate(ActiveCatalog("demo","MOVIE","active"))
        dao.activate(ActiveCatalog("second","MOVIE","active"))
        assertEquals(listOf("id-1"),dao.detailCandidates(listOf("demo"),"MOVIE",SearchNormalizer.normalize("Example")).map{it.id})
        assertEquals(setOf("id-1","other"),dao.detailCandidates(listOf("demo","second"),"MOVIE",SearchNormalizer.normalize("Example")).map{it.id}.toSet())
        assertTrue(dao.detailCandidates(listOf("demo"),"SERIES",SearchNormalizer.normalize("Example")).isEmpty())
    }
    @Test fun explicitYearAndNormalizedIdentityPersistWithoutChangingRawTitle()=runBlocking{
        val m=media(1).copy(title="EN ｜ New Film 4K",providerYear=2026)
        dao.insert(listOf(crypto.row(m,"a")))
        dao.activate(ActiveCatalog("demo","MOVIE","a"))
        val row=dao.detailCandidates(listOf("demo"),"MOVIE","newfilm").single()
        assertEquals(m.title,row.title)
        assertEquals(2026,row.releaseYear)
        assertNull(row.releaseDate)
        assertEquals(2026,crypto.media(row).providerYear)
        assertEquals(1,dao.resultCount(listOf("demo"),"MOVIE","","New Film",false,yearFrom=2026,yearTo=2026).first())
    }
    @Test fun metadataFilterIsAppliedBeforePagingAndCountAcrossSources()=runBlocking{
        val rows=(0 until 1050).map{media(it)}
        val other=rows.first().copy(source="other",title="Other, title")
        dao.insert(rows.map{crypto.row(it,"a")}+crypto.row(other,"a"))
        dao.activate(ActiveCatalog("demo","MOVIE","a"))
        dao.activate(ActiveCatalog("other","MOVIE","a"))
        val selected=KeyList.of(rows.drop(50).map{MetadataFilterIdentity.from(it).token()})
        assertEquals(1000,dao.resultCount(listOf("demo","other"),"MOVIE","", "",false,metadataKeys=selected).first())
        val page=dao.page(listOf("demo","other"),"MOVIE","","",false,metadataKeys=selected)
            .load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page
        assertEquals(40,page.data.size)
        assertEquals("id-50",page.data.first().id)
        assertEquals(0,dao.resultCount(listOf("demo"),"MOVIE","","",false,metadataKeys=KeyList.NONE).first())
        assertEquals(1050,dao.resultCount(listOf("demo"),"MOVIE","","",false).first())
        assertEquals(1,dao.resultCount(listOf("other"),"MOVIE","","",false,
            metadataKeys=KeyList.of(MetadataFilterIdentity.from(other).token())).first())
        val changed=other.copy(title="Changed")
        dao.insert(listOf(crypto.row(changed,"b")))
        dao.activate(ActiveCatalog("other","MOVIE","b"))
        assertEquals(0,dao.resultCount(listOf("other"),"MOVIE","","",false,
            metadataKeys=KeyList.of(MetadataFilterIdentity.from(other).token())).first())
    }
    @Test fun failedGenerationDoesNotReplaceVisibleCatalog()=runBlocking {
        dao.insert(listOf(crypto.row(media(1),"old")))
        dao.activate(ActiveCatalog("demo","MOVIE","old"))
        dao.insert(listOf(crypto.row(media(2),"incomplete"),crypto.row(media(2),"incomplete")))
        assertEquals(1,dao.stagedCount("demo","incomplete","MOVIE"))
        dao.discard("demo","incomplete")
        assertEquals(1,dao.counts().first().single().count)
        assertEquals(0,dao.stagedCount("demo","incomplete","MOVIE"))
        val page=dao.page(listOf("demo"),"MOVIE","","",false).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals("id-1",(page as PagingSource.LoadResult.Page).data.single().id)
    }
    @Test fun sortingAndGroupCountsUseCommittedRows()=runBlocking {
        val rows=listOf(media(1).copy(title="Zulu",group="NL | Films"),media(2).copy(title="Alpha",group="NL | Films"),media(3).copy(title="Bravo",group="BE | Films"))
        dao.insert(rows.map{crypto.row(it,"active")})
        dao.activate(ActiveCatalog("demo","MOVIE","active"))
        dao.insert(listOf(crypto.row(media(4).copy(title="Staged",group="Hidden staging"),"pending")))
        val groups=dao.groupCounts(listOf("demo"),"MOVIE").first()
        assertEquals(listOf(GroupCount("BE | Films",1),GroupCount("NL | Films",2)),groups)
        val page=dao.page(listOf("demo"),"MOVIE","NL | Films","",false,"TITLE_DESC").load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals(listOf("Zulu","Alpha"),(page as PagingSource.LoadResult.Page).data.map{it.title})
        val asc=dao.page(listOf("demo"),"MOVIE","","",false).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals(listOf("Alpha","Bravo","Zulu"),(asc as PagingSource.LoadResult.Page).data.map{it.title})
        assertEquals(2,dao.resultCount(listOf("demo"),"MOVIE","NL | Films","",false).first())
    }
    @Test fun realMetadataSortingAndFirstSeenSurviveRefresh()=runBlocking {
        val unknown=media(1).copy(title="Unknown")
        val early=media(2).copy(title="Early",providerOrder=1,providerAdded=1000,releaseDate=1000)
        val late=media(3).copy(title="Late",providerOrder=0,providerAdded=3000,releaseDate=3000)
        dao.insert(listOf(unknown,early).map{crypto.row(it,"a")})
        dao.recordSeen("demo","a","MOVIE",null)
        dao.activate(ActiveCatalog("demo","MOVIE","a"))
        dao.insert(listOf(unknown,early,late).map{crypto.row(it,"b")})
        db.withTransaction { dao.recordSeen("demo","b","MOVIE",5000L);dao.activate(ActiveCatalog("demo","MOVIE","b"));dao.prune("demo","MOVIE","b") }
        suspend fun sorted(sort:String):List<VisibleCatalog>{
            val page=dao.page(listOf("demo"),"MOVIE","","",false,sort).load(PagingSource.LoadParams.Refresh(null,40,false))
            return (page as PagingSource.LoadResult.Page).data
        }
        assertEquals(listOf("Late","Early","Unknown"),sorted("PROVIDER_ORDER").map{it.title})
        assertEquals(listOf("Late","Early","Unknown"),sorted("ADDED_NEW").map{it.title})
        assertEquals(listOf("Early","Late","Unknown"),sorted("RELEASE_OLD").map{it.title})
        assertEquals(listOf("Late","Early","Unknown"),sorted("SEEN_NEW").map{it.title})
        assertEquals(5000L,sorted("SEEN_NEW").first().firstSeen)
        assertNull(sorted("SEEN_NEW").last().firstSeen)
        dao.insert(listOf(crypto.row(late,"c")))
        db.withTransaction {dao.recordSeen("demo","c","MOVIE",9000L);dao.activate(ActiveCatalog("demo","MOVIE","c"));dao.prune("demo","MOVIE","c")}
        assertEquals(5000L,sorted("SEEN_NEW").single().firstSeen)
    }
    @Test fun withoutADateTheNewestYearComesFirst()=runBlocking {
        val rows=listOf(media(1).copy(title="Aaa (1999)"),media(2).copy(title="Bbb (2025)"),media(3).copy(title="Ccc"),media(4).copy(title="Ddd (1980)",providerAdded=1000))
        dao.insert(rows.map{crypto.row(it,"a")});dao.activate(ActiveCatalog("demo","MOVIE","a"))
        for(sort in listOf(BrowseSort.ADDED_NEW,BrowseSort.ADDED_LATEST)){
            val scope=CatalogBrowseScope(listOf("demo"),MediaKind.MOVIE,BrowseChoice(sort=sort),"",null,Long.MAX_VALUE,null)
            assertEquals(listOf(4,2,1,3).map{media(it).id},db.readPhysicalWindow(scope,null,null,0,40).map{it.id})
            val rails=db.readRailProjection(scope,IdentityPublication.session.value,identitySourceScope(listOf("demo")),true)
            assertEquals(listOf(4,2,1,3).map{media(it).id},rails.map{it.id})
            assertEquals(listOf(1980,2025,1999,null),rails.map{it.year});assertEquals(listOf(1000L,null,null,null),rails.map{it.added})
        }
    }
    @Test fun seriesGetTheirDateFromTheFieldThatProvidersSend() {
        val source=DemoProvider.source();val found=mutableListOf<Media>()
        Provider().streamCatalog(xtream(source)!!,source,MediaKind.SERIES){found+=it}
        assertTrue(found.isNotEmpty() && found.all{it.providerAdded!=null})
    }
    @Test fun browsePreferencesAreScopedAndRestored() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=java.util.UUID.randomUUID().toString()
        val p=BrowsePreferences(context)
        val expected=BrowseChoice("NL | Films",BrowseSort.TITLE_DESC,true,CatalogLayout.GRID,CardDensity.COMPACT,setOf("DE","ADULT"),"NL",2000,2026,AddedPeriod.WEEK)
        p.write(MediaKind.MOVIE,source,expected)
        assertEquals(expected,BrowsePreferences(context).read(MediaKind.MOVIE,source))
        assertEquals(BrowseChoice(),p.read(MediaKind.TV,source))
        assertEquals(BrowseChoice(),p.read(MediaKind.MOVIE,source+"other"))
    }
    @Test fun advancedFiltersCombineWithVisibilityAndPaging()=runBlocking {
        val records=listOf(
            media(1).copy(title="Amélie (2001)",group="NL | Films",providerAdded=2000),
            media(2).copy(title="Amelie (2001)",group="DE | Films",providerAdded=2000),
            media(3).copy(title="Amelie (2001)",group="NL | Films",providerAdded=500),
            media(4).copy(title="Amelie",group="NL | Films",providerAdded=2000),
            media(5).copy(title="Amelie (2001)",group="NL | Films"),
            media(6).copy(title="Amelie (2001)",group="NL | Films",providerAdded=4000)
        )
        dao.insert(records.map{crypto.row(it,"a")});dao.activate(ActiveCatalog("demo","MOVIE","a"))
        val ids=listOf("demo")
        dao.setVisibility(VisibilityRule("demo","MOVIE","COUNTRY","DE",true))
        val page=dao.page(ids,"MOVIE","","amelie",false,"ADDED_NEW",emptyList(),"",2001,2001,1000,3000)
            .load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals(listOf("id-1"),(page as PagingSource.LoadResult.Page).data.map{it.id})
        assertEquals(1,dao.resultCount(ids,"MOVIE","","AMÉLIE",false,emptyList(),"",2001,2001,1000,3000).first())
        assertEquals(5,dao.resultCount(ids,"MOVIE","","amelie",false).first())
    }
    @Test fun browseRegionsFilterPagesWithoutChangingProviderVisibility()=runBlocking {
        val records=listOf(media(1).copy(group="NL | Films"),media(2).copy(group="DE | Films"),media(3).copy(group="DE | Series"),media(4).copy(group="BE | Films"))
        dao.insert(records.map{crypto.row(it,"a")});dao.activate(ActiveCatalog("demo","MOVIE","a"))
        val ids=listOf("demo")
        assertEquals(setOf("NL","DE","BE"),dao.browseGroups(ids,"MOVIE").first().map{it.country}.toSet())
        assertEquals(2,dao.resultCount(ids,"MOVIE","","",false,listOf("DE")).first())
        val page=dao.page(ids,"MOVIE","","",false,"ADDED_NEW",listOf("DE")).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals(setOf(records[0].id,records[3].id),(page as PagingSource.LoadResult.Page).data.map{it.id}.toSet())
        assertEquals(0,dao.resultCount(ids,"MOVIE","","",false,listOf("NL","DE","BE")).first())
        assertEquals(1,dao.resultCount(ids,"MOVIE","NL | Films","",false,emptyList(),"NL").first())
        assertEquals(4,dao.resultCount(ids,"MOVIE","","",false).first())
        assertEquals(0,dao.hiddenCount("demo","MOVIE").first())
        dao.setVisibility(VisibilityRule("demo","MOVIE","COUNTRY","DE",true))
        assertEquals(setOf("NL","BE"),dao.browseGroups(ids,"MOVIE").first().map{it.country}.toSet())
        assertEquals(2,dao.resultCount(ids,"MOVIE","","",false).first())
        dao.insert(listOf(crypto.row(media(5).copy(group=""),"b"),crypto.row(media(6).copy(group="Other"),"b")))
        dao.activate(ActiveCatalog("demo","MOVIE","b"))
        assertEquals(2,dao.browseGroups(ids,"MOVIE").first().size)
        assertEquals(1,dao.resultCount(ids,"MOVIE","","",false,emptyList(),"UNKNOWN").first())
        assertEquals(0,dao.resultCount(ids,"MOVIE","","",false,listOf("UNKNOWN")).first())
    }
    @Test fun visibilityRulesRespectHierarchyAndRefreshWithoutDeletingMedia()=runBlocking {
        val nl=media(1).copy(group="NL | Films")
        val be=media(2).copy(group="BE | Films")
        val unknown=media(3).copy(group="EN | Comedy")
        val rows=listOf(nl,be,unknown)
        dao.insert(rows.map{crypto.row(it,"a")});dao.activate(ActiveCatalog("demo","MOVIE","a"))
        assertEquals(setOf("NL","BE","EN"),dao.managedGroups("demo","MOVIE").first().map{it.country}.toSet())
        dao.setVisibility(VisibilityRule("demo","MOVIE","COUNTRY","NL",true))
        assertEquals(2,dao.resultCount(listOf("demo"),"MOVIE","","",false).first())
        dao.setVisibility(VisibilityRule("demo","MOVIE","GROUP",nl.group,false))
        assertEquals(3,dao.resultCount(listOf("demo"),"MOVIE","","",false).first())
        dao.setVisibility(VisibilityRule("demo","MOVIE","ITEM",nl.id,true))
        assertEquals(1,dao.hiddenCount("demo","MOVIE").first())
        dao.insert(rows.map{crypto.row(it,"b")})
        db.withTransaction {dao.activate(ActiveCatalog("demo","MOVIE","b"));dao.prune("demo","MOVIE","b")}
        assertEquals(3,dao.counts().first().single().count)
        assertEquals(2,dao.resultCount(listOf("demo"),"MOVIE","","",false).first())
        val page=dao.managedPage("demo","MOVIE","",null,"",true).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals(nl.id,(page as PagingSource.LoadResult.Page).data.single().row.id)
        dao.clearVisibility("demo","MOVIE","ITEM",nl.id)
        dao.setCountryOverride(CountryOverride("demo","MOVIE",unknown.group,"GB"))
        assertEquals(setOf("NL","BE","GB"),dao.managedGroups("demo","MOVIE").first().map{it.country}.toSet())
        dao.resetVisibility("demo","MOVIE");dao.resetCountryOverrides("demo","MOVIE")
        assertEquals(3,dao.resultCount(listOf("demo"),"MOVIE","","",false).first())
    }
    @Test fun guideFindsNormalizedProgrammeNamesAndRespectsRegionDateAndVisibility()=runBlocking {
        val nl=Media("nl","demo","NL | RTL 7",MediaKind.TV,group="NL | TV",epgId="rtl")
        val de=Media("de","demo","DE | Channel",MediaKind.TV,group="DE | TV",epgId="de")
        val later=Media("later","demo","BE | Later",MediaKind.TV,group="BE | TV",epgId="later")
        dao.insert(listOf(nl,de,later).map{crypto.row(it,"a")})
        dao.activate(ActiveCatalog("demo","TV","a"))
        dao.insertGuide(listOf(Programme("rtl","Mr. Bean",100L,200L),Programme("de","Mr Bean",120L,220L),
            Programme("later","Mr. Bean",400L,500L)).map{crypto.guide("demo","guide",it)})
        dao.activateGuide(ActiveGuide("demo","guide"))
        suspend fun matches(search:String,excluded:List<String> = emptyList(),group:String="",region:String="",favorites:Boolean=false,menu:Pair<String,String?>?=null):Set<String>{
            val choice=BrowseChoice(excludedRegions=excluded.toSet(),group=group,groupRegion=region,favorites=favorites,sort=BrowseSort.TITLE_ASC)
            val scope=CatalogBrowseScope(listOf("demo"),MediaKind.TV,choice,search,null,Long.MAX_VALUE,null)
            val page=CardEngine(db){crypto}.guideChannelPage(scope,menu?.first,menu?.second,0L,300L).load(PagingSource.LoadParams.Refresh(null,40,false))
            val direct=dao.guidePage(listOf("demo"),search,0L,300L,excluded,group,region,favorites,navCountry=menu?.first,navCategory=menu?.second).load(PagingSource.LoadParams.Refresh(null,40,false))
            val ids=(page as PagingSource.LoadResult.Page).data.map{it.id}.toSet()
            assertEquals((direct as PagingSource.LoadResult.Page).data.map{it.id}.toSet(),ids)
            return ids
        }
        assertEquals(setOf("nl","de"),matches("Mr Bean"))
        assertEquals(setOf("nl","de"),matches("bean"))
        assertEquals(setOf("nl"),matches("RTL7"))
        assertEquals(setOf("nl"),matches("Mr. Bean",listOf("DE")))
        suspend fun times(search:String,excluded:List<String> = emptyList()):Set<GuideSpan>{
            val scope=CatalogBrowseScope(listOf("demo"),MediaKind.TV,BrowseChoice(excludedRegions=excluded.toSet()),search,null,Long.MAX_VALUE,null)
            val spans=CardEngine(db){crypto}.guideSpans(scope,null,null,0L,300L).first().toSet()
            assertEquals(dao.guideHitTimes(listOf("demo"),search,0L,300L,excluded).first().toSet(),spans)
            return spans
        }
        assertEquals("Every hit of the day, whatever the channel",setOf(GuideSpan(100,200),GuideSpan(120,220)),times("Mr Bean"))
        assertEquals(setOf(GuideSpan(100,200)),times("bean",listOf("DE")));assertEquals("Found by its name",setOf(GuideSpan(0,300)),times("RTL7"));assertTrue(times("niets").isEmpty())
        assertEquals(setOf("de"),matches("bean",group="DE | TV",region="DE"))
        assertEquals(setOf("de"),matches("",menu="DE" to null));assertEquals(emptySet<String>(),matches("",menu="DE" to "NL | TV"))
        assertEquals(emptySet<String>(),matches("",favorites=true))
        PersonalLibraryRepository(db,ProfileContext.LOCAL).toggle(LibraryCollection.FAVORITE,LibraryMediaRef.from(nl))
        assertEquals(setOf("nl"),matches("",favorites=true))
        dao.setVisibility(VisibilityRule("demo","TV","COUNTRY","DE",true))
        assertEquals(setOf("nl"),matches("bean"))
        dao.insertGuide(listOf(crypto.guide("demo","pending",Programme("rtl","Hidden pending",100L,200L))))
        assertTrue(matches("Hidden pending").isEmpty())
    }
    @Test fun selectiveActivationPreservesOtherMediaAndGuide()=runBlocking {
        val tv=Media("tv","demo","Channel",MediaKind.TV,"https://example.test/tv",epgId="channel")
        val film=media(1)
        dao.insert(listOf(tv,film).map{crypto.row(it,"old")})
        dao.activate(ActiveCatalog("demo","TV","old"));dao.activate(ActiveCatalog("demo","MOVIE","old"))
        val programme=Programme("channel","Programme",100L,200L)
        dao.insertGuide(listOf(crypto.guide("demo","guide",programme)))
        dao.activateGuide(ActiveGuide("demo","guide"))
        val selection=SyncSelection(SyncSelection.MOVIES)
        dao.insert(listOf(crypto.row(media(2),"new")))
        db.withTransaction {
            for(kind in selection.catalogKinds){
                dao.activate(ActiveCatalog("demo",kind,"new"))
                dao.prune("demo",kind,"new")
            }
        }
        val movies=dao.page(listOf("demo"),"MOVIE","","",false).load(PagingSource.LoadParams.Refresh(null,40,false))
        val channels=dao.page(listOf("demo"),"TV","","",false).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals("id-2",(movies as PagingSource.LoadResult.Page).data.single().id)
        assertEquals("tv",(channels as PagingSource.LoadResult.Page).data.single().id)
        assertEquals(1,dao.guideCounts().first().single().count)
        dao.setVisibility(VisibilityRule("demo","TV","ITEM","tv",true))
        val guide=dao.guidePage(listOf("demo"),"",0L,300L).load(PagingSource.LoadParams.Refresh(null,40,false))
        assertTrue((guide as PagingSource.LoadResult.Page).data.isEmpty())
        assertEquals(1,dao.guideCounts().first().single().count)
    }
    @Test fun manualOrderPersistsAcrossRefreshAndPreservesHiddenItems()=runBlocking {
        val a=media(1).copy(title="Alpha",group="A",providerOrder=0)
        val b=media(2).copy(title="Bravo",group="A",providerOrder=1)
        val c=media(3).copy(title="Charlie",group="B",providerOrder=2)
        val rows=listOf(a,b,c)
        dao.insert(rows.map{crypto.row(it,"a")});dao.activate(ActiveCatalog("demo","MOVIE","a"))
        val order=ManualOrdering(db)
        order.move("demo","MOVIE",null,"B",ManualMove.FIRST)
        order.move("demo","MOVIE","A",b.id,ManualMove.UP)
        suspend fun ids():List<String>{
            val page=dao.page(listOf("demo"),"MOVIE","","",false,"MANUAL").load(PagingSource.LoadParams.Refresh(null,40,false))
            return (page as PagingSource.LoadResult.Page).data.map{it.id}
        }
        assertEquals(listOf(c.id,b.id,a.id),ids())
        assertEquals(listOf("B","A"),dao.groupCounts(listOf("demo"),"MOVIE",true).first().map{it.category})
        val fresh=media(4).copy(title="Aardvark",group="A",providerOrder=0)
        dao.insert((rows+fresh).map{crypto.row(it,"b")})
        db.withTransaction {dao.activate(ActiveCatalog("demo","MOVIE","b"));dao.prune("demo","MOVIE","b")}
        assertEquals(listOf(c.id,b.id,a.id,fresh.id),ids())
        dao.setVisibility(VisibilityRule("demo","MOVIE","ITEM",b.id,true))
        assertEquals(listOf(c.id,a.id,fresh.id),ids())
        order.move("demo","MOVIE","A",fresh.id,ManualMove.FIRST)
        dao.clearVisibility("demo","MOVIE","ITEM",b.id)
        assertEquals(listOf(c.id,fresh.id,b.id,a.id),ids())
        dao.resetManualOrder("demo","MOVIE")
        assertEquals(listOf("A","B"),dao.groupCounts(listOf("demo"),"MOVIE",true).first().map{it.category})
        assertEquals(4,ids().size)
        assertEquals(4,dao.counts().first().single().count)
    }
    @Test fun unicodeCountryPrefixesAndHierarchicalOrdering()=runBlocking {
        val labels=listOf("NL │ ACTIE","NL｜SPORT","BE┃STREAMZ","DE | NEWS","IE: TV","EN | ACTION","MULTI | PRIME","FOR ADULTS","UK - NEWS","[FR] JEUNESSE","Unclassified")
        val expected=listOf("NL","NL","BE","DE","IE","EN","MULTI","ADULT","GB","FR","UNKNOWN")
        dao.insert(labels.mapIndexed{index,label->crypto.row(media(index+1).copy(group=label),"a")})
        dao.activate(ActiveCatalog("demo","MOVIE","a"))
        val actual=dao.managedGroups("demo","MOVIE").first().associate{it.category to it.country}
        assertEquals(labels.zip(expected).toMap(),actual)
        dao.setVisibility(VisibilityRule("demo","MOVIE","COUNTRY","NL",true))
        assertEquals(2,dao.hiddenCount("demo","MOVIE").first())
        dao.setVisibility(VisibilityRule("demo","MOVIE","COUNTRY","ADULT",true))
        assertEquals(3,dao.hiddenCount("demo","MOVIE").first())
        dao.setVisibility(VisibilityRule("demo","MOVIE","GROUP",labels[0],false))
        assertEquals(2,dao.hiddenCount("demo","MOVIE").first())
        dao.setVisibility(VisibilityRule("demo","MOVIE","ITEM","id-1",true))
        assertEquals(3,dao.hiddenCount("demo","MOVIE").first())
        dao.setVisibility(VisibilityRule("demo","MOVIE","ITEM","id-1",false))
        assertEquals(2,dao.hiddenCount("demo","MOVIE").first())
        dao.resetVisibility("demo","MOVIE")
        val ordering=ManualOrdering(db)
        ordering.move("demo","MOVIE",null,"NL",ManualMove.FIRST,true)
        ordering.move("demo","MOVIE",null,labels[1],ManualMove.FIRST)
        val groups=dao.managedGroups("demo","MOVIE").first()
        assertEquals(listOf(labels[1],labels[0]),groups.take(2).map{it.category})
        val page=dao.page(listOf("demo"),"MOVIE","","",false,"MANUAL").load(PagingSource.LoadParams.Refresh(null,40,false))
        assertEquals(listOf(labels[1],labels[0]),(page as PagingSource.LoadResult.Page).data.take(2).map{it.category})
        assertEquals(labels.size,dao.counts().first().single().count)
        // New groups are classified on ingestion; aborted imports never become visible.
        dao.insert(listOf(crypto.row(media(50).copy(group="ES │ Cine"),"pending")))
        assertFalse(dao.managedGroups("demo","MOVIE").first().any{it.country=="ES"})
        dao.activate(ActiveCatalog("demo","MOVIE","pending"))
        assertEquals("ES",dao.managedGroups("demo","MOVIE").first().single().country)
    }
    @Test fun authenticatedCiphertextRejectsWrongRow() {
        val sealed=crypto.seal("media:source:one","secret")
        assertTrue(runCatching{crypto.open("media:source:two",sealed)}.isFailure)
    }

    @Test fun tvNavigationCountryGroupAndHardVisibilityAgreeWithPaging()=runBlocking{
        val a=Media("a","demo","Channel A",MediaKind.TV,group="NL | Basis")
        val b=a.copy(id="b",title="Channel B",group="NL | Sport")
        val c=a.copy(id="c",title="Channel C",group="DE | Sport")
        val d=a.copy(id="d",title="Channel D",group="")
        dao.insert(listOf(a,b,c,d).map{crypto.row(it,"tv")})
        dao.insertRegions(listOf(GroupRegion("demo","TV",a.group,"NL"),GroupRegion("demo","TV",b.group,"NL"),
            GroupRegion("demo","TV",c.group,"DE"),GroupRegion("demo","TV","","NL")))
        dao.setCountryOverride(CountryOverride("demo","TV","","NL"))
        dao.activate(ActiveCatalog("demo","TV","tv"))
        val ids=listOf("demo")
        suspend fun count(country:String?=null,category:String?=null,excluded:List<String> = emptyList(),
            group:String="",region:String="")=dao.resultCount(ids,"TV",group,"",false,excluded,region,navCountry=country,navCategory=category).first()
        assertEquals(4,count());assertEquals(3,count("NL"));assertEquals(1,count("NL",""))
        assertEquals(1,count("NL","NL | Sport"))
        assertEquals(0,count("DE",excluded=listOf("DE")))
        assertEquals(0,count("NL","NL | Sport",group="NL | Basis",region="NL"))
        dao.setVisibility(VisibilityRule("demo","TV","ITEM","b",true))
        assertEquals(2,count("NL"))
        val page=dao.page(ids,"TV","","",false,navCountry="NL").load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,VisibleCatalog>
        assertEquals(setOf("a","d"),page.data.map{it.id}.toSet())
        assertFalse(dao.browseGroups(ids,"TV").first().any{it.category==b.group})
    }
    @Test fun tvMenuNavigationPreferencesSurviveReopenAndAreScoped(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source="menu-test-"+java.util.UUID.randomUUID()
        val value=TvNavigation("NL","",setOf("NL","DE"),"g:NL:",3,17)
        BrowsePreferences(context).writeTvNavigation(source,value)
        assertEquals(value,BrowsePreferences(context).readTvNavigation(source))
        assertEquals(TvNavigation(),BrowsePreferences(context).readTvNavigation(source+"-other"))
    }
    @Test fun sampledProgressRetainsExactDuplicateCountsAndOldGeneration()=runBlocking{
        val cadence=ImportProgressCadence()
        val old=media(1)
        dao.insert(listOf(crypto.row(old,"old")));dao.activate(ActiveCatalog("demo","MOVIE","old"))
        val batch=(0 until 256).map{crypto.row(media(it),"new")}
        var measurements=0
        repeat(17){i->
            db.withTransaction{
                dao.insert(batch)
                if(cadence.due(i.toLong())){assertEquals(256,dao.stagedCount("demo","new","MOVIE"));measurements++}
            }
        }
        assertEquals(3,measurements)
        assertEquals(1,dao.counts().first().single().count)
        assertEquals(256,dao.stagedCount("demo","new","MOVIE"))
        db.withTransaction{dao.activate(ActiveCatalog("demo","MOVIE","new"));dao.prune("demo","MOVIE","new")}
        assertEquals(256,dao.counts().first().single().count)
    }
}
