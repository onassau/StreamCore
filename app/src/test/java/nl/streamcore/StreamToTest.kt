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

    @Test fun aScreenThatNoLongerPlaysKeepsNothingAwake(){
        val minute=60_000L
        assertEquals(TvCalm.BUSY,tvCalm(ReceiverPhase.PLAYING,true,0))
        assertEquals("The next episode may still follow",TvCalm.BUSY,tvCalm(ReceiverPhase.ENDED,true,minute))
        assertEquals("The film is over",TvCalm.RESTING,tvCalm(ReceiverPhase.ENDED,true,2*minute));assertEquals(TvCalm.OVER,tvCalm(ReceiverPhase.ENDED,true,30*minute))
        assertEquals("A break",TvCalm.BUSY,tvCalm(ReceiverPhase.PAUSED,true,9*minute));assertEquals(TvCalm.RESTING,tvCalm(ReceiverPhase.PAUSED,true,10*minute))
        assertEquals("A long break can still go on",TvCalm.RESTING,tvCalm(ReceiverPhase.PAUSED,true,170*minute));assertEquals(TvCalm.OVER,tvCalm(ReceiverPhase.PAUSED,true,180*minute))
        assertEquals("The TV was switched off",TvCalm.RESTING,tvCalm(ReceiverPhase.PLAYING,false,10*minute));assertEquals(TvCalm.OVER,tvCalm(ReceiverPhase.PLAYING,false,30*minute))
    }
    @Test fun aDarkPhoneAsksTheScreenLessOften(){
        assertEquals("Somebody looks at the remote",1_000L,tvPause(true,true,null))
        assertEquals(5_000L,tvPause(false,false,60*60_000L));assertEquals("Live has no end",5_000L,tvPause(false,false,null))
        assertEquals("The next episode starts on time",1_000L,tvPause(false,false,10_000L))
        assertEquals(15_000L,tvPause(false,true,10_000L))
    }
    @Test fun aStoredTitleOnTheChargerIsTheMomentToCatchUp(){
        val tv=StreamToDevice("d","TV","192.168.1.20")
        fun session(kept:Boolean)=StreamToSession(tv,StreamToItem(movie,"Film",listOf(movie.url),0,ProfileContext.LOCAL,kept=if(kept)KeptTitle("mkv"){null} else null),StreamToStage.ACTIVE,online=true,route=StreamToRoute.DLNA)
        assertTrue(catchUpMoment(session(true),true))
        assertFalse("On the battery",catchUpMoment(session(true),false))
        assertFalse("From the provider",catchUpMoment(session(false),true))
        assertFalse("The film is over",catchUpMoment(session(true).copy(resting=true),true))
        assertFalse("Not playing yet",catchUpMoment(session(true).copy(stage=StreamToStage.OPENING),true))
        assertFalse(catchUpMoment(null,true))
        assertTrue("This device sends the film",session(true).serving);assertFalse("The TV fetches it itself",session(false).serving)
        assertTrue(session(false).copy(route=StreamToRoute.DLNA_TS).serving)
    }
    @Test fun onlyHomeAddressesAreAccepted(){
        for(ok in listOf("10.0.0.4","192.168.1.20","172.16.0.1","172.31.255.1"))assertTrue(ok,privateIpv4(ok))
        for(no in listOf("8.8.8.8","172.32.0.1","192.169.1.1","192.168.1","192.168.1.256","tv.local","","127.0.0.1"))assertFalse(no,privateIpv4(no))
    }
    @Test fun discoveryOnlyTrustsTheAnsweringDevice(){
        val host="192.168.1.20"
        val raw="HTTP/1.1 200 OK\r\nLocation: http://$host:1234/x.xml\r\nST: ${StreamToDiscovery.RENDERER}\r\nUSN: uuid:abc::${StreamToDiscovery.RENDERER}\r\n\r\n"
        assertEquals(StreamToDiscovery.Answer(StreamToDiscovery.RENDERER,"uuid:abc","http://$host:1234/x.xml"),StreamToDiscovery.answer(raw,"192.168.1.20"))
        assertNull(StreamToDiscovery.answer(raw,"192.168.1.21")!!.location)
        assertNull(StreamToDiscovery.answer(raw,"8.8.8.8"))
        assertNull(StreamToDiscovery.answer(raw.replace(StreamToDiscovery.RENDERER,"upnp:rootdevice"),"192.168.1.20"))
        assertEquals(StreamToDiscovery.WEBOS,StreamToDiscovery.answer(raw.replace(StreamToDiscovery.RENDERER,StreamToDiscovery.WEBOS),"192.168.1.20")!!.target)
    }
    @Test fun routesPutTheStandardFirstAndRememberWhatWorked(){
        val d=StreamToDevice("uuid:a","TV","192.168.1.20",dlna="x",webOs=true)
        assertEquals(listOf(StreamToRoute.DLNA,StreamToRoute.DLNA_RELAY,StreamToRoute.PAGE),d.routes())
        assertEquals(StreamToRoute.DLNA_RELAY,d.copy(worked=StreamToRoute.DLNA_RELAY).routes().first())
        assertEquals(StreamToRoute.DLNA,d.copy(worked=StreamToRoute.FCAST).routes().first())
    }
    @Test fun oneDnsAnswerGivesNameAndPort(){
        fun name(vararg p:String)=p.fold(ByteArray(0)){a,x->a+x.length.toByte()+x.toByteArray()}+0
        val question=MulticastDns.question(MulticastDns.FCAST);val type=byteArrayOf(0xC0.toByte(),12)
        fun record(owner:ByteArray,kind:Int,data:ByteArray)=owner+byteArrayOf(0,kind.toByte(),0,1,0,0,0,9,0,data.size.toByte())+data
        val instance=byteArrayOf(3)+"abc".toByteArray()+type
        val text=("fn=Keuken".let{byteArrayOf(it.length.toByte())+it.toByteArray()})+("id=0a1b".let{byteArrayOf(it.length.toByte())+it.toByteArray()})
        val packet=question.copyOf().also{it[2]=0x84.toByte();it[7]=3}+record(type,12,instance)+record(instance,33,byteArrayOf(0,0,0,0,0x1F,0x49)+name("host","local"))+record(instance,16,text)
        assertEquals(listOf(MulticastDns.Service("abc",8009)),MulticastDns.answers(packet))
        for(cut in listOf(5,20,packet.size-3))assertTrue(runCatching{MulticastDns.answers(packet.copyOf(cut))}.isFailure)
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
        assertEquals(listOf(SubtitleCue(0,1000,"a"),SubtitleCue(3000,4000,"b & c")),SubtitleFile.parse(SubtitleFile.srt(SubtitleFile.shifted(listOf(SubtitleCue(0,1000,"weg"),SubtitleCue(1500,3000,"a"),SubtitleCue(5000,6000,"b & c")),-2000))))
        assertEquals(listOf(SubtitleCue(3_600_000,3_600_500,"x\ny")),SubtitleFile.parse(SubtitleFile.srt(listOf(SubtitleCue(3_600_000,3_600_500,"x\ny")))))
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
        StreamToServer(InetAddress.getLoopbackAddress(),"pagina".toByteArray()).apply{received={got+=it}}.use{server->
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

    private val lo=InetAddress.getByName("127.0.0.1")
    private fun fetch(url:String,vararg h:Pair<String,String>,method:String="GET")=OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY).build().newCall(Request.Builder().url(url).method(method,null).apply{h.forEach{header(it.first,it.second)}}.build()).execute().use{Triple(it.code,it.headers,it.body!!.string())}

    @Test fun passingOnKeepsRangesAndHidesTheProvider(){
        val provider=MockWebServer().apply{
            dispatcher=object:okhttp3.mockwebserver.Dispatcher(){override fun dispatch(request:okhttp3.mockwebserver.RecordedRequest)=when(request.path){
                "/f.mkv"->if(request.getHeader("Range")!=null)MockResponse().setResponseCode(206).setHeader("Content-Range","bytes 2-4/10").setBody("cde") else MockResponse().setBody("abcdefghij")
                "/list.m3u8"->MockResponse().setBody("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"k.key\"\n#EXTINF:4,\nsub/1.ts?x=1\n")
                "/sub/1.ts?x=1"->MockResponse().setBody("segment");"/k.key"->MockResponse().setBody("k");else->MockResponse().setResponseCode(403)}}
            start(lo,0)}
        StreamToServer(lo).use{server->
            server.start();val base=provider.url("/").toString()
            val file=server.relay(base+"f.mkv","video/x-matroska",true,false)
            assertFalse(file.contains(provider.port.toString()))
            val part=fetch(file,"Range" to "bytes=2-4");assertEquals(206,part.first);assertEquals("cde",part.third);assertEquals("bytes 2-4/10",part.second["Content-Range"]);assertEquals("video/x-matroska",part.second["Content-Type"])
            assertEquals("10",fetch(file,method="HEAD").second["Content-Length"])
            assertEquals(PROVIDER_USER_AGENT,provider.takeRequest().getHeader("User-Agent"))
            val list=fetch(server.relay(base+"list.m3u8",HLS_TYPE,true,false)).third
            assertFalse(list,list.contains("sub/1.ts") || list.contains(provider.port.toString()))
            assertEquals("segment",fetch(list.lines().last{it.startsWith("http")}).third)
            assertEquals("k",fetch(Regex("URI=\"([^\"]+)").find(list)!!.groupValues[1]).third)
            assertEquals(403,fetch(server.relay(base+"other","video/mp4",true,false)).first)
            assertEquals(502,fetch(server.relay(base+"f.mkv?2","video/mp4",false,false)).first)
            server.clear();assertEquals(404,fetch(file).first)
        }
        provider.shutdown()
    }

    /** A title of this device, in memory, that tells what happened to it. */
    private class Shelf(val bytes:ByteArray):KeptFile{
        @Volatile var closed=0;@Volatile var opened=0
        override val size get()=bytes.size.toLong()
        override fun read(at:Long,into:ByteArray,length:Int):Int{val n=minOf(length,bytes.size-at.toInt());bytes.copyInto(into,0,at.toInt(),at.toInt()+n);return n}
        override fun close(){closed++}
        fun title(extension:String="mkv")=KeptTitle(extension){opened++;this}
    }
    @Test fun aScreenAsksAnyPart(){
        assertNull(byteRange(null,10));assertNull(byteRange("bytes=0-1,4-5",10));assertNull(byteRange("bytes=5-2",10));assertNull(byteRange("items=0-1",10))
        assertEquals(2L..4L,byteRange("bytes=2-4",10));assertEquals(2L..9L,byteRange("bytes=2-",10));assertEquals(2L..9L,byteRange("bytes=2-9999",10))
        assertEquals(7L..9L,byteRange("bytes=-3",10));assertEquals(0L..9L,byteRange("bytes=-30",10))
        for(outside in listOf("bytes=10-","bytes=-0","bytes=9999999999999999999-"))assertTrue(outside,byteRange(outside,10)!!.isEmpty())
    }
    @Test fun aKeptTitleIsServedInPartsAndClosedOnce()=runBlocking{
        val shelf=Shelf(ByteArray(700_000){(it%251).toByte()})
        StreamToServer(lo).use{server->
            server.start();val url=server.keep(shelf.title())!!.url
            assertTrue(url,url.endsWith(".mkv"))
            val http=OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY).build()
            fun get(range:String?)=http.newCall(Request.Builder().url(url).apply{range?.let{header("Range",it)}}.build()).execute().use{Triple(it.code,it.headers,it.body!!.bytes())}
            get(null).let{(code,h,b)->assertEquals(200,code);assertArrayEquals(shelf.bytes,b);assertEquals("bytes",h["Accept-Ranges"]);assertEquals("video/x-matroska",h["Content-Type"])}
            get("bytes=300000-").let{(code,h,b)->assertEquals(206,code);assertArrayEquals(shelf.bytes.copyOfRange(300_000,700_000),b);assertEquals("bytes 300000-699999/700000",h["Content-Range"])}
            assertEquals(416,get("bytes=700000-").first)
            assertEquals("700000",fetch(url,method="HEAD").second["Content-Length"])
            assertEquals(404,fetch(url.replace("1.mkv","2.mkv")).first)
            assertEquals(0,shelf.closed);server.clear();assertEquals(404,fetch(url).first)
        }
        assertEquals("Closed exactly once",1,shelf.closed)
    }
    @Test fun aScreenThatStillReadsDoesNotKeepTheTitleOpen()=runBlocking{
        val shelf=Shelf(ByteArray(40_000_000))
        StreamToServer(lo).use{server->
            server.start();val url=java.net.URI(server.keep(shelf.title())!!.url)
            java.net.Socket(lo,url.port).use{s->
                s.getOutputStream().write("GET ${url.path} HTTP/1.1\r\n\r\n".toByteArray());assertTrue(s.getInputStream().read()>0)
                server.clear()
                val end=System.nanoTime()+5_000_000_000L;while(shelf.closed==0 && System.nanoTime()<end)Thread.sleep(20)
                assertEquals(1,shelf.closed)
            }
            assertNull("Nothing to open",server.keep(KeptTitle("mkv"){null}))
        }
        val late=Shelf(ByteArray(10));val gone=StreamToServer(lo).apply{close()}
        assertNull(gone.keep(late.title()));assertEquals("A closed session leaves nothing open",1,late.closed)
    }
    @Test fun aKeptTitleNeverSendsTheAddressOfAProvider()=runBlocking{
        val r=Renderer();val tv=renderer(r);val shelf=Shelf(ByteArray(100))
        val d=DlnaDescription.fetch(javax.net.SocketFactory.getDefault(),tv.url("/d.xml").toString())!!
        StreamToServer(lo).use{server->
            server.start();val item=StreamToItem(movie,"Film",listOf(movie.url),0,ProfileContext.LOCAL,kept=shelf.title())
            val link=DlnaLink(javax.net.SocketFactory.getDefault(),d,server,false);link.load(item,0,emptyList())
            val sent=r.values("SetAVTransportURI","CurrentURI").single()!!
            assertTrue(sent,sent.startsWith(server.url));assertEquals(100,fetch(sent).third.length)
            assertFalse(r.calls.any{movie.url in it.second.textContent})
            link.load(item.from(5_000),5_000,emptyList());assertEquals("Each start opens it again",2,shelf.opened);assertEquals(1,shelf.closed)
            try{link.load(StreamToItem(movie,"Film",listOf(movie.url),0,ProfileContext.LOCAL,kept=KeptTitle("mkv"){null}),0,emptyList());fail()}catch(_:KeptTitleGone){}
            link.close()
        }
        assertEquals(2,shelf.closed);tv.shutdown()
        val device=StreamToDevice("id","TV","192.168.1.5",dlna="/d.xml",webOs=true,worked=StreamToRoute.DLNA)
        assertEquals(listOf(StreamToRoute.DLNA_RELAY,StreamToRoute.PAGE),device.routes(true))
        assertEquals(listOf(StreamToRoute.PAGE,StreamToRoute.DLNA_RELAY),device.copy(worked=StreamToRoute.PAGE).routes(true))
    }

    private fun bytes(vararg b:Int)=ByteArray(b.size){b[it].toByte()}
    private val matroska=bytes(0x1A,0x45,0xDF,0xA3,0x8B,0x42,0x82,0x88)+"matroska".toByteArray()
    @Test fun theFileItselfTellsWhatItIs(){
        fun packets(size:Int,from:Int)=ByteArray(size*4).also{for(i in 0..3)it[from+i*size]=0x47}
        assertEquals("mkv",fileExtension(matroska));assertEquals("webm",fileExtension(bytes(0x1A,0x45,0xDF,0xA3,0x87,0x42,0x82,0x84)+"webm".toByteArray()))
        assertEquals("mp4",fileExtension(ByteArray(4)+"ftypisom".toByteArray()));assertEquals("mov",fileExtension(ByteArray(4)+"ftypqt  ".toByteArray()))
        assertEquals("mp4",fileExtension(ByteArray(4)+"mdat".toByteArray()));assertEquals("avi",fileExtension("RIFF1234AVI LIST".toByteArray()))
        assertEquals("ts",fileExtension(packets(188,0)));assertEquals("ts",fileExtension(packets(192,4)));assertEquals("mpg",fileExtension(bytes(0,0,1,0xBA)))
        for(other in listOf(ByteArray(0),ByteArray(4096),"<html>".toByteArray(),bytes(0x47)))assertNull(fileExtension(other))
    }
    @Test fun aScreenHearsItsOwnNameForAFile(){
        val sink="http-get:*:video/mp4:*,http-get:*:video/x-mkv:DLNA.ORG_OP=01"
        assertEquals("video/x-mkv",typeFor("video/x-matroska",sink));assertEquals("video/mp4",typeFor("video/mp4",sink))
        assertEquals("Not on the list: the usual name","video/x-msvideo",typeFor("video/x-msvideo",sink))
        for(silent in listOf(null,"","*"))assertEquals("video/x-matroska",typeFor("video/x-matroska",silent))
    }
    @Test fun aWrongNameOfTheProviderDoesNotReachTheTv()=runBlocking{
        val r=Renderer(sink="http-get:*:video/x-mkv:*");val tv=renderer(r);val sockets=SocketFactory.getDefault()
        val shelf=Shelf(matroska+ByteArray(10_000))
        StreamToServer(lo).use{server->
            server.start();val link=DlnaLink(sockets,DlnaDescription.fetch(sockets,tv.url("/d.xml").toString())!!,server,true)
            link.load(StreamToItem(movie,"Film",listOf(movie.url),0,ProfileContext.LOCAL,kept=shelf.title("mp4")),0,emptyList())
            val url=r.values("SetAVTransportURI","CurrentURI").single()!!;val told=r.values("SetAVTransportURI","CurrentURIMetaData").single()!!
            assertTrue(url,url.endsWith(".mkv"));assertTrue(told,told.contains("http-get:*:video/x-mkv:") && told.contains("size=\"${shelf.size}\""))
            assertEquals("Looking inside is not fetching",0L,server.fetched)
            val answer=fetch(url);assertEquals("video/x-mkv",answer.second["Content-Type"]);assertEquals(shelf.size,server.fetched)
            assertTrue("Said the same way twice",told.contains(answer.second["contentFeatures.dlna.org"]!!))
            link.close()
        }
        tv.shutdown()
    }
    @Test fun aScreenWithoutMkvIsRemembered(){
        val d=StreamToDevice("id","TV","192.168.1.5",dlna="/d.xml",webOs=true)
        assertEquals(listOf(StreamToRoute.DLNA,StreamToRoute.DLNA_RELAY,StreamToRoute.DLNA_TS,StreamToRoute.PAGE),d.routes(false,true))
        assertEquals("Not asked again",listOf(StreamToRoute.DLNA_TS,StreamToRoute.PAGE),d.copy(mkv=false).routes(true,true))
        assertEquals("Other files stay as they are",listOf(StreamToRoute.DLNA_RELAY,StreamToRoute.PAGE),d.copy(mkv=false).routes(true))
        for(known in listOf(null,true,false))assertEquals(known,StreamToDevice.from(d.copy(mkv=known).json()).mkv)
        assertNull("Saved by an older version",StreamToDevice.from(d.json().apply{remove("mkv")}).mkv)
        assertEquals(false,takesMatroska("http-get:*:video/mp4:*"));assertEquals(true,takesMatroska("http-get:*:video/x-mkv:*"));assertEquals(true,takesMatroska("http-get:*:*:*"));assertNull(takesMatroska("http-get:*:audio/mpeg:*"));assertNull(takesMatroska(null))
    }
    @Test fun aScreenThatGivesUpIsNoticedAtOnce()=runBlocking{
        val r=Renderer();val tv=renderer(r);val sockets=SocketFactory.getDefault()
        StreamToServer(lo).use{server->
            val link=DlnaLink(sockets,DlnaDescription.fetch(sockets,tv.url("/d.xml").toString())!!,server,false);link.load(item(0),0,emptyList())
            r.state="STOPPED";repeat(5){assertEquals("Not started yet",ReceiverPhase.LOADING,link.poll()!!.phase)}
            r.state="TRANSITIONING";assertEquals(ReceiverPhase.LOADING,link.poll()!!.phase)
            r.state="STOPPED";assertEquals(listOf(ReceiverPhase.LOADING,ReceiverPhase.LOADING,ReceiverPhase.ERROR),List(3){link.poll()!!.phase})
            link.load(item(0),0,emptyList());r.state="STOPPED";assertEquals("A new start is a new chance",ReceiverPhase.LOADING,link.poll()!!.phase)
            link.close()
        }
        tv.shutdown()
    }
    @Test fun aRefusalTellsWhatCanBeDone(){
        val dts=KeptContent("mkv","H.265",2160,listOf("DTS"),6_800_000_000)
        assertTrue(refusedText(dts,0).contains("niets van dit bestand opgehaald"))
        refusedText(dts,14_000_000).let{assertTrue(it,it.contains("Er zit DTS in") && it.contains("MKV · H.265 · 2160p · DTS · 6,8 GB") && it.contains("14 MB"))}
        assertNull("One common track is enough",dts.copy(audio=listOf("TrueHD","Dolby Digital")).rare);assertEquals("AV1",dts.copy(video="AV1",audio=listOf("AAC")).rare)
        assertTrue(refusedText(null,300_000).contains("300 kB"));assertFalse(refusedText(null,5_000_000).contains("Bestand:"))
    }

    /** A DLNA player with the habits that were reported for TVs: it accepts a jump only while playing. */
    private class Renderer(val refuse:Boolean=false,val sink:String?=null):okhttp3.mockwebserver.Dispatcher(){
        val calls=java.util.Collections.synchronizedList(ArrayList<Pair<String,org.w3c.dom.Element>>());@Volatile var state="STOPPED";@Volatile var at="0:00:00"
        fun values(action:String,name:String)=calls.filter{it.first==action}.map{DlnaXml.text(it.second,name)}
        override fun dispatch(request:okhttp3.mockwebserver.RecordedRequest):MockResponse{
            if(request.path=="/d.xml")return MockResponse().setBody("""<?xml version="1.0"?><root xmlns="urn:schemas-upnp-org:device-1-0"><device><friendlyName>TV &amp; kamer</friendlyName><UDN>uuid:tv</UDN><serviceList><service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType><controlURL>/av</controlURL></service><service><serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType><controlURL>rc</controlURL></service><service><serviceType>urn:schemas-upnp-org:service:ConnectionManager:1</serviceType><controlURL>cm</controlURL></service></serviceList></device></root>""")
            val action=request.getHeader("SOAPACTION")!!.trim('"').substringAfter('#');calls+=action to DlnaXml.parse(request.body.readUtf8())
            fun fault(code:Int)=MockResponse().setResponseCode(500).setBody("<e><errorCode>$code</errorCode></e>")
            val answer=when(action){
                "SetAVTransportURI"->if(refuse)return fault(716) else ""
                "Play"->{state="PLAYING";""};"Pause"->{state="PAUSED_PLAYBACK";""};"Stop"->{state="STOPPED";""}
                "Seek"->if(state!="PLAYING")return fault(701) else {at=values("Seek","Target").last()!!;""}
                "GetTransportInfo"->"<CurrentTransportState>$state</CurrentTransportState><CurrentTransportStatus>OK</CurrentTransportStatus>"
                "GetPositionInfo"->"<TrackDuration>1:00:00</TrackDuration><RelTime>$at</RelTime>"
                "GetProtocolInfo"->if(sink==null)return fault(401) else "<Source></Source><Sink>$sink</Sink>"
                "GetVolume"->"<CurrentVolume>10</CurrentVolume>";"GetMute"->"<CurrentMute>1</CurrentMute>";"SetVolume"->"";else->return fault(401)}
            return MockResponse().setBody("<s:Envelope xmlns:s=\"x\"><s:Body><r>$answer</r></s:Body></s:Envelope>")
        }
    }
    private fun renderer(r:Renderer)=MockWebServer().apply{dispatcher=r;start(lo,0)}
    private fun item(at:Long)=StreamToItem(movie,"Film & <vervolg>",listOf(movie.url),at,ProfileContext.LOCAL)
    @Test fun dlnaStartsJumpsShowsSubtitlesAndEnds()=runBlocking{
        val tv=Renderer();val web=renderer(tv);val sockets=SocketFactory.getDefault()
        val d=DlnaDescription.fetch(sockets,"http://127.0.0.1:${web.port}/d.xml")!!
        assertEquals("TV & kamer",d.name);assertEquals("uuid:tv",d.id)
        StreamToServer(lo).use{server->
            server.start();val link=DlnaLink(sockets,d,server,false)
            link.load(item(1_200_000),1_200_000,listOf(SubtitleCue(0,1000,"Hallo")))
            assertEquals(movie.url,tv.values("SetAVTransportURI","CurrentURI").single())
            val didl=DlnaXml.parse(tv.values("SetAVTransportURI","CurrentURIMetaData").single()!!)
            assertEquals("Film & <vervolg>",DlnaXml.text(didl,"title"));assertTrue(fetch(DlnaXml.text(didl,"CaptionInfoEx")!!).third.contains("Hallo"))
            link.poll();val playing=link.poll()!!
            assertEquals(listOf("00:20:00"),tv.values("Seek","Target"));assertEquals(ReceiverPhase.PLAYING,playing.phase);assertEquals(1_200_000L,playing.position);assertEquals(3_600_000L,playing.duration)
            link.pause();assertEquals(ReceiverPhase.PAUSED,link.poll()!!.phase)
            assertEquals(10 to true,link.volume());link.volumeStep(true);assertEquals("12",tv.values("SetVolume","DesiredVolume").last())
            tv.state="STOPPED";link.poll();assertEquals(ReceiverPhase.IDLE,link.poll()!!.phase);assertEquals(1_200_000L,link.poll()!!.position)
            tv.state="PLAYING";tv.at="0:59:55";link.play();Thread.sleep(4_100);link.poll();tv.state="STOPPED";link.poll();assertEquals(ReceiverPhase.ENDED,link.poll()!!.phase)
            link.close()
        }
        web.shutdown();val bad=renderer(Renderer(true))
        StreamToServer(lo).use{server->try{DlnaLink(sockets,DlnaDescription.fetch(sockets,"http://127.0.0.1:${bad.port}/d.xml")!!,server,false).load(item(0),0,emptyList());fail()}catch(_:NotPlayable){}}
        bad.shutdown()
    }
    @Test fun commandsNeverLeaveTheFoundDevice(){
        val xml="<root><device><UDN>uuid:x</UDN><service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType><controlURL>http://elsewhere.test/a</controlURL></service></device></root>"
        assertNull(DlnaDescription.parse(xml,"http://127.0.0.1:1/d.xml"))
        assertNull(DlnaDescription.parse("<!DOCTYPE x [<!ENTITY a SYSTEM 'file:///etc/hosts'>]>"+xml.replace("elsewhere.test","127.0.0.1"),"http://127.0.0.1:1/d.xml"))
        assertNotNull(DlnaDescription.parse(xml.replace("elsewhere.test","127.0.0.1"),"http://127.0.0.1:1/d.xml"))
    }
    @Test fun fcastPlaysAndReports()=runBlocking{
        val screen=java.net.ServerSocket(0,5,lo);val got=LinkedBlockingQueue<Pair<Int,String>>()
        val t=kotlin.concurrent.thread{runCatching{screen.accept().use{s->
            val i=java.io.DataInputStream(s.getInputStream())
            while(true){val n=Integer.reverseBytes(i.readInt());val op=i.readUnsignedByte();val body=String(ByteArray(n-1).also(i::readFully));got+=op to body
                if(op==1){val b="""{"generationTime":1,"time":12.5,"duration":60,"speed":1,"state":1}""".toByteArray();s.getOutputStream().write(java.nio.ByteBuffer.allocate(5+b.size).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(b.size+1).put(6).put(b).array())}}
        }}}
        StreamToServer(lo).use{server->
            val link=FcastLink.open(SocketFactory.getDefault(),"127.0.0.1",screen.localPort,server);link.load(item(12_000),12_000,emptyList())
            assertEquals(11,got.poll(5,TimeUnit.SECONDS)!!.first)
            val play=got.poll(5,TimeUnit.SECONDS)!!;assertEquals(1,play.first);assertEquals(movie.url,JSONObject(play.second).getString("url"))
            for(n in 1..20){if(link.poll()?.phase==ReceiverPhase.PLAYING)break;Thread.sleep(50)}
            assertEquals(12_500L,link.poll()!!.position);link.close()
        }
        screen.close();t.join(2000)
    }
}
