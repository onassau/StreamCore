package nl.streamcore

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import java.util.Locale

private val countryCodes=listOf("UNKNOWN","INT","EN","MULTI","ADULT","AR_LABEL","LATAM","MENA","NORDIC")+Locale.getISOCountries().toList()
internal fun countryLabel(code:String):String=when(code){
    "UNKNOWN"->tr("Onbekend")
    "INT"->tr("Internationaal")
    "EN"->tr("Engelstalig")
    "MULTI"->tr("Meertalig")
    "ADULT"->tr("18+ / Volwassenen")
    "AR_LABEL"->tr("AR / Arabischtalig (providerlabel)")
    "LATAM"->tr("Latijns-Amerika")
    "MENA"->tr("Midden-Oosten / Noord-Afrika")
    "NORDIC"->tr("Scandinavië")
    else -> Locale("",code).getDisplayCountry(AppLanguage.locale).ifBlank{code}+" · "+code
}
private fun kindLabel(kind:MediaKind)=when(kind){MediaKind.TV->"TV";MediaKind.MOVIE->tr("Films");MediaKind.SERIES->tr("Series");else->tr("Afleveringen")}
private data class RuleTarget(val scope:String,val target:String,val label:String)
private data class OrderTarget(val group:String?,val target:String,val label:String,val countryLevel:Boolean=false)

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun VisibilityToggle(hidden:Boolean,label:String,toggle:()->Unit,advanced:()->Unit){
    Box(Modifier.size(48.dp).combinedClickable(
        role=Role.Button,
        onClickLabel=if(hidden)tr("Tonen") else tr("Verbergen"),
        onLongClickLabel=tr("Zichtbaarheidsregel"),
        onClick=toggle,onLongClick=advanced
    ),contentAlignment=Alignment.Center){
        Icon(if(hidden)Icons.Default.VisibilityOff else Icons.Default.Visibility,
            contentDescription=(if(hidden)tr("Verborgen: ") else tr("Zichtbaar: "))+label,
            tint=if(hidden)MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun ProviderCatalogManager(source:Source,vm:MainModel,close:()->Unit){
    var kind by rememberSaveable{mutableStateOf(MediaKind.TV)}
    var country by rememberSaveable(kind){mutableStateOf("")}
    var category by rememberSaveable(kind,country){mutableStateOf<String?>(null)}
    var itemsMode by rememberSaveable(kind){mutableStateOf(false)}
    var search by rememberSaveable(kind,country,category,itemsMode){mutableStateOf("")}
    var hiddenOnly by rememberSaveable(kind){mutableStateOf(false)}
    var countryMenu by remember{mutableStateOf(false)}
    var editRule by remember{mutableStateOf<RuleTarget?>(null)}
    var editCountry by remember{mutableStateOf<String?>(null)}
    var reset by remember{mutableStateOf(false)}
    var resetOrder by remember{mutableStateOf(false)}
    var help by rememberSaveable{mutableStateOf(false)}
    var orderTarget by remember{mutableStateOf<OrderTarget?>(null)}
    val groups by remember(source.id,kind){vm.dao.managedGroups(source.id,kind.name)}.collectAsState(initial=emptyList())
    val rules by remember(source.id,kind){vm.dao.visibilityRules(source.id,kind.name)}.collectAsState(initial=emptyList())
    val hidden by remember(source.id,kind){vm.dao.hiddenCount(source.id,kind.name)}.collectAsState(initial=0)
    val countries=remember(groups){groups.map{it.country}.distinct()}
    var expanded by rememberSaveable(source.id,kind){mutableStateOf(arrayListOf<String>())}
    val visibleGroups=remember(groups,country,search){groups.filter{(country.isBlank()||it.country==country) && (it.category.contains(search.trim(),true)||countryLabel(it.country).contains(search.trim(),true))}}
    fun explicit(scope:String,target:String)=rules.firstOrNull{it.scope==scope&&it.target==target}?.hidden
    fun regionHidden(code:String)=explicit("COUNTRY",code) ?: explicit("TYPE","") ?: false
    fun groupHidden(code:String,group:String)=explicit("GROUP",group) ?: regionHidden(code)
    fun chooseCountry(value:String){if(value.isNotBlank())expanded=ArrayList((expanded+value).distinct());country=value;category=null;itemsMode=false;hiddenOnly=false;countryMenu=false;search=""}
    fun back(){if(itemsMode){itemsMode=false;category=null;search="";hiddenOnly=false}else close()}
    BackScreenChrome()
    Dialog(onDismissRequest={back()},properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(modifier=Modifier.fillMaxSize().safeDrawingPadding(),color=MaterialTheme.colorScheme.surface){
            Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick={back()}){Icon(Icons.Default.ArrowBack,tr("Terug"))}
                    Column(Modifier.weight(1f)){Text(tr("Catalogus beheren"),style=MaterialTheme.typography.titleLarge,maxLines=1,overflow=TextOverflow.Ellipsis);Text(source.name,maxLines=1,overflow=TextOverflow.Ellipsis)}
                    CatalogManagerSettings(onResetVisibility={reset=true},onResetOrder={resetOrder=true},onHelp={help=true})
                }
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    listOf(MediaKind.TV,MediaKind.MOVIE,MediaKind.SERIES).forEach{k->
                        FilterChip(selected=kind==k,onClick={kind=k;country="";category=null;itemsMode=false;hiddenOnly=false;search=""},label={Text(kindLabel(k))})
                    }
                }
                Text(tr("{0} verborgen · media blijven opgeslagen",hidden),style=MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.weight(1f)){
                        OutlinedButton(onClick={countryMenu=true},modifier=Modifier.fillMaxWidth()){
                            Text(if(country.isBlank())tr("Alle landen / categorieën") else countryLabel(country),Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
                            Icon(Icons.Default.ArrowDropDown,null)
                        }
                        DropdownMenu(expanded=countryMenu,onDismissRequest={countryMenu=false}){
                            DropdownMenuItem(text={Text(tr("Alle landen / categorieën"))},onClick={chooseCountry("")})
                            countries.forEach{c->DropdownMenuItem(text={Text(countryLabel(c))},onClick={chooseCountry(c)})}
                        }
                    }
                    val scope=if(country.isBlank())"TYPE" else "COUNTRY"
                    val selectedRule=rules.firstOrNull{it.scope==scope&&it.target==country}
                    OutlinedButton(onClick={editRule=if(country.isBlank())RuleTarget("TYPE","",kindLabel(kind)) else RuleTarget("COUNTRY",country,countryLabel(country))}){
                        Icon(if(selectedRule?.hidden==true)Icons.Default.VisibilityOff else Icons.Default.Visibility,null,Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Regel"))
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    FilterChip(!itemsMode,{itemsMode=false;category=null;search="";hiddenOnly=false},{Text(tr("Groepen"))})
                    FilterChip(itemsMode&&!hiddenOnly,{itemsMode=true;category=null;search="";hiddenOnly=false},{Text(tr("Media"))})
                    FilterChip(itemsMode&&hiddenOnly,{hiddenOnly=!hiddenOnly;itemsMode=true;category=null;search=""},{Text(tr("Verborgen"))})
                }
                if(itemsMode && category!=null)Text(tr("Groep: ")+category.orEmpty().ifBlank{tr("Zonder groep")},style=MaterialTheme.typography.labelLarge)
                OutlinedTextField(search,{search=it},modifier=Modifier.fillMaxWidth(),placeholder={Text(if(itemsMode)tr("Media zoeken") else tr("Groepen zoeken"))},singleLine=true,leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={SearchClearAction(search,{search=""})})
                if(itemsMode){
                    val rows=remember(source.id,kind,country,category,search,hiddenOnly){vm.managedPage(source.id,kind,country,category,search,hiddenOnly)}.collectAsLazyPagingItems()
                    if(rows.itemCount==0 && rows.loadState.refresh is LoadState.Loading)LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if(rows.loadState.refresh is LoadState.Error)TextButton(onClick={rows.retry()}){Text(tr("Opnieuw proberen"))}
                    else if(rows.itemCount==0)Text(tr("Geen media gevonden."))
                    LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        items(rows.itemCount,key=rows.itemKey{it.row.id}){index->rows[index]?.let{item->
                            Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f)){
                                    Text(displayMediaTitle(item.row.kind,item.row.title,item.row.releaseDate,item.row.releaseYear),maxLines=2,overflow=TextOverflow.Ellipsis)
                                    Text(countryLabel(item.country)+" · "+item.row.category,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                                }
                                IconButton(onClick={orderTarget=OrderTarget(item.row.category,item.row.id,displayMediaTitle(item.row.kind,item.row.title,item.row.releaseDate,item.row.releaseYear))}){Icon(Icons.Default.Sort,tr("Volgorde media"))}
                                VisibilityToggle(item.hidden,displayMediaTitle(item.row.kind,item.row.title,item.row.releaseDate,item.row.releaseYear),
                                    toggle={vm.setVisibility(source.id,kind,"ITEM",item.row.id,!item.hidden)},
                                    advanced={editRule=RuleTarget("ITEM",item.row.id,displayMediaTitle(item.row.kind,item.row.title,item.row.releaseDate,item.row.releaseYear))})
                            }
                            HorizontalDivider()
                        }}
                        if(rows.loadState.append is LoadState.Loading)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
                        if(rows.loadState.append is LoadState.Error)item{TextButton(onClick={rows.retry()}){Text(tr("Opnieuw proberen"))}}
                    }
                }else{
                    LazyColumn(Modifier.weight(1f)){
                        visibleGroups.groupBy{it.country}.forEach{(code,children)->
                            item(key="country:"+code){
                                val opened=code in expanded || search.isNotBlank()
                                val total=children.sumOf{it.count}
                                val visible=children.sumOf{it.count-it.hiddenCount}
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                    TextButton(onClick={expanded=ArrayList(if(code in expanded)expanded.filter{it!=code} else expanded+code)},modifier=Modifier.weight(1f)){
                                        Icon(if(opened)Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,null)
                                        Column(Modifier.weight(1f)){
                                            Text(countryLabel(code),style=MaterialTheme.typography.titleMedium)
                                            Text(tr("{0} groepen · {1}/{2} zichtbaar",children.size,visible,total),style=MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    IconButton(onClick={orderTarget=OrderTarget(null,code,countryLabel(code),true)}){Icon(Icons.Default.Sort,tr("Volgorde land / categorie"))}
                                    VisibilityToggle(regionHidden(code),countryLabel(code),
                                        toggle={vm.setVisibility(source.id,kind,"COUNTRY",code,!regionHidden(code))},
                                        advanced={editRule=RuleTarget("COUNTRY",code,countryLabel(code))})
                                }
                                HorizontalDivider()
                            }
                            if(code in expanded || search.isNotBlank())items(children,key={"group:"+it.category}){g->
                            Row(Modifier.fillMaxWidth().padding(start=20.dp,top=4.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically){
                                TextButton(onClick={category=g.category;itemsMode=true;search="";hiddenOnly=false},modifier=Modifier.weight(1f)){
                                    Column(Modifier.fillMaxWidth()){
                                        Text(g.category.ifBlank{tr("Zonder groep")},maxLines=2,overflow=TextOverflow.Ellipsis)
                                        Text(countryLabel(g.country)+" · "+(g.count-g.hiddenCount)+"/"+g.count+tr(" zichtbaar"),style=MaterialTheme.typography.bodySmall)
                                    }
                                }
                                IconButton(onClick={orderTarget=OrderTarget(null,g.category,g.category.ifBlank{tr("Zonder groep")})}){Icon(Icons.Default.Sort,tr("Volgorde groep"))}
                                IconButton(onClick={editCountry=g.category}){Icon(Icons.Default.Public,tr("Land corrigeren"))}
                                VisibilityToggle(groupHidden(g.country,g.category),g.category.ifBlank{tr("Zonder groep")},
                                    toggle={vm.setVisibility(source.id,kind,"GROUP",g.category,!groupHidden(g.country,g.category))},
                                    advanced={editRule=RuleTarget("GROUP",g.category,g.category.ifBlank{tr("Zonder groep")})})
                            }
                            HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
    orderTarget?.let{target->
        AlertDialog(onDismissRequest={orderTarget=null},title={Text(target.label)},text={
            Column {
                Text(if(target.countryLevel)tr("Volgorde van landen en categorieën") else if(target.group==null)tr("Volgorde binnen dit land / categorie") else tr("Volgorde binnen de groep (ook verborgen items)"))
                listOf(ManualMove.FIRST to tr("Helemaal bovenaan"),ManualMove.UP to tr("Eén plaats omhoog"),ManualMove.DOWN to tr("Eén plaats omlaag")).forEach{(move,label)->
                    TextButton(onClick={vm.moveManual(source.id,kind,target.group,target.target,move,target.countryLevel);orderTarget=null}){Text(label)}
                }
            }
        },confirmButton={TextButton(onClick={orderTarget=null}){Text(tr("Sluiten"))}})
    }
    if(help)AlertDialog(onDismissRequest={help=false},title={Text(tr("Uitleg catalogusbeheer"))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("Tik op het oog om te tonen of verbergen. Houd het oog vast voor overerving of uitzonderingen."))
            Text(tr("De meest specifieke regel wint: media > groep > land > mediatype. Onderliggende uitzonderingen blijven behouden. De aantallen tonen de effectieve zichtbaarheid."))
            Text(tr("Gebruik de sorteerknoppen om landen, groepen en media te verplaatsen. Kies Handmatig in de catalogus om die volgorde te gebruiken."))
            Text(tr("Verborgen media en favorieten blijven opgeslagen. Zichtbaarheid en handmatige volgorde kunnen afzonderlijk worden hersteld."))
        }
    },confirmButton={TextButton(onClick={help=false}){Text(tr("Sluiten"))}})
    if(resetOrder)AlertDialog(onDismissRequest={resetOrder=false},title={Text(tr("Volgorde herstellen?"))},text={Text(tr("Verwijdert de handmatige volgorde voor dit mediatype. Zichtbaarheid en favorieten blijven behouden."))},confirmButton={TextButton(onClick={vm.resetManual(source.id,kind);resetOrder=false}){Text(tr("Herstellen"))}},dismissButton={TextButton(onClick={resetOrder=false}){Text(tr("Annuleren"))}})
    editRule?.let{target->
        val current=rules.firstOrNull{it.scope==target.scope&&it.target==target.target}?.hidden
        AlertDialog(onDismissRequest={editRule=null},title={Text(target.label)},text={
            Column{
                listOf(null to tr("Overnemen van bovenliggende regel"),false to tr("Altijd tonen"),true to tr("Verbergen")).forEach{(value,label)->
                    Row(verticalAlignment=Alignment.CenterVertically){
                        RadioButton(selected=current==value,onClick={vm.setVisibility(source.id,kind,target.scope,target.target,value);editRule=null})
                        TextButton(onClick={vm.setVisibility(source.id,kind,target.scope,target.target,value);editRule=null}){Text(label)}
                    }
                }
            }
        },confirmButton={TextButton(onClick={editRule=null}){Text(tr("Sluiten"))}})
    }
    editCountry?.let{group->
        var filter by remember(group){mutableStateOf("")}
        AlertDialog(onDismissRequest={editCountry=null},title={Text(tr("Land corrigeren"))},text={
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                OutlinedTextField(filter,{filter=it},singleLine=true,placeholder={Text(tr("Land zoeken"))},trailingIcon={SearchClearAction(filter,{filter=""})})
                TextButton(onClick={vm.setCountry(source.id,kind,group,null);editCountry=null}){Text(tr("Automatisch herkennen"))}
                LazyColumn(Modifier.heightIn(max=300.dp)){
                    items(countryCodes.filter{countryLabel(it).contains(filter.trim(),true)}.sortedBy(::countryLabel)){c->
                        TextButton(onClick={vm.setCountry(source.id,kind,group,c);editCountry=null}){Text(countryLabel(c))}
                    }
                }
            }
        },confirmButton={TextButton(onClick={editCountry=null}){Text(tr("Sluiten"))}})
    }
    if(reset)AlertDialog(onDismissRequest={reset=false},title={Text(tr("Filters herstellen?"))},text={Text(tr("Alle zichtbaarheid- en landcorrecties voor dit mediatype worden verwijderd. De catalogus en favorieten blijven behouden."))},confirmButton={TextButton(onClick={vm.resetVisibility(source.id,kind);reset=false;country="";category=null;hiddenOnly=false}){Text(tr("Herstellen"))}},dismissButton={TextButton(onClick={reset=false}){Text(tr("Annuleren"))}})
}
