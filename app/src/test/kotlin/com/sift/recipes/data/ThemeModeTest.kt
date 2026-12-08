package com.sift.recipes.data

import com.sift.recipes.ui.theme.EInkPureBlack
import com.sift.recipes.ui.theme.EInkPureWhite
import com.sift.recipes.ui.theme.collectionColorsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThemeModeTest {

    @Test
    fun roundTripsStorageKeysAndFallsBackToLight() {
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStorageKey("light"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStorageKey("dark"))
        assertEquals(AppThemeMode.EINK, AppThemeMode.fromStorageKey("eink"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStorageKey(null))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStorageKey("unknown"))
    }

    @Test
    fun eInkCollectionColorsAreHighContrastMonochrome() {
        for (index in 0..5) {
            val colors = collectionColorsFor(index, AppThemeMode.EINK)
            assertEquals(EInkPureWhite, colors.container)
            assertEquals(EInkPureBlack, colors.content)
            assertEquals(EInkPureBlack, colors.border)
        }
        assertNull(collectionColorsFor(0, AppThemeMode.LIGHT).border)
        assertNull(collectionColorsFor(0, AppThemeMode.DARK).border)
    }
}
