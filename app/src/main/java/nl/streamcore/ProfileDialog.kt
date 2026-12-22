package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable internal fun ProfileDialog(vm:MainModel,close:()->Unit,changed:()->Unit,back:(()->Unit)?=null){
    var editing by remember{mutableStateOf<LocalProfile?>(null)}
    var adding by remember{mutableStateOf(false)}
    val directory=vm.profileDirectory
    AlertDialog(onDismissRequest={if(!vm.busy)(back ?: close)()},title={SettingsHeader("Lokale profielen",back ?: close,close,enabled=!vm.busy)} ,text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Eigen kijkgeschiedenis, bibliotheek en voorkeuren. Bronnen en catalogus zijn gedeeld.",style=MaterialTheme.typography.bodySmall)
            for(item in directory.profiles){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    RadioButton(selected=item.context==vm.profile,enabled=vm.canSwitchProfile,onClick={vm.switchProfile(item.context,changed)})
                    Column(Modifier.weight(1f)){
                        Text(item.name,style=MaterialTheme.typography.titleMedium)
                        Text(if(item.owner)"Eigenaar" else if(item.manageSources)"Bronbeheer" else "Persoonlijk profiel",style=MaterialTheme.typography.labelSmall)
                    }
                    if(vm.ownsDevice)TextButton(onClick={editing=item},enabled=vm.canSwitchProfile){Text("Bewerk")}
                }
            }
            if(vm.ownsDevice && directory.profiles.size<LocalProfiles.MAX_PROFILES)
                OutlinedButton(onClick={adding=true},enabled=vm.canSwitchProfile,modifier=Modifier.fillMaxWidth()){Text("Profiel toevoegen")}
            if(!vm.canSwitchProfile)Text("Wacht tot de actieve bewerking is afgerond.",style=MaterialTheme.typography.bodySmall)
            Text("Wisselen vereist nog geen PIN. Dit is geen ouderlijk toezicht.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={})
    if(adding || editing!=null){
        val existing=editing
        var name by remember(existing,adding){mutableStateOf(existing?.name.orEmpty())}
        var manage by remember(existing,adding){mutableStateOf(existing?.manageSources ?: false)}
        val valid=LocalProfiles.validName(name.trim()) && directory.profiles.none{it.context!=existing?.context && it.name.equals(name.trim(),true)}
        AlertDialog(onDismissRequest={adding=false;editing=null},title={Text(if(adding)"Nieuw profiel" else "Profiel bewerken")},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(name,{name=it.take(40)},singleLine=true,label={Text("Naam")},isError=name.isNotBlank() && !valid)
                if(existing?.owner!=true)SettingsToggle("Gedeeld bronbeheer",manage){manage=it}
                Text("Bronbeheer mag bronnen wijzigen, verwijderen en cataloguszichtbaarheid aanpassen voor iedereen.",style=MaterialTheme.typography.bodySmall)
            }
        },confirmButton={TextButton(enabled=valid && vm.canSwitchProfile,onClick={vm.saveProfile(existing?.context,name,manage);adding=false;editing=null}){Text("Opslaan")}},
            dismissButton={TextButton(onClick={adding=false;editing=null}){Text("Annuleren")}})
    }
}
