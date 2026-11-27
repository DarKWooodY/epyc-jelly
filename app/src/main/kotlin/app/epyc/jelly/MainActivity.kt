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
		enableEdgeToEdge()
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
