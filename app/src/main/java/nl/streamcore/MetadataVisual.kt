package nl.streamcore

import androidx.compose.ui.semantics.clearAndSetSemantics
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
private fun latin(text:String):Boolean?=text.codePoints().filter(Character::isLetter).toArray().takeIf{it.isNotEmpty()}
    ?.any{Character.UnicodeScript.of(it)==Character.UnicodeScript.LATIN}
/** Every language of the app is written in Latin script. A title that has only its original script says less than the one of the [own] source. */
internal fun readableTitle(title:String,own:String):String=if(latin(title)==false && latin(own)==true)own else title
internal fun metadataCardText(media:Media,record:MetadataRecord?,full:Boolean=false,learned:Set<String> = emptySet()):MetadataCardText {
    val accepted=record?.takeIf{it.kind==media.kind.name && it.valid()}
    val identity=media.presentationIdentity(learned)
    val year=accepted?.year ?: identity.year
    fun label(expanded:Boolean,spoken:Boolean=false)=buildList{
        year?.let{add(it.toString())}
        accepted?.rating?.takeIf{accepted.votes!=0}?.let{add("★ "+String.format(Locale.getDefault(),"%.1f",it)+(if(expanded)"/10" else ""))}
        if(accepted?.scorePending==true)add(if(spoken)tr("Beoordeling laden…") else "★ …")
        if(expanded || !media.hasDetails())accepted?.votes?.let{add(if(expanded)NumberFormat.getIntegerInstance().format(it)+tr(" stemmen") else compactVotes(it))}
        if(expanded && accepted?.rating!=null)accepted.scoreSource?.let{add(it)}
    }.joinToString(" · ")
    val own=if(media.kind==MediaKind.MOVIE || media.kind==MediaKind.SERIES)identity.title else media.displayTitle()
    return MetadataCardText(accepted?.title?.let{readableTitle(it,own)} ?: own,label(full),label(true,true))
}
internal data class MetadataVisual(val record:MetadataRecord,val poster:ImageBitmap?,val stale:Boolean=false)
internal object VisibleMetadataCache {
    @Volatile private var instance:MetadataCache?=null
    fun get(context:Context):MetadataCache=instance ?: synchronized(this){
        instance ?: MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto()).also{instance=it}
    }
}

/** RAM only, bounded by artwork size. A card that scrolls back shows its last known state at once;
 * the observed row still corrects or removes it. */
private object VisualMemory {
    private val limit=(Runtime.getRuntime().maxMemory()/10).coerceIn(6L*1024*1024,40L*1024*1024).toInt()
    private val visuals=object:android.util.LruCache<String,MetadataVisual>(limit){
        override fun sizeOf(key:String,value:MetadataVisual)=1024+(value.poster?.let{it.width*it.height*4} ?: 0)+
            (value.record.posterBase64?.length ?: 0)+(value.record.details?.backdropBase64?.length ?: 0)
    }
    fun get(key:String):MetadataVisual?=visuals.get(key)
    fun put(key:String,value:MetadataVisual?){if(value==null)visuals.remove(key) else visuals.put(key,value)}
}
private fun acceptedFor(media:Media,record:MetadataRecord?,remembered:RememberedMetadataMatch?)=
    record?.takeIf{it.kind==media.kind.name && (remembered==null || remembered.sourceYear==media.identity().year)}
internal suspend fun acceptedMetadata(context:Context,media:Media,language:String):MetadataRecord?{
    val cache=VisibleMetadataCache.get(context)
    val key=metadataCacheKey(media,language)
    return acceptedFor(media,cache.read(key),cache.match(key))?.let{TitleRatings.state.value.apply(key,it)}
}

