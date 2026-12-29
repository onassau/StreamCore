package nl.streamcore

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** Stored with the session, so a room survives a restart. [peers] holds the device behind each participant this device talks to. */
internal data class LiveInfo(val room:String,val host:Boolean,val me:Int,val peers:List<String>)
internal enum class LivePresence(private val nl:String){
    SEARCHING("Zoeken…"),INVITED("Uitgenodigd"),JOINED("Doet mee"),DECLINED("Doet niet mee"),
    UPDATE("Synced Devices bijwerken op dat toestel"),CONSENT("Toegang bevestigen in Synced Devices op dat toestel"),AWAY("StreamCore is daar niet geopend");
    val label get()=tr(nl)
}
internal data class LivePerson(val peer:String,val label:String,val state:LivePresence=LivePresence.SEARCHING,val have:Set<Int>?=null)
internal data class LiveInvitation(val room:String,val peer:String,val label:String,val series:Boolean)
/** Before the start. As a guest [people] is only the host. [common]: titles that everyone who joined can play; null while comparing. */
internal data class LiveLobby(val room:String,val hosting:Boolean,val series:Boolean,val people:List<LivePerson>,val common:Int?=null,val ended:Boolean=false){
    val ready get()=hosting && !ended && people.any{it.state==LivePresence.JOINED} && (common ?: 0)>0
}
/** [online]: devices in the room of [session] that are connected now. Swiping never waits for them. */
internal data class LiveState(val invitation:LiveInvitation?=null,val lobby:LiveLobby?=null,val session:SwipeSession?=null,val online:Set<String> = emptySet(),val ended:Boolean=false)
internal enum class LiveEventType{CONNECTED,DISCONNECTED,DATA,REFUSED}
internal class LiveLinkEvent(val type:LiveEventType,val room:String,val peer:String,val label:String,val inbound:Boolean,val data:ByteArray?=null,val reason:String?=null)

/** The optional add-on carries frames; it knows neither what they mean nor who wins. */
internal interface LivePort{
    fun open(room:String,targets:List<String>)
    fun send(room:String,peer:String,data:ByteArray)
    fun close(room:String)
}
internal interface LiveSessions{
    suspend fun create(profile:String,name:String,people:List<SwipeParticipant>,candidates:List<SwipeCandidate>,live:LiveInfo):SwipeSession
    suspend fun vote(session:String,person:String,subject:String,value:Int?)
    suspend fun byRoom(profile:String,room:String):SwipeSession?
}

/**
 * One swipe room, on the device that opened it and on every guest. The host connects everyone: a guest talks to
 * the host only. Each person is the only authority on their own choices. A choice is shown and stored here first
 * and sent afterwards; after a lost connection both sides exchange the complete state once.
 * Confined to one thread (the main thread in the app).
 */
