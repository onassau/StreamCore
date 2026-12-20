package nl.streamcore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect

@Composable internal fun LibraryBookmark(media:Media,vm:MainModel,modifier:Modifier=Modifier){
    val saved=vm.isWatchlisted(media)
    IconButton(onClick={vm.watchlist(media)},modifier=modifier,enabled=vm.initialized){
        Icon(if(saved)Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
            if(saved)"Van watchlist verwijderen" else "Op watchlist zetten",
            tint=if(saved)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun MyLibraryScreen(vm:MainModel,selected:String,select:(String)->Unit,active:Boolean){
    val section=LibrarySection.entries.firstOrNull{it.name==selected} ?: LibrarySection.CONTINUE
    val enabledIds=vm.sources.filter{it.enabled}.map{it.id}.sorted()
    var search by rememberSaveable{mutableStateOf("")}
    var kind by rememberSaveable{mutableStateOf("")}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val current by rememberUpdatedState(active to section)
    var alive by remember{mutableStateOf(true)}
    DisposableEffect(Unit){onDispose{alive=false}}
    fun stillHere()=alive && current== (true to section) && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    val stateHolder=rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize().padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            for(item in LibrarySection.entries.filter{it!=LibrarySection.RECOVER}){
                FilterChip(section==item,{select(item.name)},label={Text(item.label)})
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text(section.label,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            if(section==LibrarySection.FAVORITES)TextButton(onClick={select(LibrarySection.RECOVER.name)}){Text("Oude favorieten")}
            if(section==LibrarySection.RECOVER)TextButton(onClick={select(LibrarySection.FAVORITES.name)}){Text("Terug")}
        }
        OutlinedTextField(search,{search=it},modifier=Modifier.fillMaxWidth(),singleLine=true,
            label={Text("Zoeken in bibliotheek")},leadingIcon={Icon(Icons.Default.Search,null)},
            trailingIcon={if(search.isNotBlank())IconButton(onClick={search=""}){Icon(Icons.Default.Clear,"Zoekopdracht wissen")}})
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            for((value,label) in listOf("" to "Alles","MOVIE" to "Films","SERIES" to "Series","TV" to "TV")){
                FilterChip(kind==value,{kind=value},label={Text(label)})
            }
        }
        if(!vm.initialized){LinearProgressIndicator(Modifier.fillMaxWidth());return@Column}
        stateHolder.SaveableStateProvider(section.name){
            when(section){
                LibrarySection.WATCHLIST,LibrarySection.FAVORITES,LibrarySection.RECOVER->{
                    if(section==LibrarySection.RECOVER)Text("Oude referenties kunnen meerdere versies bevatten. Kies zelf de juiste ster om ze opnieuw toe te voegen.",style=MaterialTheme.typography.bodySmall)
                    val collection=if(section==LibrarySection.WATCHLIST)LibraryCollection.WATCHLIST else LibraryCollection.FAVORITE
                    val rows=remember(vm,collection,enabledIds,kind,search,section){
                        vm.libraryPage(collection,enabledIds,kind,search,section==LibrarySection.RECOVER)
                    }.collectAsLazyPagingItems()
                    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(bottom=16.dp)){
                        if(rows.loadState.refresh is LoadState.Loading)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
                        if(rows.loadState.refresh is LoadState.Error)item{TextButton(onClick=rows::retry){Text("Opnieuw proberen")}}
                        if(rows.itemCount==0 && rows.loadState.refresh is LoadState.NotLoading)item{
                            Empty("Geen beschikbare items",if(section==LibrarySection.RECOVER)"Oude niet-herleidbare referenties blijven bewaard." else "Voeg items toe via de catalogus of details.")
                        }
                        items(rows.itemCount,key=rows.itemKey{it.catalogKey()}){index->
                            rows[index]?.let{media->
                                MediaRow(media,vm,showArtwork=true,playOverride=if(media.kind==MediaKind.EPISODE)({vm.openLegacyProgress(media,false,::stillHere)}) else null)
                            }
                        }
                        if(rows.loadState.append is LoadState.Loading)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
                        if(rows.loadState.append is LoadState.Error)item{TextButton(onClick=rows::retry){Text("Meer items ophalen")}}
                    }
                }
                else->LibraryHistory(vm,section,kind,search,active,::stillHere)
            }
        }
    }
}

private data class LibraryHistoryResult(val entries:List<WatchProgress>,val legacy:List<Media>)
@Composable private fun LibraryHistory(vm:MainModel,section:LibrarySection,kind:String,search:String,active:Boolean,stillHere:()->Boolean){
    if((section==LibrarySection.CONTINUE && !vm.continuityEnabled) || (section!=LibrarySection.CONTINUE && !vm.historyEnabled)){
        Empty("Uitgeschakeld","Je gegevens blijven bewaard. Schakel deze functie in via Afspelen & continuïteit.")
        return
    }
    var limit by rememberSaveable{mutableIntStateOf(100)}
    var epoch by remember{mutableLongStateOf(0L)}
    LaunchedEffect(vm.engine.db){
        vm.engine.db.invalidationTracker.createFlow("catalog","active_catalog","visibility_rules","country_overrides","group_regions").collect{epoch++}
    }
    val candidates=remember(vm.watchProgress,section,kind,search){libraryWatchSelection(vm.watchProgress.values,section,kind,search)}
    val result by key(candidates,limit,vm.sources,epoch,section,kind,search,active){
        produceState<LibraryHistoryResult?>(null){
            if(!active)return@produceState
            value=try{
                val entries=vm.visibleHistory(candidates.take(limit),includePartial=section==LibrarySection.CONTINUE)
                val needle=SearchNormalizer.normalize(search)
                val legacy=if(section==LibrarySection.CONTINUE)vm.legacyContinueRows().filter{
                    (kind.isEmpty() || it.kind.name==kind || (kind=="SERIES" && it.kind==MediaKind.EPISODE)) &&
                        (needle.isEmpty() || SearchNormalizer.normalize(it.displayTitle()).contains(needle))
                }else emptyList()
                LibraryHistoryResult(entries,legacy)
            }catch(e:CancellationException){throw e}
            catch(_:Exception){LibraryHistoryResult(emptyList(),emptyList())}
        }
    }
    val current=result
    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=16.dp)){
        if(current==null)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(current!=null){
            if(current.entries.isEmpty() && current.legacy.isEmpty())item{Empty("Geen beschikbare items","Kijkstatus blijft lokaal bewaard; verborgen of niet-beschikbare streams worden niet getoond.")}
            items(current.entries,key={watchKey(it.source,it.id)}){entry->
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(entry.title,style=MaterialTheme.typography.titleMedium)
                        Text(listOfNotNull(vm.sources.find{it.id==entry.source}?.name,
                            if(entry.kind==MediaKind.EPISODE)"S"+entry.season+" · A"+entry.episode else null).joinToString(" · "),style=MaterialTheme.typography.labelMedium)
                        if(entry.seen)Text("Bekeken",color=MaterialTheme.colorScheme.primary)
                        if(entry.position>0 && vm.continuityEnabled){
                            Text(playbackClock(entry.position)+(entry.duration?.let{" / "+playbackClock(it)} ?: " · duur onbekend"))
                            entry.fraction()?.let{WatchProgressBar(it)}
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            TextButton(onClick={vm.openWatchProgress(entry,false,stillHere)},enabled=!vm.busy){Text(if(entry.resume()>0 && vm.continuityEnabled)"Hervatten" else "Afspelen")}
                            if(entry.resume()>0 && vm.continuityEnabled)TextButton(onClick={vm.openWatchProgress(entry,true,stillHere)},enabled=!vm.busy){Text("Opnieuw")}
                            Spacer(Modifier.weight(1f))
                            if(vm.historyEnabled){
                                var menu by remember{mutableStateOf(false)}
                                Box{
                                    IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,"Kijkstatus")}
                                    DropdownMenu(menu,{menu=false}){
                                        DropdownMenuItem(text={Text(if(entry.seen)"Markeer onbekeken" else "Markeer bekeken")},onClick={menu=false;vm.editHistory(entry,if(entry.seen)WatchEdit.UNSEEN else WatchEdit.SEEN)})
                                        DropdownMenuItem(text={Text("Wis voortgang en geschiedenis")},onClick={menu=false;vm.editHistory(entry,WatchEdit.REMOVE)})
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if(current.legacy.isNotEmpty())item{Text("Eerdere afspeelposities · datum onbekend",style=MaterialTheme.typography.labelMedium)}
            items(current.legacy,key={"legacy:"+watchKey(it)}){media->
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(12.dp)){
                        Text(media.displayTitle(),style=MaterialTheme.typography.titleMedium)
                        Text(playbackClock(vm.resumePosition(media)))
                        Row{
                            TextButton(onClick={vm.openLegacyProgress(media,false,stillHere)},enabled=!vm.busy){Text("Hervatten")}
                            TextButton(onClick={vm.openLegacyProgress(media,true,stillHere)},enabled=!vm.busy){Text("Opnieuw")}
                        }
                    }
                }
            }
            if(candidates.size>limit)item{TextButton(onClick={limit+=100}){Text("Meer items tonen")}}
        }
    }
}
