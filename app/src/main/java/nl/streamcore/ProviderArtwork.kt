package nl.streamcore

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Dispatcher
import okhttp3.ResponseBody
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Use only the artwork already supplied by an enabled source; never add account credentials. */
internal fun artworkUrl(media:Media,source:Source?):String? = artworkUrls(media,source).firstOrNull()

internal fun artworkCacheKey(media:Media,url:String):String=stableId("artwork",media.source,url)

private object ArtworkLoader {
    private const val MAX_BYTES=8L*1024*1024
    @Volatile private var instance:ImageLoader?=null
    fun get(context:Context):ImageLoader=instance ?: synchronized(this){
        instance ?: build(context.applicationContext).also{instance=it}
    }
    private fun build(context:Context):ImageLoader {
        val dispatcher=Dispatcher().apply{maxRequests=6;maxRequestsPerHost=6}
        val client=OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .followRedirects(false).followSslRedirects(false)
            .connectTimeout(8,TimeUnit.SECONDS).readTimeout(12,TimeUnit.SECONDS).callTimeout(20,TimeUnit.SECONDS)
            .addInterceptor{chain->
                val original=chain.request()
                var request=original
                var response=chain.proceed(request)
                var redirects=0
                while(response.code in listOf(301,302,303,307,308)){
                    val next=artworkRedirect(original.url,request.url,response.header("Location"))
                    response.close()
                    if(next==null || redirects++>=3)throw IOException("Artwork redirect rejected")
                    request=original.newBuilder().url(next).build()
                    response=chain.proceed(request)
                }
                val body=response.body ?: return@addInterceptor response
                if(body.contentLength()>MAX_BYTES){
                    response.close()
                    throw IOException("Artwork exceeds size limit")
                }
                val limited=object:ResponseBody(){
                    override fun contentType()=body.contentType()
                    override fun contentLength()=body.contentLength()
                    private val bounded:BufferedSource=object:ForwardingSource(body.source()){
                        private var total=0L
                        override fun read(sink:okio.Buffer,byteCount:Long):Long{
                            val read=super.read(sink,minOf(byteCount,MAX_BYTES-total+1))
                            if(read>0){
                                total+=read
                                if(total>MAX_BYTES)throw IOException("Artwork exceeds size limit")
                            }
                            return read
                        }
                    }.buffer()
                    override fun source():BufferedSource=bounded
                }
                response.newBuilder().body(limited).build()
            }.withDemoProvider().build()
        return ImageLoader.Builder(context)
            .okHttpClient(client)
            .components{add(PosterFetcher.Factory(client){PictureStore.get(context)})}
            .memoryCache{MemoryCache.Builder(context).maxSizePercent(0.12).build()}
            // Provider image URLs may contain credentials. Only PictureStore keeps pictures: sealed, and without their address.
            .diskCache(null)
            .respectCacheHeaders(true)
            .build()
    }
}

@Composable
fun ProviderArtwork(media:Media,source:Source?,modifier:Modifier=Modifier,scale:ContentScale=ContentScale.Fit,wanted:Boolean=true) {
    val context=LocalContext.current
    val fallback=rememberVectorPainter(when(media.kind){
        MediaKind.TV->Icons.Default.LiveTv
        MediaKind.SERIES->Icons.Default.VideoLibrary
        else->Icons.Default.Movie
    })
    val urls=remember(media.logo,media.artworkAlternatives,media.kind,media.source,source){artworkUrls(media,source)}
    var index by remember(media.id,media.source,urls){mutableIntStateOf(0)}
    val url=urls.getOrNull(index)
    // The type icon stays small and quiet; only real artwork may fill or crop.
    var loaded by remember(url){mutableStateOf(false)}
    val ask=wanted || loaded
    val request=remember(url,media.source,context,scale,ask){
        ImageRequest.Builder(context).data(url.takeIf{ask})
            .setParameter(POSTER_SETTLE,POSTER_SETTLE_MS,memoryCacheKey=null)
            .memoryCacheKey(url?.let{artworkCacheKey(media,it)})
            .diskCachePolicy(CachePolicy.DISABLED)
            // A cross-fade keeps the scale of the type icon it started from, so a picture that must fill goes without.
            .crossfade(if(scale==ContentScale.Crop)0 else 180)
            .allowHardware(media.kind!=MediaKind.MOVIE && media.kind!=MediaKind.SERIES)
            .build()
    }
    val loader=remember(context){ArtworkLoader.get(context)}
    AsyncImage(model=request,imageLoader=loader,contentDescription=null,
        modifier=modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant),
        placeholder=fallback,error=fallback,fallback=fallback,
        onSuccess={state->
            loaded=true
            if(url==urls.getOrNull(index) && state.result.dataSource!=coil.decode.DataSource.MEMORY_CACHE)(state.result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.let{
                PosterEvidence.observe(context,media,it)
            }
        },
        onError={if(url==urls.getOrNull(index) && index+1<urls.size)index++},
        colorFilter=if(loaded)null else ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.55f)),
        contentScale=if(loaded)scale else ContentScale.Inside)
}

/** Billboard fallback without metadata: the same authorized artwork its card shows, RAM only. */
internal suspend fun loadProviderStage(context:Context,media:Media,source:Source?):androidx.compose.ui.graphics.ImageBitmap? =
    withTimeoutOrNull(8000L){
        val url=artworkUrl(media,source) ?: return@withTimeoutOrNull null
        val request=ImageRequest.Builder(context).data(url).size(720,1080)
            .memoryCacheKey(stableId("stage",artworkCacheKey(media,url)))
            .diskCachePolicy(CachePolicy.DISABLED).allowHardware(false).build()
        val result=ArtworkLoader.get(context).execute(request) as? SuccessResult ?: return@withTimeoutOrNull null
        (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.asImageBitmap()
    }

/** [settled]: every picture was opened or refused by the server, so trying again soon gives the same answer. */
internal data class FingerprintReading(val fingerprint:PosterFingerprint?,val settled:Boolean)
/** At most the first two authorized original artwork URLs, only from explicit detail work.
 * Generation-keyed RAM cache avoids accepting an old decoded poster after an import. */
internal suspend fun loadProviderFingerprint(context:Context,media:Media,source:Source?,generation:String):FingerprintReading =
    withTimeoutOrNull(8000L){
        var settled=true
        for(url in artworkUrls(media,source).take(2)){
            val request=ImageRequest.Builder(context).data(url).size(192,288)
                .memoryCacheKey(stableId("poster-detail",artworkCacheKey(media,url),generation))
                .diskCachePolicy(CachePolicy.DISABLED).allowHardware(false).build()
            val result=ArtworkLoader.get(context).execute(request).let{r->
                if(r is coil.request.ErrorResult && r.throwable is IOException && r.throwable !is ArtworkRefused)settled=false
                r as? SuccessResult
            } ?: continue
            val bitmap=(result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: continue
            val fp=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){bitmapFingerprint(bitmap)}
            if(fp!=null)return@withTimeoutOrNull FingerprintReading(fp,true)
        }
        FingerprintReading(null,settled)
    } ?: FingerprintReading(null,false)

/** The same picture as on the card, once, to keep with a title on this device. */
internal suspend fun offlineArtwork(context:Context,media:Media,source:Source?):android.graphics.Bitmap?{
    val url=artworkUrls(media,source).firstOrNull() ?: return null
    val result=ArtworkLoader.get(context).execute(ImageRequest.Builder(context).data(url).memoryCacheKey(artworkCacheKey(media,url)).diskCachePolicy(CachePolicy.DISABLED).allowHardware(false).build())
    return (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
}
