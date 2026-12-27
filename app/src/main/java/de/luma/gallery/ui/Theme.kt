package de.luma.gallery.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import de.luma.gallery.model.AppSettings
import de.luma.gallery.model.ThemeMode

val Inter = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(de.luma.gallery.R.font.inter_regular, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(de.luma.gallery.R.font.inter_medium, FontWeight.Medium),
    androidx.compose.ui.text.font.Font(de.luma.gallery.R.font.inter_semibold, FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(de.luma.gallery.R.font.inter_semibold, FontWeight.Bold),
)

// Offene Ansichten auf schwarzem Grund (Vollansicht): Uhr und Akku bleiben darüber auch im hellen Design hell
// Zähler je Fenster: eine zweite Galerie (Auswahl für andere Apps) behält ihre eigenen Symbole
private val LocalDarkScreens = androidx.compose.runtime.staticCompositionLocalOf { androidx.compose.runtime.mutableIntStateOf(0) }
@Composable
internal fun LightSystemIcons() {
    val open = LocalDarkScreens.current
    androidx.compose.runtime.DisposableEffect(open) {open.intValue++;onDispose {open.intValue--}}
}

@Composable
fun LumaTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val activity = LocalActivity.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // Nur neu berechnen, wenn sich Farbe oder Modus ändern, nicht bei jeder anderen Einstellung
    val scheme = remember(dark, settings.systemColors, settings.accent, settings.pureBlack) { (if (settings.systemColors && android.os.Build.VERSION.SDK_INT >= 31) {
        if (dark) androidx.compose.material3.dynamicDarkColorScheme(context) else androidx.compose.material3.dynamicLightColorScheme(context)
    } else lumaColorScheme(settings, dark)).let { if (dark && settings.pureBlack) it.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black) else it } }
    LaunchedEffect(settings.systemColors, settings.accent) {
        de.luma.gallery.Notices.rememberAccent(context, if (settings.systemColors && android.os.Build.VERSION.SDK_INT >= 31) context.getColor(android.R.color.system_accent1_400) else settings.accent.toInt())
    }
    val darkScreens = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val darkIcons = scheme.background.luminance() > .5f && darkScreens.intValue == 0
    SideEffect {
        activity?.let {
            WindowCompat.getInsetsController(it.window, it.window.decorView).apply {
                isAppearanceLightStatusBars = darkIcons
                isAppearanceLightNavigationBars = darkIcons
            }
        }
    }
    val typography=remember {Typography().let {type->type.copy(headlineLarge=type.headlineLarge.copy(fontFamily=Inter),headlineMedium=type.headlineMedium.copy(fontFamily=Inter),
        headlineSmall=type.headlineSmall.copy(fontFamily=Inter,fontWeight=FontWeight.SemiBold,letterSpacing=(-.4).sp),titleLarge=type.titleLarge.copy(fontFamily=Inter,fontWeight=FontWeight.SemiBold,letterSpacing=(-.3).sp),
        titleMedium=type.titleMedium.copy(fontFamily=Inter,letterSpacing=(-.2).sp),titleSmall=type.titleSmall.copy(fontFamily=Inter),labelLarge=type.labelLarge.copy(letterSpacing=.1.sp))}}
    // Die eigene Schriftgröße setzt MainActivity als Systemfaktor (TextScale), damit sie auch in Dialogen und Menüs gilt
    androidx.compose.runtime.CompositionLocalProvider(LocalDarkScreens provides darkScreens) {MaterialTheme(colorScheme=scheme,shapes=LumaShapes,typography=typography,content=content)}
}

private val LumaShapes=Shapes(extraSmall=RoundedCornerShape(8.dp),small=RoundedCornerShape(14.dp),medium=RoundedCornerShape(22.dp),large=RoundedCornerShape(28.dp),extraLarge=RoundedCornerShape(32.dp))

