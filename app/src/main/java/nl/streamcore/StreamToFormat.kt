package nl.streamcore

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.MetadataRetriever
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Enough of a file to recognise it. */
internal const val FORMAT_HEAD=4096
/**
 * What a file really is, from its first bytes. A provider can call a Matroska file mp4; a player on this device
 * looks inside, but many TVs believe the name and then refuse the title. Null: not recognised.
 */
internal fun fileExtension(head:ByteArray):String?{
    fun u(i:Int)=if(i in head.indices)head[i].toInt() and 255 else -1
    fun has(at:Int,vararg b:Int)=b.withIndex().all{(i,v)->u(at+i)==v}
    fun word(at:Int)=if(at+4<=head.size)String(head,at,4,Charsets.ISO_8859_1) else ""
    fun every(from:Int,step:Int)=head.size>=from+3*step && (0..2).all{u(from+it*step)==0x47}
    return when{
        has(0,0x1A,0x45,0xDF,0xA3)->if(String(head,0,minOf(head.size,64),Charsets.ISO_8859_1).contains("webm"))"webm" else "mkv"
        word(4)=="ftyp"->if(word(8)=="qt  ")"mov" else "mp4"
        word(4) in setOf("moov","mdat","wide","free","skip")->"mp4"
        word(0)=="RIFF" && word(8)=="AVI "->"avi"
        has(0,0x30,0x26,0xB2,0x75)->"wmv"
        has(0,0,0,1,0xBA) || has(0,0,0,1,0xB3)->"mpg"
        every(0,188) || every(4,192)->"ts"
        else->null
    }
}
/** Whether this title is an MKV: a stored one is looked at, of a stream only the name is known. */
internal suspend fun isMatroska(item:StreamToItem):Boolean=item.kept?.let{title->
    val file=withContext(Dispatchers.IO){title.open()} ?: throw KeptTitleGone()
    file.use{val head=ByteArray(FORMAT_HEAD);val n=withContext(Dispatchers.IO){it.read(0,head,head.size)};(fileExtension(head.copyOf(maxOf(n,0))) ?: title.extension)=="mkv"}
} ?: (!item.live && mediaType(item.direct,false)=="video/x-matroska")
/** The kinds of file in the list of a screen. */
private fun kinds(accepted:String?)=accepted.orEmpty().split(',').mapNotNull{it.split(':').getOrNull(2)?.trim()?.lowercase(Locale.ROOT)}.toSet()
/** Null: the screen does not tell, or tells nothing about video. */
internal fun takesMatroska(accepted:String?):Boolean?=kinds(accepted).let{k->when{"*" in k || sameType.first().any{it in k}->true;k.any{it.startsWith("video/")}->false;else->null}}
/** The other names that players use for the same kind of file. */
private val sameType=listOf(
    listOf("video/x-matroska","video/x-mkv","video/matroska","video/mkv"),
    listOf("video/x-msvideo","video/avi","video/x-avi","video/msvideo","video/divx"),
    listOf("video/mp2t","video/vnd.dlna.mpeg-tts","video/mpeg"),
    listOf("video/quicktime","video/mov","video/mp4"))
/** The name that the screen itself uses for [type]; [accepted] is its own list, for example `http-get:*:video/x-mkv:*`. */
internal fun typeFor(type:String,accepted:String?):String{
    val known=kinds(accepted)
    if(known.isEmpty() || type in known)return type
    return sameType.firstOrNull{it.first()==type}?.firstOrNull{it in known} ?: type
}

