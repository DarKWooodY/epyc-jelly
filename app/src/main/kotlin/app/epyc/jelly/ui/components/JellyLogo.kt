package app.epyc.jelly.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.epyc.jelly.ui.theme.Abyss
import kotlin.math.PI
import kotlin.math.sin

/**
 * Flat, lightweight version of the EPYC Jelly jar, used as the loading indicator.
 * Geometry lives in a 108 unit square shared with the themed launcher icon (res/drawable/ic_launcher_monochrome.xml).
 */
object JellyMark {
	const val BODY = "M41 38 L67 38 C72 40 76 44 76 50 L76 73 C76 79 71 83 65 83 L43 83 C37 83 32 79 32 73 L32 50 C32 44 36 40 41 38 Z"
	const val INNER = "M42 41 L66 41 C70 42.5 73 46 73 50.5 L73 72.5 C73 77 69.5 80 65 80 L43 80 C38.5 80 35 77 35 72.5 L35 50.5 C35 46 38 42.5 42 41 Z"
	const val PLAY = "M49 57.5 C49 55.6 51 54.5 52.6 55.4 L63.5 61.9 C65.1 62.8 65.1 65.2 63.5 66.1 L52.6 72.6 C51 73.5 49 72.4 49 70.5 Z"
	const val LID = "M40 26 L68 26 C69.7 26 71 27.3 71 29 L71 33 C71 34.7 69.7 36 68 36 L40 36 C38.3 36 37 34.7 37 33 L37 29 C37 27.3 38.3 26 40 26 Z"

	val Pink = Color(0xFFFF4D8D)
	val Magenta = Color(0xFFC2189B)
	val Purple = Color(0xFF6A0DAD)
	val Gradient = listOf(Pink, Magenta, Purple)

	// Visible window inside the 108 unit square
	const val VIEW_LEFT = 21f
	const val VIEW_TOP = 22f
	const val VIEW_SIZE = 66f

	const val LEVEL_FULL = 50.5f
	const val LEVEL_EMPTY = 81f
}

private fun parse(data: String): Path = PathParser().parsePathString(data).toPath()

/**
 * @param animated when false the jar is drawn full and still (lists, small sizes).
 * @param loop when true the jar keeps emptying and refilling: used as a loading indicator.
 */
