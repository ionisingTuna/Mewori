package com.mewori.app.data.local.datastore

import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmSnoozePrefsTest {

    @Test
    fun sanitizeSnoozeMinutes_acceptsAllowedValuesAndFallsBackOtherwise() {
        assertEquals(5, UserPreferencesDataStore.sanitizeSnoozeMinutes(5))
        assertEquals(10, UserPreferencesDataStore.sanitizeSnoozeMinutes(10))
        assertEquals(15, UserPreferencesDataStore.sanitizeSnoozeMinutes(15))
        assertEquals(UserPreferences.DEFAULT_SNOOZE_MINUTES, UserPreferencesDataStore.sanitizeSnoozeMinutes(null))
        assertEquals(UserPreferences.DEFAULT_SNOOZE_MINUTES, UserPreferencesDataStore.sanitizeSnoozeMinutes(7))
        assertEquals(UserPreferences.DEFAULT_SNOOZE_MINUTES, UserPreferencesDataStore.sanitizeSnoozeMinutes(-5))
    }
}
