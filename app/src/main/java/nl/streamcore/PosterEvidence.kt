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
    val small=Bitmap.createScaledBitmap(bitmap,32,32,true)
    return try{
        val rgb=IntArray(1024);small.getPixels(rgb,0,32,0,0,32,32)
        if(rgb.any{it ushr 24 !=255})null
        else PosterMatching.fingerprint(DoubleArray(1024){i->
            val p=rgb[i];.299*((p shr 16) and 255)+.587*((p shr 8) and 255)+.114*(p and 255)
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
    private suspend fun permitsGrowth(dao:ProgressiveIdentityDao,prefs:ResourcePreferences):Boolean{
        val now=android.os.SystemClock.elapsedRealtime();val limit=prefs.budgetMiB()*MIB
        if(sampledLimit!=limit || now-budgetSampleAt>=2000L){
            budgetEstimate=dao.estimatedBytes();budgetCount=dao.posterCount()
            sampledLimit=limit;budgetSampleAt=now
        }
        if(budgetCount>=100_000 || budgetEstimate+2048>limit)return false
        budgetEstimate+=2048;budgetCount++
        return true
    }
    private val slots=Semaphore(2)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    fun observe(context:Context,media:Media,bitmap:Bitmap){
        val app=context.applicationContext
        if(media.kind !in setOf(MediaKind.MOVIE,MediaKind.SERIES) || ResourcePreferences(app).posterMode()==0 ||
            IdentityBackground.playing || IdentityBackground.busy || !slots.tryAcquire())return
        scope.launch{
            try{
                val fp=runCatching{bitmapFingerprint(bitmap)}.getOrNull()
                withContext(Dispatchers.IO){
                    val prefs=ResourcePreferences(app)
                    if(prefs.posterMode()==0 || IdentityBackground.playing || IdentityBackground.busy || !CatalogEngine.gate.tryLock())return@withContext
                    try{
                        val engine=CatalogEngine(app);val dao=engine.db.identityIndex();val crypto=engine.crypto
                        IdentityPublication.mutateScoped{
                            engine.db.withTransaction{
                                if(prefs.posterMode()==0)return@withTransaction
                                val row=engine.dao.playableRow(media.source,media.kind.name,media.id) ?: return@withTransaction
                                val locator=posterLocator(crypto,media)
                                if(locator!=posterLocator(crypto,crypto.media(row)))return@withTransaction
                                val old=dao.poster(row.source,row.kind,row.id)
                                val base=PosterEvidenceRow(row.source,row.kind,row.id,row.generation,locator,PosterMatching.VERSION,byteArrayOf())
                                if(fp!=null && old!=null && old.generation==row.generation && old.locator==locator && old.algorithm==PosterMatching.VERSION &&
                                    runCatching{crypto.open(posterAad(old),old.sealed)==fp.encode()}.getOrDefault(false))return@withTransaction
                                if(fp==null && old==null)return@withTransaction
                                dao.unpublish(row.kind,row.identityTitle)
                                if(fp==null)dao.removePoster(row.source,row.kind,row.id)
                                else if(old!=null || (permitsGrowth(dao,prefs))){
                                    dao.putPoster(base.copy(sealed=crypto.seal(posterAad(base),fp.encode())))
                                }else return@withTransaction
                                dao.putPending(listOf(PendingIdentity(row.kind,row.identityTitle,2,System.currentTimeMillis())));dao.trimQueue();changes.value=changes.value+1L
                            }
                        }
                    }finally{CatalogEngine.gate.unlock()}
                }
            }catch(e:CancellationException){throw e}catch(_:Exception){/* optional evidence, fail closed */}
            finally{slots.release()}
        }
    }
    suspend fun read(db:CatalogDb,crypto:CatalogCrypto,row:VisibleCatalog):PosterFingerprint?{
        val p=db.identityIndex().poster(row.source,row.kind,row.id) ?: return null
        if(p.generation!=row.generation || p.algorithm!=PosterMatching.VERSION)return null
        return runCatching{
            if(p.locator!=posterLocator(crypto,crypto.media(row)))null else PosterFingerprint.decode(crypto.open(posterAad(p),p.sealed))
        }.getOrNull()
    }
}
