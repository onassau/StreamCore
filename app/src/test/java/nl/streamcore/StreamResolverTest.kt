package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class StreamResolverTest {
    private val now=1_800_000_000_000L
    private val a=Media("a","A","Film (2024)",MediaKind.MOVIE,"https://example.test/a")
    private val b=a.copy(id="b",source="B",url="https://example.test/b")
    private val sources=listOf(Source("A","A","https://example.test"),Source("B","B","https://example.test"))
    private val current=LocalStreamVersion(a,LocalVersionConfidence.CURRENT)
    private val second=LocalStreamVersion(b,LocalVersionConfidence.CONFIRMED)
    private val base=listOf(current,second)
    private val hd=StreamTrackSnapshot(now,listOf("nld"),listOf("eng"),1080,false,"AAC",2,3_000_000,true)
    private val uhd=StreamTrackSnapshot(now,listOf("en"),emptyList(),2160,true,"E-AC-3",6,15_000_000,true)
    private fun tracks(x:StreamTrackSnapshot=hd,y:StreamTrackSnapshot=uhd)=mapOf(streamTrackKey(a) to x,streamTrackKey(b) to y)
    private fun sample(m:Media,outcome:PlaybackOutcome)=PlaybackSample(streamTrackKey(m),providerSampleKey(m.source),now,outcome)
    private fun ranks(v:List<LocalStreamVersion> =base,p:PlaybackPreferences=PlaybackPreferences(),
        t:Map<String,StreamTrackSnapshot> =emptyMap(),s:List<PlaybackSample> = emptyList(),
        snapshots:Map<String,Snapshot> =emptyMap(),resume:Map<String,Long> =emptyMap())=
        rankStreams(v,sources,snapshots,resume,p,PlaybackEvidence(t,s),now)

    @Test fun noAddonOrEvidenceKeepsCurrentOnTies(){
        val result=ranks(v=base.reversed())
        assertEquals(a,result.single{it.recommended}.media)
        assertTrue(result.all{it.score==50})
        assertEquals(b,ranks(resume=mapOf("b" to 42000L)).first().media)
        assertTrue(ranks(v=listOf(second)).isEmpty())
    }

    @Test fun languagePreferencesAreActualTracksNotCountryTags(){
        val p=PlaybackPreferences(audio="nl-NL",subtitles="en")
        val result=ranks(p=p,t=tracks(uhd,hd))
        assertEquals(b,result.first().media)
        assertTrue(result.first().reasons.containsAll(listOf("Audio NL","Ondertiteling EN")))
        assertEquals(50,ranks(v=listOf(current.copy(media=a.copy(title="NL | Film (2024)"))),p=p).single().score)
        assertEquals(50,ranks(p=p,t=tracks(hd.copy(observedAt=now-7*86_400_000L),uhd.copy(observedAt=now+1))).first().score)
    }

    @Test fun explicitCategoryClaimsAndChoiceBonusRespectPreferences(){
        val prefs=PlaybackPreferences(audio2="en",subtitles="en")
        val labelled=current.copy(media=a.copy(group="NL | VIDEOLAND NL GESPROKEN"))
        val result=ranks(v=listOf(labelled,second),p=prefs)
        assertEquals(b,result.first().media)
        assertTrue(result.last().reasons.any{it.contains("provider")})
        val compliant=hd.copy(audio=listOf("en"),subtitles=listOf("en"))
        val many=uhd.copy(audio=listOf("nl","de","fr","es","it","tr","ja","ko","pt","ar"),
            subtitles=listOf("nl","de","fr","es","it","tr","ja","ko","pt","ar"))
        val ranked=ranks(p=prefs,t=tracks(compliant,many),resume=mapOf("b" to 42000L))
        assertEquals(a,ranked.first().media)
        assertTrue(ranked.first().score!!>=ranked.last().score!!)
        assertTrue(ranked.last().reasons.contains("Extra taalkeuze"))
        assertEquals(b,ranks(p=prefs,t=tracks(compliant.copy(supported=false),many)).first().media)
        assertTrue(ranks(t=tracks(hd,hd.copy(audio=listOf("nl","de","fr")))).first().media==b)
    }

    @Test fun firstLanguageBeatsFallbackAndOriginalIsResolvedLocally(){
        val en=hd.copy(audio=listOf("en"),subtitles=listOf("en"))
        val nl=hd.copy(audio=listOf("nl"),subtitles=listOf("nl"))
        val prefs=PlaybackPreferences(audio="en",audio2="original",subtitles="en",subtitles2="nl",original="nl")
        val result=ranks(p=prefs,t=tracks(nl,en))
        assertEquals(b,result.first().media)
        assertEquals(13,result.first().score!!-result.last().score!!)
        assertEquals(listOf("en","nl"),preferredLanguageOrder("en","original","nl"))
        assertEquals(listOf("en"),preferredLanguageOrder("original","en",null))
        assertEquals(listOf("en"),preferredLanguageOrder("en","original","en"))
        assertEquals(emptyList<String>(),preferredLanguageOrder("","",null))
    }

    @Test fun qualityDataSaverAndNetworkHeadroomMakeDifferentChoices(){
        val quality=PlaybackPreferences(PlaybackProfile.QUALITY,hdrDisplay=true)
        assertEquals(b,ranks(p=quality,t=tracks()).first().media)
        assertEquals(a,ranks(p=PlaybackPreferences(PlaybackProfile.ECONOMY),t=tracks()).first().media)
        val network=sample(a,PlaybackOutcome.SMOOTH).copy(key="other",bandwidth=8_000_000L)
        assertEquals(a,ranks(p=quality,t=tracks(),s=listOf(network)).first().media)
        assertEquals(b,ranks(p=quality,t=tracks(),s=listOf(network.copy(time=now-120_000L))).first().media)
        assertTrue(ranks(p=quality,t=tracks()).first().reasons.contains("E-AC-3 5.1"))
        assertEquals(a,ranks(p=PlaybackPreferences(hdrDisplay=false),t=tracks()).first().media)
    }

    @Test fun weakTitleHintIsLabelledAndDoesNotOverrideMeasurements(){
        val advertised=second.copy(media=b.copy(title="Film (2024) [4K]"))
        val versions=listOf(current,advertised)
        assertTrue(ranks(v=versions).first().reasons.any{it.contains("volgens titel")})
        assertEquals(a,ranks(v=versions,t=tracks(uhd,hd)).first().media)
    }

    @Test fun providerAndStreamHistoryStaySeparate(){
        val stalled=sample(a,PlaybackOutcome.STALLED)
        assertEquals(b,ranks(s=listOf(stalled)).first().media)
        assertEquals(a,ranks(s=listOf(stalled.copy(key="one"))).first().media)
        assertEquals(b,ranks(s=listOf(stalled.copy(key="one"),stalled.copy(key="two"))).first().media)
        assertEquals(a,ranks(s=listOf(stalled.copy(time=now-8*86_400_000L))).first().media)
        assertEquals(a,ranks(s=listOf(sample(b,PlaybackOutcome.DECODER)),t=tracks()).first().media)
        assertEquals(a,ranks(t=tracks(hd,uhd.copy(supported=false))).first().media)
        assertEquals(b,ranks(s=listOf(sample(a,PlaybackOutcome.FAILED))).first().media)
    }

    @Test fun provisionalRejectedOutsideWrongYearAndUnsafeVersionsAreNeverRanked(){
        for(confidence in listOf(LocalVersionConfidence.POSSIBLE,LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)){
            assertEquals(a,ranks(v=listOf(current,second.copy(confidence=confidence)),t=tracks()).single().media)
        }
        for(ineligible in listOf(second.copy(outsideFilters=true),second.copy(media=b.copy(title="Film (1999)")),
            second.copy(media=b.copy(title="Andere film (2024)")),second.copy(media=b.copy(kind=MediaKind.SERIES)),
            second.copy(media=b.copy(source="unknown")),second.copy(media=b.copy(url="http://example.test/clear")))){
            assertEquals(a,ranks(v=listOf(current,ineligible),t=tracks()).single().media)
        }
        assertEquals(b,ranks(v=listOf(current,second.copy(confidence=LocalVersionConfidence.USER_CONFIRMED)),t=tracks()).first().media)
        assertTrue(rankStreams(base,sources.map{it.copy(enabled=false)},emptyMap(),emptyMap(),PlaybackPreferences(),PlaybackEvidence(),now).isEmpty())
    }

    @Test fun fullAndExpiredAccountsAreBlockedAndStaleCountsDoNotLockPlayback(){
        val full=Account("Active",2,2,null,now)
        val expired=full.copy(active=0,expiry=now-1)
        assertNotNull(accountBlock(full,now))
        assertNotNull(accountBlock(expired,now))
        assertNotNull(accountBlock(full.copy(status="Disabled",active=0),now))
        assertNull(accountBlock(full.copy(checked=now-60_000),now))
        assertNull(accountBlock(full.copy(maximum=0),now))
        assertNull(accountBlock(null,now))
        val accounts=mapOf("A" to Snapshot(account=full),"B" to Snapshot(account=expired))
        assertTrue(ranks(snapshots=accounts).none{it.recommended || it.score!=null})
        assertEquals(b,ranks(snapshots=accounts-"B").first().media)
    }

    @Test fun startupSeekAndTransientBufferingDoNotCountAsStalls(){
        val session=PlaybackSession(now)
        session.buffer(100)
        assertFalse(session.isStall(9000))
        session.started(10000)
        session.buffer(11000)
        session.seek(11001)
        assertFalse(session.isStall(15000))
        session.started(15500)
        session.buffer(18000)
        assertFalse(session.isStall(19000))
        assertTrue(session.isStall(20600))
        assertTrue(session.accept(PlaybackOutcome.SMOOTH))
        assertFalse(session.accept(PlaybackOutcome.SMOOTH))
        assertTrue(session.accept(PlaybackOutcome.STALLED))
        assertFalse(session.accept(PlaybackOutcome.SMOOTH))
        assertTrue(session.accept(PlaybackOutcome.FAILED))
    }
}
