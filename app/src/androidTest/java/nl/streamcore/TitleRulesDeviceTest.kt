package nl.streamcore

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TitleRulesDeviceTest{
    @Test fun ownerApprovalPersistsAndGuestCannotChangeIt(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val storage="title-test-"+UUID.randomUUID()
        val profiles="profile-test-"+UUID.randomUUID()
        try{
            val rules=TitleRulePreferences(context,storage,profiles)
            val registry=LocalProfiles(context,profiles)
            assertTrue(rules.read().isEmpty())
            assertTrue(rules.set("XYZ",true))
            assertEquals(setOf("XYZ"),TitleRulePreferences(context,storage,profiles).read())
            val guest=registry.save(ProfileContext.LOCAL,null,"Guest",false).profiles.last().context
            registry.select(ProfileContext.LOCAL,guest)
            assertFalse(rules.set("XYZ",false))
            assertEquals(setOf("XYZ"),rules.read())
            registry.select(guest,ProfileContext.LOCAL)
            assertTrue(rules.set("XYZ",false))
            assertTrue(rules.read().isEmpty())
        }finally{
            context.deleteSharedPreferences(storage)
            context.deleteSharedPreferences(profiles)
        }
    }
}
