package org.gipsybuho.recetasfamiliares.ui.theme

import android.app.Activity
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// «Pizarra de Obrador» (DESIGN.md). De día, fichas de papel sobre papel de estraza; de noche, la pizarra.
private val Kraft = Color(0xFFD6BF97)
private val Papel = Color(0xFFF2E8D4)
private val Tinta = Color(0xFF1E2622)
private val Pizarra = Color(0xFF1F2B27)
private val Tiza = Color(0xFFF1EEE6)
private val TizaGastada = Color(0xFFB9C6BF)
private val VerdePizarra = Color(0xFF1F4A3C)
private val Menta = Color(0xFF9BE5C8)
private val OroDeTiza = Color(0xFFF2C14E)
private val Roble = Color(0xFF8C6A43)

internal fun pizarraLightColors(): ColorScheme = lightColorScheme(
    primary = VerdePizarra, onPrimary = Tiza,
    primaryContainer = Color(0xFFA8E0C6), onPrimaryContainer = Color(0xFF0B2A20),
    inversePrimary = Menta,
    secondary = Color(0xFF5A4127), onSecondary = Tiza,
    secondaryContainer = OroDeTiza, onSecondaryContainer = Tinta,
    tertiary = Color(0xFF6B4410), onTertiary = Tiza,
    tertiaryContainer = Color(0xFFDCC59D), onTertiaryContainer = Color(0xFF2A2118),
    background = Kraft, onBackground = Tinta,
    surface = Kraft, onSurface = Tinta,
    surfaceVariant = Color(0xFFE3D2B1), onSurfaceVariant = Color(0xFF4A4336),
    surfaceTint = VerdePizarra,
    inverseSurface = Pizarra, inverseOnSurface = Tiza,
    // Más oscuro que el rojo de los otros temas: sobre el papel de estraza aquel se queda en 3,7:1.
    error = Color(0xFF8C1D18), onError = Tiza,
    errorContainer = Color(0xFFF7DAD3), onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF66553A), outlineVariant = Color(0xFFB39A6E),
    surfaceBright = Papel, surfaceDim = Color(0xFFC9B189),
    surfaceContainerLowest = Color(0xFFF8F1E3),
    surfaceContainerLow = Papel,
    surfaceContainer = Papel,
    surfaceContainerHigh = Papel,
    surfaceContainerHighest = Color(0xFFEFE4CD),
)

internal fun pizarraDarkColors(): ColorScheme = darkColorScheme(
    primary = Menta, onPrimary = Color(0xFF0B2A20),
    primaryContainer = VerdePizarra, onPrimaryContainer = Color(0xFFC9F5E3),
    inversePrimary = VerdePizarra,
    secondary = Color(0xFFCDAE7E), onSecondary = Color(0xFF2A2118),
    secondaryContainer = Color(0xFF4A3C17), onSecondaryContainer = Color(0xFFFBE3A2),
    tertiary = OroDeTiza, onTertiary = Color(0xFF2A2118),
    tertiaryContainer = Color(0xFF5A4127), onTertiaryContainer = Color(0xFFF2E0C0),
    background = Color(0xFF161E1B), onBackground = Tiza,
    surface = Color(0xFF161E1B), onSurface = Tiza,
    surfaceVariant = Color(0xFF33443D), onSurfaceVariant = TizaGastada,
    surfaceTint = Menta,
    inverseSurface = Papel, inverseOnSurface = Tinta,
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF83958C), outlineVariant = Color(0xFF46584F),
    surfaceBright = Color(0xFF33443D), surfaceDim = Color(0xFF111816),
    surfaceContainerLowest = Color(0xFF111816),
    surfaceContainerLow = Color(0xFF1C2723),
    surfaceContainer = Color(0xFF22302B),
    surfaceContainerHigh = Color(0xFF26352F),
    surfaceContainerHighest = Color(0xFF2B3B35),
)

/** La pizarra es oscura también de día. [active] marca solo lo que está en curso o elegido; [link], lo que se puede tocar. */
@Immutable
data class BoardColors(
    val slate: Color,
    val chalk: Color,
    val chalkMuted: Color,
    val active: Color,
    val onActive: Color,
    val link: Color,
    val frame: Color,
)

/** Los demás temas pintan su pizarra con su propio modo oscuro. */
fun AppTheme.boardColors(): BoardColors = if (this == AppTheme.PIZARRA) {
    BoardColors(Pizarra, Tiza, TizaGastada, OroDeTiza, Tinta, link = Color(0xFFA8E0C6), frame = Roble)
} else {
    darkColors().let {
        BoardColors(it.background, it.onBackground, it.onSurfaceVariant, it.primary, it.onPrimary, link = it.primary, frame = it.outline)
    }
}

val LocalBoardColors = staticCompositionLocalOf { AppTheme.PIZARRA.boardColors() }

@Composable
internal fun animateBoardColors(target: BoardColors): BoardColors {
    @Composable
    fun color(value: Color) = animateColorAsState(value, tween(300), label = "board").value
    return BoardColors(
        color(target.slate), color(target.chalk), color(target.chalkMuted), color(target.active), color(target.onActive),
        color(target.link), color(target.frame),
    )
}

/** Al salir el teclado, la pantalla encoge. Si no se pide, Android la sube entera y la cabecera deja de verse. */
@Composable
internal fun ShrinkForKeyboard() {
    val window = (LocalView.current.context as? Activity)?.window ?: return
    DisposableEffect(window) {
        val previous = window.attributes.softInputMode
        window.setSoftInputMode(SOFT_INPUT_ADJUST_RESIZE)
        onDispose { window.setSoftInputMode(previous) }
    }
}

/** Bajo una barra de pizarra, los botones del sistema tienen que ser claros también de día. */
@Suppress("DEPRECATION")
@Composable
internal fun BoardSystemBar(color: Color, darkIcons: Boolean = false) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    // Al pasar de claro a oscuro, o al revés, el tema vuelve a pintar las barras: hay que ponerse otra vez encima
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    DisposableEffect(window, color, darkIcons, darkTheme) {
        val controller = WindowCompat.getInsetsController(window, view)
        val lightBars = controller.isAppearanceLightNavigationBars
        val previous = window.navigationBarColor
        controller.isAppearanceLightNavigationBars = darkIcons
        window.navigationBarColor = color.toArgb()
        onDispose {
            controller.isAppearanceLightNavigationBars = lightBars
            window.navigationBarColor = previous
        }
    }
}
