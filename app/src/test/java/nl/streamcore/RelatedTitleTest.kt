package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class RelatedTitleTest{
    private fun film(id:String,title:String,year:Int?=null)=Media(id,"s",title,MediaKind.MOVIE,url="https://example.invalid/$id",providerYear=year)
    private val item=MetadataRelated("Paper Moonlight","MOVIE",2008)
    @Test fun onlyTheSameYearIsFound(){
        val right=film("b","Paper Moonlight",2008)
        assertEquals(RelatedMatch(right,Availability.AVAILABLE),relatedMatch(item,listOf(film("a","Paper Moonlight"),right)))
        assertEquals(RelatedMatch(null,Availability.MISSING),relatedMatch(item,listOf(film("a","Paper Moonlight",1999))))
        assertEquals(RelatedMatch(null,Availability.MISSING),relatedMatch(item,emptyList()))
    }
    @Test fun anUnknownYearStaysPossibleUntilMetadataKnowsIt(){
        val unknown=film("a","Paper Moonlight");val key=PhysicalCatalogKey("s","a")
        assertEquals(Availability.POSSIBLE,relatedMatch(item,listOf(unknown)).state)
        assertEquals(Availability.AVAILABLE,relatedMatch(item,listOf(unknown),mapOf(key to 2008)).state)
        assertEquals(Availability.MISSING,relatedMatch(item,listOf(unknown),mapOf(key to 1999)).state)
        assertEquals(Availability.POSSIBLE,relatedMatch(item.copy(year=null),listOf(film("b","Paper Moonlight",2008))).state)
        assertEquals(Availability.MISSING,relatedMatch(item.copy(kind="SERIES"),listOf(unknown)).state)
    }
}
