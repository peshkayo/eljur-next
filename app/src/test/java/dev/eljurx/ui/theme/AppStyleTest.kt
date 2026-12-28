package dev.eljurx.ui.theme

import androidx.compose.ui.graphics.Color
import dev.eljurx.ui.home.dialAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStyleTest {
    @Test fun sixStylesHaveStableIdsAndLegacyPreferencesStillWork() {
        assertEquals(6, AppStyle.entries.size)
        assertEquals(6, AppStyle.entries.map { it.id }.toSet().size)
        assertEquals(AppStyle.MATERIAL, AppStyle.fromId("material"))
        assertEquals(AppStyle.EXPRESSIVE, AppStyle.fromId("expressive"))
        assertEquals(AppStyle.MATERIAL, AppStyle.fromId("unknown"))
        AppStyle.entries.forEach { assertEquals(it, AppStyle.fromId(it.id)) }
    }

    @Test fun timerRemainsReadableOnMatchingAccentBackground() {
        val yellow = Color(0xFFFFE256)
        assertEquals(Color.Black, dialAccent(yellow, yellow, Color.Black))
        assertEquals(Color.Blue, dialAccent(Color.Blue, Color.White, Color.Black))
    }

    @Test fun newStylesHaveDistinctPalettesInBothModes() {
        for (dark in listOf(false, true)) {
            val base = if (dark) androidx.compose.material3.darkColorScheme()
                else androidx.compose.material3.lightColorScheme()
            val custom = AppStyle.entries.filter { it.custom }.map { styleColorScheme(base, it, dark, true) }
            assertEquals(4, custom.map { it.background }.toSet().size)
            assertTrue(custom.all { it.onSurface != it.surface })
        }
    }
}
