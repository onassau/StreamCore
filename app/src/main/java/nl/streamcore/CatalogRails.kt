package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

@Composable internal fun CatalogRailToggle(mode:CatalogRailMode,select:(CatalogRailMode)->Unit,edit:()->Unit){
    var menu by remember{mutableStateOf(false)}
    Box{
        FilledTonalIconButton(onClick={menu=true},modifier=Modifier.size(48.dp),
            colors=IconButtonDefaults.filledTonalIconButtonColors(
                containerColor=if(mode==CatalogRailMode.FLAT)MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                contentColor=if(mode==CatalogRailMode.FLAT)MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer)){
            Icon(when(mode){CatalogRailMode.FLAT->Icons.Default.ViewList;CatalogRailMode.CHANNEL->Icons.Default.ViewCarousel;CatalogRailMode.GENRE->Icons.Default.Category},"Weergavemodus: "+mode.label)
        }
        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
            CatalogRailMode.entries.forEach{option->
                DropdownMenuItem(text={Text(option.label)},onClick={select(option);menu=false},
                    trailingIcon={if(mode==option)Icon(Icons.Default.Check,"Geselecteerd")})
            }
            HorizontalDivider()
            DropdownMenuItem(text={Text("Genres beheren")},onClick={menu=false;edit()},leadingIcon={Icon(Icons.Default.Edit,null)})
        }
    }
}

@Composable internal fun GenreRailEditor(rules:List<GenreRailRule>,save:(List<GenreRailRule>)->Unit,close:()->Unit){
    var value by remember{mutableStateOf(formatGenreRules(rules))}
    val parsed=remember(value){parseGenreRules(value)}
    AlertDialog(onDismissRequest=close,title={Text("Genres beheren")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Eén genre per regel: naam | alternatieve namen, gescheiden door komma’s. De volgorde bepaalt de volgorde van de rijen. Verwijder een regel om die categorie weg te halen.",style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(value,{if(it.length<=8192)value=it},Modifier.fillMaxWidth(),label={Text("Genres en aliassen")},minLines=8,maxLines=14,isError=parsed==null)
            if(parsed==null)Text("Gebruik 1–40 unieke genrenamen en maximaal 20 aliassen per genre.",color=MaterialTheme.colorScheme.error)
            TextButton(onClick={value=defaultGenreRulesText}){Text("Standaard herstellen")}
        }
    },confirmButton={TextButton(enabled=parsed!=null,onClick={parsed?.let(save);close()}){Text("Opslaan")}},
        dismissButton={TextButton(onClick=close){Text("Annuleren")}})
}

