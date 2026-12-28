package dev.eljurx.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class AppStyle(val id: String, val title: String, val description: String) {
    MATERIAL("material", "Material You", "Спокойные карточки и системные цвета"),
    EXPRESSIVE("expressive", "Material Expressive", "Крупные формы и выразительные движения"),
    GLASS("glass", "Liquid Glass", "Полупрозрачные панели и плавающая навигация"),
    CUPERTINO("cupertino", "Cupertino", "Светлые сгруппированные списки и лаконичные вкладки"),
    ACADEMIC("academic", "Academic", "Бумажный дневник, тёплые оттенки и книжные заголовки"),
    BRUTALISM("brutalism", "Neo Brutalism", "Жирные контуры, контрастные цвета и прямые формы");

    val custom get() = this != MATERIAL && this != EXPRESSIVE

    companion object {
        fun fromId(id: String) = entries.find { it.id == id } ?: MATERIAL
    }
}

internal val LocalAppStyle = staticCompositionLocalOf { AppStyle.MATERIAL }
internal val LocalStyleDark = staticCompositionLocalOf { false }
internal val LocalStyleBackdrop = staticCompositionLocalOf { false }

private data class StylePalette(
    val background: Color, val card: Color, val elevated: Color,
    val ink: Color, val mutedInk: Color, val border: Color,
    val accentSurface: Color, val accentInk: Color,
)

private fun palette(style: AppStyle, dark: Boolean): StylePalette? = when (style) {
    AppStyle.GLASS -> if (dark) StylePalette(
        Color(0xFF141C34), Color(0xFF252E48), Color(0xFF394768),
        Color(0xFFF3F6FF), Color(0xFFD0DBF2), Color(0xFF8291B1),
        Color(0xFF38476A), Color(0xFFF1F5FF),
    ) else StylePalette(
        Color(0xFFE5EDFF), Color.White, Color(0xFFD8E3F8),
        Color(0xFF18243A), Color(0xFF45536D), Color(0xFF95A6C6),
        Color(0xFFD6E4FF), Color(0xFF152C58),
    )
    AppStyle.CUPERTINO -> if (dark) StylePalette(
        Color(0xFF101014), Color(0xFF202025), Color(0xFF303037),
        Color(0xFFF7F7FA), Color(0xFFBEBEC8), Color(0xFF606069),
        Color(0xFF2D3444), Color(0xFFDAE7FF),
    ) else StylePalette(
        Color(0xFFF2F2F7), Color.White, Color(0xFFE8E8EE),
        Color(0xFF1B1B20), Color(0xFF55555F), Color(0xFFA8A8B2),
        Color(0xFFE6EFFF), Color(0xFF183D78),
    )
    AppStyle.ACADEMIC -> if (dark) StylePalette(
        Color(0xFF211C16), Color(0xFF302820), Color(0xFF42372B),
        Color(0xFFF7E9CF), Color(0xFFD9C9AB), Color(0xFF99836A),
        Color(0xFF4C3D28), Color(0xFFF6E2B9),
    ) else StylePalette(
        Color(0xFFF5EEDC), Color(0xFFFFFAEE), Color(0xFFE8DCC2),
        Color(0xFF302A21), Color(0xFF625744), Color(0xFFB19E7D),
        Color(0xFFE5E8DC), Color(0xFF374B3B),
    )
    AppStyle.BRUTALISM -> if (dark) StylePalette(
        Color(0xFF121212), Color(0xFF1F1F1F), Color(0xFF303030),
        Color(0xFFF9F7EF), Color(0xFFD7D4CF), Color(0xFFF9F7EF),
        Color(0xFFFFE256), Color(0xFF141414),
    ) else StylePalette(
        Color(0xFFFFF5D7), Color(0xFFFFFDF3), Color(0xFFECE2C7),
        Color(0xFF171717), Color(0xFF46413A), Color(0xFF171717),
        Color(0xFFFFE256), Color(0xFF141414),
    )
    else -> null
}

