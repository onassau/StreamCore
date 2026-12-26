package nl.streamcore

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** Render the chosen shape immediately; these are not clickable or fake media entries. */
@Composable internal fun CatalogLoadingSkeleton(layout:CatalogLayout,density:CardDensity,kind:MediaKind){
    val transition=rememberInfiniteTransition(label="catalog loading")
    val alpha by transition.animateFloat(.35f,.7f,infiniteRepeatable(tween(1000,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="placeholder pulse")
    val fill=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=alpha*.3f)
    val corner=RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp)
            Text(tr("Catalogus laden…"),style=MaterialTheme.typography.labelMedium)
        }
        if(layout==CatalogLayout.GRID){
            val expanded=density==CardDensity.LARGE && kind in setOf(MediaKind.MOVIE,MediaKind.SERIES)
            LazyVerticalGrid(columns=if(expanded)GridCells.Fixed(1) else GridCells.Adaptive(density.width.dp),
                horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp),
                userScrollEnabled=false){
                items(if(expanded)4 else 18){
                    Card(Modifier.fillMaxWidth()){
                        if(expanded){
                            Row(Modifier.padding(8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                Box(Modifier.width(100.dp).aspectRatio(2f/3f).clip(corner).background(fill))
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                                    Box(Modifier.fillMaxWidth(.8f).height(14.dp).clip(corner).background(fill))
                                    Box(Modifier.fillMaxWidth(.5f).height(10.dp).clip(corner).background(fill))
                                    Box(Modifier.fillMaxWidth(.92f).height(24.dp).clip(corner).background(fill))
                                }
                            }
                        }else Column(Modifier.padding(6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            Box(Modifier.fillMaxWidth().aspectRatio(if(kind==MediaKind.TV)16f/9f else 2f/3f).clip(corner).background(fill))
                            Box(Modifier.fillMaxWidth(.8f).height(12.dp).clip(corner).background(fill))
                            Box(Modifier.fillMaxWidth(.5f).height(10.dp).clip(corner).background(fill))
                        }
                    }
                }
            }
        }else repeat(if(density==CardDensity.LARGE)4 else 6){
            Card(Modifier.fillMaxWidth()){
                Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Box(Modifier.width(if(density==CardDensity.LARGE)100.dp else 52.dp)
                        .aspectRatio(if(kind==MediaKind.TV)16f/9f else 2f/3f).clip(corner).background(fill))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Box(Modifier.fillMaxWidth(.82f).height(14.dp).clip(corner).background(fill))
                        Box(Modifier.fillMaxWidth(.45f).height(10.dp).clip(corner).background(fill))
                        if(density==CardDensity.LARGE)Box(Modifier.fillMaxWidth(.92f).height(24.dp).clip(corner).background(fill))
                    }
                }
            }
        }
    }
}
