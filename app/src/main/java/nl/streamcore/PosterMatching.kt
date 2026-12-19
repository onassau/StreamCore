package nl.streamcore

import kotlin.math.*
/** Pure local fingerprints, independent of image source, metadata integrations and Android. */
internal data class PosterFingerprint(val hashes:List<Long>,val shape:Int){
    fun encode()= (listOf(shape.toString())+hashes.map{it.toString()}).joinToString(",")
    companion object{
        fun decode(s:String):PosterFingerprint?=runCatching{
            val p=s.split(",");require(p.size==7 || p.size==1+PosterMatching.HASH_COUNT)
            PosterFingerprint(p.drop(1).map{it.toLong()},p.first().toInt().also{require(it in 40..100)})
        }.getOrNull()
    }
}
internal object PosterMatching{
    const val VERSION=2
    // Search only bounded vertical artwork inset/resize variants; never arbitrary patches.
    private val insets=(1..5).flatMap{ listOf(it to 0,0 to it) } + listOf(1 to 1,2 to 2,3 to 3,4 to 4,2 to 1,1 to 2)
    val HASH_COUNT=6+4*insets.size
    const val OFF=0
    const val SHADOW=1
    const val AUTO=2
    private val cosine=Array(8){u->DoubleArray(32){x->cos((2*x+1)*u*PI/64)}}
    /** Input is a 32x32 normalized luminance raster; no full-size bitmap retained. */
    fun fingerprint(gray:DoubleArray,shape:Int):PosterFingerprint?{
        if(gray.size!=1024 || shape !in 40..100 || gray.any{!it.isFinite()})return null
        fun region(top:Int,bottom:Int,crop:Int):List<Long>?{
            val pixels=DoubleArray(1024){i->
                // First remove a possible letterbox/banner inset, then crop the same central region.
                val y=top+(crop+(i/32)*(31-2*crop)/31.0)*(31-top-bottom)/31.0
                val low=y.toInt();val fraction=y-low
                gray[low*32+i%32]*(1-fraction)+gray[min(31,low+1)*32+i%32]*fraction
            }
            val mean=pixels.average()
            val deviation=sqrt(pixels.sumOf{(it-mean)*(it-mean)}/1024)
            if(deviation<18)return null
            // Separable DCT: same coefficients, substantially less work for each inset.
            val horizontal=Array(32){y->DoubleArray(8){u->
                (0..31).sumOf{x->pixels[y*32+x]*cosine[u][x]}
            }}
            val h=DoubleArray(64){i->(0..31).sumOf{y->horizontal[y][i%8]*cosine[i/8][y]}}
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
            return listOf(ph,dh)
        }
        val hashes=mutableListOf<Long>()
        for(crop in listOf(0,3,5))hashes+=region(0,0,crop) ?: return null
        for((top,bottom) in insets){
            // Zero pairs are a sentinel for unsuitable regions, never a successful comparison.
            for(crop in listOf(3,5))hashes+=region(top,bottom,crop) ?: listOf(0L,0L)
        }
        return PosterFingerprint(hashes,shape)
    }
    fun distances(a:PosterFingerprint,b:PosterFingerprint):List<Int>{
        if(abs(a.shape-b.shape)>6 || a.hashes.size !in setOf(6,HASH_COUNT) || b.hashes.size !in setOf(6,HASH_COUNT))return emptyList()
        return a.hashes.take(6).zip(b.hashes.take(6)){x,y->java.lang.Long.bitCount(x xor y)}
    }
    /** Both central regions at the SAME bounded alignment must agree.
     * Symmetric comparison handles banner above or below a resized poster. */
    private fun aligned(a:PosterFingerprint,b:PosterFingerprint,strong:Boolean,strict:Boolean=false):Boolean{
        if(b.hashes.size!=HASH_COUNT)return false
        return insets.indices.any{j->
            val offset=6+4*j
            val d=(0..3).map{i->java.lang.Long.bitCount(a.hashes[2+i] xor b.hashes[offset+i])}
            (0..3).all{i->b.hashes[offset+i]!=0L && d[i]<=when{strict->4;strong && i%2==1->6;else->10}} &&
                (!strong || d.sum()<=if(strict)12 else 26)
        }
    }
    fun strong(a:PosterFingerprint,b:PosterFingerprint):Boolean{
        val d=distances(a,b)
        return d.size==6 && (
            (d[0]<=18 && d[1]<=14 && (0..2).count{d[it*2]<=4 && d[it*2+1]<=4}>=2) ||
            (d[0]<=18 && d[1]<=16 && (aligned(a,b,true)||aligned(b,a,true))) ||
            (d[0]<=32 && d[1]<=10 && (aligned(a,b,true,true)||aligned(b,a,true,true))))
    }
    fun possible(a:PosterFingerprint,b:PosterFingerprint):Boolean{
        val d=distances(a,b)
        return d.size==6 && (strong(a,b) || (0..2).count{d[it*2]<=10 && d[it*2+1]<=10}>=2 ||
            aligned(a,b,false)||aligned(b,a,false))
    }
}
