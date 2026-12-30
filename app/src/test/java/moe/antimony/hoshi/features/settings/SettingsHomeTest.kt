package moe.antimony.hoshi.features.settings

import moe.antimony.hoshi.R
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsHomeTest {
    @Test
    fun groupsFollowReadingThenLookupThenApp() {
        assertEquals(
            listOf(R.string.settings_group_reading, R.string.settings_group_lookup, R.string.settings_group_app),
            settingsGroups.map { it.titleRes },
        )
        assertEquals(
            listOf(R.string.ai_settings_title, R.string.settings_dictionaries, R.string.settings_anki, R.string.advanced_audio),
            settingsGroups[1].rows.map { it.labelRes },
        )
    }

    @Test
    fun everyDestinationIsReachableExactlyOnce() {
        // Sync opens from its own card above the groups.
        assertEquals(
            SettingsDestination.entries.toSet() - SettingsDestination.Sync,
            settingsGroups.flatMap { it.rows }.toSet(),
        )
        assertEquals(SettingsDestination.entries.size - 1, settingsGroups.sumOf { it.rows.size })
    }
}
