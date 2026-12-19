package dev.eireader.uikit

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme

// Theme modes. Atelier is the house look (Scriptorium: parchment, ink and
// antique gold) and follows the system light/dark setting; it is the default
// for new installs. Classic palettes keep their signature hue but share the
// Atelier hierarchy, container ladder, semantic tokens and gold hairline.
// System follows the OS with Material dynamic color on Android 12+ and falls
// back to Atelier below.
enum class ThemeMode(
    @StringRes val titleRes: Int,
    @StringRes val hintRes: Int,
) {
    Atelier(R.string.theme_atelier, R.string.theme_atelier_hint),
    Paper(R.string.theme_paper, R.string.theme_paper_hint),
    Night(R.string.theme_night, R.string.theme_night_hint),
    Sepia(R.string.theme_sepia, R.string.theme_sepia_hint),
    Nord(R.string.theme_nord, R.string.theme_nord_hint),
    Catppuccin(R.string.theme_catppuccin, R.string.theme_catppuccin_hint),
    Mocha(R.string.theme_mocha, R.string.theme_mocha_hint),
    Tachiyomi(R.string.theme_tachiyomi, R.string.theme_tachiyomi_hint),
    GreenApple(R.string.theme_green_apple, R.string.theme_green_apple_hint),
    Lavender(R.string.theme_lavender, R.string.theme_lavender_hint),
    MidnightDusk(R.string.theme_midnight_dusk, R.string.theme_midnight_dusk_hint),
    StrawberryDaiquiri(R.string.theme_strawberry_daiquiri, R.string.theme_strawberry_daiquiri_hint),
    Tako(R.string.theme_tako, R.string.theme_tako_hint),
    TealTurquoise(R.string.theme_teal_turquoise, R.string.theme_teal_turquoise_hint),
    TidalWave(R.string.theme_tidal_wave, R.string.theme_tidal_wave_hint),
    Yotsuba(R.string.theme_yotsuba, R.string.theme_yotsuba_hint),
    Monochrome(R.string.theme_monochrome, R.string.theme_monochrome_hint),
    YinYang(R.string.theme_yinyang, R.string.theme_yinyang_hint),
    Cloudflare(R.string.theme_cloudflare, R.string.theme_cloudflare_hint),
    CottonCandy(R.string.theme_cottoncandy, R.string.theme_cottoncandy_hint),
    Doom(R.string.theme_doom, R.string.theme_doom_hint),
    Matrix(R.string.theme_matrix, R.string.theme_matrix_hint),
    Sapphire(R.string.theme_sapphire, R.string.theme_sapphire_hint),
    // Custom carries a user background image (file or link, persisted as a
    // URI string) over the Atelier dark chrome; without one it is plain
    // Atelier dark.
    Custom(R.string.theme_custom_bg, R.string.theme_custom_hint),
    System(R.string.theme_system, R.string.theme_system_hint),
}

@Composable
fun ThemeMode.title(): String = stringResource(titleRes)

@Composable
fun ThemeMode.hint(): String = stringResource(hintRes)

// Extra tokens that have no Material3 slot (muted text, warm rating accent,
// card accent family, Atelier semantic status colors and media overlays). No
// Color() literals live outside this file: cards and dashboard read
// everything through LocalEiExtraColors.
@Immutable
data class EiExtraColors(
    val muted: Color,
    val warm: Color,
    // Card accents: per-theme secondary roles, readable on surfaces.
    val accent: Color,
    val onAccent: Color,
    // Atelier semantic tokens shared by every palette: plum secondary voice,
    // gold hairline, status colors (danger mirrors the error role) and the
    // photo/media overlay inks.
    val plum: Color = AtelierPlumLight,
    val hairline: Color = AtelierHairlineLight,
    val success: Color = AtelierSuccessLight,
    val onSuccess: Color = AtelierOnSuccessLight,
    val warning: Color = AtelierWarningLight,
    val onWarning: Color = AtelierOnWarningLight,
    val danger: Color = AtelierErrorLight,
    val onDanger: Color = AtelierOnErrorLight,
    val veil: Color = AtelierVeil,
    val mediaOverlay: Color = AtelierMediaOverlay,
    val onMedia: Color = AtelierOnMedia,
    val onMediaMuted: Color = AtelierOnMediaMuted,
    // On-cover tokens: scrim gradient end, scrim title, scrim source, dark
    // rating pill background.
    val scrim: Color = CardScrim,
    val onScrim: Color = CardOnScrim,
    val scrimMuted: Color = CardScrimMuted,
    val pillBg: Color = CardPillBg,
    val scrimStar: Color = AtelierScrimStar,
    // Photo-zone ink roles (custom background only): the per-band veil presses
    // each strip until white ink holds, so the zone only carries ink, soft ink
    // and the text shadow. Defaults = the dark-strip language classic
    // constructors had.
    val photoTop: PhotoZoneInk = DarkPhotoZone,
    val photoMid: PhotoZoneInk = DarkPhotoZone,
    val photoBottom: PhotoZoneInk = DarkPhotoZone,
)

// === Atelier semantic tokens ===
// Status colors are house-wide: every theme uses the same terracotta danger,
// sage success and amber warning so meaning never shifts with the palette.
private val AtelierSuccessLight = Color(0xFF3F6B45)
private val AtelierOnSuccessLight = Color(0xFFFFFDF7)
private val AtelierSuccessDark = Color(0xFF8FC79A)
private val AtelierOnSuccessDark = Color(0xFF12301A)
private val AtelierWarningLight = Color(0xFF8A5A12)
private val AtelierOnWarningLight = Color(0xFFFFFDF7)
private val AtelierWarningDark = Color(0xFFE7B866)
private val AtelierOnWarningDark = Color(0xFF2E1F05)
private val AtelierErrorLight = Color(0xFF9A4E3F)
private val AtelierOnErrorLight = Color(0xFFFFFDF7)
private val AtelierErrorDark = Color(0xFFDB8C7E)
private val AtelierOnErrorDark = Color(0xFF3A120C)
private val AtelierPlumLight = Color(0xFF6B4A6E)
private val AtelierPlumDark = Color(0xFFC9A6CC)
private val AtelierHairlineLight = Color(0xFFD6C6A2)
private val AtelierHairlineDark = Color(0xFF4C4332)
private val AtelierVeil = Color(0xFF0F0D12)
private val AtelierMediaOverlay = Color(0xFF0E0C12)
private val AtelierOnMedia = Color(0xFFF6EFE2)
private val AtelierOnMediaMuted = Color(0xFFC9C0B0)
private val AtelierScrimStar = Color(0xFFE3BE70)
private val AtelierLightInk = Color(0xFFFFFDF7)
private val AtelierDarkInk = Color(0xFF1F1B16)

