package nl.streamcore

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

class OnScreenPostersTest{
    private fun film(id:String)=Media(id,"s","Voorbeeldfilm $id",MediaKind.MOVIE,url="https://stream.invalid/$id",group="Films")
    private fun at(x:Float,y:Float)=Rect(x,y,x+100f,y+150f)
    @Test fun postersAreAskedInReadingOrder(){
        val shelf=PosterShelf()
        shelf.moved(1,film("below"),at(0f,300f));shelf.moved(2,film("right"),at(120f,0f));shelf.moved(3,film("left"),at(0f,0f))
        assertEquals(listOf("left","right","below"),shelf.visible().map{it.id})
        shelf.moved(1,film("below"),at(0f,-100f))
        assertEquals("After scrolling",listOf("below","left","right"),shelf.visible().map{it.id})
    }
    @Test fun whatLeftTheScreenNoLongerCounts(){
        val shelf=PosterShelf()
        shelf.moved(1,film("a"),at(0f,0f));shelf.moved(2,film("b"),at(0f,200f));shelf.moved(3,film("c"),at(0f,400f))
        shelf.gone(1);shelf.moved(2,film("b"),Rect.Zero)
        assertEquals(listOf("c"),shelf.visible().map{it.id})
        shelf.moved(3,film("d"),at(0f,400f))
        assertEquals("The same place shows another title",listOf("d"),shelf.visible().map{it.id})
    }
    @Test fun whatComesAfterTheScreenIsAskedNext(){
        val films=(0..99).map{film("$it")};val plan=posterPlan(films.subList(4,8),films.subList(6,60),Media::id)
        assertEquals("On screen first, and nothing twice",films.subList(4,60).mapIndexed{i,m->(if(i<4)1 else 2) to m},plan)
        assertTrue("Nothing on screen: a page under another one, or an empty list",posterPlan(emptyList(),films,Media::id).isEmpty())
        // One place of the grid belongs to its header.
        assertEquals((8..57).toList(),afterScreen((0..99).toList(),8,1,50))
        assertEquals("Only the header is on screen",(0..49).toList(),afterScreen((0..99).toList(),0,1,50))
        assertEquals("At the end",emptyList<Int>(),afterScreen((0..9).toList(),10,1,50))
        assertEquals("Not drawn yet",emptyList<Int>(),afterScreen((0..9).toList(),-1,1,50))
    }
    @Test fun farAheadWhenItCostsNothingAndLittleWhenTheBatteryHasToLast(){
        assertEquals("Charger and Wi-Fi",300,lookAheadTitles(charging=true,unmetered=true,saving=false))
        assertEquals("Wi-Fi",150,lookAheadTitles(charging=false,unmetered=true,saving=false))
        assertEquals("Mobile data, also on the charger",50,lookAheadTitles(charging=true,unmetered=false,saving=false))
        assertEquals("Nearly empty",25,lookAheadTitles(charging=false,unmetered=true,saving=true))
        assertEquals("Nearly empty, but charging",300,lookAheadTitles(charging=true,unmetered=true,saving=true))
    }
    @Test fun rowsGiveTheirNextTitlesFirst(){
        val rows=listOf(listOf("a1","a2","a3"),listOf("b1","b2","b3"),listOf("c1","c2","c3","c4","c5","c6"),listOf("d1"))
        val shown=setOf("a1","b1","b2")
        assertEquals("Beside what is in view, then the rows below",listOf("a2","b3","a3","c1","c2","c3","c4","c5","d1"),afterRows(rows,2,shown::contains,20))
        assertEquals("Not further than asked",listOf("a2","b3"),afterRows(rows,2,shown::contains,2))
        assertTrue("No row in view",afterRows(rows,0,shown::contains,20).isEmpty())
    }
    @Test fun theScreenDecidesWhatIsNextInAList(){
        val left=mutableListOf("a","b","c","d")
        assertEquals("c",takeOnScreenFirst(left,setOf("c","d")))
        assertEquals("Scrolled back in between","b",takeOnScreenFirst(left,setOf("b")))
        assertEquals("Nothing on screen: the order of the list","a",takeOnScreenFirst(left,emptySet()))
        assertEquals(listOf("d"),left)
    }
}
