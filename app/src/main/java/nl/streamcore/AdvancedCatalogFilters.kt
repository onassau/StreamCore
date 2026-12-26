package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
internal fun AdvancedCatalogFilters(kind:MediaKind,choice:BrowseChoice,update:(BrowseChoice)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){
        Icon(Icons.Default.Tune,null,Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(tr("Geavanceerde filters"),Modifier.weight(1f))
        Icon(Icons.Default.ArrowDropDown,null)
    }
    if(open){
        var from by rememberSaveable(kind){mutableStateOf(choice.yearFrom?.toString().orEmpty())}
        var to by rememberSaveable(kind){mutableStateOf(choice.yearTo?.toString().orEmpty())}
        var period by rememberSaveable(kind){mutableStateOf(choice.addedPeriod)}
        val low=from.toIntOrNull();val high=to.toIntOrNull()
        val yearsValid=kind==MediaKind.TV || ((from.isEmpty()||low!=null&&low in 1800..2199) && (to.isEmpty()||high!=null&&high in 1800..2199) && (low==null||high==null||low<=high))
        AlertDialog(onDismissRequest={open=false},title={Text(tr("Geavanceerde filters"))},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(kind!=MediaKind.TV){
                    Text(tr("Verschijningsjaar"))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedTextField(from,{from=it.filter(Char::isDigit).take(4)},Modifier.weight(1f),label={Text(tr("Vanaf"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
                        OutlinedTextField(to,{to=it.filter(Char::isDigit).take(4)},Modifier.weight(1f),label={Text(tr("Tot"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
                    }
                    if(!yearsValid)Text(tr("Voer geldige jaren in, vanaf ≤ tot."),color=MaterialTheme.colorScheme.error)
                    HorizontalDivider()
                }
                Text(tr("Toegevoegd door provider"))
                AddedPeriod.entries.forEach{option->
                    Row(verticalAlignment=Alignment.CenterVertically){
                        RadioButton(selected=period==option,onClick={period=option})
                        TextButton(onClick={period=option}){Text(option.label)}
                    }
                }
            }
        },confirmButton={TextButton(enabled=yearsValid,onClick={
            update(choice.copy(yearFrom=if(kind==MediaKind.TV)null else low,yearTo=if(kind==MediaKind.TV)null else high,addedPeriod=period));open=false
        }){Text(tr("Toepassen"))}},dismissButton={TextButton(onClick={open=false}){Text(tr("Annuleren"))}})
    }
}
