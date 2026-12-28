package dev.eljurx.ui.theme

import android.app.Activity
import android.content.ContextWrapper
import androidx.core.view.WindowCompat
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFF3B6BF5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF001A4D),
    secondary = Color(0xFF56647A),
    secondaryContainer = Color(0xFFDCE4F5),
    onSecondaryContainer = Color(0xFF131C2B),
    tertiary = Color(0xFF00897B),
    tertiaryContainer = Color(0xFFB2F0E5),
    onTertiaryContainer = Color(0xFF00201C),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    surface = Color(0xFFF7F8FC),
    surfaceVariant = Color(0xFFE0E3EE),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F2F9),
    surfaceContainer = Color(0xFFE9ECF5),
    surfaceContainerHigh = Color(0xFFE3E6EF),
    surfaceContainerHighest = Color(0xFFDBDEE9),
    onSurface = Color(0xFF191C23),
    onSurfaceVariant = Color(0xFF434751),
    outline = Color(0xFF737688),
    outlineVariant = Color(0xFFC3C6D7),
    background = Color(0xFFF7F8FC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4C8FF),
    onPrimary = Color(0xFF0A2C7A),
    primaryContainer = Color(0xFF14409E),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondaryContainer = Color(0xFF2E3A4D),
    onSecondaryContainer = Color(0xFFDCE4F5),
    tertiary = Color(0xFF80D5C5),
    tertiaryContainer = Color(0xFF005047),
    onTertiaryContainer = Color(0xFFB2F0E5),
    surface = Color(0xFF11141B),
    surfaceVariant = Color(0xFF333845),
    surfaceContainerLowest = Color(0xFF0C0F15),
    surfaceContainerLow = Color(0xFF181C24),
    surfaceContainer = Color(0xFF1C2029),
    surfaceContainerHigh = Color(0xFF262B35),
    surfaceContainerHighest = Color(0xFF313642),
    onSurface = Color(0xFFE2E5F0),
    onSurfaceVariant = Color(0xFFC3C6D7),
    outline = Color(0xFF8B8FA3),
    outlineVariant = Color(0xFF434751),
    background = Color(0xFF11141B),
)

/** Акцентная палитра: меняет только primary-роли, поверхности остаются нейтральными. */
data class AccentPalette(
    val id: String,
    val title: String,
    val swatch: Color,          // цвет кружка в настройках
    val lightPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val darkPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
)

val Accents = listOf(
    AccentPalette(
        id = "blue", title = "Синий",
        swatch = Color(0xFF3B6BF5),
        lightPrimary = Color(0xFF3B6BF5), lightPrimaryContainer = Color(0xFFDCE6FF),
        lightOnPrimaryContainer = Color(0xFF001A4D),
        darkPrimary = Color(0xFFB4C8FF), darkPrimaryContainer = Color(0xFF14409E),
        darkOnPrimaryContainer = Color(0xFFDCE6FF),
    ),
    AccentPalette(
        id = "green", title = "Зелёный",
        swatch = Color(0xFF2E8B57),
        lightPrimary = Color(0xFF2E8B57), lightPrimaryContainer = Color(0xFFC8F0D8),
        lightOnPrimaryContainer = Color(0xFF0A3D22),
        darkPrimary = Color(0xFF9CD3B4), darkPrimaryContainer = Color(0xFF1E5C3E),
        darkOnPrimaryContainer = Color(0xFFC8F0D8),
    ),
    AccentPalette(
        id = "violet", title = "Фиолетовый",
        swatch = Color(0xFF7C4DFF),
        lightPrimary = Color(0xFF7C4DFF), lightPrimaryContainer = Color(0xFFE6DEFF),
        lightOnPrimaryContainer = Color(0xFF23005C),
        darkPrimary = Color(0xFFCBB6FF), darkPrimaryContainer = Color(0xFF4A2BA8),
        darkOnPrimaryContainer = Color(0xFFE6DEFF),
    ),
    AccentPalette(
        id = "orange", title = "Оранжевый",
        swatch = Color(0xFFE8710A),
        lightPrimary = Color(0xFFE8710A), lightPrimaryContainer = Color(0xFFFFE0C2),
        lightOnPrimaryContainer = Color(0xFF4A1E00),
        darkPrimary = Color(0xFFFFC48D), darkPrimaryContainer = Color(0xFF8F4E12),
        darkOnPrimaryContainer = Color(0xFFFFE0C2),
    ),
    AccentPalette(
        id = "red", title = "Красный",
        swatch = Color(0xFFD32F2F),
        lightPrimary = Color(0xFFD32F2F), lightPrimaryContainer = Color(0xFFFFDAD6),
        lightOnPrimaryContainer = Color(0xFF410002),
        darkPrimary = Color(0xFFFFB4AB), darkPrimaryContainer = Color(0xFF8C1D18),
        darkOnPrimaryContainer = Color(0xFFFFDAD6),
    ),
    AccentPalette(
        id = "pink", title = "Розовый",
        swatch = Color(0xFFC2185B),
        lightPrimary = Color(0xFFC2185B), lightPrimaryContainer = Color(0xFFF8BBD0),
        lightOnPrimaryContainer = Color(0xFF3E001D),
        darkPrimary = Color(0xFFFF9EC7), darkPrimaryContainer = Color(0xFF7A1B4B),
        darkOnPrimaryContainer = Color(0xFFF8BBD0),
    ),
)

