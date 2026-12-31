package nl.streamcore

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.*

/**
 * Fetched texts, pictures, scores and lists are borrowed: a source may correct them, and may limit how long they are
 * kept. What is in use is fetched again in time; the rest goes after [KEEP], also when the add-on is gone.
 * The match itself, favourites, the watchlist and everything else that the user chose stay.
 */
internal object MetadataRetention{
    const val DAY=86_400_000L
    const val KEEP=150*DAY
    /** Early enough to notice a source or device that is away for a month. */
    const val REFRESH=120*DAY
    suspend fun run(context:Context){
        while(currentCoroutineContext().isActive){
            try{withContext(Dispatchers.IO){
                sweep(MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto(),CatalogDb.open(context)),MetadataCacheDb.get(context),CatalogDb.open(context))
            }}catch(e:CancellationException){throw e}catch(_:Exception){}
            delay(12*3_600_000L)
        }
    }
    suspend fun sweep(cache:MetadataCache,md:MetadataCacheDb,db:CatalogDb,now:Long=System.currentTimeMillis()){
        cache.expire(now-KEEP)
        md.ratings().prune(now-KEEP)
        md.people().prune(now-KEEP)
        db.withTransaction{
            // An emptied list is due at once, so it fills again as soon as its source answers.
            db.collections().expireItems(now-KEEP);db.collections().expireLists(now-KEEP)
            db.filmSeries().expireItems(now-KEEP);db.filmSeries().expireSeries(now-KEEP)
        }
    }
}
