package nl.streamcore

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.MetadataWire as W

/** Another film or series with the name of the opened one. [refused]: the user took it out of this bundle. */
internal data class NamesakeVersion(val media:Media,val year:Int?,val refused:Boolean)

/** A stream that stands with the wrong title: taken out, looked up again without that title, and found again beside it. */
internal object WrongMatch{
    /** What the opened title is, in the language on screen or otherwise in any. */
    suspend fun identity(cache:MetadataCache,media:Media,language:String):Pair<String,String>?{
        val locator=MetadataFilterIdentity.from(media)
        for(l in listOf(language)+metadataLanguages.keys.filter{it!=language}){
            val key=locator.key(l)
            cache.match(key)?.let{return it.provider to it.externalId}
            cache.readState(key)?.record?.let{return it.provider to it.externalId}
        }
        return null
    }
    /** At most one lookup, for the stream that was just taken out. Without an answer the regular matching goes on with it later. */
    suspend fun lookAgain(context:Context,media:Media,language:String,sources:List<String>){
        try{
            val prefs=MetadataPreferences(context);if(!prefs.automatic())return
            val choice=withContext(Dispatchers.IO){ExtensionPreference(context).read()} ?: return
            val learned=TitleRulePreferences(context).read()
            if(!PriorityExecution.allowed(0) || ProcessTrace.executionPaused.value || !presentationMetadataQuery(media,language,learned).valid())return
            val engine=MetadataEngine.open(context);val subject=engine.subject(media,language,choice,learned,sources)
            if(!subject.wantsLookup() || DetailLookupGate.blocked(DetailLookupGate.rateKey(choice)))return
            MetadataEngine.session(context,choice,ProcessTrace.media(media,"P0",language),0){
                enter()
                val row=engine.row(subject)
                if(row!=null && engine.unchanged(subject)){
                    open()
                    val answer=lookupCard(context,engine,subject)
                    if(answer is MetadataAnswer.Found)engine.commit(subject,answer,row){prefs.automatic()} else engine.unanswered(subject,answer)
                    done(if(answer is MetadataAnswer.Found)tr("Metadata verwerkt") else tr("Geen zekere match"))
                }
            }
        }catch(e:TimeoutCancellationException){}catch(e:CancellationException){throw e}
        catch(e:Exception){if((e as? MetadataServiceError)?.status==W.RATE_LIMIT)ExtensionPreference(context).read()?.let{DetailLookupGate.suppress(DetailLookupGate.rateKey(it),lookupPause(e).all)}}
    }
    /**
     * Titles with this name that are another film: another year, or taken out by the user. Labels behind the name do not count, and
     * the year may come from the metadata. [year]: of the opened title. [bundled]: what already stands on its page.
     */
    suspend fun namesakes(db:CatalogDb,cache:MetadataCache,media:Media,year:Int?,language:String,sources:List<String>,bundled:Set<PhysicalCatalogKey>):List<NamesakeVersion>{
        if(sources.isEmpty() || media.kind !in setOf(MediaKind.MOVIE,MediaKind.SERIES))return emptyList()
        val crypto=cache.crypto;val kind=media.kind.name;val own=media.presentationIdentity()
        fun ref(id:Pair<String,String>)=crypto.externalRef(id.first,kind,id.second)
        val mine=identity(cache,media,language)?.let(::ref);val refusedHere=cache.refused(MetadataFilterIdentity.from(media))
        val out=mine?.let{db.collections().decisions(listOf(it))}.orEmpty().filter{it.decision=="REJECT"}.associateBy{PhysicalCatalogKey(it.source,it.id)}
        // A very short name starts hundreds of others.
        val rows=setOf(media.identity().key,own.key).filter{it.isNotBlank()}.flatMap{
            if(it.length<4)db.catalog().detailCandidates(sources,kind,it) else db.catalog().titlesFrom(sources,kind,it,it+"\uffff")}+
            out.values.filter{it.source in sources}.take(30).mapNotNull{d->db.catalog().playableRow(d.source,kind,d.id)?.takeIf{it.identityTitle==d.identityTitle}}
        return rows.distinctBy{it.source to it.id}.mapNotNull{row->
            val at=PhysicalCatalogKey(row.source,row.id)
            if(at in bundled || row.source==media.source && row.id==media.id)return@mapNotNull null
            val other=runCatching{crypto.media(row)}.getOrNull() ?: return@mapNotNull null
            val locator=MetadataFilterIdentity.from(other);val name=other.presentationIdentity()
            val refused=out[at]?.identityTitle==row.identityTitle
            if(!refused && (name.conflict || !sameTitleName(name.title,own.title)))return@mapNotNull null
            val match=cache.match(locator.key(language))
            val its=other.identity().year ?: name.year ?: match?.year
            // The page of the stream that was taken out leads back to where it stood.
            val from=refusedHere.isNotEmpty() && identity(cache,other,language)?.let{ref(it) in refusedHere}==true
            NamesakeVersion(other,its,refused).takeIf{refused || from || year!=null && its!=null && its!=year}
        }.sortedWith(compareByDescending<NamesakeVersion>{it.refused}.thenByDescending{it.year ?: 0})
    }
}
