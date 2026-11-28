package app.epyc.jelly.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.epyc.jelly.ui.theme.Abyss
import app.epyc.jelly.ui.theme.LocalLayout
import androidx.compose.foundation.layout.widthIn
import app.epyc.jelly.ui.theme.T
import app.epyc.jelly.ui.theme.Type

class Option(
	val label: String,
	val icon: ImageVector? = null,
	val selected: Boolean = false,
	val detail: String? = null,
	val onClick: () -> Unit,
)

/**
 * Panel sliding in from the right with a list of choices: used for item menus, sorting, filters and
 * settings. It lives in its own window, so the remote's focus cannot wander behind it.
 */
@Composable
fun OptionsDialog(title: String, options: List<Option>, onDismiss: () -> Unit, subtitle: String? = null) {
	Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
		// The key that opened the panel (a long press on OK) is still held down when it appears. Its
		// release must not count as a click on the first option, so OK only works once it was pressed here.
		var armed by remember { mutableStateOf(false) }
		val enter = remember { Animatable(0f) }
		LaunchedEffect(Unit) { enter.animateTo(1f, tween(260, easing = Abyss.Ease)) }

		Box(
			contentAlignment = Alignment.CenterEnd,
			modifier = Modifier
				.fillMaxSize()
				.background(Color.Black.copy(alpha = 0.45f * enter.value))
				// Touch screens: a tap next to the panel puts it away
				.pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
				.onPreviewKeyEvent { event ->
					val confirm = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
					when {
						!confirm -> false
						event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0 -> { armed = true; false }
						else -> !armed
					}
				},
		) {
			Column(
				modifier = Modifier
					.padding(horizontal = if (LocalLayout.current.compact) 12.dp else 32.dp, vertical = 32.dp)
					.widthIn(max = 360.dp)
					.fillMaxWidth()
					.heightIn(max = 520.dp)
					.graphicsLayer {
						alpha = enter.value
						translationX = (1f - enter.value) * 80f
					}
					.clip(Abyss.PanelShape)
					// A tap on the panel itself, between two choices, is not a tap next to it
					.pointerInput(Unit) { detectTapGestures { } }
					.background(Color(0xF2141820))
					.border(1.dp, Abyss.GlassBorder, Abyss.PanelShape)
					.padding(vertical = 18.dp),
			) {
				T(title, style = Type.Title, maxLines = 2, modifier = Modifier.padding(horizontal = 24.dp))
				if (subtitle != null) {
					T(subtitle, style = Type.Label, color = Abyss.TextDim, maxLines = 1, modifier = Modifier.padding(horizontal = 24.dp))
				}
				val initial = options.indexOfFirst { it.selected }.coerceAtLeast(0)
				LazyColumn(
					state = rememberLazyListState(initialFirstVisibleItemIndex = (initial - 3).coerceAtLeast(0)),
					contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
					verticalArrangement = Arrangement.spacedBy(4.dp),
				) {
					items(options.size) { index ->
						OptionRow(options[index], focusFirst = index == initial)
					}
				}
			}
		}
	}
}

@Composable
private fun OptionRow(option: Option, focusFirst: Boolean) {
	val requester = remember { FocusRequester() }
	LaunchedEffect(Unit) {
		if (focusFirst) {
			// The panel's window needs a moment before it can take the focus of the remote
			repeat(4) {
				if (runCatching { requester.requestFocus() }.isSuccess) return@LaunchedEffect
				delay(60)
			}
		}
	}
	Focusable(
		onClick = option.onClick,
		shape = RoundedCornerShape(14.dp),
		scale = 1.02f,
		outline = false,
		modifier = Modifier.fillMaxWidth().focusRequester(requester),
	) { focused ->
		val background by animateColorAsState(if (focused) Abyss.Accent else Color.Transparent, tween(160), label = "optionBg")
		val content = if (focused) Abyss.OnLight else Abyss.Text
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(12.dp),
			modifier = Modifier.fillMaxWidth().background(background).padding(horizontal = 14.dp, vertical = 11.dp),
		) {
			if (option.icon != null) Icon(option.icon, tint = content, size = 18.dp)
			Column(Modifier.weight(1f)) {
				T(option.label, color = content, style = Type.BodyStrong, maxLines = 2)
				if (option.detail != null) T(option.detail, color = if (focused) Abyss.OnLightDim else Abyss.TextDim, style = Type.Label, maxLines = 1)
			}
			if (option.selected) Icon(Icons.Rounded.Check, tint = content, size = 18.dp)
		}
	}
}
