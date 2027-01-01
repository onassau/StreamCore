package nl.streamcore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Collapsing the fine-tune panel is presentation-only; never clears an active choice. */
@Composable
internal fun CatalogSearchPanel(search:String,onSearch:(String)->Unit,placeholder:String,
    sources:List<Source>,selectedSource:String,onSource:(String)->Unit,
    favorites:Boolean=false,onFavorites:((Boolean)->Unit)?=null,
    additionalSummary:List<String> = emptyList(),fieldModifier:Modifier=Modifier,fresh:Int=0,endAction:(@Composable ()->Unit)?=null,
    /** The search key. */
    onSubmit:()->Unit={},
    /** Somebody wants to narrow the words down: that is about one list. */
    onNarrow:()->Unit={},onTyping:(Boolean)->Unit={},additionalFilters:@Composable ()->Unit = {}) {
    var expanded by rememberSaveable(fresh){mutableStateOf(false)}
    // Opened to narrow a search, so it goes away with the words.
    var forSearch by rememberSaveable(fresh){mutableStateOf(false)}
    LaunchedEffect(search.isEmpty()){if(search.isEmpty() && forSearch){expanded=false;forSearch=false}}
    val focus=LocalFocusManager.current
    val filters=remember{FocusRequester()}
    var typing by remember{mutableStateOf(false)}
    // With keys or a remote the focus moves to the filters, or Android would hand it straight back to the field. A finger leaves none.
    fun stopTyping(){if(typing){filters.requestFocus();if(typing)focus.clearFocus()}}
    val active=selectedSource.isNotBlank() || favorites || additionalSummary.isNotEmpty()
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            OutlinedTextField(search,onSearch,modifier=Modifier.weight(1f).helpTopic("catalog.search").onFocusChanged{if(typing!=it.isFocused){typing=it.isFocused;onTyping(typing)}}.then(fieldModifier),placeholder={Text(placeholder,maxLines=1,overflow=TextOverflow.Ellipsis)},
                leadingIcon={Icon(Icons.Default.Search,null)},
                // Without words there is no cross, and an empty slot would cost the hint its room.
                trailingIcon=if(search.isEmpty())null else ({SearchClearAction(search,{onSearch("")})}),singleLine=true,
                keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={stopTyping();if(search.isNotBlank())onSubmit()}))
            FilledTonalIconButton(onClick={stopTyping();if(search.isNotBlank())onNarrow();expanded=!expanded;forSearch=expanded && search.isNotEmpty()},modifier=Modifier.padding(start=6.dp).size(48.dp).helpTopic("catalog.filters").focusRequester(filters),
                colors=IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor=if(expanded||active)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor=if(expanded||active)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)){
                Icon(Icons.Default.Tune,if(expanded)tr("Zoekfilters inklappen") else tr("Zoekfilters uitklappen"))
            }
            // While typing, words need the room more than the choice of a view does. The filters stay, and a tap on them ends
            // the typing: then the view can be chosen for the hits too.
            if(endAction!=null)AnimatedVisibility(search.isBlank() || !typing){Box(Modifier.padding(start=6.dp)){endAction()}}
        }
        if(!expanded && active){
            val name=sources.firstOrNull{it.id==selectedSource}?.name ?: tr("Alle bronnen")
            Text((listOfNotNull(name.takeIf{selectedSource.isNotBlank()||favorites},if(favorites)tr("Favorieten") else null)+additionalSummary).joinToString(" · "),
                style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        AnimatedVisibility(visible=expanded){
            Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant){
                Column(Modifier.fillMaxWidth().heightIn(max=300.dp).verticalScroll(rememberScrollState()).padding(8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        FilterChip(selectedSource.isBlank(),{onSource("")},{Text(tr("Alle bronnen"))})
                        sources.forEach{s->FilterChip(selectedSource==s.id,{onSource(s.id)},{Text(s.name)})}
                        if(onFavorites!=null)FilterChip(favorites,{onFavorites(!favorites)},{Text(tr("Favorieten"))})
                    }
                    additionalFilters()
                }
            }
        }
    }
}

internal fun catalogFilterSummary(choice:BrowseChoice):List<String> = buildList {
    if(choice.group.isNotBlank())add(choice.group)
    else if(choice.groupRegion.isNotBlank())add(tr("Zonder groep"))
    if(choice.excludedRegions.isNotEmpty())add(tr("{0} landen uit",choice.excludedRegions.size))
    if(choice.sort!=BrowseSort.ADDED_NEW)add(choice.sort.shortLabel)
    if(choice.yearFrom!=null||choice.yearTo!=null)add("${choice.yearFrom ?: "…"}–${choice.yearTo ?: "…"}")
    if(choice.addedPeriod!=AddedPeriod.ALL)add(choice.addedPeriod.label)
    if(choice.metadata.active())add(tr("Metadatafilters"))
}

@Composable
internal fun CatalogGroupControl(choice:BrowseChoice,onGroup:()->Unit){
    OutlinedButton(onClick=onGroup,modifier=Modifier.fillMaxWidth()){
        Icon(Icons.Default.FilterList,null,Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(choice.group.ifBlank{if(choice.groupRegion.isNotBlank())tr("Zonder groep") else if(choice.excludedRegions.isEmpty())tr("Alle groepen") else tr("Landenfilter · {0} uit",choice.excludedRegions.size)},Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
        Icon(Icons.Default.ArrowDropDown,null)
    }
}
@Composable
internal fun CatalogGroupSortControls(choice:BrowseChoice,onGroup:()->Unit,onSort:(BrowseSort)->Unit,ranked:Boolean=true){
    // Without a ranking the standard order goes by date, and says so.
    fun named(sort:BrowseSort)=if(!ranked && sort==BrowseSort.ADDED_NEW)BrowseSort.ADDED_LATEST else sort
    var chooseSort by remember{mutableStateOf(false)}
    CatalogGroupControl(choice,onGroup)
    Box(Modifier.fillMaxWidth()){
        OutlinedButton(onClick={chooseSort=true},modifier=Modifier.fillMaxWidth()){
            Icon(Icons.Default.Sort,null,Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(named(choice.sort).shortLabel,Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
            Icon(Icons.Default.ArrowDropDown,null)
        }
        DropdownMenu(expanded=chooseSort,onDismissRequest={chooseSort=false}){
            BrowseSort.choices(ranked).forEach{sort->
                DropdownMenuItem(text={Text(named(sort).label)},onClick={onSort(sort);chooseSort=false},trailingIcon={if(choice.sort==sort)Icon(Icons.Default.Check,tr("Geselecteerd"))})
            }
        }
    }
}

@Composable
internal fun CatalogManagerSettings(onResetVisibility:()->Unit,onResetOrder:()->Unit,onHelp:()->Unit){
    var open by remember{mutableStateOf(false)}
    Box{
        IconButton(onClick={open=true}){Icon(Icons.Default.Settings,tr("Catalogusinstellingen"))}
        DropdownMenu(expanded=open,onDismissRequest={open=false}){
            DropdownMenuItem(text={Text(tr("Zichtbaarheid en landen herstellen"))},onClick={open=false;onResetVisibility()})
            DropdownMenuItem(text={Text(tr("Handmatige volgorde herstellen"))},onClick={open=false;onResetOrder()})
            DropdownMenuItem(text={Text(tr("Uitleg"))},onClick={open=false;onHelp()},leadingIcon={Icon(Icons.Default.Info,null)})
        }
    }
}
