package nl.streamcore

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView

/** A persisted document URI is never sent over IPC or added to watch history. */
internal fun trailerLocalKey(media:Media,confirmedLogicalId:String?,record:MetadataRecord?):String =
    if(confirmedLogicalId!=null)stableId("extras-local",media.kind.name,confirmedLogicalId,record?.provider.orEmpty(),record?.externalId.orEmpty())
    else stableId("extras-local-physical",media.kind.name,media.source,media.id,media.title,media.identity().year.toString(),record?.provider.orEmpty(),record?.externalId.orEmpty())

/** The confirmed bundle of this title right now. What the user linked to it before build 165 comes along. */
internal suspend fun trailerBundle(context:Context,vm:MainModel,media:Media,record:MetadataRecord?,publication:String):String?{
    val logical=vm.engine.db.identityIndex().confirmedLogicalId(media.source,media.id,media.kind.name,publication,bundleScope(vm.sources)) ?: return null
    val cache=MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto,vm.engine.db)
    val earlier=metadataLanguages.keys.mapNotNull{cache.match(metadataCacheKey(media,it))}.mapNotNull{ProgressiveIdentityIndex.earlierLogicalId(vm.engine.crypto,it)}.distinct()
    TrailerLocalPreferences(context,vm.profile).adopt(trailerLocalKey(media,logical,record),earlier.map{trailerLocalKey(media,it,record)})
    return logical
}

internal class TrailerLocalPreferences(context:Context,profile:ProfileContext){
    private val app=context.applicationContext
    private val prefs=profilePrefs(app,"extras_local",profile)
    fun read(key:String):Uri?=prefs.getString(key,null)?.let(Uri::parse)?.takeIf{it.scheme=="content" && !it.authority.isNullOrBlank()}
    fun save(key:String,uri:Uri):Boolean{
        if(uri.scheme!="content" || uri.authority.isNullOrBlank() || uri.toString().length>4096)return false
        return runCatching{
            app.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            prefs.edit().putString(key,uri.toString()).commit()
        }.getOrDefault(false)
    }
    /** Moves what was kept under an earlier name of the same bundle, once. */
    fun adopt(key:String,earlier:List<String>){
        if(prefs.contains(key))return
        val old=earlier.firstOrNull{it!=key && prefs.contains(it)} ?: return
        prefs.edit().putString(key,prefs.getString(old,null)).remove(old).apply()
    }
    fun clear(key:String)=prefs.edit().remove(key).commit()
}

@Composable internal fun LocalTrailerSection(media:Media,record:MetadataRecord?,vm:MainModel,sourceIds:List<String>,eligible:Boolean,featured:Boolean=false,stage:ImageBitmap?=null){
    if(media.kind !in setOf(MediaKind.MOVIE,MediaKind.SERIES) || !eligible)return
    val context=LocalContext.current
    val prefs=remember(context,vm.profile){TrailerLocalPreferences(context,vm.profile)}
    val publication by IdentityPublication.session.collectAsState()
    var identityReady by remember(media.source,media.id,sourceIds,publication){mutableStateOf(false)}
    var logicalId by remember(media.source,media.id,sourceIds,publication){mutableStateOf<String?>(null)}
    LaunchedEffect(media.source,media.id,media.kind,sourceIds,publication,record?.provider,record?.externalId){
        logicalId=try{
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
                trailerBundle(context.applicationContext,vm,media,record,publication)
            }
        }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){null}
        identityReady=true
    }
    if(!identityReady){if(featured)TrailerStage(stage,tr("Trailer zoeken…"),tr("De eerste keer kan dit langer duren."),true,null);return}
    val key=trailerLocalKey(media,logicalId,record)
    var selected by remember(key,identityReady){mutableStateOf(prefs.read(key))}
    var playing by remember(key){mutableStateOf<Uri?>(null)}
    var message by remember(key){mutableStateOf<String?>(null)}
    var pickerKey by remember{mutableStateOf<String?>(null)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null && pickerKey==key){
            if(prefs.save(key,uri)){selected=uri;message=null}
            else message=tr("Dit bestand kon niet blijvend worden gekoppeld.")
        }
        pickerKey=null
    }
    val remote=rememberRemoteTrailers(media,record,vm.profile)
    if(featured)FeaturedTrailers(remote,stage,selected?.let{uri->{playing=uri}})
    else remote.best?.let{best->
        OutlinedButton(onClick={remote.play(best)},enabled=remote.opening==null,modifier=Modifier.fillMaxWidth()){
            Text(if(remote.opening==best.ref)tr("Trailer laden…") else if(best.external)tr("Trailer openen buiten StreamCore") else tr("Trailer bekijken"))
        }
    }
    DetailSection(if(featured)tr("Eigen trailerbestand") else tr("Trailers & extra's"),initiallyOpen=false,topic="details.trailers"){
        if(!featured)RemoteTrailerList(remote)
        if(selected!=null){
            Button(onClick={playing=selected},modifier=Modifier.fillMaxWidth()){Text(tr("Trailer afspelen"))}
            TextButton(onClick={if(prefs.clear(key)){selected=null;message=null}}){Text(tr("Lokale koppeling verwijderen"))}
        }
        OutlinedButton(onClick={pickerKey=key;picker.launch(arrayOf("video/*"))},modifier=Modifier.fillMaxWidth()){
            Text(if(selected==null)tr("Lokaal trailerbestand koppelen") else tr("Ander trailerbestand kiezen"))
        }
        message?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
    }
    playing?.let{uri->TrailerPlayer(TrailerStream(uri)){playing=null}}
    remote.playing?.let{stream->TrailerPlayer(stream){remote.stop()}}
}

