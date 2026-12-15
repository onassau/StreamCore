package nl.streamcore

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale

/** Optional poster is inline, bounded, and supplied by an explicitly chosen extension.
 * No URI, network request, dynamic loader or third-party dependency is involved. */
internal fun safePosterBytes(bytes:ByteArray?,landscape:Boolean=false):ByteArray? {
    if(bytes==null || bytes.isEmpty() || bytes.size>MetadataProtocol.MAX_POSTER_BYTES)return null
    // Accept only ordinary static JPEG and PNG; reject all other container formats.
    val jpeg=bytes.size>=3 && bytes[0]==0xff.toByte() && bytes[1]==0xd8.toByte() && bytes[2]==0xff.toByte()
    val pngSignature=byteArrayOf(0x89.toByte(),0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a)
    val png=bytes.size>=8 && bytes.copyOfRange(0,8).contentEquals(pngSignature)
    if(!jpeg && !png)return null
    return try{
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
        bytes.takeIf{bounds.outWidth in 1..(if(landscape)768 else 512) && bounds.outHeight in 1..(if(landscape)512 else 768) &&
            bounds.outMimeType in setOf("image/jpeg","image/png")}
    }catch(_:Exception){null}
}
internal fun safePosterBase64(bytes:ByteArray?,landscape:Boolean=false):String? =
    safePosterBytes(bytes,landscape)?.let{Base64.encodeToString(it,Base64.NO_WRAP)}

internal fun decodeMetadataPoster(encoded:String?,landscape:Boolean=false):Bitmap? {
    if(encoded.isNullOrBlank() || encoded.length>MetadataProtocol.MAX_POSTER_BASE64)return null
    return try{
        val bytes=safePosterBytes(Base64.decode(encoded,Base64.NO_WRAP),landscape) ?: return null
        BitmapFactory.decodeByteArray(bytes,0,bytes.size)
    }catch(_:Exception){null}
}

internal data class MetadataCardText(val title:String,val detail:String)
internal fun metadataCardText(media:Media,record:MetadataRecord?):MetadataCardText {
    val accepted=record?.takeIf{it.kind==media.kind.name && it.valid()}
    val identity=media.identity()
    val year=accepted?.year ?: identity.year
    val detail=buildList{
        year?.let{add(it.toString())}
        accepted?.rating?.takeIf{accepted.votes!=0}?.let{add("★ "+String.format(Locale.getDefault(),"%.1f",it)+"/10")}
        accepted?.votes?.let{add(NumberFormat.getIntegerInstance().format(it)+" stemmen")}
    }.joinToString(" · ")
    return MetadataCardText(accepted?.title ?: if(media.kind==MediaKind.MOVIE || media.kind==MediaKind.SERIES)identity.title else media.displayTitle(),detail)
}
internal data class MetadataVisual(val record:MetadataRecord,val poster:ImageBitmap?)
private object VisibleMetadataCache {
    @Volatile private var instance:MetadataCache?=null
    fun get(context:Context):MetadataCache=instance ?: synchronized(this){
        instance ?: MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto()).also{instance=it}
    }
}

/** Only composed movie/series cards observe a single indexed key. Never scan or enrich a whole catalog. */
@Composable internal fun rememberMetadataVisual(media:Media):MetadataVisual? {
    if(media.kind!=MediaKind.MOVIE && media.kind!=MediaKind.SERIES)return null
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    val key=remember(media.source,media.kind,media.id,media.title,media.releaseDate,language){metadataCacheKey(media,language)}
    var visual by remember(key){mutableStateOf<MetadataVisual?>(null)}
    LaunchedEffect(key){
        try{
            val cache=withContext(Dispatchers.IO){VisibleMetadataCache.get(context)}
            cache.watch(key).collectLatest{row->
                visual=if(row==null)null else withContext(Dispatchers.IO){
                    cache.decode(row)?.takeIf{it.kind==media.kind.name}?.let{
                        MetadataVisual(it,decodeMetadataPoster(it.posterBase64)?.asImageBitmap())
                    }
                }
                if(row!=null && visual!=null){
                    delay((row.expiresAt-System.currentTimeMillis()).coerceIn(0L,MetadataProtocol.TTL))
                    visual=null
                }
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){visual=null}
    }
    return visual
}

@Composable internal fun MetadataCardArtwork(media:Media,source:Source?,visual:MetadataVisual?,modifier:Modifier=Modifier){
    val poster=visual?.poster
    if(poster!=null && source?.enabled==true && source.id==media.source){
        Image(poster,contentDescription=null,modifier=modifier.clip(MaterialTheme.shapes.small),contentScale=ContentScale.Fit)
    }else ProviderArtwork(media,source,modifier)
}

@Composable internal fun MetadataPosterPreview(encoded:String?){
    var poster by remember(encoded){mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(encoded){
        poster=withContext(Dispatchers.IO){decodeMetadataPoster(encoded)?.asImageBitmap()}
    }
    poster?.let{Image(it,contentDescription=null,modifier=Modifier.width(90.dp).height(135.dp),contentScale=ContentScale.Fit)}
}

@Composable internal fun MetadataCardDetails(text:MetadataCardText){
    if(text.detail.isNotBlank())Text(text.detail,style=MaterialTheme.typography.labelSmall,
        maxLines=1,overflow=TextOverflow.Ellipsis)
}
