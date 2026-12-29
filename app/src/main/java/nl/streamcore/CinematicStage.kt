package nl.streamcore

import android.animation.ValueAnimator
import android.content.Context
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.roundToInt

/** One full-bleed picture behind the root chrome. Page and scroll are read while drawing only,
 * so swiping and scrolling never recompose the catalog. */
internal class StageScene(images:List<ImageBitmap?>,val strength:Float=1f,
    val page:()->Float={0f},val scroll:()->Float={0f},val light:()->Float={1f}){
    /** Pictures that join around the one in view do not make another scene, so nothing fades. */
    var images by mutableStateOf(images)
}

internal class CinematicStage{
    var scene by mutableStateOf<StageScene?>(null);private set
    private var owner:Any?=null
    fun show(token:Any,next:StageScene){owner=token;scene=next}
    /** A leaving screen can never wipe the picture of the screen that replaced it. */
    fun clear(token:Any){if(owner===token){owner=null;scene=null}}
}
internal val LocalCinematicStage=staticCompositionLocalOf<CinematicStage?>{null}

/** Portion of the picture (0..1) that remains visible after scrolling [offset] over [height]. */
internal fun stageVisibility(offset:Float,height:Float):Float=
    if(height<=0f)0f else (1f-offset.coerceAtLeast(0f)/(height*.85f)).coerceIn(0f,1f)

internal data class StageCrop(val x:Int,val y:Int,val width:Int,val height:Int)
/** Center crop horizontally; keep faces, which are usually in the upper part, when cropping vertically. */
internal fun stageCrop(imageWidth:Int,imageHeight:Int,targetWidth:Float,targetHeight:Float):StageCrop{
    if(imageWidth<=0 || imageHeight<=0 || targetWidth<=0f || targetHeight<=0f)return StageCrop(0,0,imageWidth.coerceAtLeast(0),imageHeight.coerceAtLeast(0))
    val target=targetWidth/targetHeight
    return if(imageWidth.toFloat()/imageHeight>target){
        val w=(imageHeight*target).roundToInt().coerceIn(1,imageWidth)
        StageCrop((imageWidth-w)/2,0,w,imageHeight)
    }else{
        val h=(imageWidth/target).roundToInt().coerceIn(1,imageHeight)
        StageCrop(0,((imageHeight-h)*.2f).roundToInt(),imageWidth,h)
    }
}

internal fun DrawScope.drawCropped(image:ImageBitmap,left:Float,top:Float,width:Float,height:Float,alpha:Float){
    if(alpha<=0f || width<1f || height<1f)return
    val crop=stageCrop(image.width,image.height,width,height)
    drawImage(image,IntOffset(crop.x,crop.y),IntSize(crop.width,crop.height),
        IntOffset(left.roundToInt(),top.roundToInt()),IntSize(width.roundToInt(),height.roundToInt()),alpha,filterQuality=FilterQuality.Medium)
}

@Composable internal fun CinematicBackdrop(stage:CinematicStage,modifier:Modifier=Modifier){
    val background=MaterialTheme.colorScheme.background
    val glow=stageGlow()
    Crossfade(stage.scene,modifier.fillMaxSize(),tween(420),label="cinematic stage"){scene->
        if(scene!=null)Spacer(Modifier.fillMaxSize().drawWithCache{
            val wide=size.width>size.height
            val left=if(wide)(size.width*.26f).roundToInt().toFloat() else 0f
            val width=size.width-left
            val height=if(wide)size.height else minOf(size.width*1.25f,size.height*.7f)
            val fade=Brush.verticalGradient(0f to background.copy(alpha=.62f),.2f to background.copy(alpha=.18f),
                .48f to background.copy(alpha=.1f),.78f to background.copy(alpha=.72f),1f to background,startY=0f,endY=height)
            val side=Brush.horizontalGradient(0f to background,.04f to background,1f to Color.Transparent,startX=left,endX=left+width*.55f)
            val light=glow(Size(size.width,height))
            onDrawBehind{
                val offset=scene.scroll()
                val visible=stageVisibility(offset,height)*scene.strength*scene.light()
                val images=scene.images
                if(visible<=0f || images.isEmpty())return@onDrawBehind
                val page=scene.page().coerceIn(0f,images.lastIndex.toFloat())
                val first=floor(page).toInt()
                val part=page-first
                clipRect(left,0f,size.width,size.height){
                    translate(top=-offset*.45f){
                        // Slight overscan leaves room for the horizontal drift between two titles.
                        val extra=width*.04f
                        fun picture(image:ImageBitmap?,x:Float,alpha:Float){
                            if(image!=null)drawCropped(image,x,0f,width+extra*2,height,alpha)
                            else drawRect(light,Offset(x,0f),Size(width+extra*2,height),alpha)
                        }
                        picture(images[first],left-extra-part*extra,visible)
                        if(part>0f)picture(images[first+1],left-extra+(1f-part)*extra,visible*part)
                        drawRect(fade,Offset(left-extra,0f),Size(width+extra*2,height+1f))
                        if(wide)drawRect(side,Offset(left,0f),Size(width,height+1f))
                    }
                }
            }
        })
    }
}

