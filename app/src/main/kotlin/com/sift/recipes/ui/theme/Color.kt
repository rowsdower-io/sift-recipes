package com.sift.recipes.ui.theme

import androidx.compose.ui.graphics.Color
import com.sift.recipes.data.AppThemeMode

// Warm Editorial Kitchen Palette — Light
val LinenBackground = Color(0xFFFAF7F2)
val ParchmentSurface = Color(0xFFFFFFFF)
val WarmSandSurface = Color(0xFFF3ECE2)
val WarmStoneContainer = Color(0xFFEAE1D5)
val HairlineDivider = Color(0xFFE5DBCD)

val EspressoInk = Color(0xFF1F1A17)
val UmberSecondary = Color(0xFF5D5148)
val WarmMutedText = Color(0xFF6E6157)

val PaprikaPrimary = Color(0xFFB8422A)
val PaprikaContainer = Color(0xFFF9E5DF)
val OnPaprikaContainer = Color(0xFF5A1B0E)

val SageSecondary = Color(0xFF3E6349)
val SageContainer = Color(0xFFE1ECE4)
val OnSageContainer = Color(0xFF1A3522)

val OchreTertiary = Color(0xFF9A6619)
val OchreContainer = Color(0xFFF7EBD5)
val OnOchreContainer = Color(0xFF472C04)

val ErrorRust = Color(0xFFB3261E)
val ErrorContainerLight = Color(0xFFFBE7E5)

// Cast Iron Palette — Dark
val CastIronBackground = Color(0xFF151210)
val DarkSurface = Color(0xFF1F1B18)
val DarkSurfaceElevated = Color(0xFF2A2420)
val DarkDivider = Color(0xFF3B332D)

val CreamInk = Color(0xFFF5EFE6)
val WarmTaupeSecondary = Color(0xFFC7BBB0)

val TerracottaDarkPrimary = Color(0xFFEA8066)
val OnTerracottaDark = Color(0xFF471207)
val TerracottaDarkContainer = Color(0xFF5B2316)
val OnTerracottaDarkContainer = Color(0xFFFFDAD1)

val SageDarkSecondary = Color(0xFF93BC9F)
val OnSageDark = Color(0xFF12301C)
val SageDarkContainer = Color(0xFF26432F)
val OnSageDarkContainer = Color(0xFFD6ECD9)

val OchreDarkTertiary = Color(0xFFE3B86D)
val OnOchreDark = Color(0xFF3C2502)
val OchreDarkContainer = Color(0xFF54380A)
val OnOchreDarkContainer = Color(0xFFFFE5B8)

val ErrorDark = Color(0xFFFFB4AB)
val ErrorContainerDark = Color(0xFF5E1B16)

// High-Contrast Monochrome Palette — E-Ink (Pure White + Pure Black, zero muddy dithering)
val EInkPureWhite = Color(0xFFFFFFFF)
val EInkPureBlack = Color(0xFF000000)
val EInkNearBlack = Color(0xFF1A1A1A)
val EInkLightFill = Color(0xFFEEEEEE)
val EInkMidFill = Color(0xFFE0E0E0)
val EInkBorderBlack = Color(0xFF141414)

// Cohesive culinary swatch accents for user-created Collections
data class CollectionAccent(
    val name: String,
    val lightTint: Color,
    val lightFg: Color,
    val darkTint: Color,
    val darkFg: Color,
)

data class ResolvedCollectionColors(
    val container: Color,
    val content: Color,
    val border: Color?,
)

val CollectionAccents: List<CollectionAccent> = listOf(
    CollectionAccent("Paprika", Color(0xFFF9E5DF), Color(0xFF9E341E), Color(0xFF4A2118), Color(0xFFF4A18C)),
    CollectionAccent("Sage", Color(0xFFE1ECE4), Color(0xFF2E543A), Color(0xFF1F3827), Color(0xFFA2CBAE)),
    CollectionAccent("Saffron", Color(0xFFF7EBD5), Color(0xFF7D500E), Color(0xFF423010), Color(0xFFE8C078)),
    CollectionAccent("Fig", Color(0xFFEEE3EE), Color(0xFF663869), Color(0xFF39213B), Color(0xFFD4A7D6)),
    CollectionAccent("Slate", Color(0xFFE2EAEF), Color(0xFF2B5269), Color(0xFF1D3240), Color(0xFF9AC0D8)),
    CollectionAccent("Espresso", Color(0xFFECE5DE), Color(0xFF523C2C), Color(0xFF342A23), Color(0xFFD1BAA6)),
)

fun accentForIndex(index: Int): CollectionAccent =
    CollectionAccents[Math.floorMod(index, CollectionAccents.size)]

fun collectionColorsFor(index: Int, themeMode: AppThemeMode): ResolvedCollectionColors {
    val accent = accentForIndex(index)
    return when (themeMode) {
        AppThemeMode.LIGHT -> ResolvedCollectionColors(
            container = accent.lightTint,
            content = accent.lightFg,
            border = null,
        )

        AppThemeMode.DARK -> ResolvedCollectionColors(
            container = accent.darkTint,
            content = accent.darkFg,
            border = null,
        )

        AppThemeMode.EINK -> ResolvedCollectionColors(
            container = EInkPureWhite,
            content = EInkPureBlack,
            border = EInkPureBlack,
        )
    }
}
