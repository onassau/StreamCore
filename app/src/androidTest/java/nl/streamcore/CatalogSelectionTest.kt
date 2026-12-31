package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

/** The short queries give the same titles in the same order as the fixed ones that define a list. */
@RunWith(AndroidJUnit4::class)
class CatalogSelectionTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val name="catalog-selection-test.db"
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(16),"AES"))
    private lateinit var db:CatalogDb
    private val ids=listOf("one","two")
    private val categories=listOf("NL | Drama","EN | Actie","Kids","","DE | Nieuws")
    private fun media(source:String,kind:MediaKind,i:Int)=Media(kind.name.take(2)+i,source,listOf("Zee","ämber","Bär & Co","zee","Alpha 2","Nacht")[i%6]+" "+(i%11)+(if(i%4==0)" (20${10+i%9})" else ""),kind,"http://example.org/$source/$i",
        categories[i%categories.size],"","","","",0,0,false,if(i%5==0)null else (97L*i)%31,if(i%3==0)null else 1_000L*((i*7)%13),if(i%4==1)null else 1_262_304_000_000L+86_400_000L*((i*37)%4000),null)

    @Before fun fill()=runBlocking{
        context.deleteDatabase(name)
        db=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
        val dao=db.catalog()
        for(source in ids)for(kind in listOf(MediaKind.MOVIE,MediaKind.SERIES,MediaKind.TV)){
            dao.insert((1..90).map{crypto.row(media(source,kind,it),"new")})
            dao.insert((1..20).map{crypto.row(media(source,kind,it),"old")})
            dao.activate(ActiveCatalog(source,kind.name,"new"))
            dao.recordSeen(source,"new",kind.name,5L)
        }
        dao.setCountryOverride(CountryOverride("one","MOVIE","Kids","NL"))
        val library=PersonalLibraryRepository(db,ProfileContext.LOCAL)
        for(i in listOf(3,8,40))library.toggle(LibraryCollection.FAVORITE,LibraryMediaRef.from(media("one",MediaKind.MOVIE,i)))
        val order=ManualOrdering(db)
        order.move("one","MOVIE",null,"Kids",ManualMove.FIRST,false)
        // A bundle over titles, of which only one part matches a search.
        val index=db.identityIndex()
        for(i in listOf(1,2,7))media("one",MediaKind.MOVIE,i).let{m->val key=m.identity().key
            index.putMembers(listOf(LogicalMember("one",m.id,"MOVIE",key,"canonical:x","CONFIRMED","e")))
            index.publish(LogicalPublication("MOVIE",key,"e","session",index.activeStamp(),"scope",1L))}
    }
    @After fun close(){db.close();context.deleteDatabase(name)}

    private fun fixed(sql:String,scope:CatalogBrowseScope,country:String?,category:String?,more:Map<String,Any?>):List<List<String?>>{
        val c=scope.choice
        val args=mapOf<String,Any?>("sources" to scope.sources,"kind" to scope.kind.name,"groupName" to c.group,"search" to scope.search,"onlyFavorites" to if(c.favorites)1 else 0,
            "sort" to c.sort.query,"excludedRegions" to c.excludedRegions.sorted(),"groupRegion" to c.groupRegion,"yearFrom" to c.yearFrom.takeIf{scope.kind!=MediaKind.TV},"yearTo" to c.yearTo.takeIf{scope.kind!=MediaKind.TV},
            "addedAfter" to scope.after,"addedBefore" to scope.before,"normalizedSearch" to SearchNormalizer.normalize(scope.search),"metadataKeys" to scope.metadataKeys,
            "navCountry" to country,"navCategory" to category,"watchMode" to scope.watchMode,"watchTokens" to scope.watchTokens,"profile" to scope.profile.id,
            "queryTerms" to SearchNormalizer.encodedTerms(scope.search),"searchAliasKeys" to scope.searchAliasKeys)+more
        return db.readers.use(db){rows(sql,args){cursor->buildList{while(cursor.moveToNext())add((0 until cursor.columnCount).map{if(cursor.getType(it)==android.database.Cursor.FIELD_TYPE_BLOB)"blob" else cursor.getString(it)})}}}
    }
    private fun hex(v:String)=sqlHex(v)
    private fun scopes():List<Triple<CatalogBrowseScope,String?,String?>>{
        val movie=MediaKind.MOVIE
        fun s(choice:BrowseChoice=BrowseChoice(sort=BrowseSort.TITLE_ASC),search:String="",sources:List<String> =ids,kind:MediaKind=movie,after:Long?=null,before:Long=Long.MAX_VALUE,keys:KeyList?=null,mode:Int=0,watch:String="",alias:KeyList=KeyList.NONE)=
            CatalogBrowseScope(sources,kind,choice,search,after,before,keys,mode,watch,ProfileContext.LOCAL,alias)
        val m=media("one",movie,9)
        val key=MetadataFilterIdentity.from(m).token()
        val watched=hex("one")+":"+hex("MO9")+":"+hex("new")+","+hex("two")+":"+hex("MO10")+":"+hex("new")+","
        return buildList{
            for(sort in BrowseSort.entries)for(sources in listOf(ids,listOf("one")))for(search in listOf("","zee 3"))add(Triple(s(BrowseChoice(sort=sort),search,sources),null,null))
            for(sort in listOf(BrowseSort.ADDED_NEW,BrowseSort.MANUAL)){
                fun c(change:BrowseChoice.()->BrowseChoice)=BrowseChoice(sort=sort).change()
                add(Triple(s(c{copy(group="Kids")}),null,null))
                add(Triple(s(c{copy(group="Kids",groupRegion="NL")}),null,null))
                add(Triple(s(c{copy(groupRegion="NL")}),null,null))
                add(Triple(s(c{copy(excludedRegions=setOf("NL","DE"))}),null,null))
                add(Triple(s(c{copy(favorites=true)}),null,null))
                add(Triple(s(c{copy(yearFrom=2012,yearTo=2015)}),null,null))
                add(Triple(s(c{this},after=3000L,before=9000L),null,null))
                add(Triple(s(c{this},keys=KeyList.of(key,MetadataFilterIdentity.from(media("two",movie,12)).token())),null,null))
                add(Triple(s(c{this},keys=KeyList.NONE),null,null))
                add(Triple(s(c{this},mode=1,watch=watched),null,null))
                add(Triple(s(c{this},mode=2,watch=watched),null,null))
                add(Triple(s(c{this},search="niets",alias=KeyList.of(MetadataFilterIdentity.from(m).searchAliasToken(m.identity().year))),null,null))
                add(Triple(s(c{this},search="Bär & Co"),null,null))
                add(Triple(s(c{this},search="!!"),null,null))
                add(Triple(s(c{this},search="a".repeat(300)),null,null))
                add(Triple(s(c{this},kind=MediaKind.TV),"NL",null))
                add(Triple(s(c{this},kind=MediaKind.TV),"DE","DE | Nieuws"))
                add(Triple(s(c{this},sources=emptyList()),null,null))
            }
        }
    }
    private fun compare(){
        var filled=0
        for((scope,country,category) in scopes()){
            val expected=fixed(if(scope.choice.sort==BrowseSort.MANUAL)MANUAL_WINDOW_SQL else PHYSICAL_WINDOW_SQL,scope,country,category,mapOf("limit" to 1000,"offset" to 0))
            fun shape(rows:List<VisibleCatalog>)=rows.map{listOf(it.source,it.generation,it.id,it.kind,it.title,it.category,it.providerOrder,it.providerAdded,it.releaseDate,it.firstSeen,it.releaseYear,it.identityTitle,it.changeToken).map{v->v?.toString()}}
            val wanted=expected.map{r->listOf(0,1,2,3,4,5,12,13,14,15,17,18,19).map{r[it]}}
            assertEquals("$scope $country $category",wanted.take(41),shape(db.readPhysicalWindow(scope,country,category,0,41)))
            if(expected.isNotEmpty())filled++
            val pages=PhysicalPages(db,scope,country,category)
            assertEquals("$scope in pages",wanted,shape((0..400 step 40).flatMap{pages.read(it,40)}))
            if(scope.kind!=MediaKind.MOVIE || country!=null)continue
            for(bundled in listOf(true,false)){
                val rails=fixed(RAIL_PROJECTION_SQL,scope,null,null,mapOf("session" to "session","sourceScope" to "scope","bundled" to if(bundled)1 else 0))
                val found=runBlocking{db.readRailProjection(scope,"session","scope",bundled)}
                assertEquals("rails $scope $bundled",rails,found.map{r->listOf(r.source,r.generation,r.id,r.title,r.category,r.releaseDate,r.presentationKey,if(r.matched)1 else 0,r.added,r.year).map{it?.toString()}})
            }
        }
        // Only the requests that should find nothing may find nothing.
        assertTrue("$filled",filled>=scopes().size-10)
    }
    @Test fun everyFilterAndOrderGivesTheSameList()=compare()
    @Test fun hiddenTitlesStayHidden(){runBlocking{
        db.catalog().setVisibility(VisibilityRule("one","MOVIE","COUNTRY","NL",true))
        db.catalog().setVisibility(VisibilityRule("one","MOVIE","GROUP","Kids",false))
        db.catalog().setVisibility(VisibilityRule("one","MOVIE","ITEM","MO5",true))
        db.catalog().setVisibility(VisibilityRule("two","MOVIE","TYPE","",true))
    };compare()}
    /** Speed that does not depend on the device: a title is looked up, and a list is read in the order in which it is stored. */
    @Test fun aTitleIsFoundWithoutReadingItsSource(){
        fun plan(sql:String,args:Map<String,Any?>)=db.readers.use(db){rows("EXPLAIN QUERY PLAN $sql",args){cursor->buildList{while(cursor.moveToNext())add(cursor.getString(3))}}}
            .single{"index_catalog_source_kind" in it || "sqlite_autoindex_catalog_1" in it || "index_catalog_kind" in it || Regex("SCAN (TABLE )?catalog( |$)").containsMatchIn(it)}
        for(sources in listOf(ids,listOf("one"))){
            val title=plan(TITLE_CANDIDATES_SQL,mapOf("kind" to "MOVIE","title" to "zee","sources" to sources))
            assertTrue(title,"identityTitle=?" in title)
            val scope=CatalogBrowseScope(sources,MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.ADDED_NEW),"",null,Long.MAX_VALUE,null)
            val list=CatalogSelection(scope).let{plan(it.placesSql(emptySet(),true),it.args+("limit" to 40))}
            assertTrue(list,"index_catalog_source_kind_generation (" in list)
        }
    }
    @Test fun aReplacedCatalogStartsTheListAgain()=runBlocking{
        val pages=PhysicalPages(db,CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.TITLE_ASC),"",null,Long.MAX_VALUE,null),null,null)
        assertEquals(40,pages.read(0,40).size);assertEquals(40,pages.read(40,40).size)
        db.catalog().insert((1..90).map{crypto.row(media("one",MediaKind.MOVIE,it),"next")})
        db.catalog().activate(ActiveCatalog("one","MOVIE","next"));db.catalog().prune("one","MOVIE","next")
        assertThrows(CatalogMovedException::class.java){pages.read(80,40)}
        assertEquals(40,PhysicalPages(db,CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.TITLE_ASC),"",null,Long.MAX_VALUE,null),null,null).read(80,40).size)
    }
    @Test fun workInAdvanceReadsOnWhereTheListStopped()=runBlocking{
        val scope=CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.TITLE_ASC),"",null,Long.MAX_VALUE,null)
        val pages=PhysicalPages(db,scope,null,null);val ahead=CatalogAhead()
        fun name(row:VisibleCatalog)=row.source+"/"+row.id
        val list=pages.read(0,41)
        // The list shows forty; the one after them only says that there is more.
        ahead.loaded(pages,name(list[39]),40)
        val next=ahead.after(name(list[39]),60)
        assertEquals("The first one after the list",name(list[40]),name(next.first()))
        assertEquals("In the same order as the list",pages.read(40,60).map(::name),next.map(::name))
        assertTrue("Unknown to the list",ahead.after("one/other",60).isEmpty())
        db.catalog().insert((1..90).map{crypto.row(media("one",MediaKind.MOVIE,it),"next")})
        db.catalog().activate(ActiveCatalog("one","MOVIE","next"));db.catalog().prune("one","MOVIE","next")
        assertTrue("The catalog was replaced meanwhile",ahead.after(name(list[39]),60).isEmpty())
    }
    @Test fun aNewDatabaseUnderTheSameNameIsReadAfresh()=runBlocking{
        val scope=CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.TITLE_ASC),"",null,Long.MAX_VALUE,null)
        assertEquals(40,db.readPhysicalWindow(scope,null,null,0,40).size)
        db.close();context.deleteDatabase(name)
        db=Room.databaseBuilder(context,CatalogDb::class.java,name).build()
        assertEquals(0,db.readPhysicalWindow(scope,null,null,0,40).size)
    }
}
