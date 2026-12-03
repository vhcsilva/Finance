package app.financas.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.financas.data.ThemeMode
import app.financas.domain.TxType

/** Cores do app em um tema (claro ou escuro). */
@Immutable
data class AppColors(
    val isDark: Boolean,
    val ground: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val ink: Color,
    val inkSoft: Color,
    val muted: Color,
    val line: Color,
    val lineSoft: Color,
    val border: Color,
    val track: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val accentText: Color,
    val deep: Color,
    val deepMuted: Color,
    val out: Color,
    val outSoft: Color,
    val outOnDeep: Color,
    val income: Color,
    val incomeSoft: Color,
    val incomeOnDeep: Color,
    val warn: Color,
    val warnSoft: Color,
    val danger: Color,
    val chartOut: Color,
)

val LightColors = AppColors(
    isDark = false,
    ground = Color(0xFFF4F5F7), surface = Color(0xFFFFFFFF), surfaceAlt = Color(0xFFF7F8FA),
    ink = Color(0xFF101828), inkSoft = Color(0xFF344054), muted = Color(0xFF5D6676),
    line = Color(0xFFE6E8EC), lineSoft = Color(0xFFF0F1F4), border = Color(0xFFD0D5DD), track = Color(0xFFE6E8EC),
    accent = Color(0xFF0A7F5A), onAccent = Color.White, accentSoft = Color(0xFFE7F6EF), accentText = Color(0xFF0A7F5A),
    deep = Color(0xFF0F3D2E), deepMuted = Color(0xFFA7D7C2),
    out = Color(0xFFC2410C), outSoft = Color(0xFFFFF1E7), outOnDeep = Color(0xFFFDBA8C),
    income = Color(0xFF1D4ED8), incomeSoft = Color(0xFFEAF0FF), incomeOnDeep = Color(0xFFBFD3FF),
    warn = Color(0xFFB54708), warnSoft = Color(0xFFFEF7E0), danger = Color(0xFFB42318), chartOut = Color(0xFFF97316),
)

val DarkColors = AppColors(
    isDark = true,
    ground = Color(0xFF0B0F14), surface = Color(0xFF151B23), surfaceAlt = Color(0xFF1B222C),
    ink = Color(0xFFECEFF3), inkSoft = Color(0xFFC5CBD3), muted = Color(0xFF98A2B3),
    line = Color(0xFF263040), lineSoft = Color(0xFF1E2632), border = Color(0xFF344054), track = Color(0xFF222B37),
    accent = Color(0xFF3CCB97), onAccent = Color(0xFF06281C), accentSoft = Color(0xFF173A2E), accentText = Color(0xFF5FDCAD),
    deep = Color(0xFF123528), deepMuted = Color(0xFF9BD3BC),
    out = Color(0xFFFB923C), outSoft = Color(0xFF3A2416), outOnDeep = Color(0xFFFDBA8C),
    income = Color(0xFF7AA2FF), incomeSoft = Color(0xFF1C2A4D), incomeOnDeep = Color(0xFFBFD3FF),
    warn = Color(0xFFF5A524), warnSoft = Color(0xFF3A2E10), danger = Color(0xFFF97066), chartOut = Color(0xFFFB923C),
)

val LocalAppColors = staticCompositionLocalOf { LightColors }

/** Atalho para as cores do tema atual. */
val C: AppColors
    @Composable @ReadOnlyComposable get() = LocalAppColors.current

