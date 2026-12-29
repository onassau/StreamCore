package nl.streamcore

import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executors

/** Three devices in memory. The net between them only carries frames, exactly like the add-on. */
class LiveSwipeEngineTest{
    private val thread=Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope=CoroutineScope(SupervisorJob()+thread)
    private val nodes=linkedMapOf<String,Node>()
    @After fun close(){scope.cancel();thread.close()}
    private inner class Store:LiveSessions{
        val sessions=linkedMapOf<String,SwipeSession>()
        override suspend fun create(profile:String,name:String,people:List<SwipeParticipant>,candidates:List<SwipeCandidate>,live:LiveInfo)=SwipeSession("s${sessions.size}",name,people,candidates,emptyList(),1,live).also{sessions[it.id]=it}
        override suspend fun vote(session:String,person:String,subject:String,value:Int?){sessions[session]=sessions.getValue(session).let{s->s.copy(votes=s.votes.filterNot{it.participant==person && it.subject==subject}+listOfNotNull(value?.let{SwipeVote(person,subject,it)}))}}
        override suspend fun byRoom(profile:String,room:String)=sessions.values.lastOrNull{it.live?.room==room}
    }
    private inner class Node(val id:String,val titles:Set<Int>,val store:Store=Store()):LivePort{
        var up=true;val links=mutableSetOf<Pair<String,String>>();var room:String?=null;var targets=emptyList<String>()
        val engine=LiveSwipeEngine(scope,this,store,{"me"},thread){offer->(0 until offer.size).map{i->if(i in titles)candidate(i,id) else null}}
        fun tell(type:LiveEventType,room:String,peer:String,inbound:Boolean,data:ByteArray?=null,reason:String?=null)=engine.event(LiveLinkEvent(type,room,peer,"Toestel $peer",inbound,data,reason))
        override fun open(room:String,targets:List<String>){this.room=room;this.targets=targets;links.filter{it.first==room && it.second !in targets}.forEach{cut(room,this,nodes.getValue(it.second))};connect()}
        fun connect(){val r=room ?: return;for(t in targets){val n=nodes[t]?.takeIf{it.up && up} ?: continue;if(links.add(r to t)){n.links.add(r to id);n.tell(LiveEventType.CONNECTED,r,id,true);tell(LiveEventType.CONNECTED,r,t,false)}}}
        override fun send(room:String,peer:String,data:ByteArray){val n=nodes[peer] ?: return;if(room to peer in links)n.tell(LiveEventType.DATA,room,id,n.room!=room,data)}
        override fun close(room:String){if(this.room==room)this.room=null;links.filter{it.first==room}.forEach{cut(room,this,nodes.getValue(it.second))}}
        val state get()=engine.state.value
        val session get()=state.session!!
    }
    private fun cut(room:String,a:Node,b:Node){if(a.links.remove(room to b.id))a.tell(LiveEventType.DISCONNECTED,room,b.id,a.room!=room);if(b.links.remove(room to a.id))b.tell(LiveEventType.DISCONNECTED,room,a.id,b.room!=room)}
    private fun candidate(i:Int,device:String)=SwipeCandidate("$device-$i","MOVIE","Titel $i",null,PhysicalCatalogKey("s","$i"))
    private fun <T> on(block:suspend ()->T):T=runBlocking{withContext(thread){block()}}
    private fun until(what:String,condition:()->Boolean){repeat(1000){if(on{condition()})return;Thread.sleep(3)};fail(what+": "+on{nodes.values.map{it.state.toString().take(500)}})}
    private fun node(id:String,titles:Set<Int>)=Node(id,titles).also{nodes[id]=it}
    private fun offer(size:Int)=LiveMessage.Offer("MOVIE",ByteArray(32),size,emptyList(),emptyList())
    private fun invite(host:Node,size:Int,maximum:Int=30,vararg to:String)=on{host.engine.host("Avond",false,(0 until size).map{candidate(it,host.id)},offer(size),maximum,to.map{it to "Toestel $it"})}
    private fun started():Triple<Node,Node,Node>{
        val a=node("a",(0..9).toSet());val b=node("b",(0..7).toSet());val c=node("c",(2..9).toSet());invite(a,10,30,"b","c")
        until("invited"){b.state.invitation!=null && c.state.invitation!=null};on{b.engine.accept();c.engine.accept()}
        until("joined"){a.state.lobby!!.people.all{it.state==LivePresence.JOINED}};on{a.engine.start()};until("started"){b.state.session!=null && c.state.session!=null}
        return Triple(a,b,c)
    }
    private fun Node.vote(i:Int,value:Int?)=on{engine.vote(session.candidates[i].subject,value)}

