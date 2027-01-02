package nl.streamcore

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.paging.compose.itemKey

@Composable internal fun LibraryBookmark(media:Media,vm:MainModel,modifier:Modifier=Modifier){
    val saved=vm.isWatchlisted(media)
    IconButton(onClick={vm.watchlist(media)},modifier=modifier,enabled=vm.initialized){
        Icon(if(saved)Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
            if(saved)tr("Van watchlist verwijderen") else tr("Op watchlist zetten"),
            tint=if(saved)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun MyLibraryScreen(vm:MainModel,selected:String,select:(String)->Unit,active:Boolean,covered:Boolean=false,browse:(MediaKind)->Unit={}){
    val offline by OfflineShelf.state.collectAsState()
    val section=LibrarySection.entries.firstOrNull{it.name==selected && (it!=LibrarySection.OFFLINE || offline.linked)} ?: LibrarySection.CONTINUE
    val enabledIds=vm.sources.filter{it.enabled}.map{it.id}.sorted()
    var search by rememberSaveable{mutableStateOf("")}
    var kind by rememberSaveable{mutableStateOf("")}
    var top by rememberSaveable{mutableIntStateOf(0)}
    SearchBack(search,active && !covered && section!=LibrarySection.OFFLINE){search="";top++}
    var filtersOpen by rememberSaveable{mutableStateOf(false)}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val current by rememberUpdatedState(active to section)
    var alive by remember{mutableStateOf(true)}
    DisposableEffect(Unit){onDispose{alive=false}}
    fun stillHere()=alive && current== (true to section) && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    val stateHolder=rememberSaveableStateHolder()
    var choice by remember(section){mutableStateOf(vm.browsePreferences.readDisplay("library:"+section.name))}
    var opened by remember{mutableStateOf<Pair<Media,Boolean>?>(null)}
    fun details(media:Media,compact:Boolean){opened=media to compact}
    // The pages of a journey carry their own title.
    var travelPage by rememberSaveable{mutableStateOf("")}
    Column(Modifier.fillMaxSize().padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        if(section!=LibrarySection.OFFLINE || travelPage.isEmpty())Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text(section.label,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            if(offline.linked && section!=LibrarySection.OFFLINE)AssistChip(onClick={select(LibrarySection.OFFLINE.name)},label={Text(LibrarySection.OFFLINE.label+(offline.ready.size.takeIf{it>0}?.let{" · $it"} ?: ""))},
                leadingIcon={Icon(Icons.Default.AirplanemodeActive,null,Modifier.size(18.dp))},modifier=Modifier.padding(end=8.dp).helpTopic("library.offline"))
            if(section==LibrarySection.OFFLINE)TextButton(onClick={select(LibrarySection.CONTINUE.name)}){Text(LibrarySection.CONTINUE.label)}
            else FilledTonalIconButton(modifier=Modifier.helpTopic("library.sections"),onClick={filtersOpen=!filtersOpen},colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=if(filtersOpen||search.isNotBlank()||kind.isNotBlank())MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)){Icon(Icons.Default.Tune,if(filtersOpen)tr("Filters sluiten") else tr("Filters openen"))}
        }
        if(section==LibrarySection.OFFLINE){OfflineScreen(vm,travelPage,{travelPage=it},browse);return@Column}
        if(filtersOpen){
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            for(item in LibrarySection.entries.filter{it!=LibrarySection.RECOVER && (it!=LibrarySection.OFFLINE || offline.linked)}){
                FilterChip(section==item,{select(item.name)},label={Text(item.label)})
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            if(section==LibrarySection.FAVORITES && vm.profile==ProfileContext.LOCAL)TextButton(onClick={select(LibrarySection.RECOVER.name)}){Text(tr("Oude favorieten"))}
            if(section==LibrarySection.RECOVER)TextButton(onClick={select(LibrarySection.FAVORITES.name)}){Text(tr("Terug"))}
        }
        OutlinedTextField(search,{search=it},modifier=Modifier.fillMaxWidth(),singleLine=true,
            label={Text(tr("Zoeken in bibliotheek"))},leadingIcon={Icon(Icons.Default.Search,null)},
            trailingIcon={SearchClearAction(search,{search=""})})
        val mediaTypes=listOf("" to tr("Alles"),"MOVIE" to tr("Films"),"SERIES" to tr("Series"),"TV" to "TV")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){
            mediaTypes.forEachIndexed{index,(value,label)->
                SegmentedButton(selected=kind==value,onClick={kind=value},shape=SegmentedButtonDefaults.itemShape(index,mediaTypes.size),icon={}){Text(label)}
            }
        }
        }
        CatalogDisplayControls(choice,0,false,null,countLabel=tr("Weergave")){choice=it;vm.browsePreferences.writeDisplay("library:"+section.name,it)}
        if(!vm.initialized){LinearProgressIndicator(Modifier.fillMaxWidth());return@Column}
        OnScreenPosters(vm,active && !covered && opened==null){stateHolder.SaveableStateProvider(section.name+":"+top){
            when(section){
                LibrarySection.WATCHLIST,LibrarySection.FAVORITES,LibrarySection.RECOVER->{
                    if(section==LibrarySection.RECOVER)Text(tr("Oude referenties kunnen meerdere versies bevatten. Kies zelf de juiste ster om ze opnieuw toe te voegen."),style=MaterialTheme.typography.bodySmall)
                    val collection=if(section==LibrarySection.WATCHLIST)LibraryCollection.WATCHLIST else LibraryCollection.FAVORITE
                    val aliases=rememberSearchAliasKeys(vm,enabledIds,kind,search)
                    val publication by IdentityPublication.session.collectAsState()
                    val grouped=vm.bundleEnabled && section!=LibrarySection.RECOVER
                    val sourceScope=bundleScope(vm.sources)
                    // Publication is a background read input, not a new user request. Keep the pager and scroll anchor.
                    val inputs=LibraryPageInputs(aliases,if(grouped)publication else "")
                    val rows=rememberKeptPages(listOf(vm,vm.profile,section,enabledIds,kind,search,grouped,sourceScope),inputs){
                        vm.savedLibraryPages(collection,enabledIds,kind,search,section==LibrarySection.RECOVER,it,grouped,sourceScope)
                    }
                    LazyVerticalGrid(columns=libraryGridCells(choice),modifier=Modifier.fillMaxSize(),state=rememberLazyGridState(),verticalArrangement=Arrangement.spacedBy(6.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(bottom=16.dp)){
                        if(rows.itemCount==0 && rows.loadState.refresh is LoadState.Loading)item(span={GridItemSpan(maxLineSpan)}){LinearProgressIndicator(Modifier.fillMaxWidth())}
                        if(rows.loadState.refresh is LoadState.Error)item(span={GridItemSpan(maxLineSpan)}){TextButton(onClick=rows::retry){Text(tr("Opnieuw proberen"))}}
                        if(section==LibrarySection.WATCHLIST)item(key="external",span={GridItemSpan(maxLineSpan)}){UnavailableWatchlist(vm,kind,search){details(it,false)}}
                        if(rows.itemCount==0 && rows.loadState.refresh is LoadState.NotLoading)item(span={GridItemSpan(maxLineSpan)}){
                            Empty(tr("Geen beschikbare items"),if(section==LibrarySection.RECOVER)tr("Oude niet-herleidbare referenties blijven bewaard.") else tr("Voeg items toe via de catalogus of details."))
                        }
                        items(rows.itemCount,key=rows.itemKey{it.kind.name+":"+it.catalogKey()}){index->
                            rows[index]?.let{media->
                                val play:()->Unit={if(media.kind==MediaKind.EPISODE)vm.openLegacyProgress(media,false,::stillHere) else vm.play(media)}
                                Box(quietly(Modifier)){if(choice.layout==CatalogLayout.GRID)MediaGridCard(media,vm.sources.find{it.id==media.source},vm.isFavorite(media),
                                    vm.resumePosition(media),play,{vm.favorite(media)},vm=vm,openDetails=::details)
                                else MediaRow(media,vm,showArtwork=true,openDetails=::details,large=choice.density==CardDensity.LARGE,playOverride=play,compactActions=true)}
                            }
                        }
                        if(rows.loadState.append is LoadState.Loading)item(span={GridItemSpan(maxLineSpan)}){LinearProgressIndicator(Modifier.fillMaxWidth())}
                        if(rows.loadState.append is LoadState.Error)item(span={GridItemSpan(maxLineSpan)}){TextButton(onClick=rows::retry){Text(tr("Meer items ophalen"))}}
                    }
                }
                else->LibraryHistory(vm,section,kind,search,choice,::stillHere,::details)
            }
        }}
    }
    opened?.let{(media,compact)->MediaDetailsDialog(media,vm,chooserOnly=compact,visibleDialog=active){opened=null}}
}

private data class LibraryHistoryResult(val entries:List<WatchProgress>,val legacy:List<Media>,val artwork:Map<String,Media>,val groups:List<HistoryCard>)
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun LibraryHistory(vm:MainModel,section:LibrarySection,kind:String,search:String,choice:BrowseChoice,stillHere:()->Boolean,details:(Media,Boolean)->Unit){
    if((section==LibrarySection.CONTINUE && !vm.continuityEnabled) || (section!=LibrarySection.CONTINUE && !vm.historyEnabled)){
        Empty(tr("Uitgeschakeld"),tr("Je gegevens blijven bewaard. Schakel deze functie in via Afspelen & continuïteit."))
        return
    }
    var limit by rememberSaveable{mutableIntStateOf(100)}
    val changes=rememberCatalogChanges(vm.engine.db)
    val candidates=remember(vm.watchProgress,section,kind,search){libraryWatchSelection(vm.watchProgress.values,section,kind,search)}
    val publication by IdentityPublication.session.collectAsState()
    val scoped by IdentityPublication.scopedChanges.collectAsState()
    val request=listOf(vm.profile,section,kind,search,vm.sources.filter{it.enabled}.map{it.id})
    val current=rememberKept(request,listOf(candidates,limit,changes.hidden),listOf(changes.content,publication,scoped),
        LibraryHistoryResult(emptyList(),emptyList(),emptyMap(),emptyList())){_->
        val entries=vm.visibleHistory(candidates.take(limit),includePartial=section==LibrarySection.CONTINUE)
        val legacy=if(section==LibrarySection.CONTINUE)vm.legacyContinueRows().filter{
            (kind.isEmpty() || it.kind.name==kind || (kind=="SERIES" && it.kind==MediaKind.EPISODE)) &&
                SearchNormalizer.matches(search,it.displayTitle())
        }else emptyList()
        val artwork=vm.historyArtwork(entries)
        val bundles=vm.engine.cards.historyBundles(entries,artwork,vm.sources,publication)
        LibraryHistoryResult(entries,legacy,artwork,historyCards(entries,bundles))
    }?.value
    val book by WatchOn.state.collectAsState()
    val elsewhere=if(section==LibrarySection.CONTINUE && search.isBlank())watchOffers(book,vm.watchProgress.values,vm.profile).filter{k->(kind.isEmpty() || k.kind==kind) && vm.sources.any{it.enabled && it.id==k.source}}.take(5) else emptyList()
    LazyVerticalGrid(columns=libraryGridCells(choice),modifier=Modifier.fillMaxSize(),state=rememberLazyGridState(),verticalArrangement=Arrangement.spacedBy(8.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(bottom=16.dp)){
        if(current==null)item(span={GridItemSpan(maxLineSpan)}){LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(elsewhere.isNotEmpty())item(key="elsewhere",span={GridItemSpan(maxLineSpan)}){WatchOnCard(vm,elsewhere)}
        if(current!=null){
            // A newer explicit unseen decision hides the confirmed film from Watched, not from its physical history.
            val displayed=if(section==LibrarySection.WATCHED)current.groups.filter{card->
                val entry=card.entries.first();val art=current.artwork[watchKey(entry.source,entry.id)]
                art==null || vm.bundleSeen(art)!=false
            }else current.groups
            if(displayed.isEmpty() && current.legacy.isEmpty() && elsewhere.isEmpty())item(span={GridItemSpan(maxLineSpan)}){Empty(tr("Geen beschikbare items"),tr("Kijkstatus blijft lokaal bewaard; verborgen of niet-beschikbare streams worden niet getoond."))}
            items(displayed,key={it.key}){card->
                val group=card.entries
                val entry=group.first()
                val artwork=current.artwork[watchKey(entry.source,entry.id)]
                val visual=artwork?.let{rememberMetadataVisual(it)}
                val title=if(entry.kind==MediaKind.EPISODE || artwork==null)entry.title else rememberMetadataCardText(artwork,visual?.record).title
                @Composable fun cover(modifier:Modifier){
                    PosterWithProgress(modifier,entry.fraction().takeIf{vm.continuityEnabled}){art->
                        if(artwork!=null)MetadataCardArtwork(artwork,vm.sources.find{it.id==artwork.source},visual,art)
                        else Box(art,contentAlignment=Alignment.Center){Icon(Icons.Default.Movie,null)}
                    }
                }
                @Composable fun summary(){
                    Text(title,style=MaterialTheme.typography.titleSmall,maxLines=3,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if(entry.kind==MediaKind.EPISODE)Text("S"+entry.season+" · A"+entry.episode,style=MaterialTheme.typography.labelSmall)
                    if(group.size>1)group.forEach{version->
                        val original=current.artwork[watchKey(version.source,version.id)]
                        val label=original?.group?.takeIf{it.isNotBlank()} ?: version.title
                        Text(label+" · "+((version.fraction() ?: 0f)*100).toInt()+"%",style=MaterialTheme.typography.labelSmall)
                    }
                    if(artwork?.let(vm::bundleSeen) ?: entry.seen)Text(tr("Bekeken"),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelSmall)
                }
                @Composable fun actions(){
                    if(choice.density==CardDensity.LARGE)IconButton(onClick={vm.openWatchProgress(entry,false,stillHere)},enabled=!vm.busy){Icon(Icons.Default.PlayArrow,if(entry.resume()>0 && vm.continuityEnabled)tr("Hervatten") else tr("Afspelen"))}
                    var menu by remember{mutableStateOf(false)}
                    Box{
                        IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,tr("Kijkstatus"))}
                        DropdownMenu(menu,{menu=false}){
                            if(choice.density!=CardDensity.LARGE)DropdownMenuItem(text={Text(if(entry.resume()>0 && vm.continuityEnabled)tr("Hervatten") else tr("Afspelen"))},enabled=!vm.busy,onClick={menu=false;vm.openWatchProgress(entry,false,stillHere)})
                            if(entry.resume()>0 && vm.continuityEnabled)DropdownMenuItem(text={Text(tr("Opnieuw afspelen"))},onClick={menu=false;vm.openWatchProgress(entry,true,stillHere)})
                            if(vm.historyEnabled){
                                DropdownMenuItem(text={Text(tr("Markeer bekeken"))},onClick={menu=false;vm.editHistory(entry,WatchEdit.SEEN)})
                                DropdownMenuItem(text={Text(tr("Markeer niet bekeken"))},onClick={menu=false;vm.editHistory(entry,WatchEdit.UNSEEN)})
                                DropdownMenuItem(text={Text(tr("Verwijder uit kijkgeschiedenis"))},onClick={menu=false;vm.editHistory(entry,WatchEdit.REMOVE)})
                            }
                        }
                    }
                }
                Card(quietly(Modifier.fillMaxWidth()).joined(watchKey(entry.source,entry.id),group.size).animateContentSize().then(if(entry.kind==MediaKind.MOVIE && artwork!=null)
                    Modifier.clickable{details(artwork,false)} else Modifier)){
                    if(choice.layout==CatalogLayout.LIST)Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        cover(Modifier.width(if(choice.density==CardDensity.LARGE)100.dp else 52.dp).aspectRatio(2f/3f))
                        Column(Modifier.weight(1f)){summary()}
                        Column(Modifier.width(48.dp)){actions()}
                    }else Column(Modifier.padding(6.dp)){
                        cover(Modifier.fillMaxWidth().aspectRatio(2f/3f))
                        summary()
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){actions()}
                    }
                }
            }
            if(current.legacy.isNotEmpty())item(span={GridItemSpan(maxLineSpan)}){Text(tr("Eerdere afspeelposities · datum onbekend"),style=MaterialTheme.typography.labelMedium)}
            items(current.legacy,key={"legacy:"+watchKey(it)}){media->
                val visual=rememberMetadataVisual(media)
                @Composable fun cover(modifier:Modifier){
                    PosterWithProgress(modifier,vm.progressFraction(media)){art->
                        MetadataCardArtwork(media,vm.sources.find{it.id==media.source},visual,art)
                    }
                }
                @Composable fun actions(){
                    IconButton(onClick={vm.openLegacyProgress(media,false,stillHere)},enabled=!vm.busy){Icon(Icons.Default.PlayArrow,tr("Hervatten"))}
                    IconButton(onClick={vm.openLegacyProgress(media,true,stillHere)},enabled=!vm.busy){Icon(Icons.Default.Refresh,tr("Opnieuw"))}
                }
                Card(quietly(Modifier.fillMaxWidth()).animateContentSize()){
                    if(choice.layout==CatalogLayout.LIST)Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        cover(Modifier.width(if(choice.density==CardDensity.LARGE)100.dp else 52.dp).aspectRatio(2f/3f))
                        Text(rememberMetadataCardText(media,visual?.record).title,modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,maxLines=3,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Column(Modifier.width(48.dp)){actions()}
                    }else Column(Modifier.padding(6.dp)){
                        cover(Modifier.fillMaxWidth().aspectRatio(2f/3f))
                        Text(rememberMetadataCardText(media,visual?.record).title,style=MaterialTheme.typography.titleSmall,maxLines=3,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){actions()}
                    }
                }
            }
            if(candidates.size>limit)item(span={GridItemSpan(maxLineSpan)}){TextButton(onClick={limit+=100}){Text(tr("Meer items tonen"))}}
        }
    }
}
