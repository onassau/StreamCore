package nl.streamcore

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Stand-ins for the other devices of the demonstration. Each one is a guest that speaks the real room protocol: it
 * compares catalogues, joins, swipes at its own pace and forgets nothing after a lost connection. Only the add-on and
 * the network between the devices are left out. Confined to the thread of the room.
 */
internal class DemoSwipePartners(private val scope:CoroutineScope,private val people:()->List<DemoCompanion>,private val deliver:(LiveLinkEvent)->Unit,
    private val providerToken:(ByteArray)->String?={ProviderIntersection.providerToken("https://"+DemoProvider.HOST,it)}){
    private class Guest(val person:DemoCompanion,val pace:Random){var me=0;var titles=0;var voted=0;var connecting:Job?=null;var swiping:Job?=null}
    private val rooms=HashMap<String,MutableMap<String,Guest>>()
    fun knows(peer:String)=people().any{it.id==peer}
    private fun event(type:LiveEventType,room:String,person:DemoCompanion,message:LiveMessage?=null)=
        deliver(LiveLinkEvent(type,room,person.id,person.label,false,message?.let(LiveSwipeWire::encode)))
    fun open(room:String,targets:List<String>){
        val guests=rooms.getOrPut(room){HashMap()}
        people().filter{it.id in targets}.forEachIndexed{i,p->
            val known=guests[p.id];val guest=known ?: Guest(p,Random((room+p.id).hashCode())).also{guests[p.id]=it}
            // An open connection stays open; opening the room again only looks for who is missing.
            if(known==null)guest.connecting=scope.launch{delay(500L+i*700L);event(LiveEventType.CONNECTED,room,p)}
        }
    }
    fun send(room:String,peer:String,data:ByteArray){
        val guest=rooms[room]?.get(peer) ?: return
        when(val m=LiveSwipeWire.decode(data)){
            is LiveMessage.Offer->guest.connecting=scope.launch{
                delay(900L+guest.pace.nextLong(1200))
                val mine=m.providers.indexOf(providerToken(m.key))
                event(LiveEventType.DATA,room,guest.person,LiveMessage.Join(m.codes.filter{it.provider==mine}.map{it.candidate}.toSet()))
            }
            is LiveMessage.Start->{guest.me=m.me;guest.titles=m.picks.size;guest.voted=0;swipe(room,guest)}
            // The host knows what this person already chose, also after a restart of the app.
            is LiveMessage.State->m.votes[guest.me]?.let{guest.voted=maxOf(guest.voted,it.size)}
            LiveMessage.End->close(room,peer)
            else->Unit
        }
    }
    private fun swipe(room:String,guest:Guest){
        guest.swiping?.cancel()
        guest.swiping=scope.launch{
            delay(1500)
            while(guest.voted<guest.titles){
                delay(1100L+guest.pace.nextLong(2600))
                val taste=guest.pace.nextDouble()
                val value=if(taste<guest.person.likes)SwipeSession.LIKE else if(taste<.94)SwipeSession.NOPE else SwipeSession.SKIP
                event(LiveEventType.DATA,room,guest.person,LiveMessage.Vote(guest.me,guest.voted++,value))
            }
        }
    }
    private fun close(room:String,peer:String){rooms[room]?.remove(peer)?.run{connecting?.cancel();swiping?.cancel()};if(rooms[room]?.isEmpty()==true)rooms.remove(room)}
    fun close(room:String){rooms[room]?.keys?.toList()?.forEach{close(room,it)}}
}
