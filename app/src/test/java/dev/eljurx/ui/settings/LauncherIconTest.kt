package dev.eljurx.ui.settings

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Test

class LauncherIconTest {
    @Test fun firstIconIsDefault() {
        assertEquals(LauncherIcon.BOOK, LauncherIcon.fromStates { PackageManager.COMPONENT_ENABLED_STATE_DEFAULT })
    }

    @Test fun enabledAliasRestoresSelection() {
        for (selected in LauncherIcon.entries) {
            assertEquals(selected, LauncherIcon.fromStates {
                if (it == selected) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            })
        }
    }
}
