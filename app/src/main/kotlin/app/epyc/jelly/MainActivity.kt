package app.epyc.jelly

import android.content.Intent
import android.os.Bundle
import app.epyc.jelly.data.DeepLink
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.epyc.jelly.ui.AppRoot

class MainActivity : ComponentActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		// The app is always dark: light system bars (a pale grey band on the right of a phone held
		// sideways with three-button navigation) would stand out on every screen
		enableEdgeToEdge(
			statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
			navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
		)
		super.onCreate(savedInstanceState)
		DeepLink.handle(intent)
		setContent { AppRoot() }
	}

	// A title picked on the home screen of the TV while the app is already running
	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
		DeepLink.handle(intent)
	}
}
