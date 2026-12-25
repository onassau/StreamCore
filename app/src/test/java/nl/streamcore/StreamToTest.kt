package nl.streamcore

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

class StreamToTest{
    private val movie=Media("m","s","Film",MediaKind.MOVIE,"https://example.test/movie/user/pass/1.mkv")
    private val live=Media("t","s","Zender",MediaKind.TV,"https://example.test/live/user/pass/7.ts")

    @Test fun onlyHomeAddressesAreAccepted(){
        for(ok in listOf("10.0.0.4","192.168.1.20","172.16.0.1","172.31.255.1"))assertTrue(ok,privateIpv4(ok))
        for(no in listOf("8.8.8.8","172.32.0.1","192.169.1.1","192.168.1","192.168.1.256","tv.local","","127.0.0.1"))assertFalse(no,privateIpv4(no))
    }
    @Test fun discoveryOnlyTrustsTheAnsweringDevice(){
        val host="192.168.1.20"
        val raw="HTTP/1.1 200 OK\r\nLocation: http://$host:1234/x.xml\r\nST: ${StreamToDiscovery.TARGET}\r\nUSN: uuid:abc::${StreamToDiscovery.TARGET}\r\n\r\n"
        assertEquals(StreamToDiscovery.Answer("uuid:abc","http://$host:1234/x.xml"),StreamToDiscovery.answer(raw,"192.168.1.20"))
        assertNull(StreamToDiscovery.answer(raw,"192.168.1.21")!!.location)
        assertNull(StreamToDiscovery.answer(raw,"8.8.8.8"))
        assertNull(StreamToDiscovery.answer(raw.replace(StreamToDiscovery.TARGET,"upnp:rootdevice"),"192.168.1.20"))
        assertEquals("TV & kamer",StreamToDiscovery.name("<device><friendlyName>TV &amp; kamer</friendlyName></device>"))
    }
    @Test fun webOsAnswersWithoutTheServiceNameStillCount(){
        val raw="HTTP/1.1 200 OK\r\nST: upnp:rootdevice\r\nSERVER: WebOS/4.0.0 UPnP/1.0\r\nUSN: uuid:other::upnp:rootdevice\r\n\r\n"
        assertEquals(StreamToDiscovery.Answer("ip:192.168.1.20",null,false),StreamToDiscovery.answer(raw,"192.168.1.20"))
        assertNull(StreamToDiscovery.answer(raw.replace("WebOS","Linux"),"192.168.1.20"))
    }
    @Test fun neighboursStayInTheOwnBlock(){
        val all=StreamToDiscovery.neighbours("192.168.1.20",24)
        assertEquals(253,all.size);assertEquals("192.168.1.1",all.first());assertEquals("192.168.1.254",all.last());assertFalse("192.168.1.20" in all)
        assertEquals(253,StreamToDiscovery.neighbours("10.4.7.9",8).size);assertTrue(StreamToDiscovery.neighbours("10.4.7.9",8).all{it.startsWith("10.4.7.")})
        assertEquals(listOf("192.168.1.21"),StreamToDiscovery.neighbours("192.168.1.22",30))
    }
    @Test fun aTvWithoutItsOwnMarkIsNotListedTwice(){
        val old=StreamToDevice("uuid:a","TV","192.168.1.20","k",lastUsed=5)
        assertEquals(listOf("uuid:a"),mergeDevices(listOf(old),listOf(StreamToDevice("ip:192.168.1.20","LG TV","192.168.1.20"))).map{it.id})
    }
    @Test fun aNewAddressKeepsTheRememberedTv(){
        val old=StreamToDevice("uuid:a","TV","192.168.1.20","sleutel",lastUsed=5,streamCore=true)
        val merged=mergeDevices(listOf(old,StreamToDevice("ip:192.168.1.30","TV 30","192.168.1.30","k2",lastUsed=9)),
            listOf(StreamToDevice("uuid:a","Woonkamer","192.168.1.44"),StreamToDevice("uuid:b","Slaapkamer","192.168.1.30"),StreamToDevice("uuid:c","Zolder","192.168.1.50")))
        assertEquals(listOf("uuid:b","uuid:a","uuid:c"),merged.map{it.id})
        assertEquals(old.copy(name="Woonkamer",host="192.168.1.44"),merged[1])
        assertEquals("k2",merged[0].key)
        assertEquals(old,StreamToDevice.from(JSONObject(old.json().toString())))
        assertFalse(old.toString().contains("sleutel"))
    }
    @Test fun liveTsPrefersHlsOnlyWhenTheAccountOffersIt(){
        assertEquals(listOf("https://example.test/live/user/pass/7.m3u8",live.url),receiverUrls(live,listOf("ts","m3u8")))
        assertEquals(listOf(live.url),receiverUrls(live,listOf("ts")))
        assertEquals(listOf(movie.url),receiverUrls(movie,emptyList()))
    }
    @Test fun subtitlesFromSrtAndWebVtt(){
        val srt="\uFEFF1\r\n00:00:01,500 --> 00:00:03,000\r\n<i>Hallo</i>\r\n{\\an8}wereld\r\n\r\n2\r\n00:01:00,000 --> 00:01:02,250\r\nTwee\r\n"
        assertEquals(listOf(SubtitleCue(1500,3000,"Hallo\nwereld"),SubtitleCue(60000,62250,"Twee")),SubtitleFile.parse(SubtitleFile.text(srt.toByteArray())))
        assertEquals(listOf(SubtitleCue(1500,3000,"a & b")),SubtitleFile.parse("WEBVTT\n\nx\n00:01.500 --> 00:03.000 line:90%\na &amp; b\n"))
        assertEquals("één",SubtitleFile.text("één".toByteArray(charset("windows-1252"))))
        assertEquals(emptyList<SubtitleCue>(),SubtitleFile.parse("geen ondertitels"))
    }
    @Test fun receiverStateIsBoundedAndUnknownMessagesAreIgnored(){
        val s=(ReceiverWire.decode("""{"e":"state","id":2,"s":"playing","t":70,"d":60.5,"a":[{"l":"nl","n":"","on":true}],"x":[],"c":0}""") as ReceiverMessage.State).value
        assertEquals(60_500L,s.position);assertEquals(listOf(StreamToTrack("nl","",true)),s.audio)
        assertEquals(0L,(ReceiverWire.decode("""{"e":"state","id":2,"s":"playing","t":5,"d":-1}""") as ReceiverMessage.State).value.duration)
        for(bad in listOf("","{}","""{"e":"state","id":1,"s":"other"}""","[1]"))assertNull(ReceiverWire.decode(bad))
        assertFalse(StreamToItem(movie,"Film",listOf(movie.url),0,ProfileContext.LOCAL).toString().contains("example"))
    }

