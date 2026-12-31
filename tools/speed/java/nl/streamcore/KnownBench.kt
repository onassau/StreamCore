package nl.streamcore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import javax.crypto.spec.SecretKeySpec
/** Everything that looks at all stored descriptions, with 50,000 of them in a catalog of 58,710 films. */
@RunWith(RobolectricTestRunner::class) @Config(sdk=[35],application=android.app.Application::class) @SQLiteMode(SQLiteMode.Mode.NATIVE)
class KnownBench{
    private fun say(name:String,value:String,more:String="")=println("BENCH|$name|$value|$more")
    private fun <T> t(name:String,runs:Int=5,block:suspend ()->T):T{var r:T?=null;val all=(1..runs).map{val a=System.nanoTime();r=runBlocking{withContext(Dispatchers.IO){block()}};(System.nanoTime()-a)/1e6}
        say(name,n(all.sorted()[runs/2]),"first "+n(all[0])+"  "+r.toString().take(24));return r!!}
    private fun n(v:Double)="%.2f".format(java.util.Locale.ROOT,v)
    private fun heap():Long{repeat(4){System.gc();Thread.sleep(60)};return Runtime.getRuntime().let{it.totalMemory()-it.freeMemory()}/1048576}
    @Test fun measure(){
        val app=ApplicationProvider.getApplicationContext<android.content.Context>();val r=java.util.Random(1)
        val sounds="ba,ra,mo,ti,ven,sto,lin,der,ka,no,pel,wa,ri,gen,zo,mer,hal,tu,fi,sk".split(',')
        val words=(0 until 3000).map{(0..1+r.nextInt(3)).joinToString(""){sounds[r.nextInt(sounds.size)]}}.distinct()
        fun text(n:Int)=(1..n).joinToString(" "){words[r.nextInt(words.size)]}
        // A few people play in many films, most in one or two.
        val people=(0 until 120_000).map{i->"Naam$i "+text(1)}
        fun person()=people[(people.size*Math.pow(r.nextDouble(),2.2)).toInt()]
        val genres="Actie,Drama,Komedie,Thriller,Familie,Horror,Documentaire,Romantiek,Western,Misdaad".split(',')
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){it.toByte()},"AES"))
        val cf=app.getDatabasePath("known-catalog.db");val mf=app.getDatabasePath("known-metadata.db")
        cf.parentFile!!.mkdirs()
        val cat=Room.databaseBuilder(app,CatalogDb::class.java,cf.path).build();var md=Room.databaseBuilder(app,MetadataCacheDb::class.java,mf.path).build();var cache=MetadataCache(md,crypto)
        val source="3f2b8c1e-55aa-4c1e-9b7e-0123456789ab";val ids=listOf(source);val total=58_710;val stored=50_000
        fun film(i:Int)=Media("$i",source,"NL | ${words[i%words.size]} ${words[(i*31)%words.size]} $i (${1960+i%66})",MediaKind.MOVIE,"http://x/$i.mkv",group="Groep ${i%150}",providerAdded=1500000000L+i)
        runBlocking(Dispatchers.IO){
            for(p in (0 until total).chunked(2000))cat.catalog().insert(p.map{crypto.row(film(it),"g")});cat.catalog().activate(ActiveCatalog(source,"MOVIE","g"))
            val a=System.nanoTime()
            for(p in (0 until stored).chunked(500))for(i in p){
                val m=film(i);val id=MetadataFilterIdentity.from(m);val title=if(i%2==0)text(3) else m.identity().title
                val record=MetadataRecord("TMDB","${100000+i}",title.take(100),"MOVIE",m.identity().year,text(60),r.nextInt(95)/10.0,r.nextInt(5000),null,
                    MetadataDetails((1..3).map{genres[(r.nextInt(100)*r.nextInt(100)/1000)]}.distinct(),80+r.nextInt(80),"en",listOf("6","12","16")[r.nextInt(3)],"NL"),
                    MetadataExtended((1..15).map{MetadataCredit(person(),text(2).take(60))},(1..8).map{MetadataCredit(person(),listOf("Director","Writer","Producer")[r.nextInt(3)])},emptyList(),
                        (1..12).map{film(r.nextInt(total)).identity().let{x->MetadataRelated(x.title.take(100),"MOVIE",x.year)}},(1..3).map{MetadataTrailer(text(3),"en")},listOf(MetadataOpaqueId("imdb","tt${r.nextInt(9999999)}"))))
                check(cache.save(id.key("nl-NL"),record,identity=id,language="nl-NL",match=RememberedMetadataMatch("example/.Service","pin".repeat(20),"TMDB",record.externalId,record.title,"MOVIE",record.year,m.identity().year)))
            }
            say("known: save one description",n((System.nanoTime()-a)/1e6/stored))
            md.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use{it.moveToFirst()}
            say("known: database in MB","${mf.length()/1048576}")
        }
        md.close()
        md=Room.databaseBuilder(app,MetadataCacheDb::class.java,mf.path).build();cache=MetadataCache(md,crypto)
        val h0=heap()
        t("known: all after a start, then nothing new"){cache.known().rows.size}
        val known=runBlocking{cache.known()};say("known: memory in MB","${heap()-h0}")
        val key=known.rows.keys.last();val row=runBlocking{md.cache().retained(key)}!!
        t("known: after one more title",7){film(50001+(System.nanoTime()%8000).toInt()).let{m->val i=MetadataFilterIdentity.from(m);cache.save(i.key("nl-NL"),cache.decode(row)!!,identity=i,language="nl-NL")};cache.known().rows.size}
        val dao=cat.catalog();val gens=runBlocking{dao.metadataGenerations(ids,"MOVIE").first()}
        fun filter(name:String,f:MetadataFilterChoice){
            val keys=t("filter $name: choose"){resolveMetadataTokens(cache.known().rows.values,dao,gens,"MOVIE","nl-NL",f)}
            val scope=CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.ADDED_NEW),"",null,Long.MAX_VALUE,keys)
            t("filter $name: first 40"){cat.readPhysicalWindow(scope,null,null,0,41).size}
            t("filter $name: count"){dao.resultCount(ids,"MOVIE","","",false,metadataKeys=keys).first()}
            t("filter $name: rails read"){cat.readRailProjection(scope,"s",identitySourceScope(ids),true).size}
            val shown=cat.readPhysicalWindow(scope,null,null,0,160)
            t("filter $name: 160 loaded films, bundles"){dao.seamlessMembers(ids,"MOVIE","","",false,metadataKeys=keys,session="s",sourceScope=identitySourceScope(ids),titles=shown.map{it.identityTitle}.distinct(),loadedIds=shown.map{it.id}).first().size}
            t("filter $name: one detail page"){dao.detailEligible(ids,"MOVIE","","",false,metadataKeys=keys,title=shown[0].identityTitle).size}
        }
        val none=CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.ADDED_NEW),"",null,Long.MAX_VALUE,null)
        t("no filter: first 40"){cat.readPhysicalWindow(none,null,null,0,41).size}
        t("no filter: rails read"){cat.readRailProjection(none,"s",identitySourceScope(ids),true).size}
        filter("Western (few)",MetadataFilterChoice(genre="Western"));filter("score 5+ (half)",MetadataFilterChoice(minRating=5.0));filter("16 minutes+ (all)",MetadataFilterChoice(minRuntime=16))
        // The old way of passing names, on the same database.
        for(n in listOf(1000,4000,10_000)){
            val names=(0 until n).joinToString(",",postfix=","){"6162".repeat(18)+":"+"31".repeat(5)+":"+"4e".repeat(30)+"$it:null"}
            t("the old way: only reading a list of $n names",1){cat.openHelper.readableDatabase.query("WITH RECURSIVE a(token,rest) AS (SELECT '',? UNION ALL SELECT substr(rest,1,instr(rest,',')-1),substr(rest,instr(rest,',')+1) FROM a WHERE rest!='' AND instr(rest,',')>0) SELECT COUNT(token) FROM a",arrayOf<Any?>(names)).use{it.moveToFirst();it.getInt(0)}}
        }
        val h1=heap()
        val docs=t("other titles: all after a start",3){resolveSearchAliases(cache,ids.toSet(),"MOVIE")};say("other titles: memory in MB","${heap()-h1}","${docs.size} titles")
        for(q in listOf("a","ven","ba mo ti")){val k=t("other titles: '$q'"){searchAliasKeys(q,docs)};val s=none.copy(search=q,searchAliasKeys=k)
            t("search '$q' with them: first 40"){cat.readPhysicalWindow(s,null,null,0,41).size};t("search '$q' without them: first 40"){cat.readPhysicalWindow(s.copy(searchAliasKeys=KeyList.NONE),null,null,0,41).size}}
        runBlocking{val lib=PersonalLibraryRepository(cat,ProfileContext.LOCAL);for(i in 1..60)lib.toggle(LibraryCollection.FAVORITE,LibraryMediaRef.from(film(i*37)))}
        t("recommendations, 60 favourites",3){RecommendationEngine(cat,md,crypto,{ids}).compute(ProfileContext.LOCAL.id,false).size}
    }
}
