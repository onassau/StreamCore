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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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

internal fun compactVotes(votes:Int,locale:Locale=Locale.getDefault()):String{
    if(votes<100)return NumberFormat.getIntegerInstance(locale).format(votes)
    val millions=votes>=999_950
    val divisor=if(millions)1_000_000 else 1000
    val number=java.math.BigDecimal.valueOf(votes.toLong()).divide(java.math.BigDecimal.valueOf(divisor.toLong()),1,java.math.RoundingMode.HALF_UP)
    val format=NumberFormat.getNumberInstance(locale).apply{minimumFractionDigits=0;maximumFractionDigits=1;isGroupingUsed=false}
    return format.format(number)+if(millions)"m" else "k"
}
internal data class MetadataCardText(val title:String,val detail:String,val accessibleDetail:String=detail)
internal fun metadataCardText(media:Media,record:MetadataRecord?,full:Boolean=false,learned:Set<String> = emptySet()):MetadataCardText {
    val accepted=record?.takeIf{it.kind==media.kind.name && it.valid()}
    val identity=media.presentationIdentity(learned)
    val year=accepted?.year ?: identity.year
    fun label(expanded:Boolean)=buildList{
        year?.let{add(it.toString())}
        accepted?.rating?.takeIf{accepted.votes!=0}?.let{add("★ "+String.format(Locale.getDefault(),"%.1f",it)+(if(expanded)"/10" else ""))}
        if(expanded || !media.hasDetails())accepted?.votes?.let{add(if(expanded)NumberFormat.getIntegerInstance().format(it)+" stemmen" else compactVotes(it))}
    }.joinToString(" · ")
    return MetadataCardText(accepted?.title ?: if(media.kind==MediaKind.MOVIE || media.kind==MediaKind.SERIES)identity.title else media.displayTitle(),label(full),label(true))
}
internal data class MetadataVisual(val record:MetadataRecord,val poster:ImageBitmap?,val stale:Boolean=false)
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
    val key=remember(media.source,media.kind,media.id,media.title,media.releaseDate,media.providerYear,language){metadataCacheKey(media,language)}
    var visual by remember(key,media.providerYear){mutableStateOf<MetadataVisual?>(null)}
    LaunchedEffect(key,media.providerYear){
        try{
            val cache=withContext(Dispatchers.IO){VisibleMetadataCache.get(context)}
            cache.watch(key).collectLatest{row->
                val previous=visual
                visual=if(row==null)null else withContext(Dispatchers.IO){
                    val remembered=cache.match(key)
                    cache.decode(row)?.takeIf{it.kind==media.kind.name && (remembered==null || remembered.sourceYear==media.identity().year)}?.let{
                        MetadataVisual(it,if(previous?.record?.posterBase64==it.posterBase64)previous?.poster else decodeMetadataPoster(it.posterBase64)?.asImageBitmap(),row.expiresAt<=System.currentTimeMillis())
                    }
                }
                if(row!=null && visual!=null && row.expiresAt>System.currentTimeMillis()){
                    delay((row.expiresAt-System.currentTimeMillis()).coerceIn(1L,MetadataProtocol.TTL))
                    visual=visual?.copy(stale=true)
                }
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){visual=null}
    }
    return visual
}

@Composable internal fun MetadataCardArtwork(media:Media,source:Source?,visual:MetadataVisual?,modifier:Modifier=Modifier){
    val context=LocalContext.current.applicationContext
    val revision by PosterChoiceStore.changes.collectAsState()
    val publication by IdentityPublication.session.collectAsState()
    var chosen by remember(media,source,revision,publication){mutableStateOf<Pair<Media,Source>?>(null)}
    LaunchedEffect(media,source,revision,publication){
        if(source?.enabled==true && PosterChoiceStore.has(context,media)){
            chosen=try{withContext(Dispatchers.IO){PosterChoiceStore.provider(context,media)}}catch(e:CancellationException){throw e}catch(_:Exception){null}
        }
    }
    val selected=chosen
    if(selected!=null){ProviderArtwork(selected.first,selected.second,modifier);return}
    val poster=visual?.poster
    androidx.compose.animation.Crossfade(targetState=poster.takeIf{source?.enabled==true && source.id==media.source},
        modifier=modifier,animationSpec=androidx.compose.animation.core.tween(180),label="poster") { image->
        if(image!=null)Image(image,contentDescription=null,modifier=Modifier.fillMaxSize().clip(MaterialTheme.shapes.small),contentScale=ContentScale.Fit)
        else ProviderArtwork(media,source,Modifier.fillMaxSize())
    }
}

@Composable internal fun MetadataPosterPreview(encoded:String?){
    var poster by remember(encoded){mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(encoded){
        poster=withContext(Dispatchers.IO){decodeMetadataPoster(encoded)?.asImageBitmap()}
    }
    poster?.let{Image(it,contentDescription=null,modifier=Modifier.width(90.dp).height(135.dp),contentScale=ContentScale.Fit)}
}

@Composable internal fun MetadataCardDetails(text:MetadataCardText){
    if(text.detail.isNotBlank())Text(text.detail,modifier=Modifier.semantics{contentDescription=text.accessibleDetail},style=MaterialTheme.typography.labelSmall,
        maxLines=1,overflow=TextOverflow.Ellipsis)
}

@Composable internal fun rememberMetadataCardText(media:Media,record:MetadataRecord?,full:Boolean=false):MetadataCardText{
    val learned=rememberTitleRules()
    return remember(media,record,full,learned){metadataCardText(media,record,full,learned)}
}
