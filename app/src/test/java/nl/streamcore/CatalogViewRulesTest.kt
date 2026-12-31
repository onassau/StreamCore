package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Rules for every screen with catalog titles, also for the ones that are still to be made. See docs/technical/catalog-continuity.md. */
class CatalogViewRulesTest{
    private val sources=File("src/main/java/nl/streamcore").walk().filter{it.extension=="kt"}.sorted().toList()

    /** State under a key that metadata changes is thrown away, and the screen is empty until the next read. */
    @Test fun whatAScreenShowsDoesNotDependOnWhatTheAppFoundOut(){
        val own=Regex("""\b(epoch|session|publication|scoped|scopedChanges|aliases|searchAliasKeys|metadataKeys|resolvedTokens|scope|browseScope)\b(?!\.\w)""")
        val state=Regex("""remember\(([^{}]*)\)\s*\{\s*mutable\w*State\w*""")
        val allowed=setOf(
            // The safety check of a trailer has to start again, and shows no list.
            "TrailerLocal.kt")
        assertTrue(sources.size>50)
        val wrong=sources.filter{it.name !in allowed}.flatMap{file->state.findAll(file.readText()).filter{own.containsMatchIn(it.groupValues[1])}.map{file.name+": "+it.value}}
        assertEquals("Use scope.request(), rememberKept or rememberKeptPages",emptyList<String>(),wrong)
    }
    @Test fun aPagedListIsReadAgainFromThePlaceOnScreen(){
        val wrong=sources.flatMap{file->Regex("""\bPager\(""").findAll(file.readText()).mapNotNull{found->
            val body=file.readText().substring(found.range.first).substringBefore(".flow")
            (file.name+": "+body.take(80)).takeUnless{"inPlace()" in body || "CatalogWindowPagingSource(" in body || "pagingSourceFactory=sources" in body}
        }}
        assertEquals("Add inPlace() to the source, or use keptPager",emptyList<String>(),wrong)
    }
    @Test fun aRefreshIsNotShownAboveAListThatIsThere(){
        val wrong=sources.flatMap{file->file.readLines().filter{"refresh is LoadState.Loading" in it && "ProgressIndicator" in it && "itemCount==0" !in it && ".align(" !in it}.map{file.name+": "+it.trim().take(120)}}
        assertEquals(emptyList<String>(),wrong)
    }
    /** A title card that comes, goes or moves in a list does so with the shared animation, also when metadata moves it. */
    @Test fun everyTitleInAListMovesQuietly(){
        val card=Regex("""\b(MediaGridCard|CatalogRowCard|ExternalTitleCard|EntryCard|WorkCard|SeriesFilmCard|FilmSeriesCard|TimelineCard)\(""")
        val list=Regex("""\bitems(Indexed)?\(""")
        val wrong=sources.flatMap{file->
            val text=file.readText();val lists=list.findAll(text).map{it.range.first}.toList()
            card.findAll(text).filter{!text.substring(0,it.range.first).endsWith("fun ")}.mapNotNull{found->
                // The card belongs to the nearest list before it in the same function.
                val start=lists.lastOrNull{it<found.range.first} ?: return@mapNotNull null
                val between=text.substring(start,text.indexOf('\n',found.range.last))
                (file.name+": "+between.take(80)).takeUnless{"\n}" in between || "quietly(" in between}
            }
        }
        assertEquals("Wrap the card in quietly()",emptyList<String>(),wrong)
        val own=sources.filter{it.name !in setOf("CatalogContinuity.kt","ProcessQueue.kt")}.flatMap{file->file.readLines().filter{".animateItem(" in it}.map{file.name+": "+it.trim().take(120)}}
        assertEquals("Use quietly(), so everything moves alike",emptyList<String>(),own)
    }
}