/** Content of this one owner only: no HTTP data source and no external intent. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun trailerMediaSource(context:Context,stream:TrailerStream):MediaSource{
    require(stream.uri.scheme=="content")
    val data=DataSource.Factory{ResolvingDataSource(ContentDataSource(context)){spec->
        if(spec.uri.scheme!="content" || spec.uri.authority!=stream.uri.authority)throw java.io.IOException("Unexpected origin")
        spec
    }}
    val factory:MediaSource.Factory=if(stream.segmented)HlsMediaSource.Factory(data) else ProgressiveMediaSource.Factory(data)
    return factory.createMediaSource(MediaItem.fromUri(stream.uri))
}
/** One embedded player for local files and extension streams; both are content URIs. Rotation keeps playing. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable private fun TrailerPlayer(stream:TrailerStream,close:()->Unit){
    val context=LocalContext.current
    val app=context.applicationContext
    val activity=context.activity()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val landscape=LocalConfiguration.current.orientation==Configuration.ORIENTATION_LANDSCAPE
    var error by remember(stream){mutableStateOf(false)}
    val player=remember(stream){ExoPlayer.Builder(app).build()}
    DisposableEffect(player,lifecycle){
        val listener=object:Player.Listener{
            override fun onPlayerError(errorValue:PlaybackException){error=true}
        }
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP)player.pause()}
        player.addListener(listener);lifecycle.addObserver(observer)
        player.setAudioAttributes(AudioAttributes.DEFAULT,true)
        runCatching{
            player.setMediaSource(trailerMediaSource(app,stream))
            player.prepare();player.playWhenReady=true
        }.onFailure{error=true}
        onDispose{lifecycle.removeObserver(observer);player.removeListener(listener);player.release()}
    }
    DisposableEffect(activity){
        val previous=activity?.requestedOrientation
        onDispose{if(previous!=null)activity.requestedOrientation=previous}
    }
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
        val window=(LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(window){
            window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT)
            window?.let(::coverWholeScreen)
            if(!wholeScreenWindow(android.os.Build.VERSION.SDK_INT))window?.let{it.attributes=it.attributes.apply{layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES}}
            onDispose{}
        }
        LaunchedEffect(window,landscape){
            window?.let{
                val bars=WindowCompat.getInsetsController(it,it.decorView)
                bars.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if(landscape)bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)){
            if(error)Text(tr("Deze trailer kan niet worden afgespeeld. Controleer het bestand of de verbinding."),Modifier.align(Alignment.Center).padding(32.dp),color=Color.White)
            else AndroidView(factory={PlayerView(it).apply{useController=true;keepScreenOn=true;setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)}},
                update={it.player=player},modifier=Modifier.fillMaxSize().then(if(landscape)Modifier else Modifier.safeDrawingPadding()))
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().safeDrawingPadding(),horizontalArrangement=Arrangement.SpaceBetween){
                IconButton(onClick=close){Icon(Icons.Default.Close,tr("Trailer sluiten"),tint=Color.White)}
                if(!error && activity!=null)IconButton(onClick={
                    activity.requestedOrientation=if(landscape)ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }){Icon(if(landscape)Icons.Default.FullscreenExit else Icons.Default.Fullscreen,if(landscape)tr("Volledig scherm verlaten") else tr("Volledig scherm"),tint=Color.White)}
            }
        }
    }
}
