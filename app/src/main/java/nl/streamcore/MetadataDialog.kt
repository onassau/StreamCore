package nl.streamcore

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Flat bounded extras; deliberately no URI grants, provider account fields or stream URLs. */
internal fun metadataIntent(q:MetadataQuery,nonce:String):Intent {
    require(q.valid())
    return Intent(MetadataProtocol.ACTION).putExtra("version",MetadataProtocol.VERSION)
        .putExtra("nonce",nonce).putExtra("title",q.title).putExtra("kind",q.kind)
        .putExtra("year",q.year ?: 0).putExtra("language",q.language)
}
internal fun metadataResult(data:Intent?,nonce:String,kind:String):MetadataRecord?=runCatching {
    require(data!=null && nonce.isNotBlank() && data.getIntExtra("version",-1)==MetadataProtocol.VERSION &&
        data.getStringExtra("nonce")==nonce)
    MetadataRecord(data.getStringExtra("provider").orEmpty(),data.getStringExtra("externalId").orEmpty(),
        data.getStringExtra("title").orEmpty(),data.getStringExtra("kind").orEmpty(),
        data.getIntExtra("year",0).takeIf{it!=0},data.getStringExtra("overview").orEmpty(),
        if(data.hasExtra("rating"))data.getDoubleExtra("rating",Double.NaN) else null,
        if(data.hasExtra("votes"))data.getIntExtra("votes",-1) else null,
        safePosterBase64(data.getByteArrayExtra("poster")),
        MetadataDetailCodec.parse(data.getStringExtra("details"),kind,safePosterBase64(data.getByteArrayExtra("backdrop"),landscape=true)),
        MetadataExtendedCodec.parse(data.getStringExtra("extended")))
        .takeIf{it.valid() && it.kind==kind}
}.getOrNull()

internal enum class ChooserSave{CONFIRMED,DESCRIPTION_ONLY,KEPT}
/** The chooser result itself has no authenticated sender. Only the already pinned metadata service
 * can turn the user's explicit choice into a manual confirmation. A result without that proof is a
 * description only and may never erase existing confirmed or received identity evidence. */
internal suspend fun saveChooserResult(context:android.content.Context,cache:MetadataCache,media:Media,language:String,record:MetadataRecord,
    choice:ExtensionChoice?=ExtensionPreference(context).read(),
    verify:suspend (ExtensionChoice,RememberedMetadataMatch)->Boolean={c,m->
        try{MetadataEngine.session(context,c,ProcessTrace.media(media,"P0",language),0){enter();open();refresh(m,language);done(tr("Handmatig bevestigd"));true}}
        catch(e:kotlinx.coroutines.TimeoutCancellationException){false}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){false}
    }):ChooserSave{
    val identity=MetadataFilterIdentity.from(media);val key=identity.key(language)
    val before=cache.readState(key);val prior=cache.match(key)
    val approved=choice?.let{RememberedMetadataMatch.from(it,record,media.identity().year,"MANUAL")}?.takeIf{it.valid() && verify(choice,it)}
    if(approved==null && prior!=null){
        if(prior.provider!=record.provider || prior.externalId!=record.externalId || prior.kind!=record.kind)return ChooserSave.KEPT
        check(cache.save(key,record,identity=identity,language=language,match=prior,refreshOf=before,expectedMatch=prior,requireUnchanged=true)){tr("Metadata gewijzigd")}
        return ChooserSave.DESCRIPTION_ONLY
    }
    check(cache.save(key,record,identity=identity,language=language,match=approved,refreshOf=before,expectedMatch=prior,requireUnchanged=true)){tr("Metadata gewijzigd")}
    check(cache.match(key)==approved){"Manual confirmation not persisted"}
    return if(approved!=null)ChooserSave.CONFIRMED else ChooserSave.DESCRIPTION_ONLY
}

