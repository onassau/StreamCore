package nl.streamcore

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView

/** Local-only pilot. A persisted document URI is never sent over IPC or added to watch history. */
internal fun trailerLocalKey(media:Media,confirmedLogicalId:String?,record:MetadataRecord?):String =
    if(confirmedLogicalId!=null)stableId("extras-local",media.kind.name,confirmedLogicalId,record?.provider.orEmpty(),record?.externalId.orEmpty())
    else stableId("extras-local-physical",media.kind.name,media.source,media.id,media.title,media.identity().year.toString(),record?.provider.orEmpty(),record?.externalId.orEmpty())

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
    fun clear(key:String)=prefs.edit().remove(key).commit()
}

@Composable internal fun LocalTrailerSection(media:Media,record:MetadataRecord?,vm:MainModel,sourceIds:List<String>,eligible:Boolean){
    if(media.kind !in setOf(MediaKind.MOVIE,MediaKind.SERIES) || !eligible)return
    val context=LocalContext.current
    val prefs=remember(context,vm.profile){TrailerLocalPreferences(context,vm.profile)}
    val publication by IdentityPublication.session.collectAsState()
    var identityReady by remember(media.source,media.id,sourceIds,publication){mutableStateOf(false)}
    var logicalId by remember(media.source,media.id,sourceIds,publication){mutableStateOf<String?>(null)}
    LaunchedEffect(media.source,media.id,media.kind,sourceIds,publication){
        logicalId=try{
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
                vm.engine.db.identityIndex().confirmedLogicalId(media.source,media.id,media.kind.name,publication,identitySourceScope(sourceIds))
            }
        }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){null}
        identityReady=true
    }
    if(!identityReady)return
    val key=trailerLocalKey(media,logicalId,record)
    var selected by remember(key){mutableStateOf(prefs.read(key))}
    var playing by remember(key){mutableStateOf<Uri?>(null)}
    var message by remember(key){mutableStateOf<String?>(null)}
    var pickerKey by remember{mutableStateOf<String?>(null)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null && pickerKey==key){
            if(prefs.save(key,uri)){selected=uri;message=null}
            else message="Dit bestand kon niet blijvend worden gekoppeld."
        }
        pickerKey=null
    }
    DetailSection("Trailers & extra's",initiallyOpen=false){
        if(selected!=null){
            Button(onClick={playing=selected},modifier=Modifier.fillMaxWidth()){Text("Trailer afspelen")}
            TextButton(onClick={if(prefs.clear(key)){selected=null;message=null}}){Text("Lokale koppeling verwijderen")}
        }
        OutlinedButton(onClick={pickerKey=key;picker.launch(arrayOf("video/*"))},modifier=Modifier.fillMaxWidth()){
            Text(if(selected==null)"Lokaal trailerbestand koppelen" else "Ander trailerbestand kiezen")
        }
        if(record?.extended?.trailers?.isNotEmpty()==true)Text("Trailerbeschrijvingen beschikbaar; externe playback nog niet beschikbaar.",style=MaterialTheme.typography.bodySmall)
        message?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
    }
    playing?.let{uri->LocalTrailerPlayer(uri){playing=null}}
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable private fun LocalTrailerPlayer(uri:Uri,close:()->Unit){
    val app=LocalContext.current.applicationContext
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var error by remember(uri){mutableStateOf(false)}
    val player=remember(uri){ExoPlayer.Builder(app).build()}
    DisposableEffect(player,lifecycle){
        val listener=object:Player.Listener{
            override fun onPlayerError(errorValue:PlaybackException){error=true}
        }
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP)player.pause()}
        player.addListener(listener);lifecycle.addObserver(observer)
        player.setAudioAttributes(AudioAttributes.DEFAULT,true)
        // No HTTP data source, adaptive manifest resolution, or external intent.
        runCatching{
            require(uri.scheme=="content")
            player.setMediaSource(ProgressiveMediaSource.Factory(DataSource.Factory{ContentDataSource(app)}).createMediaSource(MediaItem.fromUri(uri)))
            player.prepare();player.playWhenReady=true
        }.onFailure{error=true}
        onDispose{lifecycle.removeObserver(observer);player.removeListener(listener);player.release()}
    }
    AlertDialog(onDismissRequest=close,title={Text("Trailer")},text={
        if(error)Text("Het lokale videobestand kan niet worden afgespeeld. Controleer het bestand en de toegang.")
        else AndroidView(factory={PlayerView(it).apply{this.player=player;useController=true}},modifier=Modifier.fillMaxWidth().aspectRatio(16f/9f))
    },confirmButton={TextButton(onClick=close){Text("Sluiten")}})
}