/** Only composed movie/series cards observe a single indexed key. Never scan or enrich a whole catalog. */
@Composable internal fun rememberMetadataVisual(media:Media):MetadataVisual? {
    if(media.kind!=MediaKind.MOVIE && media.kind!=MediaKind.SERIES)return null
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    val key=remember(media.source,media.kind,media.id,media.title,media.releaseDate,media.providerYear,language){metadataCacheKey(media,language)}
    val memoryKey=key+":"+media.providerYear
    var visual by remember(key,media.providerYear){mutableStateOf(VisualMemory.get(memoryKey))}
    LaunchedEffect(key,media.providerYear){
        try{
            val cache=withContext(Dispatchers.IO){VisibleMetadataCache.get(context)}
            // Room reports every write to the table. Only when this title changed are its pictures read and opened again.
            cache.changes(key).collectLatest{change->
                val row=if(change==null)null else withContext(Dispatchers.IO){cache.row(key)}
                val previous=visual
                visual=if(row==null)null else withContext(Dispatchers.IO){
                    val remembered=cache.match(key)
                    acceptedFor(media,cache.decode(row),remembered)?.let{
                        MetadataVisual(it,if(previous?.record?.posterBase64==it.posterBase64)previous?.poster else decodeMetadataPoster(it.posterBase64)?.also(Bitmap::prepareToDraw)?.asImageBitmap(),row.expiresAt<=System.currentTimeMillis())
                    }
                }
                VisualMemory.put(memoryKey,visual)
                if(row!=null && visual!=null && row.expiresAt>System.currentTimeMillis()){
                    delay((row.expiresAt-System.currentTimeMillis()).coerceAtLeast(1L))
                    visual=visual?.copy(stale=true)
                }
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){VisualMemory.put(memoryKey,null);visual=null}
    }
    val ratings by TitleRatings.state.collectAsState()
    // The place of a score that is on its way stays, instead of a number that changes a moment later.
    return remember(visual,ratings.sources,ratings.scores[key],ratings.without[key],ratings.waits){visual?.let{it.copy(record=ratings.apply(key,it.record,wait=true))}}
}

@Composable internal fun MetadataCardArtwork(media:Media,source:Source?,visual:MetadataVisual?,place:Modifier=Modifier,scale:ContentScale=ContentScale.Fit){
    val modifier=place.onPosterShelf(media)
    val context=LocalContext.current.applicationContext
    val revision by PosterChoiceStore.changes.collectAsState()
    val publication by IdentityPublication.session.collectAsState()
    // The chosen picture stays until the check says otherwise; a new bundle alone is no reason to show another one first.
    var chosen by remember(media.source,media.id,media.kind,source){mutableStateOf<Pair<Media,Source>?>(null)}
    LaunchedEffect(media,source,revision,publication){
        chosen=if(source?.enabled!=true || !PosterChoiceStore.has(context,media))null else{
            try{withContext(Dispatchers.IO){PosterChoiceStore.provider(context,media)}}catch(e:CancellationException){throw e}catch(_:Exception){null}
        }
    }
    val selected=chosen
    if(selected!=null){ProviderArtwork(selected.first,selected.second,modifier,scale);return}
    val poster=visual?.poster
    androidx.compose.animation.Crossfade(targetState=poster.takeIf{source?.enabled==true && source.id==media.source},
        modifier=modifier,animationSpec=androidx.compose.animation.core.tween(180),label="poster") { image->
        if(image!=null)Image(image,contentDescription=null,modifier=Modifier.fillMaxSize().clip(MaterialTheme.shapes.small),contentScale=scale)
        else ProviderArtwork(media,source,Modifier.fillMaxSize(),scale,wanted=poster==null)
    }
}

@Composable internal fun MetadataPosterPreview(encoded:String?){
    var poster by remember(encoded){mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(encoded){
        poster=withContext(Dispatchers.IO){decodeMetadataPoster(encoded)?.asImageBitmap()}
    }
    poster?.let{Image(it,contentDescription=null,modifier=Modifier.width(90.dp).height(135.dp),contentScale=ContentScale.Fit)}
}

@Composable internal fun MetadataCardDetails(text:MetadataCardText,keepLine:Boolean=false){
    if(text.detail.isNotBlank())Text(text.detail,modifier=Modifier.semantics{contentDescription=text.accessibleDetail},style=MaterialTheme.typography.labelSmall,
        maxLines=1,overflow=TextOverflow.Ellipsis)
    else if(keepLine)Text("",Modifier.clearAndSetSemantics{},style=MaterialTheme.typography.labelSmall)
}

@Composable internal fun rememberMetadataCardText(media:Media,record:MetadataRecord?,full:Boolean=false):MetadataCardText{
    val learned=rememberTitleRules()
    return remember(media,record,full,learned){metadataCardText(media,record,full,learned)}
}