// Cover tokens: gradient end and pill stay semi-transparent per user rule
// (readable text + element, cover shows through) — never opaque black. Both
// hold the 0.66 text-scrim floor over a white photo.
// Chrome standard (header/nav on a custom image): one translucent veil so
// the element AND the background stay visible.
private val CardScrim = AtelierVeil.copy(alpha = 0.66f)
private val CardOnScrim = AtelierOnMedia
private val CardScrimMuted = Color(0xFFD6CDBB)
private val CardPillBg = AtelierMediaOverlay.copy(alpha = 0.66f)

// === Pure color math for palette building ===
// Channel blending and WCAG checks run on Compose Colors directly so palette
// schemes stay deterministic in local JVM tests (ColorUtils is a stub there).
private fun blend(a: Color, b: Color, t: Float): Color {
    val k = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * k,
        green = a.green + (b.green - a.green) * k,
        blue = a.blue + (b.blue - a.blue) * k,
        alpha = 1f,
    )
}

private fun colorLuminance(c: Color): Double {
    fun channel(v: Float): Double {
        val d = v.toDouble()
        return if (d <= 0.03928) d / 12.92 else Math.pow((d + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
}

private fun contrastOf(a: Color, b: Color): Double {
    val la = colorLuminance(a)
    val lb = colorLuminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

private fun contrastInk(fill: Color): Color =
    if (contrastOf(AtelierLightInk, fill) >= contrastOf(AtelierDarkInk, fill)) {
        AtelierLightInk
    } else {
        AtelierDarkInk
    }

// Filled roles need an ink that holds the body floor. When a mid-tone fill
// lands between both house inks, nudge the fill away from the winning ink
// (lighter for dark ink, darker for light ink) until it clears.
private fun legibleFill(fill: Color): Pair<Color, Color> {
    val ink = contrastInk(fill)
    if (contrastOf(ink, fill) >= ContrastFloor.Body) return fill to ink
    val away = if (ink == AtelierDarkInk) Color.White else Color.Black
    for (step in 1..10) {
        val f = blend(fill, away, step / 10f)
        if (contrastOf(ink, f) >= ContrastFloor.Body) return f to ink
    }
    return fill to ink
}

private fun readable(fg: Color, a: Color, b: Color = a, floor: Double = ContrastFloor.Body): Color {
    val backs = listOf(a, b).filter { it.alpha > 0f }
    if (backs.isEmpty() || backs.all { contrastOf(fg, it) >= floor }) return fg
    val darkBackdrop = backs.all { colorLuminance(it) < 0.179 }
    val toward = if (darkBackdrop) AtelierLightInk else AtelierDarkInk
    for (step in 1..20) {
        val c = blend(fg, toward, step / 20f)
        if (backs.all { contrastOf(c, it) >= floor }) return c
    }
    return toward
}

private fun extraFor(
    dark: Boolean,
    muted: Color,
    accent: Color,
    warm: Color = accent,
    plum: Color = if (dark) AtelierPlumDark else AtelierPlumLight,
): EiExtraColors {
    val (accentFill, accentInk) = legibleFill(accent)
    return EiExtraColors(
        muted = muted,
        warm = warm,
        accent = accentFill,
        onAccent = accentInk,
        plum = plum,
        hairline = if (dark) AtelierHairlineDark else AtelierHairlineLight,
        success = if (dark) AtelierSuccessDark else AtelierSuccessLight,
        onSuccess = if (dark) AtelierOnSuccessDark else AtelierOnSuccessLight,
        warning = if (dark) AtelierWarningDark else AtelierWarningLight,
        onWarning = if (dark) AtelierOnWarningDark else AtelierOnWarningLight,
        danger = if (dark) AtelierErrorDark else AtelierErrorLight,
        onDanger = if (dark) AtelierOnErrorDark else AtelierOnErrorLight,
        veil = AtelierVeil,
        mediaOverlay = AtelierMediaOverlay,
        onMedia = AtelierOnMedia,
        onMediaMuted = AtelierOnMediaMuted,
        scrim = CardScrim,
        onScrim = CardOnScrim,
        scrimMuted = CardScrimMuted,
        pillBg = CardPillBg,
        scrimStar = AtelierScrimStar,
    )
}

// === Photo zones: ink per strip over a custom background image ===
// BgPalette presses each band with its own black veil (light ink holds 4.5:1
// over the post-veil strip), so the ink is always white and only the veil
// adapts — no per-band token is derived.
@Immutable
data class PhotoZoneInk(
    // Strong ink for bare titles/values on the photo.
    val ink: Color,
    // Softened ink for descriptors (muted layer of the same language).
    val soft: Color,
    // Ink that holds the 4.5 floor over the post-veil strip gray.
    val pillInk: Color,
    // Text shadow for the strip: black, so light ink stays readable.
    val shadow: Shadow,
)

// Default zone = dark-strip language (white ink) — the look custom themes had
// before measurement, so failed/no-palette decodes and every classic-theme
// constructor stay put.
private val DarkPhotoZone = PhotoZoneInk(
    ink = AtelierOnMedia,
    soft = AtelierOnMedia.copy(alpha = 0.90f),
    pillInk = AtelierLightInk,
    shadow = Shadow(
        color = AtelierVeil.copy(alpha = 0.85f),
        offset = Offset(0f, 2f),
        blurRadius = 10f,
    ),
)

// Custom-image chrome: no solid bars — a veil behind the app header so the
// picture breathes; the mid-screen veil stays thin (0.30).
// There is NO solid bottom veil: the floating tab bar carries per-item pill
// backings instead. Bare texts carry a drop shadow (withImageShadow) and
// interactive elements sit in frosted pills (OnImageFrost).
// Top: a high plateau (0.92) holds through the WHOLE chrome — the status
// strip, the gutters beside the plate and the plate itself (the veil box is
// status bar + 6dp + plate + 6dp, so the plate bottom sits at ~92..95% of
// it) — scrolled text is erased, not dimmed. Only the tail (last 8%) eases
// out below the plate as a soft apron, never a hard band.
internal const val TopVeilAlpha = 0.92f
private val DarkTopVeil = Brush.verticalGradient(
    0f to AtelierVeil.copy(alpha = TopVeilAlpha),
    0.92f to AtelierVeil.copy(alpha = TopVeilAlpha),
    0.955f to AtelierVeil.copy(alpha = 0.45f),
    0.985f to AtelierVeil.copy(alpha = 0.10f),
    1f to Color.Transparent,
)
// Fallback until the per-band veil is measured: press a white photo to the
// InkMaxLuma ceiling (1 - 100/255) so light photo ink still holds 4.5:1.
private const val BgVeilAlpha = 0.61f

// Top chrome veil (shell): page content sliding under the header fades out
// instead of reading raw in the status-bar strip. On a photo the high
// plateau holds to the plate bottom and eases out in the tail; on classic
// themes the same shape in the flat background ink — invisible against the
// page.
@Composable
fun eiTopVeilBrush(opaque: Boolean = false): Brush =
    when {
        !LocalEiOnImage.current || opaque -> {
            val bg = MaterialTheme.colorScheme.background
            Brush.verticalGradient(
                0f to bg,
                0.92f to bg,
                0.955f to bg.copy(alpha = 0.45f),
                0.985f to bg.copy(alpha = 0.10f),
                1f to Color.Transparent,
            )
        }
        else -> DarkTopVeil
    }

enum class EiPhotoZone { Top, Mid, Bottom }

// Drop shadow for bare text on the photo, per zone: a black halo, so light
// ink stays readable. No-op on classic themes.
@Composable
fun TextStyle.withImageShadow(zone: EiPhotoZone = EiPhotoZone.Top): TextStyle {
    if (!LocalEiOnImage.current) return this
    val z = photoZone(zone)
    return copy(shadow = z.shadow)
}

@Composable
private fun photoZone(zone: EiPhotoZone): PhotoZoneInk = when (zone) {
    EiPhotoZone.Top -> LocalEiExtraColors.current.photoTop
    EiPhotoZone.Mid -> LocalEiExtraColors.current.photoMid
    EiPhotoZone.Bottom -> LocalEiExtraColors.current.photoBottom
}

// Muted ink for bare text on the photo: softened per strip, always the
// light family. Texts inside cards keep the theme muted — this is only for
// naked photo text.
@Composable
fun eiPhotoMuted(zone: EiPhotoZone = EiPhotoZone.Top): Color =
    if (LocalEiOnImage.current) {
        photoZone(zone).soft
    } else {
        LocalEiExtraColors.current.muted
    }

// Strong ink for bare titles/values on the photo; classic keeps onBackground.
@Composable
fun eiPhotoInk(zone: EiPhotoZone = EiPhotoZone.Top): Color =
    if (LocalEiOnImage.current) {
        photoZone(zone).ink
    } else {
        MaterialTheme.colorScheme.onBackground
    }

// Ink for a SOLID fill on the photo (selected pills, badges): the theme's
// own on-color first, then white/black — whichever holds the floor. Never
// returns a failing ink: worst case picks the higher of the two ratios.
fun contrastInkFor(fill: Color, largeText: Boolean = false, preferred: List<Color> = emptyList()): Color {
    val floor = if (largeText) 3.0 else 4.5
    val candidates = (preferred + listOf(Color.White, Color.Black)).distinct()
    return candidates.firstOrNull { contrastRatio(it, fill) >= floor }
        ?: candidates.maxBy { contrastRatio(it, fill) }
}

// Frosted pill backing drawn BEHIND the content: the blur touches only the
// backing layer, text and icons stay crisp. Feathered edges melt the pill
// into the photo. The tone comes from the dynamic surface role
// (surfaceContainerHigh with alpha) — never fixed black — so frosts breathe
// the picture's palette. Shape is a moderate 12dp radius by default (full
// ovals banned). contentPadding applies inside the pill on the photo
// only, so classic layouts stay pixel-perfect. Classic: plain passthrough.
@Composable
fun OnImageFrost(
    modifier: Modifier = Modifier,
    alpha: Float = PlateAlpha,
    blur: Dp = 8.dp,
    shape: Shape = RoundedCornerShape(EiRadius.Control),
    // Explicit adaptive backing (photo zones): overrides the dynamic-surface
    // default so ghost pills can turn light on bright strips. Ignored on classic.
    backingColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!LocalEiOnImage.current) {
        Box(modifier = modifier, contentAlignment = contentAlignment, content = content)
    } else {
        // Floor rule: a frost carrying text is never thinner than the plate
        // alpha (90%) — the floor the photo-theme inks were verified against —
        // so call sites passing 0.55–0.60 (old haze values) are lifted here.
        val base = backingColor ?: MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
        val tone = base.copy(alpha = base.alpha.coerceAtLeast(FrostFloor))
        Box(modifier = modifier, contentAlignment = contentAlignment) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(tone, shape)
                    .blur(blur),
            )
            Box(Modifier.padding(contentPadding)) {
                content()
            }
        }
    }
}

val LocalEiOnImage = compositionLocalOf { false }

// Migration (and other text-heavy drill-ins) can opt out of the 92% photo
// plate so cards/search fields stay readable over busy art. Null keeps the
// normal theme behavior.
val LocalEiCardSurface = compositionLocalOf<Color?> { null }

// Plates over a custom image: the theme surface at 84%. Every text color of
// the photo theme is verified against this plate composited over BOTH black
// and white (plateBackdrops), so whatever the picture does behind it, the
// ink on it holds its floor. Classic themes return the plain opaque surface.
const val PlateAlpha = 0.90f
internal const val FrostFloor = PlateAlpha

@Composable
fun eiCardSurface(): Color {
    LocalEiCardSurface.current?.let { return it }
    val surface = MaterialTheme.colorScheme.surface
    return if (LocalEiOnImage.current) surface.copy(alpha = PlateAlpha) else surface
}

// Flat Google-style surfaces: on classic themes cards sit flat on the page
// (no shadow, no border) and only the photo theme keeps its lift and hairline
// so the art behind the 90% plates still reads as layered chrome.
@Composable
fun eiCardElevation(): Dp = if (LocalEiOnImage.current) 4.dp else 0.dp

@Composable
fun Modifier.eiCardShadow(shape: Shape): Modifier =
    if (LocalEiOnImage.current) {
        this.shadow(4.dp, shape, clip = false)
    } else {
        this
    }

// Classic themes draw no plate edge; only the photo theme needs a hairline
// to separate its 90% plates from the picture.
@Composable
fun eiPlateBorder(): BorderStroke? =
    if (LocalEiOnImage.current) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.20f))
    } else {
        null
    }

