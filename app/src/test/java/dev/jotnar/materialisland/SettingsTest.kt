package dev.jotnar.materialisland

import dev.jotnar.materialisland.data.AppRule
import dev.jotnar.materialisland.data.GlanceView
import dev.jotnar.materialisland.data.IslandSettings
import dev.jotnar.materialisland.data.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsTest {
    private fun decode(json: String) = SettingsStore.decode(json)

    @Test fun oldJsonKeepsItsValuesAndDefaultsTheRest() {
        val s = decode("""{"wingDp": 80, "haptics": false, "goneInSomeVersion": 3}""")
        assertEquals(IslandSettings(wingDp = 80f, haptics = false), s)
    }

    @Test fun removedFinanceViewDoesNotLoseTheOtherSettings() {
        val kept = GlanceView.entries.first()
        val s = decode("""{"wingDp": 80, "glanceViews": ["FINANCE", "${kept.name}"]}""")
        assertEquals(IslandSettings(wingDp = 80f, glanceViews = listOf(kept)), s)
    }

    @Test fun appRulesSurviveExportAndImport() {
        val s = IslandSettings(appRules = mapOf("com.example.chat" to AppRule.entries.last()))
        assertEquals(s, decode(SettingsStore.json.encodeToString(IslandSettings.serializer(), s)))
    }

    @Test fun brokenTextIsRejected() {
        assertNull(decode("not json"))
        assertNull(decode("""{"wingDp": "wide"}"""))
    }
}
