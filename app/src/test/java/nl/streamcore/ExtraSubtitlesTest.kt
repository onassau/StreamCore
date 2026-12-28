package nl.streamcore

import nl.streamcore.ipc.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.UUID
import javax.crypto.spec.SecretKeySpec

class ExtraSubtitlesTest{
    @get:Rule val folder=TemporaryFolder()
    private fun film(title:String="Voorbeeld",group:String="",id:String="1")=Media(id,"source",title,MediaKind.MOVIE,"https://example.invalid/1",group)
    private fun offer(language:String,release:String="",source:String="a",hearing:Boolean=false,forced:Boolean=false,machine:Boolean=false,downloads:Int?=null)=SubtitleOffer(UUID.randomUUID().toString(),source,language,release,hearing,forced,machine,downloads)
    private fun cue(from:Long,to:Long,text:String="x")=SubtitleCue(from,to,text)

    @Test fun everyLanguageHasAFlagAndAName(){
        assertEquals("🇳🇱",languageFlag("nld"));assertEquals("🇬🇧",languageFlag("en"));assertEquals("🇧🇷",languageFlag("pt-BR"));assertEquals("🇵🇹",languageFlag("por"))
        assertNull(languageFlag("und"));assertNull(languageFlag(null));assertEquals("Uit",flagged("off","Uit"))
        assertEquals("sv",subtitleLanguage("swe"));assertEquals("no",subtitleLanguage("nob"))
        for(l in subtitleLanguages){assertTrue(l,SubtitlesWire.language.matches(l));assertEquals(l,subtitleLanguage(l));assertTrue(subtitleLanguageName(l)!=l)}
        assertTrue(languageOptions().map{it.first}.filter{it.isNotEmpty()}.all{it in subtitleLanguages})
    }
    @Test fun onlyWhatIsNotUnderstoodGetsSubtitles(){
        val dutch=listOf("nl")
        assertTrue(alreadyUnderstood(film(),dutch,"nld",null));assertFalse(alreadyUnderstood(film(),dutch,"eng","nl"))
        assertTrue("Unknown sound, Dutch film",alreadyUnderstood(film(),dutch,null,"nl"));assertFalse(alreadyUnderstood(film(),dutch,"und","en"));assertFalse(alreadyUnderstood(film(),dutch,null,null))
        assertTrue(alreadyUnderstood(film("Voorbeeld (NL SUBS)"),dutch,"en","en"));assertTrue(alreadyUnderstood(film("Voorbeeld [NL GESPROKEN]"),dutch,null,"en"))
        assertFalse("A bare label proves nothing",alreadyUnderstood(film("NL | Voorbeeld"),dutch,"en","en"))
        assertFalse("Dubbed in another language",alreadyUnderstood(film("Voorbeeld [DE AUDIO]"),dutch,null,"nl"))
    }
    @Test fun theBestSubtitlesComeFirst(){
        val rows=listOf(offer("en","A.WEB-DL",downloads=900),offer("nl","A.BluRay",downloads=500),offer("nl","A.WEB-DL.1080p",downloads=5),offer("nl","A.WEBRip",machine=true,downloads=999),offer("nl","A.WEBRip",hearing=true),offer("nl","A",forced=true))
        assertEquals(listOf(2,1,4,3,5,0),rankedSubtitles(rows,listOf("nl","en"),"Film 1080p WEB-DL",false,listOf("a")).map(rows::indexOf))
        assertEquals(4,rows.indexOf(rankedSubtitles(rows,listOf("nl"),"Film",true,listOf("a")).first()))
        val two=listOf(offer("nl",source="a",downloads=9),offer("nl",source="b"));assertEquals("b",rankedSubtitles(two,listOf("nl"),"",false,listOf("b","a")).first().source)
        assertTrue(releaseFit("Film Extended BluRay","film.extended.bdrip")>releaseFit("Film Extended BluRay","film.bdrip"))
    }
    @Test fun filtersCombine(){
        val f=SubtitleFilter();assertTrue(f.accepts(offer("nl",hearing=true)));assertFalse(f.accepts(offer("nl",machine=true)));assertTrue(f.copy(machine=true).accepts(offer("nl",machine=true)))
        assertFalse(f.copy(withoutHearing=true).accepts(offer("nl",hearing=true)));assertFalse(f.copy(forcedOnly=true).accepts(offer("nl")));assertFalse(f.copy(source="b").accepts(offer("nl")))
    }
    @Test fun aSourceThatFailedOnceIsNotCalledEmpty(){
        val a=FinderResult().plus(listOf("nl"),SubtitleOffers(emptyList(),mapOf("a" to "limit","b" to "none"))).plus(listOf("en"),SubtitleOffers(listOf(offer("en",source="b")),mapOf("a" to "none","b" to "ok")))
        assertEquals(mapOf("a" to "limit","b" to "ok"),a.outcomes);assertEquals(setOf("nl","en"),a.offers.keys);assertEquals(1,a.offers.getValue("en").size)
        assertNull(outcomeText("none","A"));for(o in listOf("failed","limit","account"))assertTrue(outcomeText(o,"A")!!.contains("A"))
    }
    @Test fun linesOnScreenFollowTheClock(){
        val cues=listOf(cue(1000,3000,"a"),cue(2000,4000,"b"),cue(9000,9500,"c"))
        fun at(ms:Long)=cuesAt(cues,ms).joinToString(""){it.text}
        assertEquals(listOf("","a","ab","b","","c",""),listOf(0L,1000,2500,3000,4000,9100,9500).map(::at));assertEquals(0,cuesAt(emptyList(),5).size)
    }
    @Test fun theChoiceIsKeptSealedPerProfileAndTitle(){
        val dir=folder.root.resolve("s");val shelf=SubtitleShelf(dir,CatalogCrypto(SecretKeySpec(ByteArray(32){it.toByte()},"AES")));val me=ProfileContext.LOCAL
        val s=ExtraSubtitle("nl","Bron","Voorbeeld.WEB",false,false,listOf(cue(1000,2000,"Geheime zin")),delay=500)
        shelf.keep(me,film(),s);assertEquals(KeptSubtitle.Text(s),shelf.read(me,film()));assertNull(shelf.read(ProfileContext("kind"),film()));assertNull(shelf.read(me,film(id="2")))
        assertTrue(dir.listFiles()!!.all{f->"Geheime" !in f.readText() && "source" !in f.name})
        shelf.keep(me,film(),null);assertEquals(KeptSubtitle.Off,shelf.read(me,film()))
        dir.listFiles()!!.single().writeText("damaged");assertNull(shelf.read(me,film()));assertEquals(0,dir.listFiles()!!.size)
        repeat(SubtitleShelf.MAX_FILES+5){shelf.keep(me,film(id="$it"),null)};assertEquals(SubtitleShelf.MAX_FILES,dir.listFiles()!!.size)
        shelf.clear();assertEquals(0,dir.listFiles()!!.size)
    }
    @Test fun theOrderOfTheSourcesSurvivesAnAbsentOne(){
        fun s(id:String)=SubtitleSourceInfo(id,id,"",true)
        assertEquals(listOf("b","a","c"),orderedSubtitleSources(listOf("x","b"),listOf(s("a"),s("b"),s("c"))).map{it.id})
    }
}
