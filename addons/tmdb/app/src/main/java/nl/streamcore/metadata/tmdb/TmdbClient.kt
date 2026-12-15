package nl.streamcore.metadata.tmdb

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class Lookup(val title:String,val kind:String,val year:Int?,val language:String){
    fun valid()=title.isNotBlank() && title.length<=200 && kind in setOf("MOVIE","SERIES") &&
        (year==null || year in 1800..2199) && language.matches(Regex("[a-z]{2}(-[A-Z]{2})?"))
}
internal data class Match(val id:String,val title:String,val kind:String,val year:Int?,val overview:String,val rating:Double?,val votes:Int?)
internal sealed interface SearchOutcome {
    data class Results(val matches:List<Match>):SearchOutcome
    data class Backoff(val seconds:Long):SearchOutcome
    data object Rejected:SearchOutcome
    data object Failed:SearchOutcome
}
internal fun searchUrl(q:Lookup,base:HttpUrl="https://api.themoviedb.org/3/".toHttpUrl()):HttpUrl {
    require(q.valid())
    return base.newBuilder().addPathSegment("search").addPathSegment(if(q.kind=="MOVIE")"movie" else "tv")
        .addQueryParameter("query",q.title).addQueryParameter("language",q.language)
        .addQueryParameter("include_adult","false").addQueryParameter("page","1")
        .apply{q.year?.let{addQueryParameter(if(q.kind=="MOVIE")"primary_release_year" else "first_air_date_year",it.toString())}}
        .build()
}
internal fun parseMatches(raw:String,kind:String):List<Match> {
    require(kind in setOf("MOVIE","SERIES"))
    val results=JSONObject(raw).optJSONArray("results") ?: return emptyList()
    return (0 until minOf(results.length(),20)).mapNotNull{index->
        val j=results.optJSONObject(index) ?: return@mapNotNull null
        if(j.optBoolean("adult",false))return@mapNotNull null
        val id=j.optLong("id",0).takeIf{it>0} ?: return@mapNotNull null
        val title=j.optString(if(kind=="MOVIE")"title" else "name","").trim().take(200).takeIf{it.isNotBlank() && it!="null"} ?: return@mapNotNull null
        val year=j.optString(if(kind=="MOVIE")"release_date" else "first_air_date","").take(4).toIntOrNull()?.takeIf{it in 1800..2199}
        val votes=j.optInt("vote_count",-1).takeIf{it>=0}
        val rating=j.optDouble("vote_average",Double.NaN).takeIf{votes!=null && votes>0 && it.isFinite() && it in 0.0..10.0}
        Match(id.toString(),title,kind,year,j.optString("overview","").takeUnless{it=="null"}.orEmpty().take(2000),rating,votes)
    }.distinctBy{it.id}
}
/** Network adapter is deliberately not wired to the UI until the API terms and attribution gate is satisfied. */
internal class TmdbClient(
    private val base:HttpUrl="https://api.themoviedb.org/3/".toHttpUrl(),
    private val http:OkHttpClient=OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(8,TimeUnit.SECONDS).readTimeout(10,TimeUnit.SECONDS).callTimeout(15,TimeUnit.SECONDS).build(),
    private val clock:()->Long=System::currentTimeMillis
){
    private var retryAt=0L
    @Synchronized fun search(q:Lookup,token:String):SearchOutcome {
        if(!q.valid() || token.isBlank() || token.length>4096 || token.any{it<= ' ' || it>'~'})return SearchOutcome.Rejected
        val now=clock()
        if(now<retryAt)return SearchOutcome.Backoff((retryAt-now+999)/1000)
        return try{
            val request=Request.Builder().url(searchUrl(q,base)).header("Authorization","Bearer "+token)
                .header("Accept","application/json").build()
            http.newCall(request).execute().use{response->
                when{
                    response.code==429->{
                        val seconds=response.header("Retry-After")?.toLongOrNull()?.coerceIn(1,3600) ?: 60L
                        retryAt=clock()+seconds*1000
                        SearchOutcome.Backoff(seconds)
                    }
                    response.code==401 || response.code==403->SearchOutcome.Rejected
                    !response.isSuccessful->SearchOutcome.Failed
                    else->{
                        val body=response.body ?: throw IOException("Missing response")
                        val limit=1024L*1024
                        if(body.contentLength()>limit)throw IOException("Response limit")
                        val source=body.source()
                        val bytes=okio.Buffer()
                        while(true){
                            val n=source.read(bytes,minOf(8192L,limit-bytes.size+1))
                            if(n<0)break
                            if(bytes.size>limit)throw IOException("Response limit")
                        }
                        SearchOutcome.Results(parseMatches(bytes.readUtf8(),q.kind))
                    }
                }
            }
        }catch(_:Exception){SearchOutcome.Failed}
    }
}