fun accentById(id: String): AccentPalette =
    Accents.firstOrNull { it.id == id } ?: Accents.first()

/** Форма кнопок: "round" — скруглённые «таблетки», "rect" — обычные с радиусом. */
@Composable
fun appButtonShape(style: String): androidx.compose.ui.graphics.Shape {
    val rect = style == "rect"
    val radius = when (LocalAppStyle.current) {
        AppStyle.BRUTALISM -> if (rect) 0.dp else 4.dp
        AppStyle.ACADEMIC -> if (rect) 4.dp else 10.dp
        AppStyle.CUPERTINO -> if (rect) 8.dp else 14.dp
        AppStyle.GLASS -> if (rect) 16.dp else null
        else -> if (rect) 14.dp else null
    }
    return if (radius != null) androidx.compose.foundation.shape.RoundedCornerShape(radius)
    else androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EljurTheme(
    darkTheme: Boolean? = null,   // null = как в системе
    accentId: String = "blue",
    amoled: Boolean = false,
    styleId: String = "material",
    content: @Composable () -> Unit,
) {
    val dark = darkTheme ?: isSystemInDarkTheme()
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current
    val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>().firstOrNull()
    SideEffect {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val style = AppStyle.fromId(styleId)
    val expressive = style == AppStyle.EXPRESSIVE

    var scheme = if (accentId == "dynamic" &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    ) {
        if (dark) {
            dynamicDarkColorScheme(context)
        } else {
            dynamicLightColorScheme(context)
        }
    } else {
        val accent = accentById(accentId)
        val base = when {
            expressive && !dark -> expressiveLightColorScheme()
            dark -> DarkColors
            else -> LightColors
        }
        base.copy(
            primary = if (dark) accent.darkPrimary else accent.lightPrimary,
            onPrimary = if (dark) Color(0xFF1C1B20) else Color.White,
            primaryContainer = if (dark) accent.darkPrimaryContainer else accent.lightPrimaryContainer,
            onPrimaryContainer = if (dark) accent.darkOnPrimaryContainer else accent.lightOnPrimaryContainer,
        )
    }

    scheme = styleColorScheme(scheme, style, dark, defaultAccent = accentId == "blue")

    // AMOLED: в тёмной теме уводим все поверхности в чистый чёрный
    if (dark && amoled) {
        scheme = scheme.copy(
            surface = Color.Black,
            background = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF0D0D0D),
            surfaceContainerHigh = Color(0xFF141414),
            surfaceContainerHighest = Color(0xFF1C1C1C),
            surfaceVariant = Color(0xFF141414),
        )
    }

    val backdrop = !(dark && amoled) && (style == AppStyle.GLASS || style == AppStyle.ACADEMIC)
    CompositionLocalProvider(
        LocalAppStyle provides style,
        LocalStyleDark provides dark,
        LocalStyleBackdrop provides backdrop,
    ) {
        if (expressive) {
            MaterialExpressiveTheme(
                colorScheme = scheme, motionScheme = MotionScheme.expressive(),
                shapes = styleShapes(style), typography = styleTypography(style),
            ) {
                AppBackdrop(content)
            }
        } else {
            MaterialTheme(colorScheme = scheme, shapes = styleShapes(style), typography = styleTypography(style)) {
                AppBackdrop(content)
            }
        }
    }
}
