package nl.streamcore

import okhttp3.Headers.Companion.headersOf
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.buffer
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/** Read access to the bundled Demo-data folder, so the same server runs on a device and in a plain test. */
internal interface DemoFiles{
    fun size(path:String):Long
    fun open(path:String,from:Long=0):InputStream
    fun text(path:String)=open(path).use{it.readBytes().toString(Charsets.UTF_8)}
}
/** How often each part of the demo catalogue was read; later rounds add and remove a few titles. */
internal interface DemoRounds{fun next(kind:String):Int}

/** A person on another device in a demonstration of swiping together. */
internal data class DemoCompanion(val id:String,val label:String,val likes:Double)

internal class DemoCatalog(raw:String){
    data class Stream(val id:Long,val name:String,val category:String,val video:String,val from:Int,val until:Int?,val fault:String?){
        fun listed(round:Int)=round>=from && (until==null || round<until)
    }
    data class Movie(val title:String,val released:String,val added:Int,val plot:String,val poster:String?,val streams:List<Stream>)
    /** [weekly]: week offset of the first episode and ISO weekday, so a running series keeps running. */
    data class Season(val number:Int,val episodes:List<String>,val missing:Set<Int>,val weekly:Pair<Int,Int>?)
    data class Series(val title:String,val released:String,val added:Int,val plot:String,val poster:String?,val listings:List<Stream>,val seasons:List<Season>)
    data class Programme(val title:String,val minutes:Int,val description:String)
    data class Channel(val id:Long,val name:String,val category:String,val epgId:String,val logo:String,val programmes:List<Programme>)
    private val json=JSONObject(raw).also{require(it.getInt("schema")==SCHEMA){"Unsupported demo data"}}
    private fun <T> JSONArray.rows(read:(JSONObject)->T)=(0 until length()).map{read(getJSONObject(it))}
    private fun JSONObject.text(key:String)=if(isNull(key))null else getString(key)
    private fun stream(o:JSONObject)=Stream(o.getLong("id"),o.getString("name"),o.getString("category"),o.optString("video","sd"),o.optInt("fromSync",1),if(o.has("untilSync"))o.getInt("untilSync") else null,o.text("fault"))
    val version:String=json.getString("version")
    val provider:JSONObject=json.getJSONObject("provider")
    val videos=json.getJSONObject("videos").let{v->v.keys().asSequence().associateWith{v.getJSONObject(it)}}
    val categories=json.getJSONObject("categories").let{c->c.keys().asSequence().associateWith{k->c.getJSONArray(k).rows{it.getString("id") to it.getString("name")}}}
    val movies=json.getJSONArray("movies").rows{Movie(it.getString("title"),it.getString("released"),it.getInt("addedDaysAgo"),it.getString("plot"),it.text("poster"),it.getJSONArray("streams").rows(::stream))}
    val series=json.getJSONArray("series").rows{Series(it.getString("title"),it.getString("released"),it.getInt("addedDaysAgo"),it.getString("plot"),it.text("poster"),it.getJSONArray("listings").rows(::stream),
        it.getJSONArray("seasons").rows{s->Season(s.getInt("number"),s.getJSONArray("episodes").let{e->(0 until e.length()).map(e::getString)},s.optJSONArray("missing")?.let{m->(0 until m.length()).map(m::getInt).toSet()}.orEmpty(),
            s.optJSONObject("weekly")?.let{w->w.getInt("firstWeek") to w.getInt("weekday")})})}
    val channels=json.getJSONArray("channels").rows{Channel(it.getLong("id"),it.getString("name"),it.getString("category"),it.getString("epgId"),it.getString("logo"),
        it.getJSONArray("programmes").rows{p->Programme(p.getString("title"),p.getInt("minutes"),p.getString("description"))})}
    val companions=json.getJSONArray("companions").rows{DemoCompanion(it.getString("id"),it.getString("label"),it.getDouble("likes"))}
    companion object{const val SCHEMA=1}
}

/**
 * A complete provider inside the app. It speaks the same Xtream, XMLTV, artwork, range and HLS dialect as a server on
 * the internet, so nothing above the HTTP client knows the difference and every feature runs its normal code.
 * Nothing here opens a connection.
 */
