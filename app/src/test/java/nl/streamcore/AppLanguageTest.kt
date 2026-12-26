package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AppLanguageTest{
    private val folder=File("src/main/assets/i18n")
    private val languages=AppLanguage.tongues(folder.resolve("languages.json").readText())
    private fun dictionary(code:String)=AppLanguage.dictionary(folder.resolve("$code.json").readText())
    private val sources=File("src/main/java/nl/streamcore").walk().filter{it.extension=="kt"}.associate{it.name to it.readText()}
    private val call=Regex("""\btr\("((?:[^"\\]|\\.)*)"""")
    private fun plain(literal:String)=literal.replace("\\n","\n").replace("\\t","\t").replace("\\\"","\"").replace("\\$","$").replace("\\\\","\\")
    private fun holes(text:String)=Regex("""\{(\d+)\}""").findAll(text).map{it.groupValues[1]}.sorted().toList()
    private val texts=sources.values.flatMap{s->call.findAll(s).map{plain(it.groupValues[1])}}.toSet()

    @Test fun everyTextOfTheAppExistsInEveryLanguage(){
        assertTrue(texts.size>1500)
        for(l in languages.filter{it.code!=AppLanguage.SOURCE}){
            val words=dictionary(l.code)
            assertEquals("Missing in ${l.code}.json",emptyList<String>(),(texts-words.keys).sorted())
            assertEquals("Different {n} in ${l.code}.json",emptyList<String>(),words.filter{(k,v)->holes(k)!=holes(v)}.keys.sorted())
            assertTrue(words.values.none{it.isBlank()})
        }
    }
    /** Names in an enum are translated through a getter; the text itself stands in the enum. */
    @Test fun namesInEnumsAreTranslatedToo(){
        val names=(SettingsPageId.entries.map{it.title}+SettingsGroup.entries.map{it.title}+BrowseSort.entries.flatMap{listOf(it.label,it.shortLabel)}+CardDensity.entries.map{it.label}+
            CatalogRailMode.entries.map{it.label}+Availability.entries.map{it.label}+AvailabilityFilter.entries.map{it.label}+CollectionSort.entries.map{it.label}+
            CollectionSourceType.entries.map{it.label}+CalendarState.entries.map{it.label}+SeriesOrder.entries.map{it.label}+SeriesSort.entries.map{it.label}+SeriesWatch.entries.map{it.label}+
            LivePresence.entries.map{it.label}+LibrarySection.entries.map{it.label}+SeriesCheck.entries.map{it.label}+PlaybackProfile.entries.map{it.label}+StreamToRoute.entries.map{it.label}+
            AddedPeriod.entries.map{it.label}+RealMatchStatus.entries.map{it.description}+parseGenreRules(defaultGenreRulesText).orEmpty().map{it.label}).toSet()
        for(l in languages.filter{it.code!=AppLanguage.SOURCE})assertEquals(emptyList<String>(),(names-dictionary(l.code).keys).sorted())
    }
    /** A text that nobody uses any more is a leftover of an earlier version. */
    @Test fun noLeftovers(){
        val all=sources.values.joinToString("\n")
        for(l in languages.filter{it.code!=AppLanguage.SOURCE})assertEquals(emptyList<String>(),dictionary(l.code).keys.filter{it !in texts && it !in all}.sorted())
    }
    @Test fun dutchIsTheTextInTheCodeAndArgumentsKeepTheirPlace(){
        assertEquals("nl",AppLanguage.code)
        assertEquals("Deel 3 van 8",tr("Deel {0} van {1}",3,8))
        assertEquals("a {1} {x}",tr("{0} {1} {x}","a"))
        assertEquals("{0}",tr("{0}"))
        assertEquals("{1} x",tr("{0} x","{1}"))
        assertEquals(listOf("nl","en"),languages.map{it.code})
    }
}
