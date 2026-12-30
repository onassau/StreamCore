package nl.streamcore

import android.content.Context
import android.graphics.Bitmap
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore

internal fun bitmapFingerprint(bitmap:Bitmap):PosterFingerprint?{
    if(bitmap.width<48 || bitmap.height<64)return null
    val shape=(100L*bitmap.width/bitmap.height).toInt()
    if(shape !in 40..100)return null
    // Oversample then box-average to suppress single-pixel aliasing on rescaled posters.
    val small=Bitmap.createScaledBitmap(bitmap,128,128,true)
    return try{
        val rgb=IntArray(128*128);small.getPixels(rgb,0,128,0,0,128,128)
        if(rgb.any{it ushr 24 !=255})null
        else PosterMatching.fingerprint(DoubleArray(1024){i->
            val x=(i%32)*4;val y=(i/32)*4
            var sum=0.0
            for(dy in 0..3)for(dx in 0..3){
                val p=rgb[(y+dy)*128+x+dx]
                sum+=.299*((p shr 16) and 255)+.587*((p shr 8) and 255)+.114*(p and 255)
            }
            sum/16
        },shape)
    }finally{if(small!==bitmap)small.recycle()}
}
internal fun posterLocator(crypto:CatalogCrypto,m:Media)=crypto.identityToken("poster-v1",m.source,m.kind.name,m.id,m.title,m.releaseDate.toString(),m.logo,*m.artworkAlternatives.toTypedArray())
internal fun posterAad(row:PosterEvidenceRow)="poster:"+row.source+":"+row.kind+":"+row.id+":"+row.generation+":"+row.locator+":"+row.algorithm
internal object PosterEvidence{
    val changes=kotlinx.coroutines.flow.MutableStateFlow(0L)
    private var budgetSampleAt=0L
    private var budgetEstimate=0L
    private var budgetCount=0
    private var sampledLimit=0L
    private suspend fun permitsGrowth(dao:ProgressiveIdentityDao,prefs:ResourcePreferences,existing:Boolean):Boolean{
        val now=android.os.SystemClock.elapsedRealtime();val limit=prefs.budgetMiB()*MIB
        if(sampledLimit!=limit || now-budgetSampleAt>=2000L){
            budgetEstimate=dao.estimatedBytes();budgetCount=dao.posterCount()
            sampledLimit=limit;budgetSampleAt=now
        }
        if((!existing && budgetCount>=100_000) || budgetEstimate+2048>limit)return false
        budgetEstimate+=2048;if(!existing)budgetCount++
        return true
    }
    private val slots=Semaphore(2)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    fun observe(context:Context,media:Media,bitmap:Bitmap){
        val app=context.applicationContext
        if(media.kind !in setOf(MediaKind.MOVIE,MediaKind.SERIES) || ResourcePreferences(app).posterMode()==0 ||
            IdentityBackground.playing || IdentityBackground.busy || !PriorityExecution.allowed(1) || !slots.tryAcquire())return
        scope.launch{
            try{PriorityExecution.run(1){
            if(has(app,media))return@run
            val trace=ProcessTrace.begin(ProcessTrace.media(media,"P1",MetadataPreferences(app).language()).copy(type=TraceType.POSTER),tr("Zichtbare providerposter controleren"))
            var outcome=TraceResult.CANCELLED;var reason=tr("Geen bruikbaar bewijs")
            try{
                val fp=runCatching{bitmapFingerprint(bitmap)}.getOrNull() ?: return@run
                withContext(Dispatchers.IO){
                    val engine=CatalogEngine(app)
                    val row=engine.dao.playableRow(media.source,media.kind.name,media.id) ?: return@withContext
                    val saved=persist(app,engine,media,row.generation,fp,1)
                    outcome=if(saved)TraceResult.SUCCESS else TraceResult.CANCELLED;reason=if(saved)tr("Posterbewijs beschikbaar") else "Scope / budget / mutex"
                }
            }catch(e:CancellationException){throw e}catch(e:Exception){outcome=TraceResult.FAILED;reason=ProcessTrace.failure(e)}
            finally{ProcessTrace.finish(trace,outcome,reason)}
            }}finally{slots.release()}
        }
    }

    /** Tried without a usable result. Another picture counts as a new one. [settled]: not because of the connection. */
    suspend fun failed(context:Context,crypto:CatalogCrypto,media:Media,settled:Boolean=false):Boolean=
        RecentMetadataChecks.recent(MetadataCacheDb.get(context.applicationContext),listOf(RecentMetadataChecks.posterKey(posterLocator(crypto,media))),
            until=if(settled)RecentMetadataChecks.RETRY else 0L)