internal class DemoServer(private val files:DemoFiles,private val rounds:DemoRounds,private val clock:()->Long=System::currentTimeMillis,private val zone:ZoneId=ZoneId.systemDefault()){
    val catalog by lazy{DemoCatalog(files.text("catalog.json"))}
    private val movieStreams by lazy{catalog.movies.flatMap{it.streams}.associateBy{it.id}}
    private val live by lazy{val o=JSONObject(files.text(catalog.videos.getValue("live").getString("segments")));val s=o.getJSONArray("segments")
        o.getLong("segmentMillis") to (0 until s.length()).map{s.getJSONArray(it).let{p->p.getLong(0) to p.getInt(1)}}}

    fun handle(request:Request):Response{
        val url=request.url;val path=url.pathSegments
        if(!url.isHttps || request.method !in setOf("GET","HEAD"))return status(request,405)
        return try{when(path.first()){
            "player_api.php"->if(allowed(url.queryParameter("username"),url.queryParameter("password")))json(request,api(url)) else json(request,JSONObject().put("user_info",JSONObject().put("auth",0)).toString())
            "xmltv.php"->if(allowed(url.queryParameter("username"),url.queryParameter("password")))body(request,guide(),"application/xml") else status(request,403)
            "art"->file(request,"posters/"+path[1].also{require(it.matches(Regex("[a-z0-9-]{1,80}\\.jpg")))},"image/jpeg",null)
            "movie","series"->if(allowed(path[1],path[2]))video(request,path[0],path[3].substringBeforeLast('.').toLong()) else status(request,403)
            "live"->if(allowed(path[1],path[2]))playlist(request,path[3].substringBeforeLast('.').toLong()) else status(request,403)
            "hls"->segment(request,path[2].removeSuffix(".ts").toInt())
            else->status(request,404)
        }}catch(_:IndexOutOfBoundsException){status(request,404)}catch(_:IllegalArgumentException){status(request,404)}catch(_:IOException){status(request,404)}
    }
    private fun allowed(user:String?,password:String?)=user==DemoProvider.USER && password==DemoProvider.USER

    // ---- catalogue
    private fun api(url:HttpUrl):String=when(url.queryParameter("action")){
        null->account()
        "get_vod_categories"->categories("movie");"get_series_categories"->categories("series");"get_live_categories"->categories("live")
        "get_vod_streams"->{val round=rounds.next("movie");JSONArray(catalog.movies.flatMap{m->m.streams.filter{it.listed(round)}.map{s->JSONObject().put("stream_id",s.id).put("name",s.name).put("category_id",s.category)
            .put("container_extension",extension(s.video)).put("stream_icon",art(m.poster)).put("plot",m.plot).put("release_date",m.released).put("added",added(m.added,s.id))}}).toString()}
        "get_series"->{val round=rounds.next("series");JSONArray(catalog.series.flatMap{m->m.listings.filter{it.listed(round)}.map{s->JSONObject().put("series_id",s.id).put("name",s.name).put("category_id",s.category)
            .put("cover",art(m.poster)).put("plot",m.plot).put("releaseDate",m.released).put("last_modified",added(m.added,s.id))}}).toString()}
        "get_live_streams"->JSONArray(catalog.channels.map{JSONObject().put("stream_id",it.id).put("name",it.name).put("category_id",it.category).put("stream_icon",art(it.logo)).put("epg_channel_id",it.epgId)}).toString()
        "get_series_info"->episodes(url.queryParameter("series_id")?.toLongOrNull())
        else->"[]"
    }
    private fun account():String=catalog.provider.let{p->JSONObject().put("user_info",JSONObject().put("auth",1).put("status",p.getString("status")).put("active_cons",p.getInt("activeConnections").toString())
        .put("max_connections",p.getInt("maxConnections").toString()).put("exp_date",(clock()/1000+p.getLong("expiresInDays")*86_400).toString()).put("allowed_output_formats",p.getJSONArray("liveFormats"))).toString()}
    private fun categories(kind:String)=JSONArray(catalog.categories.getValue(kind).map{(id,name)->JSONObject().put("category_id",id).put("category_name",name)}).toString()
    private fun art(name:String?)=name?.let{"https://${DemoProvider.HOST}/art/$it.jpg"}.orEmpty()
    private fun extension(video:String)=catalog.videos.getValue(video).getString("file").substringAfterLast('.')
    private fun today()=Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()
    /** Always recent, and streams of one title arrive a minute apart as they do at a provider. */
    private fun added(days:Int,id:Long)=(today().minusDays(days.toLong()).atStartOfDay(zone).toEpochSecond()+id%600*60).coerceAtMost(clock()/1000).toString()

