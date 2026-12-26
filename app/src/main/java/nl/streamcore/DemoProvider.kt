package nl.streamcore

import android.content.Context
import android.content.res.AssetFileDescriptor
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.IOException
import java.io.InputStream

/**
 * The built-in demo provider: a normal source with a reserved address. RFC 6761 guarantees that ".invalid" never exists
 * on the internet, so a request can only be answered here or fail. See Demo-data/README.md for the data.
 */
internal object DemoProvider{
    const val HOST="demo.streamcore.invalid"
    /** The account name and, as this is no secret, also its password. */
    const val USER="demo"
    const val SOURCE="demo"
    @Volatile private var server:DemoServer?=null
    @Volatile private var preferences:android.content.SharedPreferences?=null
    fun attach(context:Context){
        val app=context.applicationContext ?: context
        val prefs=app.getSharedPreferences("demo_provider",Context.MODE_PRIVATE);preferences=prefs
        DemoVideo.attach(app)
        server=DemoServer(DemoStorage(app),object:DemoRounds{
            @Synchronized override fun next(kind:String)=(prefs.getInt("round:$kind",0)+1).also{prefs.edit().putInt("round:$kind",it).apply()}
        })
    }
    fun source()=Source(SOURCE,"Demo provider","https://$HOST",SourceKind.XTREAM,USER,USER)
    fun matches(source:Source)=runCatching{java.net.URI(source.url).host.equals(HOST,true)}.getOrDefault(false)
    /** The story of the catalogue starts again: the first synchronisation, then what changed since. */
    fun restart(){preferences?.edit()?.clear()?.apply()}
    /** Changes when the demo made way for an own source. */
    val replaced=kotlinx.coroutines.flow.MutableStateFlow(0)
    /** A real catalogue has arrived, so the invented one goes. Called while the catalogue is locked. */
    suspend fun replace(context:Context,engine:CatalogEngine){
        val store=Store(context);val sources=store.sources();val demo=sources.filter(::matches)
        if(demo.isEmpty() || demo.size==sources.size)return
        store.saveSources(sources-demo.toSet())
        for(s in demo){engine.clear(s.id);TimelinePreferences(context).setStartupMask(s.id,0)}
        DemoVideo.clear()
        replaced.value++
    }
    val companions get()=runCatching{server?.catalog?.companions}.getOrNull().orEmpty()
    /** First in every client that may talk to a provider. Another address passes unchanged. */
    val interceptor=Interceptor{chain->
        val request=chain.request()
        if(!request.url.host.equals(HOST,true))chain.proceed(request)
        else server?.handle(request) ?: throw IOException("Demo provider unavailable")
    }
    /** The catalogue and pictures come from the APK, video from [DemoVideo]. */
    private class DemoStorage(private val context:Context):DemoFiles{
        private fun descriptor(path:String):AssetFileDescriptor=context.assets.openFd(path)
        private fun fetched(path:String)=path.startsWith("video/") && !path.endsWith(".json")
        override fun size(path:String)=if(fetched(path))DemoVideo.file(path).length() else descriptor(path).use{it.length}
        override fun open(path:String,from:Long):InputStream{
            if(fetched(path))return DemoVideo.file(path).inputStream().also{input->try{input.channel.position(from)}catch(e:Exception){input.close();throw e}}
            // Pictures are stored uncompressed, so any position is reached without reading what comes before it.
            val file=try{descriptor(path)}catch(e:IOException){if(from!=0L)throw e;return context.assets.open(path)}
            return file.createInputStream().also{input->
                try{var left=from;while(left>0){val n=input.skip(left);if(n<=0)throw IOException("Demo data");left-=n}}
                catch(e:Exception){input.close();throw e}
            }
        }
    }
}
internal fun OkHttpClient.Builder.withDemoProvider()=addInterceptor(DemoProvider.interceptor)
