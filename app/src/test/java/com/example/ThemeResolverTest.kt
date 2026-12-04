package com.example

import com.example.data.preferences.ThemeMode
import com.example.data.preferences.ThemeResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeResolverTest {

    @Test
    fun resolveIsDarkTheme_followsSystemAndManualModes() {
        assertTrue(ThemeResolver.resolveIsDarkTheme(ThemeMode.SYSTEM, systemIsDark = true))
        assertFalse(ThemeResolver.resolveIsDarkTheme(ThemeMode.SYSTEM, systemIsDark = false))

        assertFalse(ThemeResolver.resolveIsDarkTheme(ThemeMode.LIGHT, systemIsDark = true))
        assertFalse(ThemeResolver.resolveIsDarkTheme(ThemeMode.LIGHT, systemIsDark = false))

        assertTrue(ThemeResolver.resolveIsDarkTheme(ThemeMode.DARK, systemIsDark = true))
        assertTrue(ThemeResolver.resolveIsDarkTheme(ThemeMode.DARK, systemIsDark = false))
    }

    @Test
    fun toggleManualMode_flipsCurrentVisualThemeToExplicitManualMode() {
        assertEquals(ThemeMode.LIGHT, ThemeResolver.toggleManualMode(ThemeMode.SYSTEM, systemIsDark = true))
        assertEquals(ThemeMode.DARK, ThemeResolver.toggleManualMode(ThemeMode.SYSTEM, systemIsDark = false))
        assertEquals(ThemeMode.LIGHT, ThemeResolver.toggleManualMode(ThemeMode.DARK, systemIsDark = false))
        assertEquals(ThemeMode.DARK, ThemeResolver.toggleManualMode(ThemeMode.LIGHT, systemIsDark = true))
    }

    @Test
    fun fromStorage_handlesStoredEnumLegacyBooleanAndDefaults() {
        assertEquals(ThemeMode.SYSTEM, ThemeResolver.fromStorage(null, null))
        assertEquals(ThemeMode.DARK, ThemeResolver.fromStorage(null, legacyDarkTheme = true))
        assertEquals(ThemeMode.LIGHT, ThemeResolver.fromStorage(null, legacyDarkTheme = false))
        assertEquals(ThemeMode.LIGHT, ThemeResolver.fromStorage("LIGHT", legacyDarkTheme = true))
        assertEquals(ThemeMode.SYSTEM, ThemeResolver.fromStorage("INVALID_VALUE", legacyDarkTheme = false))
    }
}
