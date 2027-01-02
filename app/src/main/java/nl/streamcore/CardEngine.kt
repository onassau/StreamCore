package nl.streamcore

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A read-only catalog card. Its versions are eligible physical locators, not new identity or playback instructions.
 * In a search, a published canonical peer can contribute to the count without becoming a matching representative. */
internal data class CatalogCard(val locator:CatalogRailRow,val versions:List<PhysicalCatalogKey>){
    val key get()=locator.presentationKey
}

/** One owner of the lightweight, published catalog-card projection. No second matcher, store or add-on lookup.
 * Readers may choose a representative/ranking or layout, but cannot create membership from title similarity. */
internal class CardEngine(private val db:CatalogDb,private val crypto:()->CatalogCrypto){
    private suspend fun projection(scope:CatalogBrowseScope,session:String,sourceScope:String,bundled:Boolean)=
        if(scope.sources.isEmpty())emptyList() else db.readRailProjection(scope,session,sourceScope,bundled && scope.kind!=MediaKind.TV)

    /** Matching locators, including alternative matching versions for rail membership and search ranking. */
    suspend fun locators(scope:CatalogBrowseScope,session:String,sourceScope:String,bundled:Boolean):List<CatalogRailRow>{
        val rows=projection(scope,session,sourceScope,bundled)
        return withContext(Dispatchers.Default){collapseRailProjection(rows)}
    }

    /** One card per published identity. No credentials or media payloads are read for a list. */
    suspend fun cards(scope:CatalogBrowseScope,session:String,sourceScope:String,bundled:Boolean):List<CatalogCard>{
        val rows=projection(scope,session,sourceScope,bundled)
        return withContext(Dispatchers.Default){publishedCards(rows)}
    }

    /** Revalidate the exact physical row every time it is opened; a presentation key never grants access. */
    suspend fun resolve(row:CatalogRailRow,kind:MediaKind):Media?=try{
        withTimeoutOrNull(8000L){withContext(Dispatchers.IO){
            db.readRailCard(row,kind)?.takeIf{
                it.generation==row.generation && it.title==row.title && it.category==row.category && it.releaseDate==row.releaseDate
            }?.let{physical->crypto().media(physical).copy(presentationKey=row.presentationKey,variantCount=row.variantCount)}
        }}
    }catch(e:CancellationException){throw e}catch(_:Exception){null}
}

/** Same membership/count rules as the locator projection, with one stable representative per card. */
internal fun publishedCards(rows:List<RailProjectionRow>):List<CatalogCard>{
    val matching=collapseRailProjection(rows).distinctBy{it.presentationKey}
    val versions=rows.asSequence().filter{it.matched || it.presentationKey.startsWith("g:canonical:")}
        .groupBy({it.presentationKey},{PhysicalCatalogKey(it.source,it.id)})
    return matching.map{row->CatalogCard(row,versions.getValue(row.presentationKey))}
}