    suspend fun has(context:Context,media:Media):Boolean=withContext(Dispatchers.IO){
        val engine=CatalogEngine(context.applicationContext)
        val row=engine.dao.playableRow(media.source,media.kind.name,media.id) ?: return@withContext false
        posterLocator(engine.crypto,media)==posterLocator(engine.crypto,engine.crypto.media(row)) && read(engine.db,engine.crypto,row)!=null
    }

    /** User-opened details: no dependency on whether a card or review image happened to load.
     * Each call is bounded; do not hold the catalog gate during HTTP or bitmap decoding. */
    suspend fun ensure(context:Context,media:Media,source:Source?,priority:Int=2):Boolean=withContext(Dispatchers.IO){
        val app=context.applicationContext
        val prefs=ResourcePreferences(app)
        if(prefs.posterMode()==0 || IdentityBackground.playing || IdentityBackground.busy || ProcessTrace.executionPaused.value)return@withContext false
        val engine=CatalogEngine(app)
        val row=engine.dao.playableRow(media.source,media.kind.name,media.id) ?: return@withContext false
        if(posterLocator(engine.crypto,media)!=posterLocator(engine.crypto,engine.crypto.media(row)))return@withContext false
        if(read(engine.db,engine.crypto,row)!=null)return@withContext true
        if(failed(app,engine.crypto,media))return@withContext false
        val reading=loadProviderFingerprint(app,media,source,row.generation);val fp=reading.fingerprint
        if(fp==null){
            // No such picture, or one that says nothing: not again for every time that its title comes by.
            RecentMetadataChecks.completed(MetadataCacheDb.get(app),listOf(RecentMetadataChecks.posterKey(posterLocator(engine.crypto,media))),
                wait=if(reading.settled)RecentMetadataChecks.TTL else RecentMetadataChecks.RETRY)
            return@withContext false
        }
        persist(app,engine,media,row.generation,fp,priority)
    }

    private suspend fun persist(app:Context,engine:CatalogEngine,media:Media,generation:String,fp:PosterFingerprint,priority:Int):Boolean{
        val prefs=ResourcePreferences(app)
        if(prefs.posterMode()==0 || IdentityBackground.playing || IdentityBackground.busy)return false
        // Bounded wait rather than dropping every callback during normal PMII activity.
        return withTimeoutOrNull(2500L){
            CatalogEngine.gate.lock()
            try{
                val dao=engine.db.identityIndex();val crypto=engine.crypto
                IdentityPublication.mutateScoped{
                    engine.db.withTransaction{
                        if(prefs.posterMode()==0 || IdentityBackground.playing || IdentityBackground.busy)return@withTransaction false
                        val row=engine.dao.playableRow(media.source,media.kind.name,media.id) ?: return@withTransaction false
                        val locator=posterLocator(crypto,media)
                        if(row.generation!=generation || locator!=posterLocator(crypto,crypto.media(row)))return@withTransaction false
                        val old=dao.poster(row.source,row.kind,row.id)
                        val base=PosterEvidenceRow(row.source,row.kind,row.id,row.generation,locator,PosterMatching.VERSION,byteArrayOf())
                        if(old!=null && old.generation==row.generation && old.locator==locator && old.algorithm==PosterMatching.VERSION &&
                            runCatching{crypto.open(posterAad(old),old.sealed)==fp.encode()}.getOrDefault(false))return@withTransaction true
                        if((old==null || old.algorithm!=PosterMatching.VERSION) && !permitsGrowth(dao,prefs,old!=null))return@withTransaction false
                        dao.unpublish(row.kind,row.identityTitle)
                        dao.putPoster(base.copy(sealed=crypto.seal(posterAad(base),fp.encode())))
                        val existing=dao.pending(row.kind,row.identityTitle)
                        dao.putPending(listOf(PendingIdentity(row.kind,row.identityTitle,maxOf(existing?.priority ?: 0,priority.coerceIn(0,2)),existing?.queuedAt ?: System.currentTimeMillis())));dao.trimQueue()
                        changes.value=changes.value+1L
                        true
                    }
                }
            }finally{CatalogEngine.gate.unlock()}
        } ?: false
    }
    suspend fun read(db:CatalogDb,crypto:CatalogCrypto,row:VisibleCatalog):PosterFingerprint?{
        val p=db.identityIndex().poster(row.source,row.kind,row.id) ?: return null
        if(p.algorithm!=PosterMatching.VERSION)return null
        return runCatching{
            if(p.locator!=posterLocator(crypto,crypto.media(row)))null else PosterFingerprint.decode(crypto.open(posterAad(p),p.sealed))
        }.getOrNull()
    }
}
