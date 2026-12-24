package nl.streamcore

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Synthetic local servers: an account host that hands a stream over to another host. */
class PlaybackHttpTest{
    private val secure=MockWebServer()
    private val plain=MockWebServer()
    private val held=HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    private val certificates=HandshakeCertificates.Builder().heldCertificate(held).addTrustedCertificate(held.certificate).build()
    @Before fun start(){
        secure.useHttps(certificates.sslSocketFactory(),false)
        secure.start();plain.start()
    }
    @After fun stop(){secure.shutdown();plain.shutdown()}
    private fun client(allowHttp:Boolean)=playbackHttpClient(allowHttp){trust()}
    private fun OkHttpClient.Builder.trust()=sslSocketFactory(certificates.sslSocketFactory(),certificates.trustManager)
    private fun get(client:OkHttpClient,server:MockWebServer)=client.newCall(Request.Builder().url(server.url("/movie/1.mkv")).build()).execute()
    private fun redirect(to:MockWebServer)=MockResponse().setResponseCode(302).setHeader("Location",to.url("/edge/1.mkv"))

    @Test fun followsHandoverToHttpOnlyWithPermission(){
        secure.enqueue(redirect(plain));plain.enqueue(MockResponse().setBody("video"))
        get(client(true),secure).use{assertEquals(200,it.code);assertEquals("video",it.body!!.string())}
        assertEquals(1,plain.requestCount)
        secure.enqueue(redirect(plain))
        assertTrue(runCatching{get(client(false),secure).close()}.exceptionOrNull() is StreamPolicyException)
        assertEquals("No request over HTTP without permission",1,plain.requestCount)
    }
    @Test fun followsUpgradeToHttps(){
        plain.enqueue(redirect(secure));secure.enqueue(MockResponse().setBody("video"))
        get(client(true),plain).use{assertEquals(200,it.code)}
    }
    @Test fun directHttpNeedsPermission(){
        assertTrue(runCatching{get(client(false),plain).close()}.exceptionOrNull() is StreamPolicyException)
        assertEquals(0,plain.requestCount)
    }
    @Test fun failureNamesTheServerStatusAndNoAddress(){
        assertEquals("Foutcode 2004 · HTTP 403.",playbackFailureCode(2004,403))
        assertEquals("Foutcode 2001.",playbackFailureCode(2001,null))
        assertNull(playbackFailureHint(null,false))
        assertTrue(playbackFailureHint(null,true)!!.contains("Sta HTTP toe"))
        assertTrue(playbackFailureHint(404,false)!!.contains("Synchroniseer"))
        assertTrue(playbackFailureHint(503,false)!!.contains("storing"))
        assertTrue(playbackFailureHint(456,false)!!.contains("VPN"))
        for(status in listOf(302,400,401,403,404,410,429,456,458,500,503))assertFalse(playbackFailureHint(status,false)!!.contains("://"))
    }
}