internal data class RailLoad(val index:CatalogRailIndex?=null,val failed:Boolean=false)
@Composable internal fun rememberCatalogRails(vm:MainModel,scope:CatalogBrowseScope,session:String,sourceScope:String,
    bundled:Boolean,rules:List<GenreRailRule>,enabled:Boolean):RailLoad{
    val c=scope.choice
    var rows by remember(scope,session,sourceScope,bundled){mutableStateOf<List<CatalogRailRow>?>(null)}
    var error by remember(scope,session,sourceScope,bundled){mutableStateOf(false)}
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    var metadata by remember(scope.sources,scope.kind,language){mutableStateOf<Map<MetadataFilterIdentity,List<String>>>(emptyMap())}
    var index by remember(scope,session,sourceScope,bundled){mutableStateOf<CatalogRailIndex?>(null)}
    var eligibilityRevision by remember(scope){mutableLongStateOf(0L)}
    // Do not display a retained index after a hard physical eligibility change, including while flat.
    var observed by remember{mutableStateOf(false)}
    LaunchedEffect(enabled){if(enabled)observed=true}
    LaunchedEffect(scope,vm.engine.db,observed){
        if(!observed)return@LaunchedEffect
        val tables=buildList{
            addAll(listOf("active_catalog","visibility_rules","group_regions","country_overrides"))
            if(c.favorites)add("personal_library_entries")
            if(c.sort==BrowseSort.MANUAL)add("manual_order")
        }
        vm.engine.db.invalidationTracker.createFlow(*tables.toTypedArray(),emitInitialState=false).collect{
            rows=null;index=null;eligibilityRevision++
        }
    }
    LaunchedEffect(scope,session,sourceScope,bundled,enabled,eligibilityRevision){
        if(!enabled)return@LaunchedEffect
        val requestedRevision=eligibilityRevision
        if(scope.sources.isEmpty()){rows=emptyList();return@LaunchedEffect}
        try{
            vm.dao.railRows(scope.sources,scope.kind.name,c.group,scope.search,c.favorites,
                c.excludedRegions.sorted(),c.groupRegion,c.yearFrom,c.yearTo,scope.after,scope.before,
                metadataKeys=scope.metadataKeys,session=session,sourceScope=sourceScope,bundled=bundled,sort=c.sort.name,
                watchMode=scope.watchMode,watchTokens=scope.watchTokens,profile=scope.profile.id,searchAliasKeys=scope.searchAliasKeys)
                .sampledCatalogSnapshot(15000L).collect{if(requestedRevision==eligibilityRevision){rows=it;error=false}}
        }catch(e:CancellationException){throw e}catch(_:Exception){rows=null;index=null;error=true}
    }
    LaunchedEffect(scope.sources,scope.kind,language,enabled){
        if(!enabled)return@LaunchedEffect
        try{
            val cache=withContext(Dispatchers.IO){MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto)}
            cache.stamps().sampledCatalogSnapshot().collectLatest{stamps->
                metadata=withContext(Dispatchers.IO){
                    buildMap<MetadataFilterIdentity,List<String>>{
                        for(stamp in stamps){
                            val entry=cache.filterEntry(stamp.key,System.currentTimeMillis()) ?: continue
                            val id=entry.identity ?: continue
                            if(id.kind==scope.kind.name && id.source in scope.sources && entry.language==language){
                                val genres=entry.record.details?.genres.orEmpty()
                                if(genres.isNotEmpty())put(id,genres)
                            }
                        }
                    }
                }
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){metadata=emptyMap()}
    }
    LaunchedEffect(rows,rules,metadata,scope.kind,enabled,eligibilityRevision){
        if(!enabled)return@LaunchedEffect
        val snapshot=rows ?: return@LaunchedEffect
        val requestedRevision=eligibilityRevision
        val result=withContext(Dispatchers.Default){buildCatalogRails(snapshot,rules,metadata,scope.kind.name)}
        if(requestedRevision==eligibilityRevision)index=result
    }
    return RailLoad(index,error)
}

@Composable internal fun CatalogRailContent(load:RailLoad,mode:CatalogRailMode,vm:MainModel,scope:CatalogBrowseScope,
    openDetails:(Media,Boolean)->Unit,retry:()->Unit,holder:SaveableStateHolder,viewport:MutableMap<String,Media>){
    holder.SaveableStateProvider(mode.name){
        val rails=when(mode){CatalogRailMode.CHANNEL->load.index?.channels;CatalogRailMode.GENRE->load.index?.genres;else->null}
        when{
            load.failed->TextButton(onClick=retry){Text("Categorieën laden mislukt · opnieuw proberen")}
            rails==null->Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
            rails.isEmpty()->Empty("Geen resultaten","Synchroniseer je bronnen of wijzig de filters.")
            else->LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(16.dp),contentPadding=PaddingValues(bottom=16.dp)){
                items(rails,key={it.label}){rail->
                    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(rail.label,style=MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            items(rail.cards,key={it.presentationKey}){row->
                                Box(Modifier.width(136.dp)){
                                    RailMediaCard(row,vm,scope,openDetails,viewport,rail.label+":"+row.presentationKey)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun RailMediaCard(row:CatalogRailRow,vm:MainModel,scope:CatalogBrowseScope,openDetails:(Media,Boolean)->Unit,viewport:MutableMap<String,Media>,viewportKey:String){
    var media by remember(row,scope){mutableStateOf<Media?>(null)}
    LaunchedEffect(row,scope){
        media=try{
            withContext(Dispatchers.IO){
                vm.dao.playableRow(row.source,scope.kind.name,row.id)?.takeIf{
                    it.generation==row.generation && it.title==row.title && it.category==row.category && it.releaseDate==row.releaseDate
                }?.let{physical->vm.engine.crypto.media(physical).copy(presentationKey=row.presentationKey,variantCount=row.variantCount)}
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){null}
    }
    val m=media
    if(m==null)Surface(Modifier.fillMaxWidth().aspectRatio(2f/3f),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant){}
    else{
        DisposableEffect(m,viewport,viewportKey){viewport[viewportKey]=m;onDispose{viewport.remove(viewportKey)}}
        LaunchedEffect(m,vm.identityEnabled){if(vm.identityEnabled)vm.identityRunner.offer(listOf(m))}
        MediaGridCard(m,vm.sources.find{it.id==m.source},vm.isFavorite(m),vm.resumePosition(m),
            play={vm.play(m)},favorite={vm.favorite(m)},vm=vm,scope=scope,openDetails=openDetails)
    }
}
