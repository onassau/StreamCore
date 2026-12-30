package nl.streamcore

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.coroutines.resumeWithException

/**
 * The one place on this device for pictures: posters of the provider and those that came with a description. Screens ask
 * for a picture; whether it is here, may still be used or has to be downloaded is decided here for all of them.
 * An address can contain an account, so a file is named after a keyed token and its content is sealed.
 */
internal class PictureStore(private val folder:File,private val crypto:CatalogCrypto,private val limit:()->Long={DEFAULT_LIMIT},private val clock:()->Long=System::currentTimeMillis){
    /** [mark]: what the server calls this version of the picture, to ask later whether there is another one. */
    class Kept(val bytes:ByteArray,val at:Long,val mark:String)
    private class Turn{val mutex=Mutex();var users=0}
    private val turns=HashMap<String,Turn>()
    private var writes=0
    private fun name(id:String)=crypto.identityToken("picture-v1",id)+if(id.startsWith(WIDE))"-w" else ""
    fun has(id:String)=File(folder,name(id)).isFile
    fun read(id:String):Kept?{
        val name=name(id);val file=File(folder,name)
        if(!file.isFile)return null
        return try{
            val plain=ByteBuffer.wrap(crypto.openBytes("picture:"+name,file.readBytes()));val now=clock()
            val at=plain.long;val mark=ByteArray(plain.short.toInt()).also(plain::get);val bytes=ByteArray(plain.remaining()).also(plain::get)
            if(now-at !in 0L..MetadataRetention.KEEP){file.delete();return null}
            // The order in which pictures go, without a write for every look.
            if(now-file.lastModified() !in 0L..DAY)file.setLastModified(now)
            Kept(bytes,at,mark.toString(Charsets.UTF_8))
        }catch(_:Exception){file.delete();null}
    }
    /** False when it could not be kept; that is no reason not to show it. */
    fun write(id:String,bytes:ByteArray,mark:String=""):Boolean{
        try{
            folder.mkdirs()
            val name=name(id);val now=clock();val label=mark.toByteArray(Charsets.UTF_8).takeIf{it.size<=1024} ?: ByteArray(0)
            val plain=ByteBuffer.allocate(Long.SIZE_BYTES+Short.SIZE_BYTES+label.size+bytes.size).putLong(now).putShort(label.size.toShort()).put(label).put(bytes).array()
            val part=File.createTempFile("new",".tmp",folder)
            val kept=try{part.writeBytes(crypto.sealBytes("picture:"+name,plain));part.setLastModified(now);part.renameTo(File(folder,name))}finally{part.delete()}
            if(synchronized(turns){writes++%TRIM_EVERY==0})trim()
            return kept
        }catch(_:Exception){return false}
    }
    /** What was looked at longest ago goes first. A backdrop goes a month sooner: only an opened title shows it, and it is the larger one. */
    fun trim(){
        var total=0L;val room=limit();val old=clock()-MetadataRetention.KEEP
        for((file,used) in folder.listFiles().orEmpty().map{it to it.lastModified()-(if(it.name.endsWith("-w"))30*DAY else 0L)}.sortedByDescending{it.second}){
            total+=file.length();if(total>room || used<old)file.delete()
        }
    }
    fun clear(){folder.listFiles().orEmpty().forEach{it.delete()}}
    fun size()=folder.listFiles().orEmpty().sumOf{it.length()}
    /** Two places that need the same picture at the same time download it once. */
    private suspend fun <T> once(id:String,block:suspend ()->T):T{
        val turn=synchronized(turns){turns.getOrPut(id){Turn()}.also{it.users++}}
        try{return turn.mutex.withLock{block()}}finally{synchronized(turns){if(--turn.users==0)turns.remove(id)}}
    }
    private fun fresh(kept:Kept)=clock()-kept.at in 0L..FRESH
    /**
     * The kept picture, or else [download], which gives null when the picture with the mark it gets is still the same.
     * [settle]: how long somebody must want it before it is downloaded. The answer says whether it was already here.
     */
    suspend fun picture(url:String,settle:Long,usable:(ByteArray)->Boolean,download:suspend (String)->Download?):Pair<ByteArray,Boolean>{
        read(url)?.takeIf(::fresh)?.let{return it.bytes to true}
        if(settle>0)delay(settle)
        return once(url){
            val kept=read(url)
            if(kept!=null && fresh(kept))return@once kept.bytes to true
            val found=try{download(kept?.mark.orEmpty())}catch(e:IOException){if(kept!=null)return@once kept.bytes to true;throw e}
            when{
                found==null->{val same=kept ?: throw IOException("Artwork is empty");write(url,same.bytes,same.mark);same.bytes to true}
                usable(found.bytes)->{write(url,found.bytes,found.mark);found.bytes to false}
                kept!=null->kept.bytes to true
                else->found.bytes to false
            }
        }
    }
    class Download(val bytes:ByteArray,val mark:String)
    companion object{
        const val DAY=86_400_000L
        const val DEFAULT_LIMIT=512*MIB
        /** The owner's choice: after a week the server is asked whether there is another picture. The same one costs no download. */
        const val FRESH=7*DAY
        private const val TRIM_EVERY=64
        /** How the name of a backdrop starts. */
        const val WIDE="wide:"
        @Volatile private var instance:PictureStore?=null
        fun get(context:Context):PictureStore=instance ?: synchronized(this){
            instance ?: context.applicationContext.let{app->
                val folder=File(app.cacheDir,"pictures");val prefs=ResourcePreferences(app)
                // A device that is almost full keeps less.
                PictureStore(folder,Store(app).catalogCrypto(),{minOf(prefs.pictureMiB()*MIB,(app.cacheDir.usableSpace/4).coerceAtLeast(32*MIB))})
            }.also{instance=it}
        }
    }
}
/** The server answered that there is no such picture. Asking again soon gives the same answer. */
internal class ArtworkRefused(code:Int):IOException("Artwork HTTP "+code)

