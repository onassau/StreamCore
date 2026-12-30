package nl.streamcore

import androidx.room.TypeConverter

/**
 * The titles that an engine chose, as one value for a query. SQLite of older phones takes 999 values and cannot read a list,
 * so the names travel in one block: six digits with the length, then the name. A query then steps through the block, and the
 * work grows with the number of names; cutting names off the front of a text copies the rest each time, which was only
 * bearable for a thousand of them.
 */
class KeyList private constructor(internal val bytes:ByteArray,val size:Int){
    private val hash=bytes.contentHashCode()
    fun isEmpty()=size==0
    fun isNotEmpty()=size>0
    override fun equals(other:Any?)=other===this || other is KeyList && other.size==size && other.hash==hash && other.bytes.contentEquals(bytes)
    override fun hashCode()=hash
    override fun toString()="KeyList($size)"
    companion object{
        val NONE=KeyList(ByteArray(0),0)
        fun of(names:Collection<String>):KeyList{
            if(names.isEmpty())return NONE
            val out=java.io.ByteArrayOutputStream(names.size*64);val digits=ByteArray(6)
            for(name in names){
                val text=name.toByteArray(Charsets.UTF_8);require(text.size in 1..999_999)
                var rest=text.size;for(i in 5 downTo 0){digits[i]=('0'.code+rest%10).toByte();rest/=10}
                out.write(digits,0,6);out.write(text,0,text.size)
            }
            return KeyList(out.toByteArray(),names.size)
        }
        fun of(vararg names:String)=of(names.asList())
    }
}
internal class KeyListConverter{@TypeConverter fun bytes(value:KeyList):ByteArray=value.bytes}

// One step holds a name together with the length of the next one, so that the block is bound twice and not five times.
internal const val APPROVED_KEYS_CTE="approved_keys(part,size,at) AS (SELECT substr(:metadataKeys,1,6),0,1 UNION ALL SELECT substr(:metadataKeys,at+size+6,CAST(substr(part,size+1,6) AS INTEGER)+6),CAST(substr(part,size+1,6) AS INTEGER),at+size+6 FROM approved_keys WHERE length(part)>=size+6)"
internal const val ALIAS_KEYS_CTE="alias_keys(part,size,at) AS (SELECT substr(:searchAliasKeys,1,6),0,1 UNION ALL SELECT substr(:searchAliasKeys,at+size+6,CAST(substr(part,size+1,6) AS INTEGER)+6),CAST(substr(part,size+1,6) AS INTEGER),at+size+6 FROM alias_keys WHERE length(part)>=size+6)"
internal const val IN_APPROVED_KEYS=" IN (SELECT CAST(substr(part,1,size) AS TEXT) FROM approved_keys WHERE size>0)"
internal const val IN_ALIAS_KEYS=" IN (SELECT CAST(substr(part,1,size) AS TEXT) FROM alias_keys WHERE size>0)"
