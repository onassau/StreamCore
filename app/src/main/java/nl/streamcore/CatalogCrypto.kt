package nl.streamcore

import org.json.JSONObject
import org.json.JSONArray
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The data key is wrapped by the existing Android Keystore-backed Store. */
class CatalogCrypto(private val key:SecretKey) {
    // Looking up an algorithm costs more than sealing one small text with it. Both start anew for every text: init() makes a
    // new nonce, and doFinal() clears the token.
    private val ciphers=ThreadLocal.withInitial{Cipher.getInstance("AES/GCM/NoPadding")}
    private val tokens=ThreadLocal.withInitial{javax.crypto.Mac.getInstance("HmacSHA256").apply{init(javax.crypto.spec.SecretKeySpec(requireNotNull(key.encoded),"HmacSHA256"))}}
    /** Keyed, domain-separated local identity token; no external identifier is stored in plaintext. */
    internal fun identityToken(vararg values:String):String{
        val mac=requireNotNull(tokens.get())
        for(v in listOf("logical-identity-v1")+values){
            val bytes=v.toByteArray(Charsets.UTF_8)
            mac.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array());mac.update(bytes)
        }
        val bytes=mac.doFinal()
        val hex="0123456789abcdef"
        return buildString(bytes.size*2){for(b in bytes){val n=b.toInt() and 255;append(hex[n ushr 4]);append(hex[n and 15])}}
    }
    fun seal(aad:String,plain:String)=sealBytes(aad,plain.toByteArray(Charsets.UTF_8))
    internal fun sealBytes(aad:String,plain:ByteArray):ByteArray {
        val c=requireNotNull(ciphers.get())
        c.init(Cipher.ENCRYPT_MODE,key)
        c.updateAAD(aad.toByteArray(Charsets.UTF_8))
        return c.iv+c.doFinal(plain)
    }
    fun open(aad:String,bytes:ByteArray)=openBytes(aad,bytes).toString(Charsets.UTF_8)
    internal fun openBytes(aad:String,bytes:ByteArray):ByteArray {
        require(bytes.size>=28)
        val c=requireNotNull(ciphers.get())
        c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes.copyOfRange(0,12)))
        c.updateAAD(aad.toByteArray(Charsets.UTF_8))
        return c.doFinal(bytes,12,bytes.size-12)
    }
    internal fun streamToken(key:String)=if(key.isEmpty())"" else identityToken("stream-v1",key).take(32)
    fun url(source:String,id:String,sealed:ByteArray)=JSONObject(open("media:$source:$id",sealed)).optString("url")
    fun row(m:Media,gen:String,streamKey:String?=null):CatalogRow {
        val payload=JSONObject().put("url",m.url).put("logo",m.logo).put("description",m.description)
            .apply{if(m.artworkAlternatives.isNotEmpty())put("artwork",JSONArray(m.artworkAlternatives.take(2)));m.providerYear?.let{put("providerYear",it)}}.toString()
        val identity=m.identity()
        return CatalogRow(m.source,gen,m.id,m.kind.name,m.title,m.group,m.epgId,m.seriesId,m.season,m.episode,m.hls,seal("media:"+m.source+":"+m.id,payload),m.providerOrder,m.providerAdded,m.releaseDate,releaseYear=identity.year,identityTitle=identity.key,changeToken=identityToken("timeline-payload-v1",m.source,m.kind.name,m.id,payload),streamKey=streamKey?.let(::streamToken))
    }
    fun media(row:VisibleCatalog):Media {
        val j=JSONObject(open("media:"+row.source+":"+row.id,row.sealed))
        return Media(row.id,row.source,row.title,MediaKind.valueOf(row.kind),j.optString("url"),row.category,row.epgId,j.optString("logo"),row.seriesId,j.optString("description"),row.season,row.episode,row.hls,row.providerOrder,row.providerAdded,row.releaseDate,row.firstSeen,j.optJSONArray("artwork")?.let{arr->(0 until minOf(2,arr.length())).map{arr.optString(it)}.filter{it.isNotBlank()}}.orEmpty(),j.optInt("providerYear",-1).takeIf{it in 1800..2199})
    }
    fun guide(source:String,gen:String,p:Programme):ProgrammeRow {
        val id=stableId(source,p.channel,p.start.toString(),p.end.toString(),p.title)
        return ProgrammeRow(source,gen,id,p.channel,p.title,p.start,p.end,seal("guide-details:"+source+":"+id,p.details.encode()))
    }
    /** A guide from before v0.8.3 holds the description alone, until its source is synchronized again. */
    fun programme(p:VisibleProgramme):ProgrammeDetails=runCatching{programmeDetails(open("guide-details:"+p.source+":"+p.id,p.sealed))}
        .getOrElse{ProgrammeDetails(open("guide:"+p.source+":"+p.id,p.sealed))}
}
