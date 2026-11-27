package app.epyc.jelly.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Palette inspired by the Abyss theme: near black depths, frosted glass, bright white accents. */
object Abyss {
	val Background = Color(0xFF07080A)
	val BackgroundRaised = Color(0xFF101216)
	val Glass = Color(0x1FFFFFFF)
	val GlassStrong = Color(0x33FFFFFF)
	val GlassBorder = Color(0x24FFFFFF)
	val Scrim = Color(0xB307080A)

	val Text = Color(0xFFF5F5F7)
	val TextDim = Color(0xB3F5F5F7)
	val TextFaint = Color(0x73F5F5F7)
	val OnLight = Color(0xFF111114)
	val OnLightDim = Color(0xB3111114)

	val Accent = Color(0xFFF5F5F7)
	val Heart = Color(0xFFFF2D6F)
	val Progress = Color(0xFFF5F5F7)
	val ProgressTrack = Color(0x40FFFFFF)

	val Ease = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

	val CardShape = RoundedCornerShape(14.dp)
	val PillShape = RoundedCornerShape(50)
	val PanelShape = RoundedCornerShape(22.dp)
}

/**
 * Google Sans Flex (SIL Open Font License, see licenses/), the family Abyss is designed around.
 * One variable file serves every weight; a touch of the roundness axis suits the jelly.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun flex(weight: Int) = Font(
	resId = app.epyc.jelly.R.font.google_sans_flex,
	weight = FontWeight(weight),
	variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("ROND", 45f)),
)

val AppFont = FontFamily(flex(400), flex(500), flex(600), flex(700), flex(900))

object Type {
	val Display = TextStyle(fontFamily = AppFont, fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, lineHeight = 44.sp)
	val Title = TextStyle(fontFamily = AppFont, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em)
	val Section = TextStyle(fontFamily = AppFont, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
	val Body = TextStyle(fontFamily = AppFont, fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp)
	val BodyStrong = TextStyle(fontFamily = AppFont, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
	val Label = TextStyle(fontFamily = AppFont, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)
	val Caption = TextStyle(fontFamily = AppFont, fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.04.em)
}

val LocalContentColor = compositionLocalOf { Abyss.Text }

@Composable
fun ContentColor(color: Color, content: @Composable () -> Unit) =
	CompositionLocalProvider(LocalContentColor provides color, content = content)

/** Text using the ambient content color unless one is given. */
@Composable
fun T(
	text: String,
	modifier: Modifier = Modifier,
	style: TextStyle = Type.Body,
	color: Color = Color.Unspecified,
	maxLines: Int = Int.MAX_VALUE,
	align: TextAlign? = null,
) {
	val resolved = if (color != Color.Unspecified) color else LocalContentColor.current
	BasicText(
		text = text,
		modifier = modifier,
		style = style.copy(color = resolved, textAlign = align ?: TextAlign.Unspecified),
		maxLines = maxLines,
		overflow = TextOverflow.Ellipsis,
	)
}

/**
 * How the interface adapts to the screen it runs on. Everything is derived from the width of the
 * window, so a TV, a tablet, a phone in either orientation and a resized window all get a fitting layout.
 */
data class ScreenLayout(
	/** Phone sized width: single column forms, stacked headers. */
	val compact: Boolean,
	/** Space kept free on the left and right of every screen. */
	val edge: androidx.compose.ui.unit.Dp,
	/** True on TVs: driven by a remote, never touched. */
	val tv: Boolean,
)

val LocalLayout = compositionLocalOf { ScreenLayout(compact = false, edge = 48.dp, tv = true) }

/** Horizontal page margin of the current screen. */
val Edge: androidx.compose.ui.unit.Dp
	@Composable get() = LocalLayout.current.edge
