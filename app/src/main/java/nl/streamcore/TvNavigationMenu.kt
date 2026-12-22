package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable internal fun TvNavigationMenu(groups:List<BrowseGroup>,selection:TvNavigation,update:(TvNavigation)->Unit,
    saveAnchor:(String?,Int,Int)->Unit,modifier:Modifier=Modifier){
    val keys=remember(groups,selection.expanded){tvMenuKeys(groups,selection.expanded)}
    val start=selection.anchorKey?.let{keys.indexOf(it).takeIf{i->i>=0}} ?: selection.anchorIndex.coerceIn(0,keys.lastIndex.coerceAtLeast(0))
    val state=rememberLazyListState(start,selection.anchorOffset.coerceAtLeast(0))
    val persist by rememberUpdatedState(saveAnchor)
    fun anchor()=state.layoutInfo.visibleItemsInfo.firstOrNull{it.index==state.firstVisibleItemIndex}?.key as? String
    LaunchedEffect(state){
        snapshotFlow{Triple(state.isScrollInProgress,state.firstVisibleItemIndex,state.firstVisibleItemScrollOffset)}
            .collect{(moving,index,offset)->if(!moving && anchor()!=null)persist(anchor(),index,offset)}
    }
    DisposableEffect(state){onDispose{if(anchor()!=null)persist(anchor(),state.firstVisibleItemIndex,state.firstVisibleItemScrollOffset)}}
    Surface(modifier,shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainer){
        LazyColumn(state=state,modifier=Modifier.fillMaxSize(),contentPadding=PaddingValues(4.dp)){
            item(key="all"){
                TextButton(onClick={update(selection.copy(country=null,category=null))},modifier=Modifier.fillMaxWidth()){
                    Text(if(selection.country==null)"✓ Alle zenders" else "Alle zenders",style=MaterialTheme.typography.labelMedium)
                }
                HorizontalDivider()
            }
            if(groups.isEmpty())item{Text("Geen toegestane groepen",Modifier.padding(6.dp),style=MaterialTheme.typography.bodySmall)}
            groups.groupBy{it.country}.forEach{(code,children)->
                val open=code in selection.expanded
                item(key=tvRegionKey(code)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        IconButton(onClick={update(selection.copy(expanded=if(open)selection.expanded-code else selection.expanded+code))},
                            modifier=Modifier.size(48.dp)){
                            Icon(if(open)Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                                (if(open)"Inklappen " else "Uitklappen ")+countryLabel(code))
                        }
                        Column(Modifier.weight(1f).clickable{update(selection.copy(country=code,category=null,expanded=selection.expanded+code))}.padding(vertical=8.dp)){
                            Text((if(selection.country==code && selection.category==null)"✓ " else "")+countryLabel(code),style=MaterialTheme.typography.labelMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                            Text(children.sumOf{it.count}.toString()+" zenders",style=MaterialTheme.typography.labelSmall)
                        }
                    }
                    HorizontalDivider()
                }
                if(open)items(children,key={tvGroupKey(it.country,it.category)}){row->
                    val active=selection.country==row.country && selection.category==row.category
                    TextButton(onClick={update(selection.copy(country=row.country,category=row.category))},modifier=Modifier.fillMaxWidth(),
                        colors=ButtonDefaults.textButtonColors(containerColor=if(active)MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)){
                        Text((if(active)"✓ " else "")+tvGroupLabel(row.category),style=MaterialTheme.typography.labelSmall,maxLines=3,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable internal fun ImportDiagnosticsDialog(sources:List<Source>,back:(()->Unit)?=null,close:()->Unit){
    var audit by remember{mutableStateOf(false)}
    if(audit){MovieCatalogAuditDialog(sources){audit=false};return}
    val context=androidx.compose.ui.platform.LocalContext.current
    var enabled by remember{mutableStateOf(ImportDiagnostics.enabled(context))}
    var report by remember{mutableStateOf(ImportDiagnostics.last(context))}
    AlertDialog(onDismissRequest=back ?: close,title={SettingsHeader("Importdiagnostiek",back ?: close,close,enabled=true)} ,text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked=enabled,onCheckedChange={enabled=it;ImportDiagnostics.setEnabled(context,it)})
                Text("Meet volgende synchronisatie lokaal")
            }
            Text("Geen telemetrie of brongegevens. Voer een synchronisatie uit en open dit scherm opnieuw.",style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={audit=true}){Text("Filmcatalogus controleren")}
            Text(report,style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={report=ImportDiagnostics.last(context)}){Text("Rapport vernieuwen")}
            TextButton(onClick={ImportDiagnostics.clear(context);report=ImportDiagnostics.last(context)}){Text("Rapport wissen")}
        }
    },confirmButton={})
}