@Composable internal fun MetadataDialog(media:Media,onClose:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val language=remember(context){MetadataPreferences(context).language()}
    val learned=rememberTitleRules()
    val query=remember(media,language,learned){presentationMetadataQuery(media,language,learned)}
    val key=remember(media,language){metadataCacheKey(media,language)}
    var title by rememberSaveable(key){mutableStateOf(query.title)}
    var year by rememberSaveable(key){mutableStateOf(query.year?.toString().orEmpty())}
    var requestedTitle by rememberSaveable(key){mutableStateOf(query.title)}
    var requestedYear by rememberSaveable(key){mutableStateOf(query.year ?: 0)}
    var pending by rememberSaveable(key){mutableStateOf("")}
    var candidate by remember{mutableStateOf<MetadataRecord?>(null)}
    var saved by remember{mutableStateOf<MetadataRecord?>(null)}
    var message by remember{mutableStateOf<String?>(null)}
    var loading by remember{mutableStateOf(true)}
    var manual by rememberSaveable(key){mutableStateOf(false)}
    suspend fun cache():MetadataCache=withContext(Dispatchers.IO){
        MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto(),CatalogDb.open(context))
    }
    LaunchedEffect(key){
        try{val c=cache();saved=withContext(Dispatchers.IO){c.read(key)}}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){message=tr("Lokale metadata niet beschikbaar.")}
        finally{loading=false}
    }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){ result->
        val nonce=pending
        pending=""
        message=null
        if(result.resultCode==Activity.RESULT_OK){
            candidate=metadataResult(result.data,nonce,media.kind.name)
            if(candidate==null)message=tr("Ongeldig antwoord van metadata-app.")
        }
    }
    AlertDialog(onDismissRequest=onClose,title={Text(tr("Metadata"))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(query.title,style=MaterialTheme.typography.titleMedium)
            query.year?.let{Text(tr("Jaar: {0}",it))}
            Text(tr("Metadatataal: ")+metadataLanguages.getValue(language),style=MaterialTheme.typography.labelMedium)
            if(media.description.isNotBlank())Text(media.description.take(2000))
            if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
            saved?.let{record->
                Text(tr("Lokaal opgeslagen"),style=MaterialTheme.typography.labelMedium)
                Text(record.title)
                MetadataPosterPreview(record.posterBase64)
                MetadataFacts(record.details)
                ExtendedMetadataPreview(record.extended)
                record.rating?.let{Text(tr("Waardering: {0} / 10",it))}
                Text(record.overview)
                TextButton(onClick={scope.launch{
                    try{val c=cache();withContext(Dispatchers.IO){c.remove(key,MetadataFilterIdentity.from(media),language)};saved=null}
                    catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(_:Exception){message=tr("Verwijderen mislukt.")}
                }}){Text(tr("Metadata verwijderen"))}
            }
            HorizontalDivider()
            Text(tr("Optionele metadata-app"),style=MaterialTheme.typography.titleSmall)
            Text(tr("Je kiest zelf een geïnstalleerde app. Alleen onderstaande titel, mediatype, jaar en taal worden gedeeld. Er worden geen IPTV-inloggegevens of streamlinks gedeeld."))
            OutlinedTextField(value=title,onValueChange={title=it.take(MetadataProtocol.MAX_TITLE)},label={Text(tr("Zoektitel"))},trailingIcon={SearchClearAction(title,{title=""})},singleLine=true)
            OutlinedTextField(year,{year=it.filter(Char::isDigit).take(4)},label={Text(tr("Zoekjaar (optioneel)"))},trailingIcon={SearchClearAction(year,{year=""})},singleLine=true)
            val alternatives=remember(media,learned){providerTitle(media.title,media.group,learned).alternatives}
            alternatives.forEach{alternate->TextButton(onClick={title=alternate.take(MetadataProtocol.MAX_TITLE)}){Text(tr("Alternatieve zoektitel: ")+alternate)}}
            val validYear=year.isBlank() || year.toIntOrNull()?.let{it in 1800..2199}==true
            if(validYear && title.isNotBlank()){
                val edited=query.copy(title=title.trim(),year=year.toIntOrNull())
                androidx.compose.runtime.key(edited){HeadlessLookupPanel(media,edited){record->saved=record;candidate=null;onClose()}}
            }
            TextButton(onClick={manual=!manual}){Text(if(manual)tr("Handmatige route verbergen") else tr("Handmatige metadata-app (oude route)"))}
            if(manual)Text(tr("Je keuze telt als bevestigd wanneer de gekoppelde metadata-app hetzelfde resultaat herkent. Anders wordt alleen de beschrijving lokaal opgeslagen."),style=MaterialTheme.typography.bodySmall)
            if(manual)TextButton(enabled=title.isNotBlank() && validYear && pending.isEmpty(),onClick={
                val q=query.copy(title=title.trim(),year=year.toIntOrNull())
                if(!q.valid()){message=tr("Ongeldige zoektitel.");return@TextButton}
                candidate=null
                message=null
                val nonce=UUID.randomUUID().toString()
                val intent=metadataIntent(q,nonce)
                if(intent.resolveActivity(context.packageManager)==null){message=tr("Geen compatibele metadata-app geïnstalleerd.");return@TextButton}
                requestedTitle=q.title;requestedYear=q.year ?: 0
                pending=nonce
                try{launcher.launch(Intent.createChooser(intent,tr("Kies metadata-app")))}
                catch(_:Exception){pending="";message=tr("Metadata-app kon niet worden geopend.")}
            }){Text(if(saved==null)tr("Kies metadata-app") else tr("Metadata opnieuw zoeken"))}
            candidate?.let{record->
                HorizontalDivider()
                Text(tr("Metadataresultaat"),style=MaterialTheme.typography.titleSmall)
                Text(record.title+" "+(record.year?.toString() ?: ""))
                if(!metadataMatches(query.copy(title=requestedTitle,year=requestedYear.takeIf{it!=0}),record) || !metadataMatches(query,record))Text(tr("Titel of jaar wijkt af. Controleer de match."))
                MetadataPosterPreview(record.posterBase64)
                Text(record.overview)
                ExtendedMetadataPreview(record.extended)
                saved?.let{Text(tr("Vervangt de opgeslagen match: ")+it.title+" ("+(it.year?.toString() ?: tr("jaar onbekend"))+")",style=MaterialTheme.typography.bodySmall)}
                Row{
                    TextButton(onClick={candidate=null}){Text(tr("Negeren"))}
                    TextButton(enabled=!loading,onClick={scope.launch{
                        loading=true
                        try{val c=cache();val outcome=withContext(Dispatchers.IO){saveChooserResult(context,c,media,language,record)}
                            if(outcome==ChooserSave.KEPT)message=tr("Je eerdere bevestigde match is behouden. Gebruik Zoeken binnen StreamCore om die te wijzigen.")
                            else{saved=record;candidate=null;onClose()}}
                        catch(e:kotlinx.coroutines.CancellationException){throw e}
                        catch(_:Exception){message=tr("Opslaan mislukt.")}
                        finally{loading=false}
                    }}){Text(if(saved==null)tr("Match opslaan") else tr("Match vervangen"))}
                }
            }
            message?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
        }
    },confirmButton={TextButton(onClick=onClose){Text(tr("Sluiten"))}})
}

