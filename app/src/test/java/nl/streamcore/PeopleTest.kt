package nl.streamcore

import nl.streamcore.ipc.*
import org.junit.Assert.*
import org.junit.Test

class PeopleTest{
    private val now=releaseMillis("2026-12-27")!!
    private fun entry(id:String,state:Availability,released:String?="2010-01-01",kind:String="MOVIE")=WorkEntry(PersonTitle(id,kind,"Titel $id",released=released),"ref$kind$id",state,releaseMillis(released))
    private fun shelf(vararg entries:WorkEntry,films:Int=0,series:Int=0)=PersonShelf.of(entries.toList(),PersonWork(entries.map{it.title},films,series,"Bron"),now)

    @Test fun onlyWhatIsCertainIsAvailableAndOnlyWhatIsOutCounts(){
        val s=shelf(entry("1",Availability.AVAILABLE),entry("2",Availability.POSSIBLE),entry("3",Availability.MISSING),entry("4",Availability.SOON,"2030-01-01"),entry("5",Availability.MISSING,null),
            entry("6",Availability.AVAILABLE,null),entry("1",Availability.AVAILABLE,kind="SERIES"))
        assertEquals(WorkCount(2,4),s.films);assertEquals(WorkCount(1,1),s.series);assertEquals("Bron",s.attribution)
        assertEquals(2,s.counts().size);assertTrue(s.counts()[0].endsWith(" 2/4"));assertTrue(s.counts()[1].endsWith(" 1/1"))
    }
    @Test fun titlesBeyondTheLimitStillCount(){assertEquals(WorkCount(1,41),shelf(entry("1",Availability.AVAILABLE),films=40).films)}
    @Test fun aKindWithoutWorkIsLeftOut(){
        assertEquals(1,shelf(entry("1",Availability.MISSING)).counts().size);assertTrue(shelf().counts().isEmpty());assertTrue(shelf().countsInWords().isEmpty())
    }
    @Test fun somebodyWithTwoJobsIsOnePersonWithBoth(){
        val people=creditedPeople("P",listOf(MetadataCredit("A","Director","1"),MetadataCredit("B","Writer"),MetadataCredit("A","Writer","1","/a.jpg"),MetadataCredit("A","Editor","2")))
        assertEquals(listOf("1",null,"2"),people.map{it.id});assertEquals(listOf("Director","Writer"),people[0].roles);assertEquals("/a.jpg",people[0].photo)
    }
    @Test fun creditsKeepTheirReferenceAndNamesSurviveABadOne(){
        val e=MetadataExtended(cast=listOf(MetadataCredit("A","Rol","12","/a.jpg"),MetadataCredit("B","")))
        assertEquals(e,MetadataExtendedCodec.parse(MetadataExtendedCodec.encode(e)))
        val odd=MetadataExtendedCodec.parse("""{"cast":[{"name":"A","role":"Rol","person":"../7","photo":"${"x".repeat(900)}"}]}""")!!.cast.single()
        assertEquals("A",odd.name);assertNull(odd.person);assertNull(odd.photo)
        // What an older add-on sent.
        assertEquals(listOf(MetadataCredit("A","Rol")),MetadataExtendedCodec.parse("""{"cast":[{"name":"A","role":"Rol"}]}""")!!.cast)
    }
    @Test fun aFullListOfCreditsFits(){
        val c={n:Int->(1..n).map{MetadataCredit("N".repeat(60),"R".repeat(60),"1234567890","/"+"p".repeat(40)+".jpg")}}
        assertNotNull(MetadataExtendedCodec.parse(MetadataExtendedCodec.encode(MetadataExtended(cast=c(30),crew=c(20)))))
    }
    @Test fun initialsAreOfTheFirstAndLastName(){assertEquals(listOf("MV","TM","C",""),listOf("Mira Valkenhorst","Theo van der Marlowe","Cher","123").map(::initials))}
}
