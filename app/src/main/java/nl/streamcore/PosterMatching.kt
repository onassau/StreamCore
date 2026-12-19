package nl.streamcore

import kotlin.math.*
/** Pure local fingerprints, independent of image source, metadata integrations and Android. */
internal data class PosterFingerprint(val hashes:List<Long>,val shape:Int){
    fun encode()= (listOf(shape.toString())+hashes.map{it.toString()}).joinToString(",")
    companion object{
        fun decode(s:String):PosterFingerprint?=runCatching{
            val p=s.split(",");require(p.size==7)
            PosterFingerprint(p.drop(1).map{it.toLong()},p.first().toInt().also{require(it in 40..100)})
        }.getOrNull()
    }
}
internal object PosterMatching{
    const val VERSION=1
    const val OFF=0
    const val SHADOW=1
    const val AUTO=2
    private val cosine=Array(8){u->DoubleArray(32){x->cos((2*x+1)*u*PI/64)}}
    /** Input is a 32x32 normalized luminance raster; no full-size bitmap retained. */
    fun fingerprint(gray:DoubleArray,shape:Int):PosterFingerprint?{
        if(gray.size!=1024 || shape !in 40..100 || gray.any{!it.isFinite()})return null
        val hashes=mutableListOf<Long>()
        for(crop in listOf(0,3,5)){
            val pixels=DoubleArray(1024){i->
                val y=crop+(i/32)*(31-2*crop)/31.0
                val low=y.toInt();val fraction=y-low
                gray[low*32+i%32]*(1-fraction)+gray[min(31,low+1)*32+i%32]*fraction
            }
            val mean=pixels.average()
            val deviation=sqrt(pixels.sumOf{(it-mean)*(it-mean)}/1024)
            if(deviation<18)return null
            val h=DoubleArray(64)
            for(v in 0..7)for(u in 0..7){
                var sum=0.0
                for(y in 0..31)for(x in 0..31)sum+=pixels[y*32+x]*cosine[u][x]*cosine[v][y]
                h[v*8+u]=sum
            }
            val median=h.drop(1).sorted()[31]
            var ph=0L;var dh=0L
            for(i in 1..63)if(h[i]>median)ph=ph or (1L shl i)
            for(y in 0..7)for(x in 0..7){
                fun block(col:Int):Double{
                    val sx=col*28/8;var sum=0.0
                    for(dy in 0..3)for(dx in 0..3)sum+=pixels[(y*4+dy)*32+sx+dx]
                    return sum
                }
                if(block(x)>block(x+1))dh=dh or (1L shl (y*8+x))
            }
            if(java.lang.Long.bitCount(dh) !in 8..56)return null
            hashes+=ph;hashes+=dh
        }
        return PosterFingerprint(hashes,shape)
    }
    fun distances(a:PosterFingerprint,b:PosterFingerprint):List<Int>{
        if(abs(a.shape-b.shape)>6 || a.hashes.size!=6 || b.hashes.size!=6)return emptyList()
        return a.hashes.zip(b.hashes){x,y->java.lang.Long.bitCount(x xor y)}
    }
    /** Two independently sized regions must agree on BOTH hashes; full region also bounded.
     * Thresholds are deliberately conservative until representative device UAT. */
    fun strong(a:PosterFingerprint,b:PosterFingerprint):Boolean{
        val d=distances(a,b)
        return d.size==6 && d[0]<=18 && d[1]<=14 && (0..2).count{d[it*2]<=4 && d[it*2+1]<=4}>=2
    }
    fun possible(a:PosterFingerprint,b:PosterFingerprint):Boolean{
        val d=distances(a,b)
        return d.size==6 && (0..2).count{d[it*2]<=10 && d[it*2+1]<=10}>=2
    }
}
