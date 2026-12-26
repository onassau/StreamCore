package nl.streamcore

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun ArtworkViewer(media:Media,source:Source?,visual:MetadataVisual?,backdrop:ImageBitmap?,initialPage:Int,onClose:()->Unit){
    val count=if(backdrop!=null)2 else 1
    val pager=rememberPagerState(initialPage=initialPage.coerceIn(0,count-1)){count}
    val scope=rememberCoroutineScope()
    var zoom by remember(pager.currentPage){mutableFloatStateOf(1f)}
    var pan by remember(pager.currentPage){mutableStateOf(Offset.Zero)}
    BackScreenChrome()
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)){
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clipToBounds()){
            val w=constraints.maxWidth.toFloat()
            val h=constraints.maxHeight.toFloat()
            val gesture=rememberTransformableState{factor,delta,_->
                zoom=(zoom*factor).coerceIn(1f,5f)
                val x=w*(zoom-1f)/2f
                val y=h*(zoom-1f)/2f
                pan=Offset((pan.x+delta.x).coerceIn(-x,x),(pan.y+delta.y).coerceIn(-y,y))
            }
            HorizontalPager(pager,modifier=Modifier.fillMaxSize(),userScrollEnabled=zoom<=1f){page->
                Box(Modifier.fillMaxSize().transformable(gesture,canPan={zoom>1f}).graphicsLayer{
                    if(page==pager.currentPage){scaleX=zoom;scaleY=zoom;translationX=pan.x;translationY=pan.y}
                },contentAlignment=Alignment.Center){
                    val image=if(page==0)visual?.poster else backdrop
                    if(image!=null)Image(image,if(page==0)tr("Poster") else tr("Achtergrondillustratie"),Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                    else ProviderArtwork(media,source,Modifier.fillMaxSize())
                }
            }
            IconButton(onClick=onClose,modifier=Modifier.align(Alignment.TopEnd)){Icon(Icons.Default.Close,tr("Sluiten"),tint=Color.White)}
            if(count>1){
                IconButton(onClick={scope.launch{pager.animateScrollToPage(pager.currentPage-1)}},enabled=pager.currentPage>0,modifier=Modifier.align(Alignment.CenterStart)){
                    Icon(Icons.Default.ChevronLeft,tr("Vorige afbeelding"),tint=Color.White.copy(alpha=if(pager.currentPage>0)1f else .3f))
                }
                IconButton(onClick={scope.launch{pager.animateScrollToPage(pager.currentPage+1)}},enabled=pager.currentPage<count-1,modifier=Modifier.align(Alignment.CenterEnd)){
                    Icon(Icons.Default.ChevronRight,tr("Volgende afbeelding"),tint=Color.White.copy(alpha=if(pager.currentPage<count-1)1f else .3f))
                }
            }
        }
    }
}