// Classic cards use an invisible stroke (call sites keep a non-null type);
// the photo theme keeps its hairline.
@Composable
fun eiCardBorder(): BorderStroke =
    if (LocalEiOnImage.current) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
    } else {
        BorderStroke(1.dp, Color.Transparent)
    }

// === Atelier (house theme): Scriptorium light/dark ===
// Parchment, ink and antique gold for the light scheme; ink-night, parchment
// text and gilded brass for the dark one. Plum is the secondary voice, error
// stays a warm terracotta. Every container role is defined so no default M3
// purple leaks through components that read surfaceContainerHigh/Highest.
private val AtelierLightScheme = lightColorScheme(
    primary = Color(0xFF8A6420),
    onPrimary = Color(0xFFFFFDF7),
    primaryContainer = Color(0xFFF0E2C4),
    onPrimaryContainer = Color(0xFF4A3510),
    inversePrimary = Color(0xFFD9B36A),
    secondary = Color(0xFF6B4A6E),
    onSecondary = Color(0xFFFFFDF7),
    secondaryContainer = Color(0xFFEADDEB),
    onSecondaryContainer = Color(0xFF2E1F30),
    tertiary = Color(0xFF6B4A6E),
    onTertiary = Color(0xFFFFFDF7),
    tertiaryContainer = Color(0xFFEADDEB),
    onTertiaryContainer = Color(0xFF2E1F30),
    background = Color(0xFFFAF6EE),
    onBackground = Color(0xFF1F1B16),
    surface = Color(0xFFFFFDF7),
    onSurface = Color(0xFF1F1B16),
    surfaceVariant = Color(0xFFEFE8DA),
    onSurfaceVariant = Color(0xFF4A4438),
    surfaceContainerLowest = Color(0xFFFFFEFB),
    surfaceContainerLow = Color(0xFFF7F2E8),
    surfaceContainer = Color(0xFFF1EADC),
    surfaceContainerHigh = Color(0xFFEBE3D2),
    surfaceContainerHighest = Color(0xFFE5DCC9),
    outline = Color(0xFFB9AE99),
    outlineVariant = Color(0xFFD6CCB8),
    surfaceBright = Color(0xFFFFFEFB),
    surfaceDim = Color(0xFFE9E1D1),
    surfaceTint = Color(0xFF8A6420),
    inverseSurface = Color(0xFF2A251E),
    inverseOnSurface = Color(0xFFFAF6EE),
    error = Color(0xFF9A4E3F),
    onError = Color(0xFFFFFDF7),
    errorContainer = Color(0xFFF5DAD4),
    onErrorContainer = Color(0xFF4A1710),
    scrim = Color(0xFF000000),
)

