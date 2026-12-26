package nl.streamcore

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class OnboardingPage{HELLO,PATH,SETTINGS,ADDONS}
/** Who you are, in which language, and how much the app does by itself. [done] opens the app with everything read again. */
@Composable internal fun Onboarding(stage:FirstRunStage,done:()->Unit){
    val context=LocalContext.current
    val coroutine=rememberCoroutineScope()
    var page by rememberSaveable(stage){mutableStateOf(if(stage==FirstRunStage.SETUP)OnboardingPage.SETTINGS else OnboardingPage.HELLO)}
    val profiles=remember{LocalProfiles(context)}
    var name by rememberSaveable{mutableStateOf(runCatching{profiles.read().selected.name}.getOrDefault("").takeUnless{it==tr("Eigenaar")}.orEmpty())}
    var chosen by rememberSaveable{mutableStateOf(AppLanguage.chosen)}
    var busy by remember{mutableStateOf(false)}
    val demo=remember(stage){stage==FirstRunStage.SETUP && runCatching{Store(context).sources().any(DemoProvider::matches)}.getOrDefault(false)}
    // The first word is already in the language of the device.
    LaunchedEffect(Unit){if(!chosen)runCatching{AppLanguage.choose(context,AppLanguage.suggested(context))};chosen=true}
    fun work(block:suspend ()->Unit){if(busy)return;busy=true;coroutine.launch{
        try{block()}catch(e:CancellationException){throw e}catch(_:Exception){Toast.makeText(context,tr("Opslaan is niet gelukt. Probeer het opnieuw."),Toast.LENGTH_LONG).show()}finally{busy=false}
    }}
    suspend fun remember()=withContext(Dispatchers.IO){
        if(name.isNotBlank())profiles.save(ProfileContext.LOCAL,ProfileContext.LOCAL,name.trim(),true)
        SetupPresets.language(context,AppLanguage.code)
    }
    fun preset(value:SetupPreset){work{withContext(Dispatchers.IO){SetupPresets.apply(context,value)};AddonExtras.setStyle(context,value.file);PortableSettings.applied(context);page=OnboardingPage.ADDONS}}
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)work{
            val ok=withContext(Dispatchers.IO){runCatching{PortableSettings.import(context,PortableSettings.read(context,uri))}.isSuccess}
            if(ok){AddonExtras.setStyle(context,"custom");PortableSettings.applied(context);page=OnboardingPage.ADDONS}
            else Toast.makeText(context,tr("Ongeldig of niet-ondersteund instellingenbestand."),Toast.LENGTH_LONG).show()
        }
    }
    val first=if(stage==FirstRunStage.SETUP)OnboardingPage.SETTINGS else OnboardingPage.HELLO
    BackHandler(page!=first && !busy){page=OnboardingPage.entries[page.ordinal-1]}
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
        val glow=MaterialTheme.colorScheme.primary
        Box(Modifier.fillMaxSize().drawBehind{drawRect(Brush.radialGradient(listOf(glow.copy(alpha=.22f),Color.Transparent),Offset(size.width*.85f,0f),size.maxDimension*.7f))}.safeDrawingPadding(),contentAlignment=Alignment.TopCenter){
            AnimatedContent(page,Modifier.widthIn(max=560.dp).fillMaxSize(),transitionSpec={
                val d=if(targetState>initialState)1 else -1
                (slideInHorizontally(tween(280)){it/3*d}+fadeIn(tween(220))) togetherWith (slideOutHorizontally(tween(220)){-it/4*d}+fadeOut(tween(140)))
            },label="onboarding"){shown->
                when(shown){
                    OnboardingPage.HELLO->Page(tr("Welkom bij StreamCore"),tr("Je films, series en zenders in één app, op je eigen toestel."),
                        action=tr("Verder"),enabled=!busy && (name.isBlank() || LocalProfiles.validName(name.trim())),next={work{remember();page=OnboardingPage.PATH}}){
                        LanguagePicker()
                        val focus=LocalFocusManager.current
                        OutlinedTextField(name,{if(it.length<=40)name=it},Modifier.fillMaxWidth().testTag("onboarding-name"),label={Text(tr("Hoe heet je?"))},placeholder={Text(tr("Eigenaar"))},
                            supportingText={Text(tr("De naam van je profiel, alleen op dit toestel."))},singleLine=true,leadingIcon={Icon(Icons.Default.Person,null)},shape=MaterialTheme.shapes.large,
                            keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Words,imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={focus.clearFocus()}))
                    }
                    OnboardingPage.PATH->Page(if(name.isBlank())tr("Hoe wil je beginnen?") else tr("Hoi {0}, hoe wil je beginnen?",name.trim()),tr("Je kunt later alles nog aanpassen.")){
                        BigChoice(Icons.Default.PlayCircle,tr("Laat me de app zien"),tr("Een korte rondleiding met een demo-catalogus. Zonder account en zonder internet."),"onboarding-demo",true,!busy){FirstRun.move(context,FirstRunStage.TOUR)}
                        BigChoice(Icons.Default.Tune,tr("Ik stel het zelf in"),tr("Kies hoe automatisch de app werkt en voeg je eigen bron toe."),"onboarding-self",false,!busy){page=OnboardingPage.SETTINGS}
                    }
                    OnboardingPage.SETTINGS->Page(tr("Hoeveel mag de app zelf doen?"),tr("Eén keuze, daarna pas je losse onderdelen aan bij de instellingen.")){
                        BigChoice(Icons.Default.AutoAwesome,tr("Alles automatisch"),tr("Metadata ophalen, titels herkennen, bij het opstarten synchroniseren, meldingen en trailers. Schermopnames zijn toegestaan."),"preset-automatic",true,!busy){preset(SetupPreset.AUTOMATIC)}
                        BigChoice(Icons.Default.Shield,tr("Kaal"),tr("Niets gaat vanzelf en alles staat op veilig. Je zet zelf aan wat je wilt."),"preset-bare",false,!busy){preset(SetupPreset.BARE)}
                        BigChoice(Icons.Default.FileOpen,tr("Uit een bestand"),tr("Neem de instellingen over die je eerder als JSON hebt geëxporteerd."),"preset-import",false,!busy){import.launch(arrayOf("application/json","text/plain","application/octet-stream"))}
                    }
                    OnboardingPage.ADDONS->{
                        val linker=rememberAddonLinker(demo)
                        val open=linker.addons.orEmpty().let{all->all.filter{a->!a.linked && all.none{it.role==a.role && it.linked}}.distinctBy{it.role}}
                        Page(tr("Uitbreidingen"),tr("StreamCore werkt ook zonder. Een add-on is een aparte app en vraagt zelf toestemming voor wat die doet."),
                            action=if(open.isNotEmpty())tr("Vertrouwen en koppelen") else tr("Naar StreamCore"),enabled=!busy && linker.addons!=null && linker.current==null,next={if(open.isNotEmpty())linker.link(open) else done()},
                            second=if(open.isNotEmpty())tr("Later koppelen") else null,skip=done){AddonRows(linker)}
                    }
                }
            }
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }
}
@Composable private fun Page(title:String,text:String,action:String?=null,enabled:Boolean=true,next:()->Unit={},second:String?=null,skip:()->Unit={},content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxSize().padding(horizontal=24.dp)){
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top=36.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
            Image(painterResource(R.drawable.streamcore_brand),null,Modifier.size(64.dp).clip(MaterialTheme.shapes.large))
            Text(title,Modifier.semantics{heading()},style=MaterialTheme.typography.headlineLarge)
            Text(text,style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            content()
        }
        if(action!=null)Button(onClick=next,enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=54.dp).testTag("onboarding-next")){Text(action,style=MaterialTheme.typography.titleMedium)}
        if(second!=null)TextButton(onClick=skip,modifier=Modifier.fillMaxWidth().testTag("onboarding-skip")){Text(second)}
        Spacer(Modifier.height(20.dp))
    }
}
@Composable private fun BigChoice(icon:ImageVector,title:String,text:String,tag:String,first:Boolean,enabled:Boolean,open:()->Unit){
    val colors=MaterialTheme.colorScheme
    Surface(onClick=open,enabled=enabled,modifier=Modifier.fillMaxWidth().testTag(tag),shape=MaterialTheme.shapes.large,color=if(first)colors.primaryContainer else colors.surfaceContainer,contentColor=if(first)colors.onPrimaryContainer else colors.onSurface){
        Row(Modifier.padding(18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
            Icon(icon,null,Modifier.size(32.dp),tint=if(first)colors.onPrimaryContainer else colors.primary)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(title,style=MaterialTheme.typography.titleMedium)
                Text(text,style=MaterialTheme.typography.bodyMedium,color=if(first)colors.onPrimaryContainer.copy(alpha=.82f) else colors.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight,null)
        }
    }
}
/** The language of the app itself. Changes at once, also while this is on screen. */
@Composable internal fun LanguagePicker(changed:()->Unit={}){
    val context=LocalContext.current
    val tongues=remember{AppLanguage.available(context)}
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).semantics{collectionInfo=CollectionInfo(1,tongues.size)},horizontalArrangement=Arrangement.spacedBy(10.dp)){
        for(tongue in tongues){
            val selected=AppLanguage.code==tongue.code
            Surface(Modifier.testTag("language-"+tongue.code).clip(MaterialTheme.shapes.large).selectable(selected,role=Role.RadioButton){
                runCatching{AppLanguage.choose(context,tongue.code)}.onSuccess{changed()}
            },shape=MaterialTheme.shapes.large,color=if(selected)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                border=BorderStroke(if(selected)2.dp else 1.dp,if(selected)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)){
                Row(Modifier.padding(horizontal=18.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Text(tongue.flag,Modifier.clearAndSetSemantics{},style=MaterialTheme.typography.headlineSmall)
                    Text(tongue.name,style=MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
/** While the demo arrives. Always long enough to see what happens, never longer than the import needs. */
@Composable internal fun TourImport(films:Int,series:Int,channels:Int){
    val turn=rememberInfiniteTransition(label="import").animateFloat(0f,1f,infiniteRepeatable(tween(1100,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="pulse")
    Surface(Modifier.fillMaxSize().testTag("tour-import"),color=MaterialTheme.colorScheme.background){
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp,Alignment.CenterVertically)){
            Image(painterResource(R.drawable.streamcore_brand),null,Modifier.size(88.dp).graphicsLayer{val s=.94f+turn.value*.08f;scaleX=s;scaleY=s}.clip(MaterialTheme.shapes.extraLarge))
            Text(tr("Demo-catalogus importeren"),Modifier.semantics{liveRegion=LiveRegionMode.Polite},style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
            Text(tr("{0} films · {1} series · {2} zenders",films,series,channels),style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(Modifier.widthIn(max=260.dp).fillMaxWidth().clip(CircleShape))
        }
    }
}