internal fun styleColorScheme(base: ColorScheme, style: AppStyle, dark: Boolean, defaultAccent: Boolean): ColorScheme {
    val p = palette(style, dark) ?: return base
    // Keep opaque surface for dialogs; only the glass cards/nav are translucent.
    val glass = style == AppStyle.GLASS
    val card = if (glass) p.card.copy(alpha = if (dark) .78f else .68f) else p.card
    val elevated = if (glass) p.elevated.copy(alpha = if (dark) .86f else .80f) else p.elevated
    var result = base.copy(
        background = p.background, onBackground = p.ink,
        surface = p.card, onSurface = p.ink, onSurfaceVariant = p.mutedInk,
        surfaceVariant = elevated, surfaceContainerLowest = card,
        surfaceContainerLow = card, surfaceContainer = card,
        surfaceContainerHigh = lerp(card, elevated, .5f), surfaceContainerHighest = elevated,
        outline = p.border, outlineVariant = if (style == AppStyle.BRUTALISM) p.border else p.border.copy(alpha = .45f),
        secondaryContainer = p.accentSurface, onSecondaryContainer = p.accentInk,
    )
    // Signature accents for the default blue setting; other selected accents stay intact.
    if (defaultAccent) {
        val roles = when (style) {
            AppStyle.GLASS -> if (dark) listOf(Color(0xFFC4D3FF), Color(0xFF172748), Color(0xFF3D517D), Color(0xFFF1F5FF))
                else listOf(Color(0xFF3156C8), Color.White, Color(0xFFD7E4FF), Color(0xFF152B57))
            AppStyle.CUPERTINO -> if (dark) listOf(Color(0xFF78B9FF), Color(0xFF092B50), Color(0xFF243A54), Color(0xFFD9EBFF))
                else listOf(Color(0xFF0064D4), Color.White, Color(0xFFE1EDFF), Color(0xFF123D72))
            AppStyle.ACADEMIC -> if (dark) listOf(Color(0xFFBFD9EB), Color(0xFF203243), Color(0xFF324B5A), Color(0xFFEEF2E5))
                else listOf(Color(0xFF244D70), Color.White, Color(0xFFD9E2E4), Color(0xFF1C3547))
            AppStyle.BRUTALISM -> if (dark) listOf(Color(0xFFFFE256), Color(0xFF171717), Color(0xFFFFE256), Color(0xFF171717))
                else listOf(Color(0xFF243BD0), Color.White, Color(0xFFFFE256), Color(0xFF171717))
            else -> null
        }
        if (roles != null) result = result.copy(
            primary = roles[0], onPrimary = roles[1], primaryContainer = roles[2],
            onPrimaryContainer = roles[3], surfaceTint = roles[0],
        )
    }
    return if (glass) result.copy(primaryContainer = result.primaryContainer.copy(alpha = .88f)) else result
}

internal fun styleShapes(style: AppStyle): Shapes = when (style) {
    AppStyle.EXPRESSIVE -> Shapes(
        RoundedCornerShape(8.dp), RoundedCornerShape(14.dp),
        RoundedCornerShape(topStart = 24.dp, topEnd = 10.dp, bottomEnd = 24.dp, bottomStart = 10.dp),
        RoundedCornerShape(topStart = 28.dp, topEnd = 14.dp, bottomEnd = 28.dp, bottomStart = 14.dp),
        RoundedCornerShape(topStart = 36.dp, topEnd = 16.dp, bottomEnd = 36.dp, bottomStart = 16.dp),
    )
    AppStyle.GLASS -> Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(16.dp), RoundedCornerShape(24.dp), RoundedCornerShape(28.dp), RoundedCornerShape(32.dp))
    AppStyle.CUPERTINO -> Shapes(RoundedCornerShape(4.dp), RoundedCornerShape(8.dp), RoundedCornerShape(12.dp), RoundedCornerShape(16.dp), RoundedCornerShape(20.dp))
    AppStyle.ACADEMIC -> Shapes(RoundedCornerShape(2.dp), RoundedCornerShape(4.dp), RoundedCornerShape(6.dp), RoundedCornerShape(8.dp), RoundedCornerShape(10.dp))
    AppStyle.BRUTALISM -> Shapes(RoundedCornerShape(0.dp), RoundedCornerShape(2.dp), RoundedCornerShape(2.dp), RoundedCornerShape(4.dp), RoundedCornerShape(4.dp))
    else -> Shapes()
}

