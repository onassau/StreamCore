package nl.streamcore

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.BitSet

/**
 * What two StreamCore devices say to each other in one swipe room. Titles, names from the catalog, provider
 * addresses and accounts are not part of it: a title is only a code that has a meaning under the key of this
 * room and for a provider that both devices already use. Everything received is bounded and checked.
 */
internal sealed interface LiveMessage{
    /** [codes]: every known listing of a candidate, as candidate index, provider index and shortened item code. */
    class Offer(val kind:String,val key:ByteArray,val size:Int,val providers:List<String>,val codes:List<Code>):LiveMessage
    data class Code(val candidate:Int,val provider:Int,val item:String)
    data class Join(val have:Set<Int>):LiveMessage
    /** [names] in the order of the participants; the host is first and stays unnamed: a guest has its own name for it. */
    data class Start(val me:Int,val names:List<String>,val picks:List<Int>):LiveMessage
    /** [value] null takes a choice back. */
    data class Vote(val person:Int,val index:Int,val value:Int?):LiveMessage
    /** Complete choices of these people; replaces what was known, so a lost message never matters for long. */
    data class State(val votes:Map<Int,Map<Int,Int>>):LiveMessage
    /** This device no longer knows the room it joined, for example after a restart. */
    data object Again:LiveMessage
    data object Leave:LiveMessage
    data object End:LiveMessage
}
internal object LiveSwipeWire{
    const val VERSION=1
    const val MAX_FRAME=48*1024
    const val MAX_POOL=400
    const val MAX_CODES=1200
    const val MAX_PICKS=100
    const val MAX_PEOPLE=8
    /** Half of the code of an item: 128 bits stay unique within one catalog and keep the offer in one frame. */
    const val CODE=32
    private const val HEX="0123456789abcdef"
    private fun DataOutputStream.hex(value:String){for(i in value.indices step 2)writeByte(HEX.indexOf(value[i])*16+HEX.indexOf(value[i+1]))}
    private fun DataInputStream.hex(size:Int):String{val b=ByteArray(size/2).also{readFully(it)};return buildString(size){for(x in b){append(HEX[x.toInt() shr 4 and 15]);append(HEX[x.toInt() and 15])}}}
    private fun DataInputStream.count(max:Int)=readUnsignedShort().also{require(it<=max)}
    fun encode(m:LiveMessage):ByteArray{
        val bytes=ByteArrayOutputStream()
        DataOutputStream(bytes).use{o->
            o.writeByte(VERSION)
            when(m){
                is LiveMessage.Offer->{
                    o.writeByte(1);o.writeByte(if(m.kind=="SERIES")1 else 0);o.write(m.key);o.writeShort(m.size)
                    o.writeShort(m.providers.size);m.providers.forEach{o.hex(it)}
                    o.writeShort(m.codes.size);m.codes.forEach{o.writeShort(it.candidate);o.writeByte(it.provider);o.hex(it.item)}
                }
                is LiveMessage.Join->{o.writeByte(2);val b=BitSet().apply{m.have.forEach(::set)}.toByteArray();o.writeShort(b.size);o.write(b)}
                is LiveMessage.Start->{o.writeByte(3);o.writeByte(m.me);o.writeShort(m.names.size);m.names.forEach{o.writeUTF(it.take(60))};o.writeShort(m.picks.size);m.picks.forEach{o.writeShort(it)}}
                is LiveMessage.Vote->{o.writeByte(4);o.writeByte(m.person);o.writeShort(m.index);o.writeByte(m.value ?: 2)}
                is LiveMessage.State->{o.writeByte(5);o.writeShort(m.votes.size);m.votes.forEach{(p,v)->o.writeByte(p);o.writeShort(v.size);v.forEach{(i,x)->o.writeShort(i);o.writeByte(x)}}}
                LiveMessage.Again->o.writeByte(6)
                LiveMessage.Leave->o.writeByte(7)
                LiveMessage.End->o.writeByte(8)
            }
        }
        return bytes.toByteArray().also{require(it.size<=MAX_FRAME)}
    }
    /** Null for anything that is not exactly one known message. */
    fun decode(raw:ByteArray):LiveMessage?=runCatching{
        require(raw.size in 2..MAX_FRAME)
        val i=DataInputStream(ByteArrayInputStream(raw));require(i.readUnsignedByte()==VERSION)
        val m:LiveMessage=when(i.readUnsignedByte()){
            1->{
                val kind=if(i.readUnsignedByte().also{require(it<=1)}==1)"SERIES" else "MOVIE";val key=ByteArray(32).also{i.readFully(it)}
                val size=i.count(MAX_POOL);val providers=List(i.count(BundleWire.MAX_PROVIDERS)){i.hex(64)};require(providers.distinct().size==providers.size)
                LiveMessage.Offer(kind,key,size,providers,List(i.count(MAX_CODES)){LiveMessage.Code(i.count(size-1),i.readUnsignedByte().also{require(it<providers.size)},i.hex(CODE))})
            }
            2->LiveMessage.Join(BitSet.valueOf(ByteArray(i.count(MAX_POOL/8+1)).also{i.readFully(it)}).let{b->require(b.length()<=MAX_POOL);generateSequence(b.nextSetBit(0)){b.nextSetBit(it+1)}.takeWhile{it>=0}.toSet()})
            3->{
                val me=i.readUnsignedByte();val names=List(i.count(MAX_PEOPLE)){i.readUTF().filterNot(Char::isISOControl).trim().take(60)};require(names.size>=2 && me in 1 until names.size)
                LiveMessage.Start(me,names,List(i.count(MAX_PICKS)){i.count(MAX_POOL-1)}.also{require(it.isNotEmpty() && it.distinct().size==it.size)})
            }
            4->LiveMessage.Vote(i.readUnsignedByte().also{require(it<MAX_PEOPLE)},i.count(MAX_PICKS-1),i.readByte().toInt().also{require(it in -1..2)}.takeIf{it!=2})
            5->LiveMessage.State((0 until i.count(MAX_PEOPLE)).associate{i.readUnsignedByte().also{require(it<MAX_PEOPLE)} to (0 until i.count(MAX_PICKS)).associate{i.count(MAX_PICKS-1) to i.readByte().toInt().also{require(it in -1..1)}}})
            6->LiveMessage.Again;7->LiveMessage.Leave;8->LiveMessage.End
            else->throw IllegalArgumentException()
        }
        require(i.read()==-1);m
    }.getOrNull()
}
