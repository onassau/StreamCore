package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class RecommendationTest{
    private fun title(name:String,genres:Set<String> = emptySet(),makers:Set<String> = emptySet(),cast:Set<String> = emptySet(),related:Set<String> = emptySet(),rating:Double?=7.0,source:String="s")=
        TasteTitle(PhysicalCatalogKey(source,name),"MOVIE",name,name,genres,makers,cast,related,rating,500)
    @Test fun strongestReasonIsNamedAndOrdered(){
        val liked=listOf(LikedTitle(title("Dawn",setOf("Drama"),setOf("Maker"),setOf("Actor"),setOf("Suggested")),3.0))
        val all=listOf(title("Genre",setOf("Drama")),title("Other",setOf("Horror")),title("Cast",cast=setOf("Actor")),title("Made",makers=setOf("Maker")),title("Suggested"))
        val result=recommend(liked,all,setOf("Dawn"))
        assertEquals(listOf("Suggested","Made","Cast","Genre"),result.map{it.key.id})
        assertEquals(listOf("Aanbevolen bij Dawn","Maker maakte ook Dawn","Met Actor, net als Dawn","Je kijkt graag Drama"),result.map{it.reason})
    }
    @Test fun likedWatchedAndDuplicateCopiesAreLeftOut(){
        val liked=listOf(LikedTitle(title("Dawn",setOf("Drama")),1.0))
        val result=recommend(liked,listOf(title("Dawn",setOf("Drama"),source="t"),title("Seen",setOf("Drama")),title("New",setOf("Drama")),title("New",setOf("Drama"),source="t")),setOf("Dawn","Seen"))
        assertEquals(listOf(PhysicalCatalogKey("s","New")),result.map{it.key})
        assertTrue(recommend(emptyList(),listOf(title("New",setOf("Drama"))),emptySet()).isEmpty())
    }
    @Test fun oneFavouriteDoesNotFillTheRow(){
        val liked=listOf(LikedTitle(title("A",makers=setOf("Maker A")),3.0),LikedTitle(title("B",makers=setOf("Maker B")),2.0))
        val all=(1..10).map{title("a$it",makers=setOf("Maker A"))}+(1..10).map{title("b$it",makers=setOf("Maker B"))}
        val top=recommend(liked,all,setOf("A","B"),6)
        assertEquals(6,top.size);assertTrue(top.count{it.reason.startsWith("Maker B")}>=2)
        assertEquals("Same input, same order",top,recommend(liked,all.reversed(),setOf("A","B"),6))
    }
    @Test fun aGenreMustBeAClearPreference(){
        val liked=listOf("Drama","Comedy","Crime","War","Music").map{LikedTitle(title("l$it",setOf(it)),1.0)}
        assertTrue(recommend(liked,listOf(title("x",setOf("War")),title("y",setOf("Drama"))),emptySet()).isEmpty())
    }
}