/** Global cache controls are independent of catalog, history and source configuration. */
@Composable internal fun MetadataSettingsPage(back:()->Unit,close:()->Unit,addon:()->Unit){
    val context=LocalContext.current
    val preferences=remember(context){MetadataPreferences(context)}
    val scope=rememberCoroutineScope()
    var automatic by remember{mutableStateOf(preferences.automatic())}
    var visibleAutomatic by remember{mutableStateOf(preferences.visibleAutomatic())}
    var minimized by remember{mutableStateOf(preferences.minimizedAutomatic())}
    var confirm by remember{mutableStateOf(false)}
    var clearing by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf<String?>(null)}
    SettingsPage(tr("Metadata ophalen"),back,close,enabled=!clearing){
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Checkbox(checked=automatic,enabled=!clearing,onCheckedChange={automatic=it;preferences.setAutomatic(it);IdentityBackground.schedule(context)})
            Text(tr("Metadata automatisch ophalen (details en achtergrondmatching)"))
        }
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Checkbox(checked=visibleAutomatic,enabled=!clearing,onCheckedChange={visibleAutomatic=it;preferences.setVisibleAutomatic(it)})
            Text(tr("Metadata automatisch ophalen bij zichtbare kaarten"))
        }
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Checkbox(checked=minimized,enabled=automatic && !clearing,onCheckedChange={
                minimized=it;preferences.setMinimizedAutomatic(it);IdentityBackground.schedule(context)
            })
            Text(tr("Metadata blijven ophalen wanneer de app op de achtergrond staat"))
        }
        if(minimized){
            Text(tr("Android bepaalt wanneer achtergrondwerk kan draaien; de laad- en accuvoorkeuren bij Titels en posters herkennen gelden ook hier. Na expliciet afsluiten pauzeert metadata tot je de app opnieuw opent."),style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={
                runCatching{context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:"+context.packageName)))}
            }){Text(tr("Android app- en accu-instellingen"))}
        }
        Text(tr("Alleen met een gekoppelde app. Titel, type, jaar en taal worden dan automatisch gedeeld. Alle vier catalogusweergaven: verrijking van stilstaande zichtbare items. Achtergrondmatching verwerkt kleine groepen incrementeel wanneer automatische posterherkenning aan staat. Alleen zekere matches, maximaal één automatische aanvraag tegelijk."),style=MaterialTheme.typography.bodySmall)
        RatingOrderSettings()
        SettingsLink(tr("Add-on instellen"),addon)
        Text(tr("Lokale metadatacache"),style=MaterialTheme.typography.titleSmall)
        SettingsNote(tr("Na 7 dagen verouderd, maar behouden totdat de begrensde cache ruimte nodig heeft. Vernieuwing bij volledige details. Wat 150 dagen niet is vernieuwd, wordt verwijderd; de match blijft, zodat het vanzelf terugkomt."))
        if(!confirm){
            TextButton(enabled=!clearing,onClick={confirm=true;message=null}){Text(tr("Alle opgeslagen metadata wissen"))}
        }else{
            Text(tr("Dit verwijdert alle lokaal verrijkte metadata en onthouden matches voor alle talen. Je catalogus, bronnen, favorieten en kijkposities blijven behouden."))
            Row{
                TextButton(enabled=!clearing,onClick={confirm=false}){Text(tr("Annuleren"))}
                TextButton(enabled=!clearing,onClick={scope.launch{
                    clearing=true
                    try{
                        withContext(Dispatchers.IO){MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto(),CatalogDb.open(context)).clear()}
                        message=tr("Metadatacache gewist.");confirm=false
                    }catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(_:Exception){message=tr("Wissen mislukt.")}
                    finally{clearing=false}
                }}){Text(tr("Wissen"))}
            }
        }
        if(clearing)LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
    }
}