/** Compatibilidade com telas antigas que usam Palette.X. */
object Palette {
    val Ground: Color @Composable @ReadOnlyComposable get() = C.ground
    val Surface: Color @Composable @ReadOnlyComposable get() = C.surface
    val Ink: Color @Composable @ReadOnlyComposable get() = C.ink
    val InkSoft: Color @Composable @ReadOnlyComposable get() = C.inkSoft
    val Muted: Color @Composable @ReadOnlyComposable get() = C.muted
    val Line: Color @Composable @ReadOnlyComposable get() = C.line
    val LineSoft: Color @Composable @ReadOnlyComposable get() = C.lineSoft
    val Border: Color @Composable @ReadOnlyComposable get() = C.border
    val Track: Color @Composable @ReadOnlyComposable get() = C.track
    val Accent: Color @Composable @ReadOnlyComposable get() = C.accent
    val AccentDark: Color @Composable @ReadOnlyComposable get() = C.accentText
    val AccentSoft: Color @Composable @ReadOnlyComposable get() = C.accentSoft
    val Deep: Color @Composable @ReadOnlyComposable get() = C.deep
    val DeepMuted: Color @Composable @ReadOnlyComposable get() = C.deepMuted
    val Out: Color @Composable @ReadOnlyComposable get() = C.out
    val OutSoft: Color @Composable @ReadOnlyComposable get() = C.outSoft
    val OutOnDark: Color @Composable @ReadOnlyComposable get() = C.outOnDeep
    val In: Color @Composable @ReadOnlyComposable get() = C.income
    val InSoft: Color @Composable @ReadOnlyComposable get() = C.incomeSoft
    val InOnDark: Color @Composable @ReadOnlyComposable get() = C.incomeOnDeep
    val ChartOut: Color @Composable @ReadOnlyComposable get() = C.chartOut
    val Warn: Color @Composable @ReadOnlyComposable get() = C.warn

    @Composable @ReadOnlyComposable
    fun amount(type: TxType) = if (type == TxType.IN) C.income else C.out

    /** Cores oferecidas para contas, cartões, categorias e pessoas. */
    val choices: List<Int> = listOf(
        0xFF6D28D9, 0xFF5B21B6, 0xFF1F4FC8, 0xFF0E7490, 0xFF0A7F5A, 0xFF4D7C0F, 0xFFCA8A04, 0xFFE06A00,
        0xFFC2410C, 0xFFBE123C, 0xFFDB2777, 0xFF9D174D, 0xFF1F2937, 0xFF475569, 0xFF78716C, 0xFF0F766E,
    ).map { it.toInt() }
}

/** Fonte de números: a do sistema, em largura fixa para alinhar valores. */
val NumberStyle = TextStyle(fontFeatureSettings = "tnum")

private val base = Typography()
private val Display = FontFamily.SansSerif

private val AppTypography = Typography(
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = (-0.6).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = (-0.5).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-0.3).sp, fontFamily = Display),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyLarge = base.bodyLarge.copy(fontSize = 15.sp),
    bodyMedium = base.bodyMedium.copy(fontSize = 14.sp),
    bodySmall = base.bodySmall.copy(fontSize = 12.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelMedium = base.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
    labelSmall = base.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
)

@Composable
fun FinancasTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accentSoft, onPrimaryContainer = c.accentText,
            secondary = c.income, background = c.ground, onBackground = c.ink, surface = c.surface, onSurface = c.ink,
            surfaceVariant = c.surfaceAlt, onSurfaceVariant = c.muted, surfaceContainerLowest = c.surface,
            surfaceContainerLow = c.surface, surfaceContainer = c.surface, surfaceContainerHigh = c.surfaceAlt,
            surfaceContainerHighest = c.surfaceAlt, outline = c.border, outlineVariant = c.line, error = c.danger,
            inverseSurface = c.ink, inverseOnSurface = c.ground,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accentSoft, onPrimaryContainer = c.accentText,
            secondary = c.income, background = c.ground, onBackground = c.ink, surface = c.surface, onSurface = c.ink,
            surfaceVariant = c.surfaceAlt, onSurfaceVariant = c.muted, surfaceContainerLowest = c.surface,
            surfaceContainerLow = c.surface, surfaceContainer = c.surface, surfaceContainerHigh = c.surfaceAlt,
            surfaceContainerHighest = c.surfaceAlt, outline = c.border, outlineVariant = c.line, error = c.danger,
        )
    }
    CompositionLocalProvider(LocalAppColors provides c) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            shapes = Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(14.dp),
                large = RoundedCornerShape(20.dp),
                extraLarge = RoundedCornerShape(28.dp),
            ),
            content = content,
        )
    }
}