@Composable
fun JellyLoader(size: Dp, modifier: Modifier = Modifier, animated: Boolean = true, loop: Boolean = true) {
	val body = remember { parse(JellyMark.BODY) }
	val inner = remember { parse(JellyMark.INNER) }
	val play = remember { parse(JellyMark.PLAY) }
	val lid = remember { parse(JellyMark.LID) }

	val transition = rememberInfiniteTransition(label = "jelly")
	val wave by transition.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "wave")
	val sway by transition.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "sway")
	val bubbles by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(3400, easing = LinearEasing)), label = "bubbles")
	val refill by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(1300, easing = Abyss.Ease), RepeatMode.Reverse), label = "refill")

	// Entrance: the jar pops in, then the jelly pours up to its level
	val pop = remember { Animatable(if (animated) 0.6f else 1f) }
	val pour = remember { Animatable(if (animated) 0f else 1f) }
	LaunchedEffect(animated) {
		if (!animated) return@LaunchedEffect
		pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 220f))
	}
	LaunchedEffect(animated) {
		if (!animated) return@LaunchedEffect
		pour.animateTo(1f, tween(1500, delayMillis = 150, easing = Abyss.Ease))
	}

	Canvas(modifier.size(size)) {
		val unit = this.size.minDimension / JellyMark.VIEW_SIZE
		val moving = if (animated) 1f else 0f
		val fill = if (loop) refill else pour.value
		val level = JellyMark.LEVEL_EMPTY + (JellyMark.LEVEL_FULL - JellyMark.LEVEL_EMPTY) * fill

		scale(unit, unit, pivot = Offset.Zero) {
			translate(-JellyMark.VIEW_LEFT, -JellyMark.VIEW_TOP) {
				// Breathing glow behind the jar
				val breath = 0.75f + 0.25f * sin(sway) * moving
				drawCircle(
					brush = Brush.radialGradient(
						listOf(JellyMark.Pink.copy(alpha = 0.42f * breath), JellyMark.Magenta.copy(alpha = 0.14f * breath), Color.Transparent),
						center = Offset(54f, 62f),
						radius = 40f,
					),
					radius = 40f,
					center = Offset(54f, 62f),
				)

				val tilt = 2.2f * sin(sway) * moving
				val lift = -1.1f * sin(sway * 2f) * moving
				translate(0f, lift) {
					scale(pop.value, pop.value, pivot = Offset(54f, 83f)) {
						rotate(tilt, pivot = Offset(54f, 83f)) {
							// Glass
							drawPath(body, Color.White.copy(alpha = 0.07f))

							clipPath(inner) {
								// The surface leans against the tilt of the jar, like a real liquid
								fun surface(phase: Float, amplitude: Float, offset: Float) = Path().apply {
									moveTo(30f, 86f)
									var x = 30f
									while (x <= 78f) {
										val slosh = -(x - 54f) * 0.05f * tilt
										val y = level + offset + slosh +
											amplitude * sin(x * 0.2f + phase) +
											amplitude * 0.5f * sin(x * 0.43f - phase * 1.4f)
										lineTo(x, y)
										x += 1.5f
									}
									lineTo(78f, 86f)
									close()
								}

								val amplitude = 1.5f * moving + 0.9f * (1f - moving)
								drawPath(
									surface(wave + 2.1f, amplitude, -1.4f),
									Brush.verticalGradient(listOf(JellyMark.Magenta, JellyMark.Purple), startY = level, endY = 82f),
									alpha = 0.55f,
								)
								drawPath(
									surface(wave, amplitude, 0f),
									Brush.verticalGradient(JellyMark.Gradient, startY = level - 2f, endY = 82f),
								)

								// Bubbles drifting up through the jelly
								if (animated) {
									val lanes = floatArrayOf(40f, 46.5f, 61f, 67.5f)
									lanes.forEachIndexed { index, lane ->
										val progress = (bubbles + index * 0.27f) % 1f
										val y = 79f - progress * (79f - level - 2f)
										val fade = (if (progress < 0.15f) progress / 0.15f else if (progress > 0.8f) (1f - progress) / 0.2f else 1f)
										drawCircle(
											color = Color.White.copy(alpha = 0.5f * fade * fill),
											radius = 0.9f + 0.5f * ((index + 1) % 3),
											center = Offset(lane + 1.2f * sin(progress * 9f + index), y),
										)
									}
								}

								// Play button set in the jelly
								val pulse = 1f + 0.05f * sin(wave) * moving
								val shown = ((fill - 0.55f) / 0.35f).coerceIn(0f, 1f)
								scale(pulse * (0.7f + 0.3f * shown), pivot = Offset(56f, 64f)) {
									drawPath(play, Color.White.copy(alpha = shown))
								}
							}

							// Glass outline and highlights
							drawPath(body, Color.White.copy(alpha = 0.92f), style = Stroke(width = 2.2f))
							drawLine(Color.White.copy(alpha = 0.5f), Offset(38.4f, 52f), Offset(38.4f, 68f), strokeWidth = 1.8f, cap = StrokeCap.Round)
							drawLine(Color.White.copy(alpha = 0.5f), Offset(38.4f, 72f), Offset(38.4f, 73.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)

							// A drop of jelly escaping under the lid
							val drip = 6.5f + 2.2f * sin(wave * 0.5f) * moving
							val dripPath = Path().apply {
								addRoundRect(
									androidx.compose.ui.geometry.RoundRect(
										Rect(61.6f, 34f, 66.4f, 38f + drip),
										androidx.compose.ui.geometry.CornerRadius(2.4f),
									)
								)
							}
							drawPath(dripPath, Brush.verticalGradient(listOf(JellyMark.Pink, JellyMark.Magenta), startY = 34f, endY = 38f + drip), alpha = fill.coerceIn(0f, 1f))

							// Lid
							drawPath(lid, Brush.verticalGradient(listOf(Color.White, Color(0xFFD9D9E0)), startY = 26f, endY = 36f))
							drawLine(Color(0x33000000), Offset(40f, 31f), Offset(68f, 31f), strokeWidth = 0.9f, cap = StrokeCap.Round)
						}
					}
				}
			}
		}
	}
}