private val AtelierLightExtra = extraFor(
    dark = false,
    muted = Color(0xFF6B6355),
    accent = Color(0xFF8A6420),
    warm = Color(0xFF8A6420),
)

private val AtelierDarkScheme = darkColorScheme(
    primary = Color(0xFFD9B36A),
    onPrimary = Color(0xFF2A2110),
    primaryContainer = Color(0xFF4A3718),
    onPrimaryContainer = Color(0xFFF0D9A6),
    inversePrimary = Color(0xFF7A5518),
    secondary = Color(0xFFC9A6CC),
    onSecondary = Color(0xFF2E1F30),
    secondaryContainer = Color(0xFF4A3550),
    onSecondaryContainer = Color(0xFFEEDDF0),
    tertiary = Color(0xFFC9A6CC),
    onTertiary = Color(0xFF2E1F30),
    tertiaryContainer = Color(0xFF4A3550),
    onTertiaryContainer = Color(0xFFEEDDF0),
    background = Color(0xFF15141A),
    onBackground = Color(0xFFECE6DA),
    surface = Color(0xFF1E1D25),
    onSurface = Color(0xFFECE6DA),
    surfaceVariant = Color(0xFF2A2833),
    onSurfaceVariant = Color(0xFFCFC7B8),
    surfaceContainerLowest = Color(0xFF100F14),
    surfaceContainerLow = Color(0xFF23212B),
    surfaceContainer = Color(0xFF262431),
    surfaceContainerHigh = Color(0xFF2F2C3A),
    surfaceContainerHighest = Color(0xFF393545),
    outline = Color(0xFF7A7262),
    outlineVariant = Color(0xFF3D3947),
    surfaceBright = Color(0xFF3E3A4B),
    surfaceDim = Color(0xFF100F14),
    surfaceTint = Color(0xFFD9B36A),
    inverseSurface = Color(0xFFEDE7DB),
    inverseOnSurface = Color(0xFF1F1B16),
    error = Color(0xFFDB8C7E),
    onError = Color(0xFF3A120C),
    errorContainer = Color(0xFF5A2A22),
    onErrorContainer = Color(0xFFFFD9D2),
    scrim = Color(0xFF000000),
)

private val AtelierDarkExtra = extraFor(
    dark = true,
    muted = Color(0xFFB9B0A1),
    accent = Color(0xFFD9B36A),
    warm = Color(0xFFD9B36A),
)

// Exposed for palette contrast tests in this module.
internal fun atelierScheme(dark: Boolean): ColorScheme =
    if (dark) AtelierDarkScheme else AtelierLightScheme

internal fun atelierExtra(dark: Boolean): EiExtraColors =
    if (dark) AtelierDarkExtra else AtelierLightExtra

// === Classic palettes, aligned to Atelier ===
// Every theme keeps its signature hue, but hierarchy, containers, outlines
// and semantic roles follow Atelier: full role coverage (no Material default
// purple), a strict tonal ladder and the shared terracotta/gold/plum tokens.

private fun eiScheme(
    dark: Boolean,
    background: Color,
    surface: Color,
    ink: Color,
    inkVariant: Color,
    primary: Color,
    secondary: Color,
    primaryContainer: Color? = null,
    onPrimaryContainer: Color? = null,
    secondaryContainer: Color? = null,
    onSecondaryContainer: Color? = null,
): ColorScheme {
    val variant = readable(inkVariant, surface, background)
    val lowest = if (dark) blend(surface, Color.Black, 0.22f) else blend(surface, Color.White, 0.25f)
    val low = blend(surface, ink, 0.03f)
    val container = blend(surface, ink, 0.055f)
    val high = blend(surface, ink, 0.08f)
    val highest = blend(surface, ink, 0.105f)
    val surfaceVariant = blend(surface, ink, 0.05f)
    val pc = primaryContainer ?: if (dark) blend(primary, surface, 0.70f) else blend(primary, surface, 0.82f)
    val pcon = readable(onPrimaryContainer ?: contrastInk(pc), pc)
    val sc = secondaryContainer ?: if (dark) blend(secondary, surface, 0.68f) else blend(secondary, surface, 0.82f)
    val scon = readable(onSecondaryContainer ?: contrastInk(sc), sc)
    val errorScheme = if (dark) AtelierDarkScheme else AtelierLightScheme
    // Text accents must read on the page first; the fill/ink pair then holds
    // the floor for solid buttons and chips.
    val (primaryFill, onPrimary) = legibleFill(readable(primary, surface, background))
    val (secondaryFill, onSecondary) = legibleFill(readable(secondary, surface, background))
    val inverseSurface = if (dark) AtelierLightScheme.surface else AtelierDarkScheme.surface
    val inverseOnSurface = if (dark) AtelierLightScheme.onSurface else AtelierDarkScheme.onSurface
    val inversePrimary = readable(
        if (dark) blend(primaryFill, Color.Black, 0.45f) else blend(primaryFill, Color.White, 0.45f),
        inverseSurface,
    )
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = primaryFill,
        onPrimary = onPrimary,
        primaryContainer = pc,
        onPrimaryContainer = pcon,
        inversePrimary = inversePrimary,
        secondary = secondaryFill,
        onSecondary = onSecondary,
        secondaryContainer = sc,
        onSecondaryContainer = scon,
        tertiary = secondaryFill,
        onTertiary = onSecondary,
        tertiaryContainer = sc,
        onTertiaryContainer = scon,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = variant,
        surfaceTint = primaryFill,
        inverseSurface = inverseSurface,
        inverseOnSurface = inverseOnSurface,
        error = errorScheme.error,
        onError = errorScheme.onError,
        errorContainer = errorScheme.errorContainer,
        onErrorContainer = errorScheme.onErrorContainer,
        outline = blend(surface, ink, if (dark) 0.36f else 0.32f),
        outlineVariant = blend(surface, ink, if (dark) 0.18f else 0.14f),
        scrim = Color(0xFF000000),
        surfaceBright = if (dark) blend(surface, ink, 0.14f) else blend(surface, Color.White, 0.25f),
        surfaceContainer = container,
        surfaceContainerHigh = high,
        surfaceContainerHighest = highest,
        surfaceContainerLow = low,
        surfaceContainerLowest = lowest,
        surfaceDim = if (dark) blend(surface, Color.Black, 0.25f) else blend(surface, ink, 0.06f),
    )
}

