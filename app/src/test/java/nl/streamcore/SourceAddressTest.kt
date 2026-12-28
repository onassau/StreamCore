package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class SourceAddressTest{
    private val empty=SourceAddress.of("")
    private fun source(url:String,epg:String="")=Source("s","Test",url,epg=epg)

    @Test fun pastedAddressSetsTheChoiceAndLeavesTheRest(){
        assertEquals(SourceAddress(false,"tv.example.test:8080/x"),empty.typed("http://tv.example.test:8080/x"))
        assertEquals(SourceAddress(true,"tv.example.test"),SourceAddress(false,"old").typed("  HTTPS://tv.example.test"))
    }
    @Test fun textWithoutASchemeKeepsTheChoice(){
        assertEquals("http://tv.example.test",SourceAddress(false,"").typed("tv.example.test").full)
        assertEquals("https://tv.example.test",empty.typed("tv.example.test ").full)
        assertEquals("http://tv.example.test/https",SourceAddress(false,"").typed("tv.example.test/https").full)
    }
    @Test fun storedAddressesComeBackUnchanged(){
        for(url in listOf("https://example.test/get.php?type=m3u","http://example.test:8080",""))assertEquals(url,SourceAddress.of(url).full)
    }
    @Test fun anotherSchemeIsNotTurnedIntoAnAddress(){
        val typed=empty.typed("rtsp://example.test/live")
        assertEquals("rtsp://example.test/live",typed.full)
        assertTrue(runCatching{validateUrl(typed.full,true)}.isFailure)
        assertTrue(runCatching{validateUrl(empty.full,true)}.isFailure)
    }
    @Test fun httpMovesTheGuideOfTheSameServerAlongAndNothingElse(){
        val next=source("https://example.test:8080/x","https://EXAMPLE.test/guide").overHttp()!!
        assertEquals("http://example.test:8080/x",next.url);assertEquals("http://EXAMPLE.test/guide",next.epg);assertTrue(next.allowHttp)
        assertEquals("s",next.id)
        assertEquals("https://guide.test/a",source("https://example.test","https://guide.test/a").overHttp()!!.epg)
        assertEquals("",source("https://example.test").overHttp()!!.epg)
        assertNull(source("http://example.test").overHttp())
    }
    @Test fun httpIsOfferedOnlyWhenHttpsFailedAndNothingCanBeLost(){
        val s=source("https://example.test")
        val failed=listOf(syncError("TV",javax.net.ssl.SSLException("x")))
        assertTrue(mayTryHttp(s,failed,false))
        assertFalse(mayTryHttp(s,emptyList(),false))
        assertFalse(mayTryHttp(s,failed,true))
        assertFalse(mayTryHttp(s.copy(enabled=false),failed,false))
        assertFalse(mayTryHttp(s.copy(url="http://example.test"),failed,false))
        assertFalse(mayTryHttp(s,listOf(syncError("TV",java.net.UnknownHostException("x"))),false))
    }
}
