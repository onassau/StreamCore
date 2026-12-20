package nl.streamcore

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class LocalProfilesDeviceTest{
    @Test fun directoryPersistsSelectionAndOwnerControls(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val storage="profiles-test-"+UUID.randomUUID()
        val local=ProfileContext.LOCAL
        try{
            val registry=LocalProfiles(context,storage)
            assertEquals(local,registry.read().active)
            val added=registry.save(local,null,"Alex",false).profiles.last()
            assertFalse(added.manageSources)
            assertTrue(runCatching{registry.save(local,null," alex ",true)}.isFailure)
            registry.select(local,added.context)
            val reopened=LocalProfiles(context,storage)
            assertEquals(added,reopened.read().selected)
            assertTrue(runCatching{reopened.save(added.context,null,"Not allowed",true)}.isFailure)
            assertTrue(runCatching{reopened.select(local,local)}.isFailure)
            reopened.select(added.context,local)
            reopened.save(local,added.context,"Alex renamed",true)
            assertTrue(reopened.read().profiles.last().manageSources)
            assertEquals(added.context,reopened.read().profiles.last().context)
            assertTrue(reopened.save(local,local,"Owner",false).selected.manageSources)
        }finally{context.deleteSharedPreferences(storage)}
    }

    @Test fun preferencesAndSeriesObservationsStaySeparate(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val a=ProfileContext(UUID.randomUUID().toString())
        val b=ProfileContext(UUID.randomUUID().toString())
        val parent=Media("series","source","Sample",MediaKind.SERIES,"")
        val episode=Media("episode","source","Sample S1E1",MediaKind.EPISODE,"https://example.test/episode",seriesId=parent.id,season=1,episode=1)
        val observation=observeSeries(parent,listOf(episode),null,1)!!
        val data=mapOf(observation.parent to observation)
        try{
            profilePrefs(context,"player-preferences",a).edit().putBoolean("smart-enabled",false).putString("audio","nl").commit()
            profilePrefs(context,"personal_library",a).edit().putBoolean("history",false).commit()
            BrowsePreferences(context,a).writeDisplay("episodes",BrowseChoice(layout=CatalogLayout.GRID))
            assertFalse(smartPlaybackEnabled(context,a))
            assertTrue(smartPlaybackEnabled(context,b))
            assertEquals("nl",playbackPreferences(context,a).audio)
            assertEquals("",playbackPreferences(context,b).audio)
            assertTrue(profilePrefs(context,"personal_library",b).getBoolean("history",true))
            assertEquals(CatalogLayout.GRID,BrowsePreferences(context,a).readDisplay("episodes").layout)
            assertEquals(CatalogLayout.LIST,BrowsePreferences(context,b).readDisplay("episodes").layout)
            Store(context).saveSeriesObservations(data,a)
            assertEquals(data,Store(context).seriesObservations(a))
            assertTrue(Store(context).seriesObservations(b).isEmpty())
            assertEquals("player-preferences",profileStorageName("player-preferences",ProfileContext.LOCAL))
        }finally{
            for(profile in listOf(a,b)){
                for(base in listOf("player-preferences","personal_library","catalog-browse"))context.deleteSharedPreferences(profileStorageName(base,profile))
                Store(context).saveSeriesObservations(emptyMap(),profile)
            }
        }
    }
}