/** "EPYC Jelly" with the second word dipped in the jelly gradient. */
@Composable
fun JellyWordmark(modifier: Modifier = Modifier, fontSize: TextUnit = 38.sp) {
	val base = TextStyle(fontFamily = app.epyc.jelly.ui.theme.AppFont, fontSize = fontSize, fontWeight = FontWeight.Black, letterSpacing = (-0.03).em)
	Row(modifier, verticalAlignment = Alignment.Bottom) {
		BasicText("EPYC ", style = base.copy(color = Abyss.Text))
		BasicText("Jelly", style = base.copy(brush = Brush.linearGradient(listOf(JellyMark.Pink, JellyMark.Magenta, Color(0xFF9B4DFF)))))
	}
}

/** Logo and wordmark side by side. */
@Composable
fun JellyBrand(modifier: Modifier = Modifier, logoSize: Dp = 84.dp, fontSize: TextUnit = 38.sp) {
	Row(modifier, verticalAlignment = Alignment.CenterVertically) {
		JellyLogo(logoSize)
		JellyWordmark(Modifier, fontSize)
	}
}

private const val SHEET_FRAMES = 36
private const val SHEET_COLUMNS = 6

/**
 * The EPYC Jelly logo: a rendered glass jar of glowing jelly that sways in a seamless loop.
 * Frames come from a sprite sheet (design/jelly_logo.py) and are cross faded so the motion stays
 * smooth at any refresh rate.
 */
@Composable
fun JellyLogo(size: Dp, modifier: Modifier = Modifier, animated: Boolean = true) {
	val sheet = androidx.compose.ui.graphics.ImageBitmap.imageResource(app.epyc.jelly.R.drawable.jelly_sheet)
	val tile = sheet.width / SHEET_COLUMNS

	val transition = rememberInfiniteTransition(label = "jellyLogo")
	val time by transition.animateFloat(
		0f, SHEET_FRAMES.toFloat(),
		infiniteRepeatable(tween(3600, easing = LinearEasing)),
		label = "frame",
	)
	val glow by transition.animateFloat(0.7f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "glow")

	// Entrance: drops in with a jelly-like bounce
	val pop = remember { Animatable(if (animated) 0.4f else 1f) }
	LaunchedEffect(animated) {
		if (animated) pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 180f))
	}

	Canvas(modifier.size(size)) {
		val position = if (animated) time else 3f
		val first = position.toInt() % SHEET_FRAMES
		val second = (first + 1) % SHEET_FRAMES
		val blend = position - position.toInt()
		val side = this.size.minDimension
		val target = androidx.compose.ui.unit.IntSize(side.toInt(), side.toInt())

		drawCircle(
			brush = Brush.radialGradient(
				listOf(JellyMark.Pink.copy(alpha = 0.5f * glow), JellyMark.Magenta.copy(alpha = 0.14f * glow), Color.Transparent),
				center = Offset(side / 2f, side * 0.56f),
				radius = side * 0.62f,
			),
			radius = side * 0.62f,
			center = Offset(side / 2f, side * 0.56f),
		)

		fun frame(index: Int, alpha: Float) = drawImage(
			image = sheet,
			srcOffset = androidx.compose.ui.unit.IntOffset((index % SHEET_COLUMNS) * tile, (index / SHEET_COLUMNS) * tile),
			srcSize = androidx.compose.ui.unit.IntSize(tile, tile),
			dstSize = target,
			alpha = alpha,
			filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
		)

		scale(pop.value, pivot = Offset(side / 2f, side * 0.86f)) {
			frame(first, 1f)
			if (animated && blend > 0.02f) frame(second, blend)
		}
	}
}
