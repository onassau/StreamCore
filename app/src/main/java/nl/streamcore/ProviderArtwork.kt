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
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import okhttp3.OkHttpClient
import okhttp3.Dispatcher
import okhttp3.ResponseBody
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Use only the artwork already supplied by an enabled source; never add account credentials. */
internal fun artworkUrl(media:Media,source:Source?):String? {
    if(source==null || !source.enabled || source.id!=media.source || media.logo.isBlank() || media.logo.length>4096)return null
    return runCatching { validateUrl(media.logo,source.allowHttp).toASCIIString() }.getOrNull()
}

internal fun artworkCacheKey(media:Media,url:String):String=stableId("artwork",media.source,url)

private object ArtworkLoader {
    private const val MAX_BYTES=8L*1024*1024
    @Volatile private var instance:ImageLoader?=null
    fun get(context:Context):ImageLoader=instance ?: synchronized(this){
        instance ?: build(context.applicationContext).also{instance=it}
    }
    private fun build(context:Context):ImageLoader {
        val dispatcher=Dispatcher().apply{maxRequests=6;maxRequestsPerHost=3}
        val client=OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .followRedirects(false).followSslRedirects(false)
            .connectTimeout(8,TimeUnit.SECONDS).readTimeout(12,TimeUnit.SECONDS).callTimeout(20,TimeUnit.SECONDS)
            .addInterceptor{chain->
                val response=chain.proceed(chain.request())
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
            }.build()
        return ImageLoader.Builder(context)
            .okHttpClient(client)
            .memoryCache{MemoryCache.Builder(context).maxSizePercent(0.12).build()}
            // Provider image URLs may contain credentials. Do not persist requests or artwork.
            .diskCache(null)
            .respectCacheHeaders(true)
            .build()
    }
}

@Composable
fun ProviderArtwork(media:Media,source:Source?,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val fallback=rememberVectorPainter(when(media.kind){
        MediaKind.TV->Icons.Default.LiveTv
        MediaKind.SERIES->Icons.Default.VideoLibrary
        else->Icons.Default.Movie
    })
    val url=remember(media.logo,media.source,source){artworkUrl(media,source)}
    val request=remember(url,media.source,context){
        ImageRequest.Builder(context).data(url)
            .memoryCacheKey(url?.let{artworkCacheKey(media,it)})
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
    }
    val loader=remember(context){ArtworkLoader.get(context)}
    AsyncImage(model=request,imageLoader=loader,contentDescription=null,
        modifier=modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant),
        placeholder=fallback,error=fallback,fallback=fallback,
        contentScale=ContentScale.Fit)
}