private fun classicExtra(
    scheme: ColorScheme,
    dark: Boolean,
    muted: Color,
    accent: Color,
    warm: Color = accent,
): EiExtraColors = extraFor(
    dark = dark,
    muted = readable(muted, scheme.surface, scheme.background),
    accent = readable(accent, scheme.surface, scheme.background),
    warm = readable(warm, scheme.surface, scheme.background),
)

private val PaperScheme = eiScheme(
    dark = false,
    background = Color(0xFFF5F3ED),
    surface = Color(0xFFFBFAF6),
    ink = Color(0xFF242622),
    inkVariant = Color(0xFF424640),
    primary = Color(0xFF53604B),
    secondary = Color(0xFFA17C4D),
    primaryContainer = Color(0xFFE6E9DF),
    onPrimaryContainer = Color(0xFF53604B),
)

private val PaperExtra = classicExtra(
    scheme = PaperScheme,
    dark = false,
    muted = Color(0xFF64675F),
    accent = Color(0xFF7A5F36),
    warm = Color(0xFF53604B),
)

private val NightScheme = eiScheme(
    dark = true,
    background = Color(0xFF171916),
    surface = Color(0xFF20231F),
    ink = Color(0xFFE9E9E1),
    inkVariant = Color(0xFFD0D2C9),
    primary = Color(0xFFB2BCA8),
    secondary = Color(0xFFD2AD7C),
    primaryContainer = Color(0xFF30372E),
    onPrimaryContainer = Color(0xFFB2BCA8),
)

private val NightExtra = classicExtra(
    scheme = NightScheme,
    dark = true,
    muted = Color(0xFFA4A79E),
    accent = Color(0xFFD2AD7C),
    warm = Color(0xFFB2BCA8),
)

private val SepiaScheme = eiScheme(
    dark = false,
    background = Color(0xFFEDE5D6),
    surface = Color(0xFFF6F0E4),
    ink = Color(0xFF302D27),
    inkVariant = Color(0xFF4A4439),
    primary = Color(0xFF6D6952),
    secondary = Color(0xFF9A7446),
    primaryContainer = Color(0xFFE2DAC5),
    onPrimaryContainer = Color(0xFF6D6952),
)

private val SepiaExtra = classicExtra(
    scheme = SepiaScheme,
    dark = false,
    muted = Color(0xFF6E6557),
    accent = Color(0xFF83613A),
    warm = Color(0xFF6D6952),
)

private val NordScheme = eiScheme(
    dark = true,
    background = Color(0xFF242933),
    surface = Color(0xFF2E3440),
    ink = Color(0xFFECEFF4),
    inkVariant = Color(0xFFECEFF4),
    primary = Color(0xFF88C0D0),
    secondary = Color(0xFF81A1C1),
    primaryContainer = Color(0xFF2A5060),
    onPrimaryContainer = Color(0xFFB8E0EA),
)

private val NordExtra = classicExtra(
    scheme = NordScheme,
    dark = true,
    muted = Color(0xFF9AA5B8),
    accent = Color(0xFF81A1C1),
    warm = Color(0xFF88C0D0),
)

private val CatppuccinScheme = eiScheme(
    dark = true,
    background = Color(0xFF141420),
    surface = Color(0xFF1E1E2E),
    ink = Color(0xFFCDD6F4),
    inkVariant = Color(0xFFCDD6F4),
    primary = Color(0xFFCBA6F7),
    secondary = Color(0xFF89B4FA),
    primaryContainer = Color(0xFF4A2080),
    onPrimaryContainer = Color(0xFFE8D0FF),
)

private val CatppuccinExtra = classicExtra(
    scheme = CatppuccinScheme,
    dark = true,
    muted = Color(0xFFA6ADC8),
    accent = Color(0xFF89B4FA),
    warm = Color(0xFFCBA6F7),
)

private val MochaScheme = eiScheme(
    dark = true,
    background = Color(0xFF140E09),
    surface = Color(0xFF201711),
    ink = Color(0xFFEFDFD6),
    inkVariant = Color(0xFFD7C3B8),
    primary = Color(0xFFFFB77F),
    secondary = Color(0xFFF6BC70),
    primaryContainer = Color(0xFF6C3A08),
    onPrimaryContainer = Color(0xFFFFDCC3),
)

private val MochaExtra = classicExtra(
    scheme = MochaScheme,
    dark = true,
    muted = Color(0xFFB8A99E),
    accent = Color(0xFFF6BC70),
    warm = Color(0xFFFFB77F),
)

private val TachiyomiScheme = eiScheme(
    dark = true,
    background = Color(0xFF0B0C0E),
    surface = Color(0xFF15171A),
    ink = Color(0xFFEBEEF1),
    inkVariant = Color(0xFFE1E6EB),
    primary = Color(0xFF0088FF),
    secondary = Color(0xFF0088FF),
    primaryContainer = Color(0xFF003A7A),
    onPrimaryContainer = Color(0xFFB0D0F0),
)

private val TachiyomiExtra = classicExtra(
    scheme = TachiyomiScheme,
    dark = true,
    muted = Color(0xFF8A939E),
    accent = Color(0xFF0088FF),
    warm = Color(0xFF0088FF),
)

private val GreenAppleScheme = eiScheme(
    dark = true,
    background = Color(0xFF0B100C),
    surface = Color(0xFF151D16),
    ink = Color(0xFFDFE4DB),
    inkVariant = Color(0xFFBECABC),
    primary = Color(0xFF7ADB8F),
    secondary = Color(0xFF7ADB8F),
    primaryContainer = Color(0xFF005320),
    onPrimaryContainer = Color(0xFF80FF9A),
)

private val GreenAppleExtra = classicExtra(
    scheme = GreenAppleScheme,
    dark = true,
    muted = Color(0xFF93A295),
    accent = Color(0xFF7ADB8F),
    warm = Color(0xFF7ADB8F),
)

private val LavenderScheme = eiScheme(
    dark = true,
    background = Color(0xFF0D0D20),
    surface = Color(0xFF171633),
    ink = Color(0xFFE7E0EC),
    inkVariant = Color(0xFFCBC3D6),
    primary = Color(0xFFA177FF),
    secondary = Color(0xFFA177FF),
    primaryContainer = Color(0xFF3E2080),
    onPrimaryContainer = Color(0xFFE8D0FF),
)

private val LavenderExtra = classicExtra(
    scheme = LavenderScheme,
    dark = true,
    muted = Color(0xFFA89DBD),
    accent = Color(0xFFA177FF),
    warm = Color(0xFFA177FF),
)