/** Brand light for a title without any artwork, so Core looks finished without optional add-ons. */
@Composable internal fun stageGlow():(Size)->Brush{
    val violet=MaterialTheme.colorScheme.secondaryContainer
    val cyan=MaterialTheme.colorScheme.primaryContainer
    val background=MaterialTheme.colorScheme.background
    return remember(violet,cyan,background){{size:Size->Brush.linearGradient(0f to cyan,.45f to violet,1f to background,start=Offset.Zero,end=Offset(size.width,size.height))}}
}

internal fun motionEnabled():Boolean=ValueAnimator.areAnimatorsEnabled()

/** RAM only and bounded; identical artwork is decoded once per visit instead of once per appearance. */
internal object BackdropMemory{
    private val limit=(Runtime.getRuntime().maxMemory()/12).coerceIn(4L*1024*1024,24L*1024*1024).toInt()
    private val images=object:LruCache<String,ImageBitmap>(limit){
        override fun sizeOf(key:String,value:ImageBitmap)=value.width*value.height*4+key.length
    }
    fun peek(encoded:String?):ImageBitmap?=encoded?.let(images::get)
    suspend fun load(encoded:String?):ImageBitmap?{
        if(encoded.isNullOrBlank())return null
        return images.get(encoded) ?: withContext(Dispatchers.Default){
            decodeMetadataPoster(encoded,landscape=true)?.let{it.prepareToDraw();it.asImageBitmap()}
        }?.also{images.put(encoded,it)}
    }
}

@Composable internal fun rememberBackdrop(encoded:String?):ImageBitmap?{
    var image by remember(encoded){mutableStateOf(BackdropMemory.peek(encoded))}
    LaunchedEffect(encoded){if(image==null)image=BackdropMemory.load(encoded)}
    return image
}

/** [kept]: the title of an earlier visit, which was there before the rails were. */
internal data class HeroTitle(val media:Media,val record:MetadataRecord?,val image:ImageBitmap?,val kept:Boolean=false)

/** Reads locally retained, accepted metadata only. A billboard never starts a lookup. */
internal suspend fun localHero(context:Context,media:Media,language:String):HeroTitle?{
    if(!media.hasDetails())return null
    return try{
        withContext(Dispatchers.IO){acceptedMetadata(context,media,language)}?.let{record->
            HeroTitle(media,record,BackdropMemory.load(record.details?.backdropBase64))
        }
    }catch(e:CancellationException){throw e}catch(_:Exception){null}
}

/** Flat lists: a softer picture of the first title in view, replaced once scrolling rests. */
@Composable internal fun AmbientStage(active:Boolean,first:()->Media?,scrolling:()->Boolean){
    val stage=LocalCinematicStage.current ?: return
    val context=LocalContext.current.applicationContext
    val token=remember{Any()}
    val currentFirst by rememberUpdatedState(first)
    val currentScrolling by rememberUpdatedState(scrolling)
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    LaunchedEffect(stage,active,language){
        if(!active){stage.clear(token);return@LaunchedEffect}
        var shown:ImageBitmap?=null
        snapshotFlow{if(currentScrolling())null else currentFirst()}.collectLatest{media->
            if(media==null)return@collectLatest
            delay(140L)
            val image=localHero(context,media,language)?.image ?: return@collectLatest
            if(image!==shown){shown=image;stage.show(token,StageScene(listOf(image),.6f))}
        }
    }
    DisposableEffect(stage,token){onDispose{stage.clear(token)}}
}

/** A single known title, for example an opened series. */
@Composable internal fun TitleStage(visual:MetadataVisual?,scroll:()->Float={0f}){
    val stage=LocalCinematicStage.current ?: return
    val token=remember{Any()}
    val image=rememberBackdrop(visual?.record?.details?.backdropBase64) ?: visual?.poster
    DisposableEffect(stage,image){
        if(image!=null)stage.show(token,StageScene(listOf(image),.7f,scroll=scroll))
        onDispose{stage.clear(token)}
    }
}