internal class LiveSwipeEngine(private val scope:CoroutineScope,private val port:LivePort,private val store:LiveSessions,private val profile:()->String,
    private val io:CoroutineDispatcher=Dispatchers.IO,private val compare:suspend (LiveMessage.Offer)->List<SwipeCandidate?>){
    val state=MutableStateFlow(LiveState())
    private class Hosted(val room:String,val name:String,val pool:List<SwipeCandidate>,val offer:ByteArray,val maximum:Int)
    private class Invited(val offer:LiveMessage.Offer,var found:List<SwipeCandidate?>?=null,var comparing:Job?=null)
    private var hosted:Hosted?=null
    private var invited:Pair<String,Invited>?=null
    private val events=Channel<LiveLinkEvent>(Channel.UNLIMITED)
    private val writes=Channel<suspend ()->Unit>(Channel.UNLIMITED)
    init{
        scope.launch{for(e in events)try{handle(e)}catch(x:CancellationException){throw x}catch(_:Exception){/* One damaged message never ends the room. */}}
        scope.launch{for(w in writes)try{withContext(io){w()}}catch(x:CancellationException){throw x}catch(_:Exception){/* The choice stays in memory and in the room. */}}
    }
    private fun send(room:String,peer:String,m:LiveMessage)=port.send(room,peer,LiveSwipeWire.encode(m))
    private inline fun lobby(room:String,change:(LiveLobby)->LiveLobby)=state.update{s->if(s.lobby?.room==room)s.copy(lobby=change(s.lobby)) else s}
    private fun person(room:String,peer:String,change:(LivePerson)->LivePerson)=lobby(room){l->
        val people=l.people.map{if(it.peer==peer)change(it) else it}
        l.copy(people=people,common=if(l.hosting)picks(people).size else l.common)
    }
    /** Titles that every device that joined can play, in the order of the pile. */
    private fun picks(people:List<LivePerson>):List<Int>{
        val joined=people.filter{it.state==LivePresence.JOINED}.mapNotNull{it.have}
        return if(joined.isEmpty())emptyList() else hosted?.pool.orEmpty().indices.filter{i->joined.all{i in it}}
    }

    fun host(name:String,series:Boolean,pool:List<SwipeCandidate>,offer:LiveMessage.Offer,maximum:Int,targets:List<Pair<String,String>>){
        require(targets.isNotEmpty() && targets.size<LiveSwipeWire.MAX_PEOPLE && pool.size==offer.size)
        leave()
        val h=Hosted(UUID.randomUUID().toString(),name,pool,LiveSwipeWire.encode(offer),minOf(maximum,LiveSwipeWire.MAX_PICKS));hosted=h
        state.update{it.copy(lobby=LiveLobby(h.room,true,series,targets.map{(id,label)->LivePerson(id,label)}),session=null,online=emptySet(),ended=false)}
        port.open(h.room,targets.map{it.first})
    }
    /** Everyone who joined starts at the same moment; who is still being looked for is not waited for. */
    suspend fun start():SwipeSession?{
        val l=state.value.lobby?.takeIf{it.ready} ?: return null;val h=hosted?.takeIf{it.room==l.room} ?: return null
        val joined=l.people.filter{it.state==LivePresence.JOINED};val picks=picks(l.people).take(h.maximum)
        val people=listOf(SwipeParticipant("p:"+profile(),SELF))+joined.map{SwipeParticipant("d:"+it.peer,it.label)}
        val session=withContext(io){store.create(profile(),h.name,people,picks.map{h.pool[it]},LiveInfo(l.room,true,0,listOf("")+joined.map{it.peer}))}
        if(state.value.lobby?.room!=l.room)return null
        started=picks
        state.update{it.copy(lobby=null,session=session,online=joined.map{p->p.peer}.toSet(),ended=false)}
        for(p in l.people)if(p in joined)welcome(session,p.peer) else if(p.state==LivePresence.INVITED)send(l.room,p.peer,LiveMessage.End)
        port.open(l.room,joined.map{it.peer})
        return session
    }
    private var started:List<Int> = emptyList()
    private fun welcome(s:SwipeSession,peer:String){
        val live=s.live!!;val me=live.peers.indexOf(peer);if(me<1)return
        if(started.isNotEmpty() && hosted?.room==live.room)send(live.room,peer,LiveMessage.Start(me,s.participants.mapIndexed{i,p->if(i==0)"" else p.name},started))
        send(live.room,peer,LiveMessage.State(s.participants.indices.filter{it!=me}.associateWith{s.indexed(it)}))
    }
    fun accept(){
        val i=state.value.invitation ?: return;val offer=invited?.takeIf{it.first==i.room}?.second ?: return
        if(state.value.lobby!=null || state.value.session!=null)leave(keep=i.room)
        state.update{it.copy(invitation=null,lobby=LiveLobby(i.room,false,i.series,listOf(LivePerson(i.peer,i.label,LivePresence.JOINED))),session=null,online=emptySet(),ended=false)}
        compare(i.room,i.peer,offer)
    }
    private fun compare(room:String,peer:String,offer:Invited){
        offer.found?.let{answer(room,peer,it);return}
        if(offer.comparing?.isActive==true)return
        offer.comparing=scope.launch{
            val found=try{withContext(io){compare(offer.offer)}}catch(e:CancellationException){throw e}catch(_:Exception){List(offer.offer.size){null}}
            offer.found=found;answer(room,peer,found)
        }
    }
    private fun answer(room:String,peer:String,found:List<SwipeCandidate?>){
        lobby(room){it.copy(common=found.count{c->c!=null})}
        send(room,peer,LiveMessage.Join(found.indices.filter{found[it]!=null}.toSet()))
    }
    fun decline(){
        val i=state.value.invitation ?: return
        send(i.room,i.peer,LiveMessage.Leave);port.close(i.room);if(invited?.first==i.room)invited=null
        state.update{it.copy(invitation=null)}
    }
    /** Ends the room for this device. What was swiped stays. */
    fun leave(keep:String?=null){
        val s=state.value
        s.lobby?.takeIf{!it.ended}?.let{l->
            l.people.filter{it.state in setOf(LivePresence.INVITED,LivePresence.JOINED)}.forEach{send(l.room,it.peer,if(l.hosting)LiveMessage.End else LiveMessage.Leave)}
            port.close(l.room)
        }
        s.session?.live?.takeIf{!s.ended}?.let{l->s.online.forEach{send(l.room,it,if(l.host)LiveMessage.End else LiveMessage.Leave)};port.close(l.room)}
        if(invited?.first!=keep){invited?.second?.comparing?.cancel();invited=null}
        hosted=null;started=emptyList()
        state.update{it.copy(lobby=null,session=null,online=emptySet(),ended=false)}
    }
    /** A stored room is opened again on the page of its session. */
    fun resume(s:SwipeSession){
        val live=s.live ?: return
        if(state.value.session?.id==s.id)return
        if(state.value.lobby!=null || state.value.session!=null)leave()
        state.update{it.copy(session=s,online=emptySet(),ended=false)}
        if(live.host && !s.finished)port.open(live.room,live.peers.filter{it.isNotEmpty()})
    }
    fun vote(subject:String,value:Int?){
        val s=state.value.session ?: return;val live=s.live ?: return;val index=s.candidates.indexOfFirst{it.subject==subject}
        if(index<0)return
        record(live.me,mapOf(index to value))
        for(peer in state.value.online)send(live.room,peer,LiveMessage.Vote(live.me,index,value))
    }
    /** Memory first, so a choice is visible in the same frame; storage follows in order. */
    private fun record(person:Int,changes:Map<Int,Int?>){
        val s=state.value.session ?: return;val who=s.participants[person].id
        val real=changes.mapKeys{s.candidates[it.key].subject}.filter{(subject,value)->s.vote(who,subject)!=value}
        if(real.isEmpty())return
        val votes=s.votes.filterNot{it.participant==who && it.subject in real}+real.mapNotNull{(subject,value)->value?.let{SwipeVote(who,subject,it)}}
        state.update{if(it.session===s)it.copy(session=s.copy(votes=votes)) else it}
        for((subject,value) in real)writes.trySend{store.vote(s.id,who,subject,value)}
    }
    private fun replace(person:Int,votes:Map<Int,Int>){
        val s=state.value.session ?: return
        record(person,s.candidates.indices.associateWith{votes[it]})
    }

    fun event(e:LiveLinkEvent){events.trySend(e)}
    /** The add-on is within reach (again): rooms of this device are opened there. */
    fun attached(){
        val s=state.value;val l=s.lobby
        if(l!=null && l.hosting && !l.ended)port.open(l.room,l.people.map{it.peer})
        else s.session?.live?.takeIf{it.host && !s.ended && !s.session.finished}?.let{live->port.open(live.room,live.peers.filter{it.isNotEmpty()})}
    }
    fun detached()=state.update{s->s.copy(online=emptySet(),invitation=null,lobby=s.lobby?.let{l->if(l.hosting)l.copy(people=l.people.map{if(it.state==LivePresence.INVITED)it.copy(state=LivePresence.SEARCHING) else it}) else l})}

    private suspend fun handle(e:LiveLinkEvent){
        val s=state.value;val live=s.session?.live?.takeIf{it.room==e.room && !s.ended}
        when(e.type){
            // An own room that nobody here knows was opened before StreamCore was closed. The add-on would keep connecting
            // for it, and what waits for that device would never get its turn.
            LiveEventType.CONNECTED->if(!e.inbound)when{
                s.lobby?.room==e.room && s.lobby.hosting->{person(e.room,e.peer){it.copy(state=if(it.have==null)LivePresence.INVITED else LivePresence.JOINED)};hosted?.let{port.send(e.room,e.peer,it.offer)}}
                live!=null && live.host && e.peer in live.peers->{state.update{it.copy(online=it.online+e.peer)};welcome(s.session,e.peer)}
                else->{send(e.room,e.peer,LiveMessage.End);if(live==null)port.close(e.room)}
            }else{
                // A room that this device joined before, also when StreamCore was restarted in between.
                val known=if(live!=null && !live.host)s.session else if(s.lobby==null && (s.session==null || s.ended || s.session.finished))withContext(io){store.byRoom(profile(),e.room)}?.takeIf{it.live?.host==false && !it.finished} else null
                if(known!=null && known.live!!.peers.firstOrNull()==e.peer){
                    state.update{it.copy(session=known,online=setOf(e.peer),ended=false)}
                    send(e.room,e.peer,LiveMessage.State(mapOf(known.live.me to known.indexed(known.live.me))))
                }
            }
            LiveEventType.DISCONNECTED->{
                state.update{it.copy(online=if(live!=null)it.online-e.peer else it.online,invitation=it.invitation?.takeIf{i->i.room!=e.room})}
                if(s.lobby?.hosting==true)person(e.room,e.peer){if(it.state in setOf(LivePresence.INVITED,LivePresence.JOINED))it.copy(state=LivePresence.SEARCHING) else it}
            }
            LiveEventType.REFUSED->if(live==null && s.lobby?.room!=e.room)port.close(e.room) else if(s.lobby?.hosting==true)person(e.room,e.peer){it.copy(state=when(e.reason){"UPDATE"->LivePresence.UPDATE;"CONSENT"->LivePresence.CONSENT;else->LivePresence.AWAY})}
            LiveEventType.DATA->message(e,LiveSwipeWire.decode(e.data ?: return) ?: return)
        }
    }
    private suspend fun message(e:LiveLinkEvent,m:LiveMessage){
        val s=state.value;val live=s.session?.live?.takeIf{it.room==e.room && !s.ended}
        if(e.inbound)when(m){
            // Guest: only the device that opened the room says anything here.
            is LiveMessage.Offer->{
                val old=invited?.takeIf{it.first==e.room}?.second
                when{
                    live!=null->Unit
                    s.lobby?.room==e.room->{val offer=old ?: Invited(m).also{invited=e.room to it};compare(e.room,e.peer,offer)}
                    else->{
                        val resume=e.room==asked;if(old==null)invited=e.room to Invited(m)
                        state.update{it.copy(invitation=LiveInvitation(e.room,e.peer,e.label,m.kind=="SERIES"))}
                        if(resume){asked=null;accept()}
                    }
                }
            }
            is LiveMessage.Start->{
                if(live!=null)return
                val found=invited?.takeIf{it.first==e.room && s.lobby?.room==e.room}?.second?.found
                if(found==null){if(s.lobby==null && s.session==null){asked=e.room;send(e.room,e.peer,LiveMessage.Again)};return}
                val candidates=m.picks.map{found.getOrNull(it) ?: run{send(e.room,e.peer,LiveMessage.Leave);return}}
                val people=m.names.mapIndexed{i,name->when(i){0->SwipeParticipant("d:"+e.peer,e.label);m.me->SwipeParticipant("p:"+profile(),SELF);else->SwipeParticipant("o:"+e.room.take(8)+":"+i,name.ifBlank{tr("Toestel {0}",i+1)})}}
                val session=withContext(io){store.create(profile(),tr("Samen met ")+e.label,people,candidates,LiveInfo(e.room,false,m.me,m.names.indices.map{if(it==0)e.peer else ""}))}
                invited=null
                state.update{it.copy(lobby=null,session=session,online=setOf(e.peer),ended=false)}
            }
            is LiveMessage.Vote->if(live!=null && !live.host && m.person!=live.me && m.person in s.session.participants.indices && m.index in s.session.candidates.indices)record(m.person,mapOf(m.index to m.value))
            is LiveMessage.State->if(live!=null && !live.host)m.votes.filterKeys{it!=live.me && it in s.session.participants.indices}.forEach{(p,v)->replace(p,v)}
            LiveMessage.End->{
                port.close(e.room)
                state.update{it.copy(invitation=it.invitation?.takeIf{i->i.room!=e.room},lobby=it.lobby?.let{l->if(l.room==e.room)l.copy(ended=true) else l},
                    online=if(live!=null)emptySet() else it.online,ended=it.ended || live!=null)}
            }
            else->Unit
        }else when(m){
            // Host: a guest speaks for itself only, whatever number it sends.
            is LiveMessage.Join->if(s.lobby?.room==e.room && s.lobby.hosting){
                val size=hosted?.pool?.size ?: 0
                person(e.room,e.peer){it.copy(state=LivePresence.JOINED,have=m.have.filter{i->i<size}.toSet())}
            }else if(live!=null && live.host)welcome(s.session,e.peer)
            LiveMessage.Again->if(live!=null && live.host){hosted?.takeIf{it.room==e.room}?.let{port.send(e.room,e.peer,it.offer)} ?: send(e.room,e.peer,LiveMessage.End)}
            LiveMessage.Leave->{
                person(e.room,e.peer){it.copy(state=LivePresence.DECLINED,have=null)}
                if(live!=null)state.update{it.copy(online=it.online-e.peer)}
            }
            is LiveMessage.Vote,is LiveMessage.State->{
                val who=live?.takeIf{it.host}?.peers?.indexOf(e.peer) ?: return
                if(who<1)return
                val known=s.session.candidates.indices
                val relay=if(m is LiveMessage.Vote){if(m.index !in known)return;record(who,mapOf(m.index to m.value));LiveMessage.Vote(who,m.index,m.value)}
                    else{val votes=(m as LiveMessage.State).votes[who].orEmpty().filterKeys{it in known};replace(who,votes);LiveMessage.State(mapOf(who to votes))}
                for(peer in state.value.online)if(peer!=e.peer)send(e.room,peer,relay)
            }
            else->Unit
        }
    }
    /** Joined before a restart; the next offer of this room needs no second yes. */
    private var asked:String?=null
    companion object{const val SELF="Jij"}
}
/** Choices of one participant by position in the pile, which is the same on every device. */
internal fun SwipeSession.indexed(person:Int):Map<Int,Int>{
    val who=participants[person].id
    return candidates.mapIndexedNotNull{i,c->vote(who,c.subject)?.let{i to it}}.toMap()
}