// Farbton drehen und Sättigung anpassen (HSL), für die Nachbartöne der Akzentfarbe
private fun shifted(color: Int, degrees: Float, saturation: Float): Int {
    val hsl = FloatArray(3); androidx.core.graphics.ColorUtils.colorToHSL(color, hsl)
    hsl[0] = (hsl[0] + degrees + 360f) % 360f; hsl[1] = (hsl[1] * saturation).coerceIn(0f, 1f)
    return androidx.core.graphics.ColorUtils.HSLToColor(hsl)
}

fun lumaColorScheme(settings: AppSettings, dark: Boolean): androidx.compose.material3.ColorScheme {
    val background = if (dark) 0xFF121216.toInt() else 0xFFF1F0F5.toInt()
    val accentInt = readableAccent(settings.accent.toInt(), background)
    // Flächen ganz leicht in Richtung Akzent getönt, damit die App aus einem Guss wirkt
    fun tone(base: Long, amount: Float = if (dark) .035f else .03f) = Color(androidx.core.graphics.ColorUtils.blendARGB(base.toInt(), accentInt, amount) or 0xFF000000.toInt())
    fun role(color: Int): Triple<Color, Color, Pair<Color, Color>> {
        val readable = readableAccent(color, background)
        val container = androidx.core.graphics.ColorUtils.blendARGB(background, readable, if (dark) .2f else .16f) or 0xFF000000.toInt()
        return Triple(Color(readable), Color(textOnAccent(readable)), Color(container) to Color(readableAccent(readable, container)))
    }
    val (primary, onPrimary, primaryBox) = role(accentInt)
    val (secondary, onSecondary, secondaryBox) = role(shifted(accentInt, -28f, .65f))
    val (tertiary, onTertiary, tertiaryBox) = role(shifted(accentInt, 42f, .9f))
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = primary, onPrimary = onPrimary, primaryContainer = primaryBox.first, onPrimaryContainer = primaryBox.second,
        secondary = secondary, onSecondary = onSecondary, secondaryContainer = secondaryBox.first, onSecondaryContainer = secondaryBox.second,
        tertiary = tertiary, onTertiary = onTertiary, tertiaryContainer = tertiaryBox.first, onTertiaryContainer = tertiaryBox.second,
        background = Color(background), onBackground = if (dark) Color(0xFFF4F4FA) else Color(0xFF1B1B24),
        surface = Color(background), onSurface = if (dark) Color(0xFFF4F4FA) else Color(0xFF1B1B24),
        surfaceVariant = tone(if (dark) 0xFF30303A else 0xFFE6E4EE),
        onSurfaceVariant = if (dark) Color(0xFFBBBAC7) else Color(0xFF4E4E5C),
        surfaceDim = tone(if (dark) 0xFF0D0D11 else 0xFFE0DFE8),
        surfaceBright = tone(if (dark) 0xFF36363E else 0xFFFCFCFF),
        // Hell: weiße Karten, Leisten, Menüs und Dialoge auf hellgrauem Grund; die höchste Stufe ist für Felder innerhalb einer Karte
        surfaceContainerLowest = if (dark) Color(0xFF0D0D11) else Color.White,
        surfaceContainerLow = if (dark) tone(0xFF18181E) else Color.White,
        surfaceContainer = if (dark) tone(0xFF1E1E25) else Color.White,
        surfaceContainerHigh = if (dark) tone(0xFF26262E) else Color.White,
        surfaceContainerHighest = tone(if (dark) 0xFF31313B else 0xFFE9E7F0),
        surfaceTint = primary,
        outline = if (dark) Color(0xFF8D8C9B) else Color(0xFF6B6B7A),
        outlineVariant = tone(if (dark) 0xFF3B3B46 else 0xFFD6D4E0),
        inverseSurface = if (dark) Color(0xFFE8E7EF) else Color(0xFF25252D),
        inverseOnSurface = if (dark) Color(0xFF20202A) else Color(0xFFF4F4FA),
        inversePrimary = Color(readableAccent(accentInt, if (dark) 0xFFE8E7EF.toInt() else 0xFF25252D.toInt())),
    )
}