private val MidnightDuskScheme = eiScheme(
    dark = true,
    background = Color(0xFF121018),
    surface = Color(0xFF1C1824),
    ink = Color(0xFFE5E1E5),
    inkVariant = Color(0xFFD6C1C4),
    primary = Color(0xFFF02475),
    secondary = Color(0xFFF02475),
    primaryContainer = Color(0xFF8A0035),
    onPrimaryContainer = Color(0xFFFFD9E1),
)

private val MidnightDuskExtra = classicExtra(
    scheme = MidnightDuskScheme,
    dark = true,
    muted = Color(0xFFAB9DA0),
    accent = Color(0xFFF02475),
    warm = Color(0xFFF02475),
)

private val StrawberryDaiquiriScheme = eiScheme(
    dark = true,
    background = Color(0xFF181313),
    surface = Color(0xFF241D1D),
    ink = Color(0xFFF7DCDD),
    inkVariant = Color(0xFFE1BEC0),
    primary = Color(0xFFFFB2B8),
    secondary = Color(0xFFED4A65),
    primaryContainer = Color(0xFFA00030),
    onPrimaryContainer = Color(0xFFFFD0D8),
)

private val StrawberryDaiquiriExtra = classicExtra(
    scheme = StrawberryDaiquiriScheme,
    dark = true,
    muted = Color(0xFFB29597),
    accent = Color(0xFFED4A65),
    warm = Color(0xFFFFB2B8),
)

private val TakoScheme = eiScheme(
    dark = true,
    background = Color(0xFF191924),
    surface = Color(0xFF232332),
    ink = Color(0xFFE3E0F2),
    inkVariant = Color(0xFFCBC4CE),
    primary = Color(0xFFF3B375),
    secondary = Color(0xFFC8A0D8),
    primaryContainer = Color(0xFF5C3D1E),
    onPrimaryContainer = Color(0xFFFFD9B0),
)

private val TakoExtra = classicExtra(
    scheme = TakoScheme,
    dark = true,
    muted = Color(0xFFA79DA8),
    accent = Color(0xFFC8A0D8),
    warm = Color(0xFFF3B375),
)

private val TealTurquoiseScheme = eiScheme(
    dark = true,
    background = Color(0xFF16181B),
    surface = Color(0xFF202428),
    ink = Color(0xFFDFDEDA),
    inkVariant = Color(0xFFDFDEDA),
    primary = Color(0xFF40E0D0),
    secondary = Color(0xFF40E0D0),
    primaryContainer = Color(0xFF004D48),
    onPrimaryContainer = Color(0xFF80F0E8),
)

private val TealTurquoiseExtra = classicExtra(
    scheme = TealTurquoiseScheme,
    dark = true,
    muted = Color(0xFF9BA6A2),
    accent = Color(0xFF40E0D0),
    warm = Color(0xFF40E0D0),
)

private val TidalWaveScheme = eiScheme(
    dark = true,
    background = Color(0xFF00142B),
    surface = Color(0xFF062242),
    ink = Color(0xFFD5E3FF),
    inkVariant = Color(0xFFBFC8CC),
    primary = Color(0xFF5ED4FC),
    secondary = Color(0xFF5ED4FC),
    primaryContainer = Color(0xFF004D61),
    onPrimaryContainer = Color(0xFFB8EAFF),
)

private val TidalWaveExtra = classicExtra(
    scheme = TidalWaveScheme,
    dark = true,
    muted = Color(0xFF93A0A6),
    accent = Color(0xFF5ED4FC),
    warm = Color(0xFF5ED4FC),
)

private val YotsubaScheme = eiScheme(
    dark = true,
    background = Color(0xFF191311),
    surface = Color(0xFF251D1A),
    ink = Color(0xFFEDE0DD),
    inkVariant = Color(0xFFD8C2BC),
    primary = Color(0xFFFFB59D),
    secondary = Color(0xFFFFB59D),
    primaryContainer = Color(0xFF862200),
    onPrimaryContainer = Color(0xFFFFDBCF),
)

private val YotsubaExtra = classicExtra(
    scheme = YotsubaScheme,
    dark = true,
    muted = Color(0xFFAC978F),
    accent = Color(0xFFFFB59D),
    warm = Color(0xFFFFB59D),
)

private val MonochromeScheme = eiScheme(
    dark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    ink = Color(0xFFFFFFFF),
    inkVariant = Color(0xFFFFFFFF),
    primary = Color(0xFFFFFFFF),
    secondary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFFFFF),
    onPrimaryContainer = Color(0xFF000000),
)

private val MonochromeExtra = classicExtra(
    scheme = MonochromeScheme,
    dark = true,
    muted = Color(0xFF9A9A9A),
    accent = Color(0xFFFFFFFF),
    warm = Color(0xFFFFFFFF),
)

private val YinYangScheme = eiScheme(
    dark = true,
    background = Color(0xFF141414),
    surface = Color(0xFF1F1F1F),
    ink = Color(0xFFE6E6E6),
    inkVariant = Color(0xFFD1D1D1),
    primary = Color(0xFFFFFFFF),
    secondary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFFFFF),
    onPrimaryContainer = Color(0xFF000000),
)

private val YinYangExtra = classicExtra(
    scheme = YinYangScheme,
    dark = true,
    muted = Color(0xFF9A9A9A),
    accent = Color(0xFFFFFFFF),
    warm = Color(0xFFFFFFFF),
)

private val CloudflareScheme = eiScheme(
    dark = true,
    background = Color(0xFF131318),
    surface = Color(0xFF1D1D25),
    ink = Color(0xFFEFF2F5),
    inkVariant = Color(0xFFD0CDD4),
    primary = Color(0xFFF38020),
    secondary = Color(0xFFF5A623),
    primaryContainer = Color(0xFF6A3500),
    onPrimaryContainer = Color(0xFFFFE0C0),
)

private val CloudflareExtra = classicExtra(
    scheme = CloudflareScheme,
    dark = true,
    muted = Color(0xFF9E928A),
    accent = Color(0xFFF5A623),
    warm = Color(0xFFF38020),
)

private val CottonCandyScheme = eiScheme(
    dark = true,
    background = Color(0xFF140D0E),
    surface = Color(0xFF201617),
    ink = Color(0xFFF0DEDE),
    inkVariant = Color(0xFFD7C1C1),
    primary = Color(0xFFFFB3B4),
    secondary = Color(0xFF80D4D8),
    primaryContainer = Color(0xFF733336),
    onPrimaryContainer = Color(0xFFFFDAD9),
)

private val CottonCandyExtra = classicExtra(
    scheme = CottonCandyScheme,
    dark = true,
    muted = Color(0xFFA89393),
    accent = Color(0xFF80D4D8),
    warm = Color(0xFFFFB3B4),
)

private val DoomScheme = eiScheme(
    dark = true,
    background = Color(0xFF121212),
    surface = Color(0xFF1D1D1D),
    ink = Color(0xFFFFFFFF),
    inkVariant = Color(0xFFD0CCCC),
    primary = Color(0xFFFF0000),
    secondary = Color(0xFFCC2200),
    primaryContainer = Color(0xFF5C0000),
    onPrimaryContainer = Color(0xFFFFB3B3),
)

