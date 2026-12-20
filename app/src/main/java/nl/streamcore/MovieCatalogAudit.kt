package nl.streamcore

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class MovieAuditFinding { EXACT_ENDPOINT, SAME_TITLE_DIFFERENT_ENDPOINT }
internal data class MovieAuditPair(val kind:MovieAuditFinding,val firstId:String,val secondId:String)
internal data class MovieAuditRow(val title:String,val group:String,val reference:String,val providerId:String?,val firstSeen:Long?)
internal data class MovieAuditExample(val type:MovieAuditFinding,val first:MovieAuditRow,val second:MovieAuditRow)
internal data class MovieAuditReport(
    val scanned:Int,val exact:Int,val candidates:Int,val unknown:Int,
    val matchingExact:Int,val matchingCandidates:Int,val examples:List<MovieAuditExample>
)

/** One comparison per additional observation, not an all-pairs expansion. No raw URLs retained. */
internal class MovieAuditIndex(private val limitPerKind:Int=100){
    private data class Ref(val id:String,val endpoint:String,val matchesFilter:Boolean)
    private val byEndpoint=hashMapOf<String,Ref>()
    private val byTitle=hashMapOf<String,Ref>()
    private val exactExamples=ArrayList<MovieAuditPair>()
    private val candidateExamples=ArrayList<MovieAuditPair>()
    var scanned=0; private set
    var exact=0; private set
    var candidates=0; private set
    var unknown=0; private set
    var matchingExact=0; private set
    var matchingCandidates=0; private set
    val pairs:List<MovieAuditPair> get()=exactExamples+candidateExamples
    fun observe(key:MovieImportKey,matchesFilter:Boolean){
        scanned++
        val endpoint=key.endpoint ?: run{unknown++;return}
        val row=Ref(key.id,endpoint,matchesFilter)
        val sameEndpoint=byEndpoint.putIfAbsent(endpoint,row)
        if(sameEndpoint!=null){
            exact++
            if(matchesFilter || sameEndpoint.matchesFilter){
                matchingExact++
                if(exactExamples.size<limitPerKind)exactExamples+=MovieAuditPair(MovieAuditFinding.EXACT_ENDPOINT,sameEndpoint.id,row.id)
            }
        }
        val title=key.title ?: return
        val sameTitle=byTitle.putIfAbsent(title,row)
        if(sameTitle!=null && sameTitle.endpoint!=endpoint){
            candidates++
            if(matchesFilter || sameTitle.matchesFilter){
                matchingCandidates++
                if(candidateExamples.size<limitPerKind)candidateExamples+=MovieAuditPair(MovieAuditFinding.SAME_TITLE_DIFFERENT_ENDPOINT,sameTitle.id,row.id)
            }
        }
    }
}

/** Explicit owner-only, local snapshot. No provider requests, no catalog or personal-state writes. */
internal suspend fun auditMovieCatalog(context:Context,sourceId:String,query:String):MovieAuditReport=withContext(Dispatchers.IO){
    val app=context.applicationContext
    val profiles=LocalProfiles(app)
    require(profiles.read().active==ProfileContext.LOCAL)
    val store=Store(app)
    val source=store.sources().single{it.id==sourceId}
    val dao=CatalogDb.open(app).catalog()
    val crypto=store.catalogCrypto()
    val term=SearchNormalizer.normalize(query.take(160))
    CatalogEngine.gate.withLock{
        require(profiles.read().active==ProfileContext.LOCAL)
        val generation=dao.auditMovieGeneration(sourceId)
        val index=MovieAuditIndex()
        if(generation!=null){
            var after:String?=null
            while(true){
                currentCoroutineContext().ensureActive()
                val rows=dao.movieIntegrityPage(sourceId,after)
                if(rows.isEmpty())break
                for(row in rows){
                    currentCoroutineContext().ensureActive()
                    check(row.generation==generation)
                    val media=crypto.media(row)
                    index.observe(movieImportKey(media){crypto.identityToken(*it)},term.isBlank() || term in SearchNormalizer.normalize(media.title))
                }
                after=rows.last().id
            }
        }
        val details=hashMapOf<String,MovieAuditRow>()
        suspend fun detail(id:String):MovieAuditRow {
            details[id]?.let{return it}
            val row=checkNotNull(dao.auditMovieRow(sourceId,id))
            check(row.generation==generation)
            val origin=streamOrigin(crypto.media(row),source)
            return MovieAuditRow(row.title,row.category,origin.localRef,origin.providerId,row.firstSeen).also{details[id]=it}
        }
        val examples=index.pairs.map{pair->
            currentCoroutineContext().ensureActive()
            MovieAuditExample(pair.kind,detail(pair.firstId),detail(pair.secondId))
        }
        check(generation==dao.auditMovieGeneration(sourceId))
        require(profiles.read().active==ProfileContext.LOCAL && store.sources().any{it.id==sourceId})
        MovieAuditReport(index.scanned,index.exact,index.candidates,index.unknown,index.matchingExact,index.matchingCandidates,examples)
    }
}
