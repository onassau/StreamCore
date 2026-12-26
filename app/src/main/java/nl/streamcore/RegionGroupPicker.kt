package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Browse-only selections. Provider visibility rules are never written here. */
internal fun BrowseChoice.toggleRegion(code:String):BrowseChoice =
    copy(group="",groupRegion="",excludedRegions=if(code in excludedRegions)excludedRegions-code else excludedRegions+code)

internal fun BrowseChoice.selectGroup(row:BrowseGroup):BrowseChoice =
    copy(group=row.category,groupRegion=row.country,excludedRegions=excludedRegions-row.country)

@Composable
internal fun RegionGroupPicker(groups:List<BrowseGroup>,choice:BrowseChoice,update:(BrowseChoice)->Unit,close:()->Unit){
    var query by rememberSaveable{mutableStateOf("")}
    var expanded by rememberSaveable{mutableStateOf(arrayListOf<String>())}
    val regions=remember(groups){groups.groupBy{it.country}}
    val filtered=remember(regions,query){
        val q=query.trim()
        regions.mapValues{(code,children)->
            if(q.isBlank()||countryLabel(code).contains(q,true)||code.contains(q,true))children
            else children.filter{it.category.ifBlank{tr("Zonder groep")}.contains(q,true)}
        }.filterValues{it.isNotEmpty()}
    }
    AlertDialog(onDismissRequest=close,title={Text(tr("Groep kiezen"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),placeholder={Text(tr("Landen of groepen zoeken"))},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={SearchClearAction(query,{query=""})},singleLine=true)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={update(choice.copy(group="",groupRegion="",excludedRegions=emptySet()))},modifier=Modifier.weight(1f)){
                    Text(if(choice.group.isBlank()&&choice.groupRegion.isBlank()&&choice.excludedRegions.isEmpty())tr("✓ Alle groepen") else tr("Alle groepen"))
                }
                IconButton(onClick={
                    val codes=regions.keys
                    val allEnabled=codes.isNotEmpty()&&codes.none{it in choice.excludedRegions}
                    update(choice.copy(group="",groupRegion="",excludedRegions=if(allEnabled)choice.excludedRegions+codes else emptySet()))
                },enabled=regions.isNotEmpty()){
                    Icon(if(regions.keys.any{it !in choice.excludedRegions})Icons.Default.Visibility else Icons.Default.VisibilityOff,tr("Alle landen aan/uit"))
                }
            }
            Text(tr("{0}/{1} landen / categorieën · {2} groepen",regions.keys.count{it !in choice.excludedRegions},regions.size,filtered.values.sumOf{it.size}),style=MaterialTheme.typography.labelSmall)
            if(filtered.isEmpty())Text(tr("Geen groepen gevonden"),style=MaterialTheme.typography.bodyMedium)
            LazyColumn(Modifier.heightIn(max=420.dp)){
                filtered.forEach{(code,children)->
                    val enabled=code !in choice.excludedRegions
                    val open=code in expanded || query.isNotBlank()
                    item(key="region:"+code){
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Row(Modifier.weight(1f).clickable{expanded=ArrayList(if(code in expanded)expanded.filter{it!=code} else expanded+code)}.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                                Icon(if(open)Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,null)
                                Column(Modifier.weight(1f)){
                                    Text(countryLabel(code),style=MaterialTheme.typography.titleSmall)
                                    Text(tr("{0} groepen · {1} items",regions[code].orEmpty().size,regions[code].orEmpty().sumOf{it.count}),style=MaterialTheme.typography.labelSmall)
                                }
                            }
                            IconButton(onClick={update(choice.toggleRegion(code))}){
                                Icon(if(enabled)Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    (if(enabled)tr("Deselecteer ") else tr("Selecteer "))+countryLabel(code),
                                    tint=if(enabled)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider()
                    }
                    if(open)items(children,key={"group:"+it.country+":"+it.category}){row->
                        Row(Modifier.fillMaxWidth().clickable{update(choice.selectGroup(row));close()}.padding(start=16.dp,top=6.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
                            RadioButton(enabled&&choice.group==row.category&&(choice.groupRegion==row.country||choice.groupRegion.isBlank()&&choice.group.isNotBlank()),onClick=null)
                            Spacer(Modifier.width(6.dp))
                            Text(row.category.ifBlank{tr("Zonder groep")},Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis,color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(6.dp))
                            Text(row.count.toString(),style=MaterialTheme.typography.labelSmall)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick=close){Text(tr("Gereed"))}})
}
