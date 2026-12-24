package org.gipsybuho.recetasfamiliares.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeTest {

    private val newThemes = listOf(
        AppTheme.RUBI_NOCTURNO,
        AppTheme.AURORA_BOREAL,
        AppTheme.JADE_IMPERIAL,
        AppTheme.COBRE_LUNAR,
        AppTheme.CIRUELA_SOLAR,
        AppTheme.CORAL_ABISAL,
    )

    @Test
    fun pizarraLeadsACatalogOfSeventeenThemes() {
        assertEquals(17, AppTheme.entries.size)
        assertEquals(AppTheme.PIZARRA, AppTheme.entries.first())
    }

    @Test
    fun legacyThemeIdsAndOrderRemainFrozen() {
        assertEquals(
            listOf(
                "BOSQUE",
                "TERRACOTA",
                "OCASO",
                "MEDITERRANEO",
                "LAVANDA",
                "OLIVA",
                "CANELA",
                "MENTA",
                "FRAMBUESA",
                "NOCHE_VERANO",
            ),
            AppTheme.entries.drop(1).take(10).map(AppTheme::name),
        )
    }

    @Test
    fun pizarraIsTheMainThemeAndRubiTheOnlyDarkRecommendation() {
        assertEquals(listOf(AppTheme.PIZARRA), AppTheme.entries.filter(AppTheme::isFeatured))
        assertEquals(listOf(AppTheme.RUBI_NOCTURNO), AppTheme.entries.filter(AppTheme::recommendedDark))
    }

    @Test
    fun newThemeMetadataMatchesProductNames() {
        assertEquals(
            listOf(
                "Rubí Nocturno" to "Carbón, borgoña y luz rubí",
                "Aurora Boreal" to "Índigo, menta y violeta",
                "Jade Imperial" to "Jade, celadón y cobre",
                "Cobre Lunar" to "Grafito, cobre y amatista",
                "Ciruela Solar" to "Ciruela, ámbar y seda",
                "Coral Abisal" to "Océano profundo y coral",
            ),
            newThemes.map { it.displayName to it.description },
        )
    }

    @Test
    fun newThemeAnchorsRemainExact() {
        val expected = mapOf(
            AppTheme.RUBI_NOCTURNO to AnchorSet(0xFF8F1236, 0xFFFFF8F8, 0xFFFF9EB4, 0xFF100A0D),
            AppTheme.AURORA_BOREAL to AnchorSet(0xFF3555A5, 0xFFFAF8FF, 0xFFB8C4FF, 0xFF0C1020),
            AppTheme.JADE_IMPERIAL to AnchorSet(0xFF006B52, 0xFFF5FBF6, 0xFF70DBB5, 0xFF091713),
            AppTheme.COBRE_LUNAR to AnchorSet(0xFF8B4A1A, 0xFFFFF8F4, 0xFFFFB783, 0xFF111319),
            AppTheme.CIRUELA_SOLAR to AnchorSet(0xFF7B2B64, 0xFFFFF7FC, 0xFFF4AFDB, 0xFF180E17),
            AppTheme.CORAL_ABISAL to AnchorSet(0xFF006875, 0xFFF5FAFC, 0xFF4FD8E9, 0xFF06161A),
        )

        expected.forEach { (theme, anchors) ->
            assertEquals("${theme.name} light primary", Color(anchors.lightPrimary), theme.lightColors().primary)
            assertEquals("${theme.name} light background", Color(anchors.lightBackground), theme.lightColors().background)
            assertEquals("${theme.name} dark primary", Color(anchors.darkPrimary), theme.darkColors().primary)
            assertEquals("${theme.name} dark background", Color(anchors.darkBackground), theme.darkColors().background)
        }
    }

    @Test
    fun pizarraAndNewThemeSemanticPairsMeetAaContrast() {
        (newThemes + AppTheme.PIZARRA).forEach { theme ->
            assertSemanticContrast(theme, "light", theme.lightColors())
            assertSemanticContrast(theme, "dark", theme.darkColors())
        }
    }

    /** En Pizarra el fondo no es casi blanco: lo que se escribe directamente encima también tiene que leerse. */
    @Test
    fun pizarraTextReadsOnEverySurfaceItIsWrittenOn() {
        listOf(AppTheme.PIZARRA.lightColors(), AppTheme.PIZARRA.darkColors()).forEach { colors ->
            val surfaces = listOf(
                colors.background, colors.surfaceVariant, colors.surfaceContainerLow, colors.surfaceContainer,
                colors.surfaceContainerHigh, colors.surfaceContainerHighest,
            )
            val texts = listOf(colors.onSurface, colors.onSurfaceVariant, colors.primary, colors.tertiary, colors.error)
            surfaces.forEach { surface ->
                texts.forEach { text ->
                    val ratio = contrastRatio(text, surface)
                    assertTrue("$text on $surface contrast was $ratio", ratio >= 4.5f)
                }
                val outline = contrastRatio(colors.outline, surface)
                assertTrue("outline on $surface contrast was $outline", outline >= 3f)
            }
        }
    }

    /** Los diez primeros temas no decían de qué color es su papel y Material ponía el suyo, que es lila. */
    @Test
    fun everyThemePaintsItsOwnPaper() {
        AppTheme.entries.forEach { theme ->
            listOf(theme.lightColors() to lightColorScheme(), theme.darkColors() to darkColorScheme()).forEach { (colors, material) ->
                assertNotEquals("${theme.name} papel", material.surfaceContainerLow, colors.surfaceContainerLow)
                assertNotEquals("${theme.name} diálogos", material.surfaceContainerHigh, colors.surfaceContainerHigh)
                assertNotEquals("${theme.name} inverso", material.inverseSurface, colors.inverseSurface)
                listOf(colors.surfaceContainerLow, colors.surfaceContainerHigh).forEach { paper ->
                    assertTrue(theme.name, contrastRatio(colors.onSurface, paper) >= 4.5f)
                    assertTrue(theme.name, contrastRatio(colors.onSurfaceVariant, paper) >= 4.5f)
                }
                assertTrue(theme.name, contrastRatio(colors.inverseOnSurface, colors.inverseSurface) >= 4.5f)
            }
        }
    }

    @Test
    fun everyThemeHasALegibleBoard() {
        AppTheme.entries.forEach { theme ->
            val board = theme.boardColors()
            listOf(
                board.chalk to board.slate,
                board.chalkMuted to board.slate,
                board.active to board.slate,
                board.link to board.slate,
                board.onActive to board.active,
            ).forEach { (text, background) ->
                val ratio = contrastRatio(text, background)
                assertTrue("${theme.name} $text on $background contrast was $ratio", ratio >= 4.5f)
            }
        }
    }

    @Test
    fun transitionsWithinTheSameModeKeepSemanticContrast() {
        listOf(false, true).forEach { dark ->
            AppTheme.entries.forEach { fromTheme ->
                AppTheme.entries.forEach { toTheme ->
                    val fromPairs = semanticPairs(
                        if (dark) fromTheme.darkColors() else fromTheme.lightColors()
                    )
                    val toPairs = semanticPairs(
                        if (dark) toTheme.darkColors() else toTheme.lightColors()
                    )
                    (0..10).forEach { step ->
                        val fraction = step / 10f
                        fromPairs.zip(toPairs).forEach { (from, to) ->
                            val ratio = contrastRatio(
                                lerp(from.second.first, to.second.first, fraction),
                                lerp(from.second.second, to.second.second, fraction),
                            )
                            assertTrue(
                                "${fromTheme.name}->${toTheme.name} " +
                                    "${if (dark) "dark" else "light"} ${from.first} " +
                                    "at $fraction contrast was $ratio",
                                ratio >= 4.5f,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun assertSemanticContrast(theme: AppTheme, mode: String, colors: ColorScheme) {
        semanticPairs(colors).forEach { (label, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue(
                "${theme.name} $mode $label contrast was $ratio",
                ratio >= 4.5f,
            )
        }
    }

    private fun semanticPairs(colors: ColorScheme) = listOf(
            "onPrimary/primary" to (colors.onPrimary to colors.primary),
            "onPrimaryContainer/primaryContainer" to (colors.onPrimaryContainer to colors.primaryContainer),
            "onSecondary/secondary" to (colors.onSecondary to colors.secondary),
            "onSecondaryContainer/secondaryContainer" to (colors.onSecondaryContainer to colors.secondaryContainer),
            "onTertiary/tertiary" to (colors.onTertiary to colors.tertiary),
            "onTertiaryContainer/tertiaryContainer" to (colors.onTertiaryContainer to colors.tertiaryContainer),
            "onBackground/background" to (colors.onBackground to colors.background),
            "onSurface/surface" to (colors.onSurface to colors.surface),
            "onSurfaceVariant/surfaceVariant" to (colors.onSurfaceVariant to colors.surfaceVariant),
            "onError/error" to (colors.onError to colors.error),
            "onErrorContainer/errorContainer" to (colors.onErrorContainer to colors.errorContainer),
        )

    private fun contrastRatio(first: Color, second: Color): Float {
        val firstLuminance = first.luminance()
        val secondLuminance = second.luminance()
        val lighter = maxOf(firstLuminance, secondLuminance)
        val darker = minOf(firstLuminance, secondLuminance)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private data class AnchorSet(
        val lightPrimary: Long,
        val lightBackground: Long,
        val darkPrimary: Long,
        val darkBackground: Long,
    )
}
