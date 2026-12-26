package nl.streamcore

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal sealed interface DemoVideoState{
    data object Missing:DemoVideoState
    data class Loading(val fraction:Float):DemoVideoState
    data object Failed:DemoVideoState
    data object Ready:DemoVideoState
}
internal data class DemoVideoFile(val path:String,val bytes:Long,val sha256:String)

/**
 * The video of the demo provider. It is not in the APK: one tap fetches it once from StreamCore's own public
 * repository, after which the demo plays without internet. Only a file with the expected size and checksum is used.
 */
internal class DemoVideoStore(private val folder:File,private val base:String=BASE,private val files:List<DemoVideoFile> =FILES,
    private val client:OkHttpClient=OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).connectTimeout(12,TimeUnit.SECONDS).readTimeout(20,TimeUnit.SECONDS).build()){
    private val total=files.sumOf{it.bytes}
    private val states=MutableStateFlow(if(complete())DemoVideoState.Ready else DemoVideoState.Missing)
    val state:StateFlow<DemoVideoState> get()=states
    @Volatile private var current:Call?=null
    @Volatile private var generation=0
    private fun target(f:DemoVideoFile)=File(folder,f.path.substringAfterLast('/'))
    /** A file only gets its own name after its checksum was right, so its size is enough here. */
    private fun present(f:DemoVideoFile)=target(f).length()==f.bytes
    private fun complete()=files.all(::present)
    fun file(path:String):File=files.firstOrNull{it.path==path}?.takeIf(::present)?.let(::target) ?: throw IOException("Demo video not fetched")

    /** Blocking. Files that arrived before are kept, so a second attempt only fetches the rest. */
    fun fetch(){
        val mine=synchronized(this){
            if(states.value is DemoVideoState.Loading || states.value==DemoVideoState.Ready)return
            states.value=DemoVideoState.Loading(0f);++generation
        }
        val ok=try{
            if(!folder.isDirectory && !folder.mkdirs())throw IOException("Storage")
            var done=0L
            for(f in files){
                if(!present(f))download(f,mine,done)
                done+=f.bytes;report(mine,done)
            }
            true
        }catch(_:IOException){false}
        synchronized(this){if(mine==generation)states.value=if(ok)DemoVideoState.Ready else DemoVideoState.Failed}
    }
    private fun report(mine:Int,done:Long)=synchronized(this){
        if(mine!=generation)throw IOException("Cancelled")
        states.value=DemoVideoState.Loading((done.toFloat()/total).coerceIn(0f,1f))
    }
    private fun download(f:DemoVideoFile,mine:Int,before:Long){
        val part=File.createTempFile("demo",".part",folder)
        try{
            val call=client.newCall(Request.Builder().url(base+f.path).header("Accept-Encoding","identity").build())
            current=call
            call.execute().use{r->
                val body=r.body
                if(r.code!=200 || body==null)throw IOException("HTTP "+r.code)
                val digest=MessageDigest.getInstance("SHA-256");var size=0L
                part.outputStream().use{out->
                    val input=body.byteStream();val buffer=ByteArray(64*1024)
                    while(true){
                        val n=input.read(buffer);if(n<0)break
                        size+=n;if(size>f.bytes)throw IOException("Unexpected size")
                        digest.update(buffer,0,n);out.write(buffer,0,n);report(mine,before+size)
                    }
                }
                if(size!=f.bytes || digest.digest().joinToString(""){"%02x".format(it)}!=f.sha256)throw IOException("Unexpected content")
            }
            synchronized(this){if(mine!=generation || !part.renameTo(target(f)))throw IOException("Storage")}
        }finally{current=null;part.delete()}
    }
    /** Stops a running download; what already arrived stays for a next attempt. */
    fun cancel(){
        synchronized(this){if(states.value !is DemoVideoState.Loading)return;generation++;states.value=DemoVideoState.Missing}
        current?.cancel()
    }
    /** The demo is gone, so its video takes no space either. */
    fun clear(){
        synchronized(this){generation++;folder.listFiles()?.forEach{it.delete()};states.value=DemoVideoState.Missing}
        current?.cancel()
    }
    companion object{
        /** A published tag never moves. Changed video needs a new tag here and new values below. */
        const val BASE="https://raw.githubusercontent.com/onassau/StreamCore/v0.8.0/Demo-data/"
        val FILES=listOf(
            DemoVideoFile("video/bbb-360p.mp4",4_032_017,"841880c76b4889f6f46105ceafcb82eff607ba57ac2766d6ab9dbe66bb6f4f6d"),
            DemoVideoFile("video/bbb-720p.mp4",8_594_386,"d7b6f3c2467dfc2612e54aee0bfb0d41fe07be3872893b9a6a907f33a61a1117"),
            DemoVideoFile("video/bbb-480p.mkv",5_022_511,"e6052352ff93a14c6b739cda8d22866d25ac17261ed8b30e871001dcbd86b5ce"),
            DemoVideoFile("video/bbb-live.ts",2_604_552,"ed46908455edceb5247c0bb6391532bcc8b06a613ca492ec8f416447b79f3d22"),
        )
        val MEGABYTES=((FILES.sumOf{it.bytes}+999_999)/1_000_000).toInt()
    }
}