private val DoomExtra = classicExtra(
    scheme = DoomScheme,
    dark = true,
    muted = Color(0xFF9C9A9A),
    accent = Color(0xFFCC2200),
    warm = Color(0xFFFF0000),
)

private val MatrixScheme = eiScheme(
    dark = true,
    background = Color(0xFF0A0D0A),
    surface = Color(0xFF141914),
    ink = Color(0xFFFFFFFF),
    inkVariant = Color(0xFFD0D0D0),
    primary = Color(0xFF00FF00),
    secondary = Color(0xFF00CC00),
    primaryContainer = Color(0xFF003300),
    onPrimaryContainer = Color(0xFF80FF80),
)

private val MatrixExtra = classicExtra(
    scheme = MatrixScheme,
    dark = true,
    muted = Color(0xFF8F9C8F),
    accent = Color(0xFF00CC00),
    warm = Color(0xFF00FF00),
)

private val SapphireScheme = eiScheme(
    dark = true,
    background = Color(0xFF14171C),
    surface = Color(0xFF1E2229),
    ink = Color(0xFFFFFFFF),
    inkVariant = Color(0xFFD0D0D0),
    primary = Color(0xFF1E88E5),
    secondary = Color(0xFF42A5F5),
    primaryContainer = Color(0xFF003A7A),
    onPrimaryContainer = Color(0xFFC0E0FF),
)

private val SapphireExtra = classicExtra(
    scheme = SapphireScheme,
    dark = true,
    muted = Color(0xFF93A0AC),
    accent = Color(0xFF42A5F5),
    warm = Color(0xFF1E88E5),
)

val LocalEiExtraColors = staticCompositionLocalOf { PaperExtra }

internal data class ThemeColors(val scheme: ColorScheme, val extra: EiExtraColors)

// === Photo theme: derived from the picture, verified against the plates ===
// Photo theme contrast rules:
//  1. Plates are ALWAYS dark: hue from the picture's accent swatch, saturation
//     clamped 0.12–0.45, lightness on a fixed ladder (0.08 / 0.13 / 0.16 /
//     0.22 / 0.27). They can never become mid-tones where neither white nor
//     black ink works.
//  2. Every ink/accent is generated from hue + lightness and then passed
//     through ensureContrastOn() against all plates via plateBackdrops() —
//     worst case over black photo AND the post-veil ceiling: ink 7:1,
//     muted/primary/error 4.5:1.
//  3. Accent fills double as text (links, "Open"), so they are held to the
//     TEXT floor, not the graphics floor.
//  4. onX colors are chosen by contrastInkFor against their own fill.
private fun photoThemeColors(p: BgPalette): ThemeColors {
    val a = p.accent.toHsl()
    val hue = a[0]
    val tint = a[1].coerceIn(0.12f, 0.45f)
    val background = hslColor(hue, tint, 0.08f)
    val surface = hslColor(hue, tint, 0.13f)
    val surfaceLowest = hslColor(hue, tint, 0.06f)
    val surfaceLow = hslColor(hue, tint, 0.16f)
    val surfaceContainer = hslColor(hue, tint, 0.19f)
    val surfaceHigh = hslColor(hue, tint, 0.22f)
    val surfaceHighest = hslColor(hue, tint, 0.27f)
    val outlineVariant = hslColor(hue, tint, 0.31f)
    val outline = hslColor(hue, tint, 0.38f)
    val backs = plateBackdrops(listOf(surface, surfaceLow, surfaceHigh, surfaceHighest), PlateAlpha)

    val onSurface = hslColor(hue, 0.06f, 0.94f).ensureContrastOn(backs, ContrastFloor.Strong)
    val onSurfaceVariant = hslColor(hue, 0.06f, 0.84f).ensureContrastOn(backs, ContrastFloor.Body)
    val muted = hslColor(hue, 0.06f, 0.74f).ensureContrastOn(backs, ContrastFloor.Body)

    val accentSat = a[1].coerceIn(0.45f, 0.90f)
    val primary = hslColor(hue, accentSat, 0.72f).ensureContrastOn(backs, ContrastFloor.Body)
    val onPrimary = contrastInkFor(primary, false, listOf(AtelierDarkInk))
    val primaryContainer = hslColor(hue, (accentSat * 0.7f).coerceIn(0.20f, 0.50f), 0.24f)
    val onPrimaryContainer = hslColor(hue, 0.50f, 0.90f)
        .ensureContrastOn(listOf(primaryContainer), ContrastFloor.Strong)
    val error = Color(0xFFDB8C7E).ensureContrastOn(backs, ContrastFloor.Body)
    val onError = contrastInkFor(error, false, listOf(AtelierOnErrorDark))

    val scheme = AtelierDarkScheme.copy(
        background = background,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceLow,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = surfaceLowest,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        surfaceBright = surfaceHighest,
        surfaceDim = background,
        surfaceTint = primary,
        outline = outline,
        outlineVariant = outlineVariant,
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = primaryContainer,
        onSecondaryContainer = onPrimaryContainer,
        tertiary = primary,
        onTertiary = onPrimary,
        tertiaryContainer = primaryContainer,
        onTertiaryContainer = onPrimaryContainer,
        error = error,
        onError = onError,
    )
    val extra = AtelierDarkExtra.copy(
        accent = primary,
        onAccent = onPrimary,
        warm = primary,
        muted = muted,
        plum = primary,
        hairline = hslColor(hue, 0.20f, 0.34f),
        success = AtelierSuccessDark.ensureContrastOn(backs, ContrastFloor.Body),
        warning = AtelierWarningDark.ensureContrastOn(backs, ContrastFloor.Body),
        danger = error,
        onDanger = onError,
    )
    return ThemeColors(scheme, extra)
}

// Vertical black veil, one stop per measured band (screen position).
private fun photoVeilBrush(bands: List<Float>?): Brush {
    val alphas = bands ?: List(BgBands) { BgVeilAlpha }
    val n = alphas.size
    val stops = Array(n) { i -> ((i + 0.5f) / n) to AtelierVeil.copy(alpha = alphas[i]) }
    return Brush.verticalGradient(*stops)
}

