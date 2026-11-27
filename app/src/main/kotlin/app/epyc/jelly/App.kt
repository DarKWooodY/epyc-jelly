package app.epyc.jelly

import android.app.Application
import app.epyc.jelly.data.Jelly
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade

class App : Application(), SingletonImageLoader.Factory {
	override fun onCreate() {
		super.onCreate()
		if (BuildConfig.DEBUG) timber.log.Timber.plant(timber.log.Timber.DebugTree())
		app.epyc.jelly.data.Settings.init(this)
		Jelly.init(this)
		app.epyc.jelly.data.Downloads.init(this)
		app.epyc.jelly.data.TvHome.schedule(this)
	}

	// Every image fades in: no popping artwork
	override fun newImageLoader(context: PlatformContext): ImageLoader =
		ImageLoader.Builder(context)
			.crossfade(350)
			.build()
}
