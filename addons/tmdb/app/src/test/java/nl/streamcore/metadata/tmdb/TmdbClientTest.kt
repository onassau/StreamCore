package nl.streamcore.metadata.tmdb

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class TmdbClientTest {
    private val q=Lookup("Amélie & friends","MOVIE",2001,"nl-NL")
    @Test fun requestContainsOnlySearchFields(){
        val url=searchUrl(q)
        assertEquals("api.themoviedb.org",url.host)
        assertEquals("/3/search/movie",url.encodedPath)
        assertEquals(q.title,url.queryParameter("query"))
        assertEquals("2001",url.queryParameter("primary_release_year"))
        assertEquals("false",url.queryParameter("include_adult"))
        assertNull(url.queryParameter("api_key"))
        assertEquals("/3/search/tv",searchUrl(q.copy(kind="SERIES")).encodedPath)
    }
    @Test fun resultsAreBoundedAndUnknownRatingsRemainUnknown(){
        val result=parseMatches("""{"results":[{"id":42,"title":"Film","release_date":"2001-01-01","vote_count":0,"vote_average":0},{"id":43,"title":"Adult","adult":true},{"id":44,"title":"Film 2","vote_count":5,"vote_average":8.0}]}""","MOVIE")
        assertEquals(listOf("42","44"),result.map{it.id})
        assertNull(result[0].rating)
        assertEquals(8.0,result[1].rating!!,0.0)
    }
    @Test fun rateLimitPreventsFurtherRequestsAndRedirectsAreNotFollowed(){
        MockWebServer().use{server->
            server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After","30"))
            var now=1000L
            val client=TmdbClient(server.url("/3/"),OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build()){now}
            assertEquals(SearchOutcome.Backoff(30),client.search(q,"synthetic"))
            assertEquals(SearchOutcome.Backoff(30),client.search(q,"synthetic"))
            assertEquals(1,server.requestCount)
            assertEquals("Bearer synthetic",server.takeRequest().getHeader("Authorization"))
            now+=30_000
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location",server.url("/other")))
            assertEquals(SearchOutcome.Failed,client.search(q,"synthetic"))
            assertEquals(2,server.requestCount)
        }
    }
}