internal object DemoVideo{
    @Volatile private var store:DemoVideoStore?=null
    private val none=MutableStateFlow<DemoVideoState>(DemoVideoState.Missing)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    fun attach(context:Context){store=DemoVideoStore(File(context.noBackupFilesDir,"demo-video"))}
    val state:StateFlow<DemoVideoState> get()=store?.state ?: none
    fun file(path:String)=store?.file(path) ?: throw IOException("Demo video not fetched")
    /** True when [source] is the demo and its streams cannot play yet. */
    fun missing(source:Source?)=source!=null && DemoProvider.matches(source) && state.value!=DemoVideoState.Ready
    fun fetch(){scope.launch{store?.fetch()}}
    fun cancel(){store?.cancel()}
    suspend fun clear()=withContext(Dispatchers.IO){store?.clear()}
}

@Composable private fun explanation()=tr("De demovideo (Big Buck Bunny, {0} MB) zit niet in de app. Je haalt hem één keer op bij de projectpagina van StreamCore op GitHub. Daarna speelt de demo ook zonder internet.",DemoVideoStore.MEGABYTES)
@Composable private fun Progress(state:DemoVideoState){
    if(state is DemoVideoState.Loading)LinearProgressIndicator(progress={state.fraction},modifier=Modifier.fillMaxWidth())
    if(state==DemoVideoState.Failed)Text(tr("Ophalen mislukt. Controleer je internetverbinding en probeer het opnieuw."),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
}

/** With the sources, as long as the demo is one of them and its video is not here yet. */
@Composable internal fun DemoVideoCard(){
    val state by DemoVideo.state.collectAsState()
    if(state==DemoVideoState.Ready)return
    Card(Modifier.fillMaxWidth().helpTopic("connections.demo.video").testTag("demo-video"),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(tr("Video voor de demo"),style=MaterialTheme.typography.titleMedium)
            Text(explanation(),style=MaterialTheme.typography.bodyMedium)
            Progress(state)
            if(state is DemoVideoState.Loading)OutlinedButton(onClick=DemoVideo::cancel,modifier=Modifier.fillMaxWidth()){Text(tr("Annuleren"))}
            else Button(onClick=DemoVideo::fetch,modifier=Modifier.fillMaxWidth()){Text(tr("Demovideo ophalen"))}
        }
    }
}
/** Someone wants to watch a demo title: fetch first, then [ready] continues where they were. */
@Composable internal fun DemoVideoDialog(close:()->Unit,ready:()->Unit){
    val state by DemoVideo.state.collectAsState()
    LaunchedEffect(state){if(state==DemoVideoState.Ready)ready()}
    AlertDialog(onDismissRequest=close,modifier=Modifier.testTag("demo-video-dialog"),title={Text(tr("Video voor de demo"))},
        text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){Text(explanation());Progress(state)}},
        confirmButton={TextButton(onClick=DemoVideo::fetch,enabled=state !is DemoVideoState.Loading){Text(tr("Ophalen en afspelen"))}},
        dismissButton={TextButton(onClick={DemoVideo.cancel();close()}){Text(tr("Annuleren"))}})
}