    private class Client:WebSocketListener(){
        val messages=LinkedBlockingQueue<String>();val opened=LinkedBlockingQueue<Boolean>()
        override fun onOpen(webSocket:WebSocket,response:Response){opened+=true}
        override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?){opened+=false}
        override fun onMessage(webSocket:WebSocket,text:String){messages+=text}
    }
    @Test fun pageAndSocketNeedTheRandomPath(){
        val got=LinkedBlockingQueue<String>();val http=OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY).build()
        StreamToServer(InetAddress.getLoopbackAddress(),"pagina".toByteArray()){got+=it}.use{server->
            server.start()
            fun get(url:String)=http.newCall(Request.Builder().url(url).build()).execute().use{it.code to it.body!!.string()}
            assertEquals(200 to "pagina",get(server.url))
            val root=server.url.dropLast(1).substringBeforeLast('/')
            for(wrong in listOf("$root/","$root/${"0".repeat(32)}/","${server.url}other"))assertEquals(404,get(wrong).first)
            val stranger=Client();http.newWebSocket(Request.Builder().url("$root/ws").build(),stranger)
            assertEquals(false,stranger.opened.poll(5,TimeUnit.SECONDS))
            assertFalse(server.send("niemand"))
            val page=Client();val socket=http.newWebSocket(Request.Builder().url(server.url+"ws").build(),page)
            assertEquals(true,page.opened.poll(5,TimeUnit.SECONDS))
            socket.send("hallo");assertEquals("hallo",got.poll(5,TimeUnit.SECONDS))
            val long="ë".repeat(100_000)
            assertTrue(server.send(long));assertEquals(long,page.messages.poll(5,TimeUnit.SECONDS))
            assertTrue(server.send("x".repeat(300)));assertEquals(300,page.messages.poll(5,TimeUnit.SECONDS)!!.length)
        }
    }

    /** Behaves like the TV: asks once, returns a key, and opens an address. */
    private class Tv(val allow:Boolean=true):WebSocketListener(){
        val requests=LinkedBlockingQueue<JSONObject>()
        override fun onClosing(webSocket:WebSocket,code:Int,reason:String){webSocket.close(1000,null)}
        override fun onMessage(webSocket:WebSocket,text:String){
            val j=JSONObject(text);requests+=j;val id=j.getString("id")
            fun answer(type:String,payload:JSONObject)=webSocket.send(JSONObject().put("type",type).put("id",id).put("payload",payload).toString())
            if(j.getString("type")=="hello"){webSocket.send("""{"type":"hello","id":"hello","payload":{"deviceOS":"webOS","deviceUUID":"0123-4567-89"}}""");return}
            if(j.getString("type")=="register"){
                if(j.getJSONObject("payload").optString("client-key")!="sleutel"){
                    answer("response",JSONObject().put("pairingType","PROMPT"))
                    if(!allow){webSocket.send("""{"type":"error","id":"register","error":"403 User denied access"}""");return}
                }
                answer("registered",JSONObject().put("client-key","sleutel"))
            }else answer("response",when(j.getString("uri")){"ssap://audio/getVolume"->JSONObject("""{"volume":12,"muted":true}""");else->JSONObject("""{"id":"browser","sessionId":"q"}""")})
        }
    }
    private fun server(vararg tv:Tv,tls:HeldCertificate?=null)=MockWebServer().apply{
        tls?.let{useHttps(HandshakeCertificates.Builder().heldCertificate(it).build().sslSocketFactory(),false)}
        tv.forEach{enqueue(MockResponse().withWebSocketUpgrade(it))};start(InetAddress.getByName("127.0.0.1"),0)
    }
    private fun certificate()=HeldCertificate.Builder().commonName("tv").build()
    private val device=StreamToDevice("uuid:a","TV","127.0.0.1")

    @Test fun olderTvUsesThePlainPortAndAsksOnce()=runBlocking{
        val first=Tv();val second=Tv();val tv=server(first,second);var asked=0
        val closed=java.net.ServerSocket(0).use{it.localPort}
        val control=TvControl.connect(SocketFactory.getDefault(),device,closed,tv.port){asked++}
        assertEquals("sleutel",control.device.key);assertEquals(false,control.device.secure);assertEquals(1,asked)
        control.open("http://phone.test/x/");assertEquals(12 to true,control.volume());control.closeBrowser();control.close()
        first.requests.poll()
        assertEquals("http://phone.test/x/",first.requests.poll()!!.getJSONObject("payload").getString("target"));first.requests.poll()
        assertEquals("browser",first.requests.poll()!!.getJSONObject("payload").getString("id"))
        TvControl.connect(SocketFactory.getDefault(),control.device,closed,tv.port){asked++}.close()
        assertEquals(1,asked);tv.shutdown()
    }
    @Test fun aGreetingFindsTheTvWithoutPermission()=runBlocking{
        val tls=server(Tv(),tls=certificate());assertEquals("uuid:0123-4567-89",greetTv(SocketFactory.getDefault(),"127.0.0.1",tls.port,true));tls.shutdown()
        val plain=server(Tv());assertEquals("uuid:0123-4567-89",greetTv(SocketFactory.getDefault(),"127.0.0.1",plain.port,false));plain.shutdown()
        val other=MockWebServer().apply{enqueue(MockResponse().setBody("iets anders"));start(InetAddress.getByName("127.0.0.1"),0)}
        assertNull(greetTv(SocketFactory.getDefault(),"127.0.0.1",other.port,false));other.shutdown()
    }
    @Test fun refusalOnTheTvIsReported()=runBlocking{
        val tv=server(Tv(false))
        try{TvControl.connect(SocketFactory.getDefault(),device.copy(secure=false),1,tv.port){};fail()}catch(_:TvRefused){}
        tv.shutdown()
    }
    @Test fun ownCertificateIsRememberedAndAnotherOneRefused()=runBlocking{
        val own=certificate();val tv=server(Tv(),tls=own)
        val known=TvControl.connect(SocketFactory.getDefault(),device,tv.port,1){}.let{it.close();it.device}
        assertEquals(true,known.secure);assertEquals(64,known.certificate.length);tv.shutdown()
        val other=Tv();val stranger=server(other,other,tls=certificate())
        try{TvControl.connect(SocketFactory.getDefault(),known,stranger.port,1){};fail()}catch(_:TvChanged){}
        assertTrue("the key never leaves",other.requests.isEmpty());stranger.shutdown()
    }
}