// Non-composable palette table for every classic theme (see
// ThemeContrastTest). Atelier takes the caller's dark flag; System returns
// null because it reads the device's dynamic colours; Custom with a photo
// palette is resolved by themeColorsFor before this lookup.
internal fun classicThemeColors(mode: ThemeMode, dark: Boolean = false): ThemeColors? = when (mode) {
    ThemeMode.Atelier -> ThemeColors(atelierScheme(dark), atelierExtra(dark))
    ThemeMode.Paper -> ThemeColors(PaperScheme, PaperExtra)
    ThemeMode.Night -> ThemeColors(NightScheme, NightExtra)
    ThemeMode.Sepia -> ThemeColors(SepiaScheme, SepiaExtra)
    ThemeMode.Nord -> ThemeColors(NordScheme, NordExtra)
    ThemeMode.Catppuccin -> ThemeColors(CatppuccinScheme, CatppuccinExtra)
    ThemeMode.Mocha -> ThemeColors(MochaScheme, MochaExtra)
    ThemeMode.Tachiyomi -> ThemeColors(TachiyomiScheme, TachiyomiExtra)
    ThemeMode.GreenApple -> ThemeColors(GreenAppleScheme, GreenAppleExtra)
    ThemeMode.Lavender -> ThemeColors(LavenderScheme, LavenderExtra)
    ThemeMode.MidnightDusk -> ThemeColors(MidnightDuskScheme, MidnightDuskExtra)
    ThemeMode.StrawberryDaiquiri -> ThemeColors(StrawberryDaiquiriScheme, StrawberryDaiquiriExtra)
    ThemeMode.Tako -> ThemeColors(TakoScheme, TakoExtra)
    ThemeMode.TealTurquoise -> ThemeColors(TealTurquoiseScheme, TealTurquoiseExtra)
    ThemeMode.TidalWave -> ThemeColors(TidalWaveScheme, TidalWaveExtra)
    ThemeMode.Yotsuba -> ThemeColors(YotsubaScheme, YotsubaExtra)
    ThemeMode.Monochrome -> ThemeColors(MonochromeScheme, MonochromeExtra)
    ThemeMode.YinYang -> ThemeColors(YinYangScheme, YinYangExtra)
    ThemeMode.Cloudflare -> ThemeColors(CloudflareScheme, CloudflareExtra)
    ThemeMode.CottonCandy -> ThemeColors(CottonCandyScheme, CottonCandyExtra)
    ThemeMode.Doom -> ThemeColors(DoomScheme, DoomExtra)
    ThemeMode.Matrix -> ThemeColors(MatrixScheme, MatrixExtra)
    ThemeMode.Sapphire -> ThemeColors(SapphireScheme, SapphireExtra)
    // Custom rides the Atelier ink palette; the image (if any) is drawn
    // separately behind the content with the Atelier veil.
    ThemeMode.Custom -> ThemeColors(AtelierDarkScheme, AtelierDarkExtra)
    ThemeMode.System -> null
}

private fun dynamicExtra(scheme: ColorScheme, dark: Boolean): EiExtraColors = extraFor(
    dark = dark,
    muted = readable(if (dark) Color(0xFFB9B0A1) else Color(0xFF6B6355), scheme.surface, scheme.background),
    accent = readable(scheme.primary, scheme.surface, scheme.background),
    warm = readable(scheme.primary, scheme.surface, scheme.background),
    plum = readable(scheme.secondary, scheme.surface, scheme.background),
)

internal fun themeFollowsSystemDark(mode: ThemeMode): Boolean =
    mode == ThemeMode.Atelier || mode == ThemeMode.System

private fun themeColorsFor(
    mode: ThemeMode,
    bgPalette: BgPalette?,
    dark: Boolean,
    context: Context,
): ThemeColors {
    // Custom with a decoded image palette: the whole theme is built from
    // the picture M3-dynamic-color style - the vibrant seed re-tints the
    // primary/accent roles AND the dark/muted swatches carry the surface
    // family and dividers. Every role falls back to the Atelier ink value on
    // a missing/bad swatch (never a crash, never unreadable).
    if (mode == ThemeMode.Custom && bgPalette != null) return photoThemeColors(bgPalette)
    classicThemeColors(mode, dark)?.let { return it }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) {
            val scheme = dynamicDarkColorScheme(context)
            ThemeColors(scheme, dynamicExtra(scheme, true))
        } else {
            val scheme = dynamicLightColorScheme(context)
            ThemeColors(scheme, dynamicExtra(scheme, false))
        }
    } else if (dark) {
        ThemeColors(AtelierDarkScheme, AtelierDarkExtra)
    } else {
        ThemeColors(AtelierLightScheme, AtelierLightExtra)
    }
}

@Composable
fun EiTheme(
    mode: ThemeMode,
    background: ThemeBackground = ThemeBackground.None,
    // Decoded by the host (SAF/cache stays in :app); null falls back to the
    // flat palette while the picture loads or when it cannot be decoded.
    backgroundBitmap: ImageBitmap? = null,
    // Numbers inside the theme must use the interface language, not the device
    // one, so the host passes its chosen locale down.
    locale: Locale = Locale.getDefault(),
    content: @Composable () -> Unit,
) {
    val bgSource = (background as? ThemeBackground.Image)?.source
    // Palette rides the same source: image colors re-tint Custom (Atelier
    // fallback while loading or on bad swatches - never a crash).
    val bgPalette = if (mode == ThemeMode.Custom) rememberBgPalette(bgSource) else null
    // Palette tables (contrast passes, dynamic colors, photo scheme) are built
    // once per mode/dark/palette change, not on every host recomposition.
    // Explicit classic palettes and photo palettes ignore dark; Atelier and
    // System follow the device, so a system dark-mode toggle only rebuilds
    // those two instead of every theme.
    val systemDark = isSystemInDarkTheme()
    val dark = themeFollowsSystemDark(mode) && systemDark
    val context = LocalContext.current
    val colors = remember(mode, bgPalette, dark, context) {
        themeColorsFor(mode, bgPalette, dark, context)
    }
    val veilBrush = remember(bgPalette) { photoVeilBrush(bgPalette?.veilBands) }
    val bgBitmap = if (background is ThemeBackground.Image) backgroundBitmap else null
    CompositionLocalProvider(
        LocalEiExtraColors provides colors.extra,
        LocalEiOnImage provides (bgBitmap != null),
        LocalEiLocale provides locale,
    ) {
        MaterialTheme(
            colorScheme = colors.scheme,
            typography = EiTypography,
            shapes = EiShapes,
        ) {
            // One stable wrapper for the lifetime of this theme: switching
            // between a photo background and a flat palette must not dispose
            // the caller's subtree (it would drop the shell's sheet/nav state).
            // The layers are conditional, the content slot is not.
            Box(
                modifier = when {
                    bgBitmap != null -> Modifier.fillMaxSize()
                    background is ThemeBackground.Image -> Modifier
                        .fillMaxSize()
                        .background(colors.scheme.background)
                    else -> Modifier
                },
            ) {
                // The full-bleed layer exists only with a real bitmap: an
                // unconditional fillMaxSize Box would also stretch size-wrapping
                // hosts (theme preview tiles nest EiTheme inside LazyRow items).
                // A requested image that is still loading or failed to decode
                // falls back to the flat palette so transparent chrome never
                // floats over the window background.
                if (bgBitmap != null) {
                    Image(
                        bitmap = bgBitmap,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                    )
                    // Adaptive veil: alpha per screen band is MEASURED from the
                    // picture (BgPalette.veilBands) so light ink holds 4.5:1
                    // over its brightest pixels. Dark art keeps the thin 0.28,
                    // bright art gets up to 0.64 — and only where it is bright.
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(veilBrush),
                    )
                }
                content()
            }
        }
    }
}