/** Header inspection of authorized streams from opened details; no metadata add-on involved. */
@Composable internal fun StreamInspectionSettings(){
    val context=LocalContext.current
    val preferences=remember(context){MetadataPreferences(context)}
    var inspection by remember{mutableStateOf(preferences.inspection())}
    SettingsToggle(tr("IPTV-streammetadata (MKV)"),inspection){inspection=it;preferences.setInspection(it)}
    Text(tr("Alleen in geopende details. Streams worden één voor één onderzocht; dit kan tijdelijk een providerconnectie gebruiken."),style=MaterialTheme.typography.bodySmall)
    val headerRevision by MetadataPreferences.headerRevision.collectAsState()
    val headerSettingsRevision by MetadataPreferences.changes.collectAsState()
    val manualHeader=remember(headerSettingsRevision){preferences.manualHeaderKiB()}
    val learnedHeader=remember(headerRevision){preferences.learnedHeaderKiB()}
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        Text(if(manualHeader==0)"Auto · P95 $learnedHeader KiB" else tr("Handmatig · {0} KiB",manualHeader),Modifier.weight(1f))
        TextButton(onClick={preferences.setManualHeaderKiB(0)},enabled=inspection && manualHeader!=0){Text(tr("Auto"))}
    }
    Slider(value=(if(manualHeader==0)learnedHeader else manualHeader).toFloat()/MKV_STEP_KIB,
        onValueChange={preferences.setManualHeaderKiB(kotlin.math.round(it).toInt()*MKV_STEP_KIB)},
        valueRange=1f..(MKV_MAX_KIB/MKV_STEP_KIB).toFloat(),steps=MKV_MAX_KIB/MKV_STEP_KIB-2,enabled=inspection)
    Text(tr("Auto leert uit de laatste 100 complete headers, met een harde grens van 4 MiB. Handmatig begrenst de probe."),style=MaterialTheme.typography.bodySmall)
}
@Composable internal fun MetadataLanguageSettings(){
    val context=LocalContext.current
    val preferences=remember(context){MetadataPreferences(context)}
    var language by remember{mutableStateOf(preferences.language())}
    Text(tr("Taal voor optionele metadata"),style=MaterialTheme.typography.titleSmall)
    metadataLanguages.forEach{(code,label)->
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            RadioButton(selected=language==code,onClick={
                preferences.setLanguage(code);language=code
            })
            Text(label)
        }
    }
    Text(tr("De taal geldt voor nieuwe zoekopdrachten. Opgeslagen metadata blijft per taal gescheiden."),style=MaterialTheme.typography.bodySmall)
}