    /** The episodes that have been released by now; a provider can also lack one. */
    private fun released(s:DemoCatalog.Season):List<Pair<Int,String>>{
        val now=today()
        return s.episodes.withIndex().filter{(i,_)->i+1 !in s.missing && (s.weekly==null || !weeklyDate(s.weekly,i,now).isAfter(now))}.map{it.index+1 to it.value}
    }
    private fun episodes(id:Long?):String{
        val series=catalog.series.firstOrNull{m->m.listings.any{it.id==id}} ?: return JSONObject().put("episodes",JSONObject()).toString()
        return JSONObject().put("info",JSONObject().put("name",series.title)).put("episodes",JSONObject().apply{series.seasons.forEach{s->put(s.number.toString(),JSONArray(released(s).map{(n,title)->
            JSONObject().put("id",(id!!*EPISODES+s.number*100+n).toString()).put("title",title).put("container_extension",extension(episodeVideo(s.number,n))).put("season",s.number).put("episode_num",n)}))}}).toString()
    }
    private fun episodeVideo(season:Int,number:Int)=listOf("hd","sd","tracks")[(season+number)%3]

    // ---- guide
    private fun guide():ByteArray{
        val time=DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);val first=today().minusDays(1)
        fun esc(v:String)=v.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
        return buildString{
            // A film or series of the catalog has its picture in the guide too, and a series its episode.
            fun extra(p:DemoCatalog.Programme,start:Instant):String{
                val name=p.title.substringAfter(": ")
                catalog.movies.firstOrNull{it.title==name && it.poster!=null}?.let{return "<category>Film</category><date>${it.released.take(4)}</date><icon src=\"${esc(art(it.poster).toString())}\"/>"}
                val s=catalog.series.firstOrNull{it.title==name && it.poster!=null} ?: return ""
                val season=s.seasons.first();val e=(start.epochSecond/86_400%season.episodes.size).toInt()
                return "<sub-title>${esc(season.episodes[e])}</sub-title><category>Serie</category><icon src=\"${esc(art(s.poster).toString())}\"/><episode-num system=\"xmltv_ns\">${season.number-1}.$e.</episode-num>"
            }
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<tv>\n")
            for(c in catalog.channels)append("<channel id=\"${c.epgId}\"><display-name>${esc(c.name)}</display-name></channel>\n")
            for(c in catalog.channels)for(day in 0L..8L){
                val date=first.plusDays(day);var at=date.atStartOfDay(zone).toInstant();val end=date.plusDays(1).atStartOfDay(zone).toInstant()
                // Another first programme every day, so the week does not repeat itself.
                var i=((date.toEpochDay()+c.id)%c.programmes.size).toInt()
                while(at<end){
                    val p=c.programmes[i++%c.programmes.size];val until=minOf(at.plusSeconds(p.minutes*60L),end)
                    append("<programme start=\"${time.format(at)} +0000\" stop=\"${time.format(until)} +0000\" channel=\"${c.epgId}\"><title>${esc(p.title)}</title><desc>${esc(p.description)}</desc>${extra(p,at)}</programme>\n")
                    at=until
                }
            }
            append("</tv>\n")
        }.toByteArray()
    }

    // ---- streams
    private fun video(request:Request,kind:String,id:Long):Response{
        val stream=if(kind=="movie")movieStreams[id] ?: return status(request,404) else null
        if(stream?.fault=="gone")return status(request,404)
        val video=stream?.video ?: run{
            val series=catalog.series.firstOrNull{m->m.listings.any{it.id==id/EPISODES}} ?: return status(request,404)
            val season=(id%EPISODES/100).toInt();val number=(id%100).toInt()
            if(series.seasons.firstOrNull{it.number==season}?.let(::released)?.none{it.first==number}!=false)return status(request,404)
            episodeVideo(season,number)
        }
        val path=catalog.videos.getValue(video).getString("file")
        return file(request,path,if(path.endsWith(".mkv"))"video/x-matroska" else "video/mp4",if(stream?.fault=="drops")files.size(path)*DROP/100 else null)
    }
    /** A sliding window over an endless loop. Channels start at different places; a wrap is announced as a discontinuity. */
    private fun playlist(request:Request,id:Long):Response{
        if(catalog.channels.none{it.id==id})return status(request,404)
        val (length,segments)=live;val n=segments.size;val shift=id*7%n
        val first=clock()/length-WINDOW;val text=buildString{
            append("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:${(length+999)/1000}\n#EXT-X-MEDIA-SEQUENCE:$first\n#EXT-X-DISCONTINUITY-SEQUENCE:${(first+shift-1)/n}\n")
            for(i in first until first+WINDOW){
                if((i+shift)%n==0L)append("#EXT-X-DISCONTINUITY\n")
                append("#EXTINF:${"%.3f".format(java.util.Locale.ROOT,length/1000.0)},\nhttps://${DemoProvider.HOST}/hls/$id/${(i+shift)%n}.ts\n")
            }
        }
        return body(request,text.toByteArray(),"application/vnd.apple.mpegurl")
    }
    private fun segment(request:Request,index:Int):Response{
        val (from,size)=live.second[index]
        val bytes=files.open(catalog.videos.getValue("live").getString("file"),from).use{input->ByteArray(size).also{java.io.DataInputStream(input).readFully(it)}}
        return body(request,bytes,"video/mp2t")
    }
    private fun file(request:Request,path:String,type:String,drop:Long?):Response{
        val size=files.size(path);val asked=request.header("Range")
        val range=asked?.let{Regex("bytes=([0-9]+)-([0-9]*)").matchEntire(it)}?.groupValues
        if(asked!=null && range==null || range!=null && (range[1].toLongOrNull() ?: size)>=size)return base(request,416).headers(headersOf("Content-Range","bytes */$size")).body(ByteArray(0).toResponseBody()).build()
        val from=range?.get(1)?.toLong() ?: 0L;val last=range?.get(2)?.toLongOrNull()?.coerceIn(from,size-1) ?: (size-1);val length=last-from+1
        val input=if(request.method=="HEAD")ByteArray(0).inputStream() else Window(files.open(path,from),length,drop?.let{maxOf(0,it-from)})
        val source=input.source().buffer()
        return base(request,if(range==null)200 else 206).header("Content-Type",type).header("Content-Length",length.toString()).header("Accept-Ranges","bytes")
            .apply{if(range!=null)header("Content-Range","bytes $from-$last/$size")}
            .body(object:ResponseBody(){override fun contentType()=type.toMediaType();override fun contentLength()=length;override fun source()=source}).build()
    }
    /** [limit]: after this many bytes the connection fails, as it does with an overloaded server. */
    private class Window(input:InputStream,private var left:Long,private var limit:Long?):FilterInputStream(input){
        private fun room(wanted:Int):Int{if(limit==0L)throw IOException("Demo: connection lost");return minOf(wanted.toLong(),left,limit ?: Long.MAX_VALUE).toInt()}
        private fun took(n:Int):Int{if(n>0){left-=n;limit=limit?.minus(n)};return n}
        override fun read():Int{val one=ByteArray(1);return if(read(one,0,1)<1)-1 else one[0].toInt() and 255}
        override fun read(b:ByteArray,off:Int,len:Int):Int=if(left<=0)-1 else took(super.read(b,off,room(len)))
        override fun markSupported()=false
    }
    private fun json(request:Request,text:String)=body(request,text.toByteArray(),"application/json")
    private fun body(request:Request,bytes:ByteArray,type:String)=base(request,200).header("Content-Type",type).header("Content-Length",bytes.size.toString())
        .body((if(request.method=="HEAD")ByteArray(0) else bytes).toResponseBody(type.toMediaType())).build()
    private fun status(request:Request,code:Int)=base(request,code).body(ByteArray(0).toResponseBody()).build()
    private fun base(request:Request,code:Int)=Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message(if(code<300)"OK" else "Demo").header("Cache-Control","no-store")

    companion object{
        private const val EPISODES=10_000L
        private const val WINDOW=6L
        /** Share of the file that a dropping stream delivers. */
        private const val DROP=35L
        /** Also used by the metadata companion for the same demo series, so both sides agree without talking about it. */
        fun weeklyDate(weekly:Pair<Int,Int>,index:Int,today:LocalDate):LocalDate=
            today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks((weekly.first+index).toLong()).plusDays(weekly.second-1L)
    }
}
