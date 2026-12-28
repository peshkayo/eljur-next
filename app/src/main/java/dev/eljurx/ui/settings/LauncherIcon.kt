package dev.eljurx.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.MipmapRes
import dev.eljurx.R

internal enum class LauncherIcon(
    val title: String,
    @MipmapRes val resource: Int,
    private val alias: String,
) {
    BOOK("Книга", R.mipmap.ic_launcher, "LauncherIconBook"),
    X("EljurX", R.mipmap.ic_launcher_x, "LauncherIconXBook"),
    CALENDAR("Календарь", R.mipmap.ic_launcher_calendar, "LauncherIconCalendar"),
    NOTEBOOK("Блокнот", R.mipmap.ic_launcher_notebook, "LauncherIconNotebook");

    private fun component(context: Context) = ComponentName(context.packageName, "dev.eljurx.$alias")

    fun apply(context: Context) {
        val pm = context.packageManager
        val flags = PackageManager.DONT_KILL_APP
        if (Build.VERSION.SDK_INT >= 33) {
            // Apply the alias changes atomically on recent Android versions.
            pm.setComponentEnabledSettings(entries.map { icon ->
                PackageManager.ComponentEnabledSetting(
                    icon.component(context),
                    if (icon == this) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    flags,
                )
            })
        } else {
            // Keep an accessible launcher entry throughout the switch on older Android.
            pm.setComponentEnabledSetting(component(context), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags)
            entries.filter { it != this }.forEach { icon ->
                pm.setComponentEnabledSetting(icon.component(context), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flags)
            }
        }
    }

    companion object {
        fun current(context: Context): LauncherIcon = fromStates {
            context.packageManager.getComponentEnabledSetting(it.component(context))
        }

        internal fun fromStates(state: (LauncherIcon) -> Int): LauncherIcon =
            entries.firstOrNull { state(it) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED } ?: BOOK
    }
}
