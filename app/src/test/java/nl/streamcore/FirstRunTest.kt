package nl.streamcore

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FirstRunTest{
    private val assets=File("src/main/assets")
    private val codes=AppLanguage.tongues(assets.resolve("i18n/languages.json").readText()).map{it.code}
    private fun book(code:String)=HelpBook.parse(assets.resolve("help/$code.json").readText())
    private val source=File("src/main/java/nl/streamcore").walk().filter{it.extension=="kt"}.joinToString("\n"){it.readText()}

    @Test fun everyLanguageExplainsTheSameThings(){
        val first=book(AppLanguage.SOURCE)
        for(code in codes){
            val b=book(code)
            assertEquals(first.topics.keys,b.topics.keys)
            assertEquals(first.topics.mapValues{it.value.steps.size},b.topics.mapValues{it.value.steps.size})
            assertEquals(first.tour.map{it.screen to it.topic},b.tour.map{it.screen to it.topic})
            for(s in b.topics.values.flatMap{it.steps}+b.tour.map{it.step}){assertTrue(s.title,s.title.length in 2..40);assertTrue(s.text,s.text.length in 10..200)}
        }
    }
    @Test fun everythingThatCanBeTappedHasAnExplanation(){
        val topics=book("nl").topics.keys
        val used=Regex("""helpTopic\(([^\n]{0,120})""").findAll(source).flatMap{Regex(""""([a-z][a-z.-]+[a-z])"""").findAll(it.groupValues[1].substringBefore(").")).map{m->m.groupValues[1]}}.toSet()
        assertEquals(emptySet<String>(),used-topics)
        for(s in listOf("connections","movies","series","tv","library"))assertTrue(s,"tab.$s" in topics)
        for(s in listOf("connections","movies","series","tv","guide","library"))assertTrue(s,"screen.$s" in topics)
        for(t in topics.filter{!it.startsWith("tab.") && !it.startsWith("screen.")})assertTrue(t,"\"$t\"" in source)
        for(t in book("nl").tour){assertTrue(t.topic,t.topic==null || t.topic in topics);assertTrue(t.screen in listOf(null,"connections","movies","series","tv","guide","library","discover"))}
    }
    @Test fun largeThenSmallAndFromTopToBottom(){
        fun topic(id:String,parts:List<String>?=null)=id to HelpTopic(id,listOf(HelpStep(id,"text")),parts)
        val book=HelpBook(mapOf(topic("rail"),topic("title"),topic("swipe"),topic("card")),emptyList())
        val spots=listOf(HelpSpot("card",60f,300f),HelpSpot("card",60f,10f),HelpSpot("swipe",12f,200f),HelpSpot("title",10f,10f),HelpSpot("unknown",0f,0f))
        assertEquals(listOf("rail","title","swipe","card"),helpStory(book,book.topics.getValue("rail"),spots).map{it.first.title})
        assertEquals(10f,helpStory(book,book.topics.getValue("rail"),spots).last().second!!.left)
        assertEquals(listOf("rail","card"),helpStory(book,HelpTopic("rail",listOf(HelpStep("rail","t")),listOf("card")),spots).map{it.first.title})
        assertEquals(listOf("rail"),helpStory(book,HelpTopic("rail",listOf(HelpStep("rail","t")),emptyList()),spots).map{it.first.title})
        assertEquals(HelpBook.MAX_STEPS,helpStory(book,HelpTopic("rail",List(12){HelpStep("$it","t")}),spots).size)
        assertEquals(6000,helpMillis(HelpStep("a","b",6)));assertEquals(4000,helpMillis(HelpStep("a","b")));assertEquals(12000,helpMillis(HelpStep("a","b".repeat(900))))
    }
    /** The files use the format of an export, so a wrong name or value would stop the first start. */
    @Test fun presetsMatchTheSettingsThatExist(){
        val names=File("src/main/java/nl/streamcore/PortableSettings.kt").readText()
        val files=assets.resolve("presets").listFiles()!!
        assertEquals(setOf("automatic.json","bare.json")+codes.map{"language-$it.json"},files.map{it.name}.toSet())
        for(f in files)PortableSettings.check(JSONObject(f.readText()),f.name)
        assertTrue(names.contains("fun check"))
        val dutch=JSONObject(assets.resolve("presets/language-nl.json").readText()).getJSONObject("settings").getJSONObject("player-preferences")
        assertEquals(listOf("","en","en","nl",false),listOf("audio","audio2","text","text2","textOff").map(dutch::get))
    }
    @Test fun judgedTitlesReturnAfterTheChosenPeriod(){
        val now=java.time.Instant.parse("2026-12-26T12:00:00Z").toEpochMilli()
        assertEquals(0L,judgedSince(now,null))
        assertEquals("2026-09-26T12:00:00Z",java.time.Instant.ofEpochMilli(judgedSince(now,3)).toString())
        assertEquals(listOf(15,30,50,100),SwipeOptions.SIZES);assertEquals(15,SwipeOptions().maximum)
    }
    @Test fun theStandardSettingsAreTheOnesThatWereAgreed(){
        assertEquals(setOf("3","4"),DEFAULT_PAUSED)
        assertEquals(300,MetadataPreferences.DEFAULT_INTERVAL)
    }
}