/** Standalone pairing/status: never sends any media query or requires an imported catalog. */
@Composable internal fun MetadataConnectionSettings(){
    val context=LocalContext.current
    val prefs=remember(context){ExtensionPreference(context)}
    var available by remember{mutableStateOf(discoverMetadataServices(context))}
    var selected by remember{mutableStateOf(prefs.read())}
    var status by remember{mutableStateOf(tr("Niet gecontroleerd"))}
    var checking by remember{mutableStateOf(false)}
    var check by remember{mutableIntStateOf(0)}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        MetadataPreferences.connectionChanged()
        check++
    }
    LaunchedEffect(selected,check){
        val choice=selected
        if(choice==null){status=tr("Niet gekoppeld");checking=false;return@LaunchedEffect}
        checking=true;status=tr("Controleren…")
        val client=MetadataServiceClient(context,choice)
        try{
            client.connect();client.status();status=tr("Gekoppeld · gereed")
        }catch(e:kotlinx.coroutines.TimeoutCancellationException){status=extensionError(e)}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){status=extensionError(e)}
        finally{client.close();checking=false}
    }
    Text(tr("Metadata-app koppelen"),style=MaterialTheme.typography.titleSmall)
    Text("Status: "+status,style=MaterialTheme.typography.bodySmall)
    selected?.let{choice->
        Text(choice.label,style=MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            TextButton(enabled=!checking,onClick={
                val intent=extensionSetupIntent(context,choice)
                if(intent==null)status=tr("Geen compatibel configuratiescherm.")
                else try{launcher.launch(intent)}catch(_:Exception){status=tr("Configuratie openen mislukt.")}
            }){Text(tr("Koppelen / instellen"))}
            TextButton(enabled=!checking,onClick={check++}){Text(tr("Status controleren"))}
        }
        TextButton(enabled=!checking,onClick={prefs.clear();selected=null;available=discoverMetadataServices(context)}){Text(tr("Andere app"))}
    } ?: run{
        if(available.isEmpty())Text(tr("Geen compatibele metadata-app gevonden."),style=MaterialTheme.typography.bodySmall)
        available.forEach{choice->OutlinedButton(modifier=Modifier.fillMaxWidth(),onClick={
            if(prefs.choose(choice))selected=choice else status=tr("App-identiteit niet geldig.")
        }){Text(choice.label)}}
        TextButton(onClick={available=discoverMetadataServices(context)}){Text(tr("Opnieuw detecteren"))}
    }
    Text(tr("Koppelen en status controleren kan vóór de eerste bronimport. Er worden hierbij geen titels of brongegevens gedeeld."),style=MaterialTheme.typography.bodySmall)
}
