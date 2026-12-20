package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import java.net.URI

class MyLibraryTest {
    @Test fun collectionsSeparateObservedHistoryFromManualWatchedAndResume(){
        val movie=Media("m","source","Example Movie",MediaKind.MOVIE,"https://example.test/a")
        val partial=watchCheckpoint(movie,1000,10000,1L)!!
        val manual=watchEdit(partial.copy(recorded=false),WatchEdit.SEEN,2L)
        val removed=watchEdit(partial,WatchEdit.REMOVE,3L)
        val episode=watchCheckpoint(movie.copy(id="e",kind=MediaKind.EPISODE,title="Example Episode"),500,1000,4L)!!
        val rewatch=partial.copy(id="rewatch",seen=true,lastPlayed=5L,revision=5L)
        val entries=listOf(partial,manual.copy(id="manual"),removed.copy(id="removed"),episode,rewatch)
        assertEquals(listOf("rewatch","e","m"),libraryWatchSelection(entries,LibrarySection.CONTINUE,"","").map{it.id})
        assertEquals(listOf("e"),libraryWatchSelection(entries,LibrarySection.RECENT,"SERIES","").map{it.id})
        assertEquals(listOf("rewatch","manual"),libraryWatchSelection(entries,LibrarySection.WATCHED,"","Movie").map{it.id})
        assertFalse(libraryWatchSelection(entries,LibrarySection.RECENT,"","").any{it.id=="removed" || it.id=="manual"})
    }
    @Test fun originRedactsCredentialsAndOnlyIdentifiesVerifiedProviderId(){
        val raw=URI("https","demo:fixture","example.test",8443,"/movie/demo/fixture/123.mp4","x=sample","fragment").toString()
        val media=Media(stableId("src","MOVIE","123"),"src","Provider name",MediaKind.MOVIE,raw)
        val origin=streamOrigin(media,Source("src","iptv1","https://example.test",SourceKind.XTREAM))
        assertEquals("https://example.test:8443/…",origin.url)
        assertEquals("123",origin.providerId)
        assertEquals("iptv1 · XTREAM",origin.source)
        assertNull(streamOrigin(media.copy(id="other"),null).providerId)
        assertEquals("Onbekend",safeStreamOrigin("not a URL"))
    }
}