    @Test fun messagesSurviveTheWireAndDamageIsRefused(){
        val key=ByteArray(32){it.toByte()};val code="ab".repeat(16)
        val offer=LiveSwipeWire.decode(LiveSwipeWire.encode(LiveMessage.Offer("SERIES",key,3,listOf("cd".repeat(32)),listOf(LiveMessage.Code(2,0,code))))) as LiveMessage.Offer
        assertEquals("SERIES",offer.kind);assertArrayEquals(key,offer.key);assertEquals(listOf(LiveMessage.Code(2,0,code)),offer.codes)
        for(m in listOf(LiveMessage.Join(setOf(0,5,399)),LiveMessage.Join(emptySet()),LiveMessage.Start(1,listOf("","Kelly"),listOf(4,2)),LiveMessage.Vote(1,99,-1),LiveMessage.Vote(0,0,null),LiveMessage.State(mapOf(0 to mapOf(1 to 1,2 to 0),2 to emptyMap())),LiveMessage.Again,LiveMessage.Leave,LiveMessage.End)){
            val raw=LiveSwipeWire.encode(m);assertEquals(m,LiveSwipeWire.decode(raw));assertNull(LiveSwipeWire.decode(raw+1));assertNull(LiveSwipeWire.decode(raw.copyOf(raw.size-1)));assertNull(LiveSwipeWire.decode(raw.copyOf().also{it[0]=9}))
        }
        // The largest offer still fits in one frame of the add-on.
        LiveSwipeWire.encode(LiveMessage.Offer("MOVIE",key,400,List(BundleWire.MAX_PROVIDERS){"%064x".format(it)},List(LiveSwipeWire.MAX_CODES){LiveMessage.Code(it%400,0,code)}))
        val random=java.util.Random(7);repeat(5000){LiveSwipeWire.decode(ByteArray(random.nextInt(80)).also(random::nextBytes))}
    }
    @Test fun thePileHasOnlyWhatEverybodyCanPlay(){
        val (a,b,c)=started()
        for(n in listOf(a,b,c)){assertEquals(3,n.session.participants.size);assertEquals((2..7).map{"Titel $it"},n.session.candidates.map{it.title})}
        assertEquals(listOf("Jij","Toestel b","Toestel c"),a.session.participants.map{it.name});assertEquals(listOf("Toestel a","Jij","Toestel c"),b.session.participants.map{it.name});assertEquals(2,c.session.live!!.me)
    }
    @Test fun choicesAndMatchesArriveEverywhere(){
        val (a,b,c)=started();val all=listOf(a,b,c)
        all.forEach{it.vote(0,1)};until("match"){all.all{it.session.matches().map{m->m.title}==listOf("Titel 2")}}
        // Taking a yes back also takes the match back.
        b.vote(0,null);until("undone"){all.all{it.session.matches().isEmpty()}}
        for(i in 0..5)all.forEach{it.vote(i,if(i==4)-1 else 1)};until("finished"){all.all{it.session.finished && it.session.matches().size==5}}
        until("stored"){all.all{it.store.sessions.values.single().votes.size==18}}
    }
    @Test fun swipingGoesOnWithoutAConnectionAndCatchesUp(){
        val (a,b,c)=started();on{cut(a.room!!,a,b)};until("offline"){"b" !in a.state.online && b.state.online.isEmpty()}
        for(i in 0..5){b.vote(i,1);a.vote(i,1);c.vote(i,1)};b.vote(5,null);assertEquals(5,b.session.rated("p:me"));assertTrue(a.session.matches().isEmpty())
        on{a.connect()};until("caught up"){listOf(a,b,c).all{it.session.matches().size==5}}
    }
    @Test fun aRestartedGuestReturnsToItsRoom(){
        val (a,b,_)=started();b.vote(0,1);until("seen"){a.session.rated("d:b")==1};on{cut(a.room!!,a,b)}
        val again=Node("b",b.titles,b.store).also{nodes["b"]=it};a.vote(1,1);on{a.connect()}
        until("back"){again.state.session?.rated("d:a")==1 && again.session.rated("p:me")==1};again.vote(1,1);until("live again"){a.session.rated("d:b")==2}
    }
    @Test fun aRestartedHostOpensItsStoredRoom(){
        val (a,b,c)=started();a.vote(0,1);until("seen"){b.session.rated("d:a")==1};on{cut(a.room!!,a,b);cut(a.room!!,a,c)}
        until("stored"){a.store.sessions.values.single().votes.size==1}
        val again=Node("a",a.titles,a.store).also{nodes["a"]=it};b.vote(0,1);on{again.engine.resume(again.store.sessions.values.single())}
        until("back"){again.state.online==setOf("b","c") && again.session.rated("d:b")==1 && c.session.votes.size==2}
    }
    /** StreamCore was closed in the middle of it. The add-on still holds the room, and must not keep the line to the other device busy. */
    @Test fun aRoomOfAClosedStreamCoreEndsAtTheAddOnToo(){
        val (a,b,c)=started();val room=a.room!!;val targets=a.targets;on{cut(room,a,b);cut(room,a,c)}
        val again=Node("a",a.titles,a.store).also{nodes["a"]=it;it.room=room;it.targets=targets};on{again.connect()}
        until("closed"){again.room==null && again.links.isEmpty() && b.state.ended && b.links.isEmpty()}
        // The room can still be opened from its own page.
        on{again.engine.resume(again.store.sessions.values.single())};until("open again"){again.state.session!=null && again.room==room}
        val third=Node("a",a.titles,a.store).also{it.room=room;it.targets=targets};on{third.tell(LiveEventType.REFUSED,room,"b",false,reason="AWAY")};until("refused"){third.room==null}
    }
    @Test fun aGuestSpeaksOnlyForItself(){
        val (a,b,c)=started();val room=a.room!!
        on{b.send(room,"a",LiveSwipeWire.encode(LiveMessage.Vote(2,0,1)));b.send(room,"a",LiveSwipeWire.encode(LiveMessage.State(mapOf(0 to mapOf(1 to 1),2 to mapOf(1 to 1)))));b.send(room,"a",byteArrayOf(1,2,3));b.send(room,"a",LiveSwipeWire.encode(LiveMessage.Vote(1,99,1)))}
        c.vote(3,1);until("c"){a.session.rated("d:c")==1};assertEquals(0,a.session.rated("p:me"));assertEquals(0,a.session.rated("d:b"))
    }
    @Test fun decliningLeavingAndEndingAreShown(){
        val a=node("a",(0..3).toSet());val b=node("b",(0..3).toSet());val c=node("c",(0..3).toSet());invite(a,4,2,"b","c");until("invited"){b.state.invitation!=null && c.state.invitation!=null}
        on{c.engine.decline();b.engine.accept()};until("answers"){a.state.lobby!!.people.map{it.state}==listOf(LivePresence.JOINED,LivePresence.DECLINED)}
        on{a.engine.start()};until("started"){b.state.session!=null};assertEquals(2,a.session.candidates.size);assertNull(c.state.session)
        on{a.engine.leave()};until("ended"){b.state.ended};b.vote(0,1);assertEquals(1,b.session.rated("p:me"))
    }
    @Test fun nothingInCommonCannotStartAndProblemsAreNamed(){
        val a=node("a",setOf(0,1));val b=node("b",emptySet());invite(a,2,30,"b","z");until("invited"){b.state.invitation!=null};on{b.engine.accept()}
        until("compared"){a.state.lobby!!.common==0 && a.state.lobby!!.people[0].state==LivePresence.JOINED};assertFalse(a.state.lobby!!.ready);assertNull(on{a.engine.start()})
        val room=a.room!!;for((reason,state) in listOf("UPDATE" to LivePresence.UPDATE,"CONSENT" to LivePresence.CONSENT,"AWAY" to LivePresence.AWAY)){a.tell(LiveEventType.REFUSED,room,"z",false,reason=reason);until(reason){a.state.lobby!!.people[1].state==state}}
    }
}