internal fun styleTypography(style: AppStyle): Typography {
    val base = Typography()
    return when (style) {
        AppStyle.EXPRESSIVE -> base.copy(
            headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 26.sp),
            titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 23.sp),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        AppStyle.GLASS -> base.copy(
            headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        AppStyle.CUPERTINO -> base.copy(
            headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
            titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        AppStyle.ACADEMIC -> base.copy(
            headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            headlineSmall = base.headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            titleLarge = base.titleLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
            titleMedium = base.titleMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            titleSmall = base.titleSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            bodyLarge = base.bodyLarge.copy(fontFamily = FontFamily.Serif),
        )
        AppStyle.BRUTALISM -> base.copy(
            headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Black, letterSpacing = .2.sp),
            headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Black),
            titleLarge = base.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Bold),
            titleSmall = base.titleSmall.copy(fontWeight = FontWeight.Bold),
            labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Bold),
        )
        else -> base
    }
}

@Composable
internal fun AppBackdrop(content: @Composable () -> Unit) {
    val style = LocalAppStyle.current
    val dark = LocalStyleDark.current
    val active = LocalStyleBackdrop.current
    val colors = MaterialTheme.colorScheme
    val modifier = Modifier.fillMaxSize()
    val backdrop = when {
        active && style == AppStyle.GLASS -> {
            val tones = if (dark) listOf(Color(0xFF11182A), Color(0xFF233453), Color(0xFF392947))
            else listOf(Color(0xFFDDE8FF), Color(0xFFF4F1FF), Color(0xFFD5EFF2), Color(0xFFD6E4FF))
            modifier.background(Brush.linearGradient(tones))
        }
        active && style == AppStyle.ACADEMIC -> modifier.background(colors.background).drawBehind {
            val line = colors.outline.copy(alpha = if (dark) .13f else .16f)
            val spacing = 28.dp.toPx()
            var y = spacing
            while (y < size.height) {
                drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                y += spacing
            }
            val x = 14.dp.toPx()
            drawLine(line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        }
        else -> modifier.background(colors.background)
    }
    Box(backdrop) { content() }
}

@Composable
internal fun appScaffoldColor(): Color =
    if (LocalStyleBackdrop.current) Color.Transparent else MaterialTheme.colorScheme.background

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun appTopBarColors() = if (LocalStyleBackdrop.current)
    TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
else TopAppBarDefaults.topAppBarColors()

@Composable
internal fun appCardBorder(): BorderStroke? {
    val colors = MaterialTheme.colorScheme
    return when (LocalAppStyle.current) {
        AppStyle.GLASS -> BorderStroke(1.dp, if (LocalStyleDark.current) Color.White.copy(alpha = .20f) else Color.White.copy(alpha = .82f))
        AppStyle.CUPERTINO -> BorderStroke(.5.dp, colors.outlineVariant)
        AppStyle.ACADEMIC -> BorderStroke(1.dp, colors.outlineVariant)
        AppStyle.BRUTALISM -> BorderStroke(2.dp, colors.onSurface)
        else -> null
    }
}

@Composable
internal fun appHeroShape(): Shape =
    if (LocalAppStyle.current != AppStyle.MATERIAL) MaterialTheme.shapes.extraLarge else RoundedCornerShape(24.dp)