/** For a card in a list: one that only flies past while scrolling is gone before its picture is asked for. */
internal const val POSTER_SETTLE_MS=120L
internal const val POSTER_SETTLE="settle"

internal class PosterFetcher(private val url:String,private val options:Options,private val client:OkHttpClient,private val store:()->PictureStore):Fetcher{
    override suspend fun fetch():FetchResult=withContext(Dispatchers.IO){
        val (bytes,kept)=store().picture(url,(options.parameters.value(POSTER_SETTLE) as? Long) ?: 0L,::isPicture,::download)
        SourceResult(ImageSource(Buffer().write(bytes),options.context),null,if(kept)DataSource.DISK else DataSource.NETWORK)
    }
    private suspend fun download(mark:String):PictureStore.Download?=suspendCancellableCoroutine{next->
        val request=Request.Builder().url(url)
        // The first letter says which of the two the server gave.
        if(mark.startsWith("e"))request.header("If-None-Match",mark.drop(1)) else if(mark.startsWith("m"))request.header("If-Modified-Since",mark.drop(1))
        val call=client.newCall(request.build())
        next.invokeOnCancellation{call.cancel()}
        call.enqueue(object:Callback{
            override fun onFailure(call:Call,e:IOException){next.resumeWithException(e)}
            // The body is read here too, so that its turn in the queue lasts until it is complete and leaving stops it at once.
            override fun onResponse(call:Call,response:Response){
                val result=runCatching{response.use{
                    if(it.code==304 && mark.isNotEmpty())return@use null
                    if(!it.isSuccessful)throw if(it.code in listOf(400,401,403,404,410))ArtworkRefused(it.code) else IOException("Artwork HTTP "+it.code)
                    PictureStore.Download(it.body?.bytes() ?: throw IOException("Artwork is empty"),it.header("ETag")?.let{tag->"e"+tag} ?: it.header("Last-Modified")?.let{date->"m"+date} ?: "")
                }}
                result.fold({found->next.resumeWith(Result.success(found))},{e->next.resumeWithException(e as? IOException ?: IOException("Artwork failed"))})
            }
        })
    }
    /** A provider can answer with a page instead of a picture; that must not stay for a week. */
    private fun isPicture(bytes:ByteArray):Boolean{
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
        return bounds.outWidth>0 && bounds.outHeight>0
    }
    class Factory(private val client:OkHttpClient,private val store:()->PictureStore):Fetcher.Factory<Uri>{
        override fun create(data:Uri,options:Options,imageLoader:ImageLoader):Fetcher?=
            if(data.scheme=="https" || data.scheme=="http")PosterFetcher(data.toString(),options,client,store) else null
    }
}
