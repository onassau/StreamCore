package nl.streamcore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal val LocalBackScreenRegistry=staticCompositionLocalOf<(Any,Boolean)->Unit>{{_,_->}}
/** Full-screen child surfaces own their navigation; root chrome must not bleed through. */
@Composable internal fun BackScreenChrome(){
    val registry=LocalBackScreenRegistry.current
    val token=remember{Any()}
    DisposableEffect(registry,token){
        registry(token,true)
        onDispose{registry(token,false)}
    }
}

/** Back is always on the left. [brief] shows the label as part of the back action, as on the first page. */
@Composable internal fun SettingsBar(title:String,back:()->Unit,close:()->Unit,enabled:Boolean=true,brief:Boolean=false,actions:@Composable ()->Unit={}){
    Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
        if(brief){
            TextButton(onClick=back,enabled=enabled){Icon(Icons.Default.ArrowBack,null);Spacer(Modifier.width(8.dp));Text(title)}
            Spacer(Modifier.weight(1f))
        }else{
            IconButton(onClick=back,enabled=enabled){Icon(Icons.Default.ArrowBack,tr("Terug"))}
            Text(title,Modifier.weight(1f).semantics{heading()},style=MaterialTheme.typography.titleLarge)
        }
        actions()
        IconButton(onClick=close,enabled=enabled){Icon(Icons.Default.Close,tr("Sluiten"))}
    }
}
/** One settings page. While [enabled] is false a running change finishes before the page can be left. */
@Composable internal fun SettingsPage(title:String,back:()->Unit,close:()->Unit,enabled:Boolean=true,content:@Composable ColumnScope.()->Unit){
    BackHandler(!enabled){}
    Column(Modifier.fillMaxSize()){
        SettingsBar(title,back,close,enabled)
        ProvideTextStyle(MaterialTheme.typography.bodyMedium){
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start=20.dp,end=20.dp,top=8.dp,bottom=24.dp),
                verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
        }
    }
}
@Composable internal fun SettingsNote(text:String)=Text(text,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)

@Composable internal fun SettingsLink(title:String,open:()->Unit,enabled:Boolean=true){
    Column{
        Row(Modifier.fillMaxWidth().clickable(enabled=enabled,onClick=open).padding(vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically){
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,
                color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Default.KeyboardArrowRight,null)
        }
        HorizontalDivider()
    }
}