/** What is inside a stored title, to explain why a screen refused it. */
internal data class KeptContent(val extension:String,val video:String?,val height:Int,val audio:List<String>,val size:Long){
    /** Formats that a TV often lacks. The sound only counts when no track in the file is a common one. */
    val rare:String? get()=video?.takeIf{it in rareVideo} ?: audio.takeIf{it.isNotEmpty() && it.all(rareAudio::contains)}?.first()
    fun line()=(listOfNotNull(extension.uppercase(Locale.ROOT).ifEmpty{null},video,if(height>0)"${height}p" else null)+audio+offlineSize(size)).joinToString(" · ")
    private companion object{val rareVideo=setOf("AV1","VC-1");val rareAudio=setOf("DTS","DTS-HD","TrueHD","Opus","Vorbis","FLAC")}
}
@OptIn(UnstableApi::class) internal fun formatName(mime:String?)=when(mime){
    null->null
    MimeTypes.VIDEO_H264->"H.264";MimeTypes.VIDEO_H265->"H.265";MimeTypes.VIDEO_AV1->"AV1";MimeTypes.VIDEO_VP9->"VP9";MimeTypes.VIDEO_DOLBY_VISION->"Dolby Vision"
    MimeTypes.VIDEO_VC1->"VC-1";MimeTypes.VIDEO_MPEG2->"MPEG-2";MimeTypes.VIDEO_MP4V->"MPEG-4"
    MimeTypes.AUDIO_AAC->"AAC";MimeTypes.AUDIO_AC3->"Dolby Digital";MimeTypes.AUDIO_E_AC3,MimeTypes.AUDIO_E_AC3_JOC->"Dolby Digital Plus";MimeTypes.AUDIO_TRUEHD->"TrueHD"
    MimeTypes.AUDIO_DTS->"DTS";MimeTypes.AUDIO_DTS_HD,MimeTypes.AUDIO_DTS_EXPRESS,MimeTypes.AUDIO_DTS_X->"DTS-HD";MimeTypes.AUDIO_MPEG->"MP3"
    MimeTypes.AUDIO_OPUS->"Opus";MimeTypes.AUDIO_VORBIS->"Vorbis";MimeTypes.AUDIO_FLAC->"FLAC";MimeTypes.AUDIO_RAW->"PCM"
    else->mime.substringAfter('/').take(24)
}
/** Reads only the parts that describe the tracks. Null: the title cannot be opened or tells nothing. */
@OptIn(UnstableApi::class) internal suspend fun keptContent(context:Context,title:KeptTitle):KeptContent?=withContext(Dispatchers.IO){
    val file=title.open() ?: return@withContext null
    try{
        val head=ByteArray(FORMAT_HEAD);val n=file.read(0,head,head.size)
        val extension=fileExtension(head.copyOf(maxOf(n,0))) ?: title.extension
        val job=MetadataRetriever.retrieveMetadata(ProgressiveMediaSource.Factory(DataSource.Factory{KeptSource(file)}),MediaItem.fromUri("kept:title"))
        val groups=try{job.get(10,TimeUnit.SECONDS)}catch(_:Exception){job.cancel(true);null}
        val tracks=(0 until (groups?.length ?: 0)).map{groups!![it].getFormat(0)}
        val video=tracks.firstOrNull{MimeTypes.isVideo(it.sampleMimeType)}
        KeptContent(extension,formatName(video?.sampleMimeType),video?.height?.takeIf{it!=Format.NO_VALUE} ?: 0,
            tracks.filter{MimeTypes.isAudio(it.sampleMimeType)}.mapNotNull{formatName(it.sampleMimeType)}.distinct().take(4),file.size)
    }catch(_:IOException){null}finally{file.close()}
}
@OptIn(UnstableApi::class) private class KeptSource(private val file:KeptFile):BaseDataSource(false){
    private var at=0L;private var left=0L;private var uri:Uri?=null
    override fun open(spec:DataSpec):Long{
        transferInitializing(spec);uri=spec.uri;at=spec.position
        if(at>file.size)throw IOException("Outside the title")
        left=if(spec.length==C.LENGTH_UNSET.toLong())file.size-at else minOf(spec.length,file.size-at)
        transferStarted(spec);return left
    }
    override fun read(buffer:ByteArray,offset:Int,length:Int):Int{
        if(length==0)return 0
        if(left<=0)return C.RESULT_END_OF_INPUT
        val part=ByteArray(minOf(length.toLong(),left,64L*1024).toInt());val n=file.read(at,part,part.size)
        if(n<=0)throw IOException("Stored title ended early")
        part.copyInto(buffer,offset,0,n);at+=n;left-=n;bytesTransferred(n);return n
    }
    override fun getUri()=uri
    override fun close(){if(uri!=null){uri=null;transferEnded()}}
}
/** Tells apart what a person can act on: the TV never came for the file, or came and did not take it. */
internal fun refusedText(content:KeptContent?,fetched:Long,repacked:Boolean=true):String{
    val main=when{
        !repacked->tr("De TV speelt dit bestand niet, en het past ook niet in een vorm die elke TV kent.")+(content?.audio?.firstOrNull()?.let{" "+tr("Het geluid is {0}.",it)} ?: "")+" "+tr("Kies een andere versie van deze titel, bijvoorbeeld met Dolby Digital of AAC.")
        fetched==0L->tr("De TV heeft niets van dit bestand opgehaald. Controleer of dit apparaat en de TV in hetzelfde wifi-netwerk zitten en geen gastnetwerk gebruiken.")
        content?.rare!=null->tr("De TV kan dit bestand niet afspelen. Er zit {0} in en veel TV's kennen dat niet. Zet een andere versie van deze titel klaar.",content.rare)
        else->tr("De TV kan dit bestand niet afspelen. Meestal kent hij het beeld- of geluidsformaat niet. Op dit apparaat speelt de titel gewoon.")
    }
    return main+(content?.let{"\n\n"+tr("Bestand: {0}",it.line())} ?: "")+if(fetched>0)"\n"+tr("Opgehaald door de TV: {0}",if(fetched<1_000_000)"${(fetched+999)/1_000} kB" else offlineSize(fetched)) else ""
}
