package dev.eireader.uikit

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import dev.eireader.uikit.R

// === Type system ===
// Body/UI family: Noto Sans. It is the font Google designed so that no script
// renders as "tofu", and it is what Android already uses as the system
// fallback for scripts we cannot bundle (CJK, Arabic, Hebrew, Thai, Indic).
// Bundled files cover Latin + Latin Ext (incl. Vietnamese), Cyrillic + Ext
// and Greek, instanced per weight and un-hinted (Android does not use TT
// hints), OFL licensed. Offline render stays deterministic.
//
// Display family: Alegreya (OFL), a literary serif used only for display and
// screen/book titles. It gives the house look its atelier/scriptorium voice
// while controls, body copy and metadata stay on the clean Noto Sans scale.
val EiSansFamily = FontFamily(
    Font(R.font.noto_sans_regular, FontWeight.Normal),
    Font(R.font.noto_sans_medium, FontWeight.Medium),
    Font(R.font.noto_sans_semibold, FontWeight.SemiBold),
    Font(R.font.noto_sans_bold, FontWeight.Bold),
)

val EiSerifFamily = FontFamily(
    Font(R.font.alegreya_regular, FontWeight.Normal),
    Font(R.font.alegreya_medium, FontWeight.Medium),
    Font(R.font.alegreya_bold, FontWeight.Bold),
)

// Single mono role for code, ids, patterns and regex markers. UI code must
// reference EiMonoType rather than switching families on its own.
val EiMonoFamily: FontFamily = FontFamily.Monospace

// Noto has tall ascenders/descenders (Cyrillic and Vietnamese diacritics
// need the room), so line height is centred inside the line box instead of
// being trimmed: a stacked accent never clips and one-line labels sit at the
// optical middle of their container in every script.
private val Centered = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

private fun style(
    weight: FontWeight,
    size: Int,
    line: Int,
    tracking: Double = 0.0,
    family: FontFamily = EiSansFamily,
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    lineHeightStyle = Centered,
)

private fun displayStyle(
    weight: FontWeight,
    size: Int,
    line: Int,
    tracking: Double = 0.0,
) = style(weight, size, line, tracking, family = EiSerifFamily)

// Section card headings: the display serif one step below the screen title,
// so a settings page reads as a stack of folios instead of a flat list.
object EiSectionType {
    val Title = displayStyle(FontWeight.Bold, 18, 24, tracking = -0.05)
}

// Scale (sp / line height). Nothing readable is below 12; 11 is for caps
// micro-labels only. The card meta/num is a deliberate 10 sp exception.
// Every screen takes its text from here — no per-screen fontSize overrides.
//
//   displaySmall  24/30  Bold      cover placeholder initial, big numbers (Alegreya)
//   headlineSmall 26/32  Bold      gate / error screen titles (Alegreya)
//   titleLarge    20/26  Bold      book / screen titles (Alegreya)
//   titleMedium   16/22  SemiBold  section + card titles
//   titleSmall    14/20  SemiBold  small titles, list-card titles, stat values
//   bodyLarge     16/24  Regular   long reading text
//   bodyMedium    14/21  Regular   default body
//   bodySmall     12/17  Regular   captions, secondary lines
//   labelLarge    14/20  Medium    buttons, links
//   labelMedium   12/16  Medium    chips, tags, counters
//   labelSmall    11/14  SemiBold  caps eyebrows (+0.5 tracking)
val EiTypography = Typography(
    displaySmall = displayStyle(FontWeight.Bold, 24, 30),
    headlineSmall = displayStyle(FontWeight.Bold, 26, 32, tracking = -0.1),
    titleLarge = displayStyle(FontWeight.Bold, 20, 26, tracking = -0.1),
    titleMedium = style(FontWeight.SemiBold, 16, 22),
    titleSmall = style(FontWeight.SemiBold, 14, 20),
    bodyLarge = style(FontWeight.Normal, 16, 24),
    bodyMedium = style(FontWeight.Normal, 14, 21),
    bodySmall = style(FontWeight.Normal, 12, 17),
    labelLarge = style(FontWeight.Medium, 14, 20, tracking = 0.1),
    labelMedium = style(FontWeight.Medium, 12, 16),
    labelSmall = style(FontWeight.SemiBold, 11, 14, tracking = 0.5),
)

// Card roles. The card typography scale (Bento / Breezy):
// 13.5 title, 11 meta/num/rating, 10 cover-meta.
object EiCardType {
    val Title = style(FontWeight.SemiBold, 13, 18).copy(
        fontSize = 13.5.sp,
        // Greedy line breaking: EiCardTitleText handles cross-script syllable
        // hyphenation and compound wrapping so line 1 stays filled on API 26+.
        lineBreak = LineBreak.Simple,
        hyphens = Hyphens.Auto,
    )
    val Meta = style(FontWeight.Normal, 11, 14)
    val Rating = style(FontWeight.SemiBold, 11, 14).copy(fontSize = 11.sp)
    // Source chip on a cover: one step smaller than the list meta.
    val CoverMeta = style(FontWeight.Normal, 10, 13)
    val Num = style(FontWeight.SemiBold, 11, 14)
}

// Mono roles for code-like UI: chapter numbers, URLs, regex patterns and the
// whole-word marker. Same scale as bodySmall/labelSmall, one family token.
object EiMonoType {
    val Code = style(FontWeight.Normal, 12, 17, family = EiMonoFamily)
    val Label = style(FontWeight.SemiBold, 11, 14, tracking = 0.5, family = EiMonoFamily)
}
