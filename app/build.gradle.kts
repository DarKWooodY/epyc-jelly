import java.util.Properties

plugins {
	alias(libs.plugins.android.application)
	alias(libs.plugins.kotlin.compose)
	alias(libs.plugins.kotlin.serialization)
}

val localProperties = Properties().apply {
	val file = rootProject.file("local.properties")
	if (file.exists()) file.inputStream().use(::load)
}

android {
	namespace = "app.epyc.jelly"
	compileSdk = libs.versions.android.compileSdk.get().toInt()

	defaultConfig {
		applicationId = "app.epyc.jelly"
		minSdk = libs.versions.android.minSdk.get().toInt()
		targetSdk = libs.versions.android.targetSdk.get().toInt()
		// Bump both for every APK that leaves this machine: the code must grow for an update to install
		versionCode = 56
		versionName = "0.28.1"

		val defaultServer = localProperties.getProperty("epyc.defaultServer", "")
		buildConfigField("String", "DEFAULT_SERVER", "\"$defaultServer\"")

	}

	// Two ways to hand the app out. "direct" is the APK people install themselves: it updates itself
	// from the GitHub releases. "play" is for Google Play, whose rules forbid an app to update itself
	// any other way than through the store: no updater, no permission to install packages.
	flavorDimensions += "store"
	productFlavors {
		create("direct") {
			dimension = "store"
			// GitHub repository ("owner/name") whose releases feed the in-app updater; empty disables it
			val updateRepo = providers.gradleProperty("epyc.updateRepo").getOrElse("")
			buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
		}
		create("play") {
			dimension = "store"
			buildConfigField("String", "UPDATE_REPO", "\"\"")
		}
	}

	buildFeatures {
		buildConfig = true
		compose = true
	}

	compileOptions {
		isCoreLibraryDesugaringEnabled = true
	}

	// Updates only install over a build signed with the same key. Its location and passwords live in
	// local.properties (never committed): epyc.keystore, epyc.keystorePassword, epyc.keyAlias, epyc.keyPassword
	signingConfigs {
		val keystore = localProperties.getProperty("epyc.keystore")
		if (keystore != null) create("release") {
			storeFile = file(keystore)
			storePassword = localProperties.getProperty("epyc.keystorePassword")
			keyAlias = localProperties.getProperty("epyc.keyAlias")
			keyPassword = localProperties.getProperty("epyc.keyPassword")
		}
		// Upload key for Google Play, a different one on purpose: epyc.playKeystore, epyc.playKeystorePassword,
		// epyc.playKeyAlias, epyc.playKeyPassword
		val playKeystore = localProperties.getProperty("epyc.playKeystore")
		if (playKeystore != null) create("play") {
			storeFile = file(playKeystore)
			storePassword = localProperties.getProperty("epyc.playKeystorePassword")
			keyAlias = localProperties.getProperty("epyc.playKeyAlias")
			keyPassword = localProperties.getProperty("epyc.playKeyPassword")
		}
	}

	buildTypes {
		release {
			// Removes the code and resources nothing uses: the APK is several times smaller
			isMinifyEnabled = true
			isShrinkResources = true
			// TVs, sticks and phones are ARM; x86_64 stays for the emulator, 32-bit x86 has no device left
			ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
			proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
			// The key depends on where the build goes, and a key set on the build type would win over the
			// one of the flavor: none here, each flavor carries its own
			signingConfig = null
			val ownKey = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
			productFlavors.getByName("direct").signingConfig = ownKey
			// The Play bundle is signed with its own upload key once there is one
			productFlavors.getByName("play").signingConfig = signingConfigs.findByName("play") ?: ownKey
		}
	}

	lint {
		abortOnError = false
		checkReleaseBuilds = false
	}
}

dependencies {
	implementation(libs.jellyfin.sdk)

	implementation(libs.kotlinx.coroutines)
	implementation(libs.kotlinx.serialization.json)

	implementation(libs.androidx.core)
	implementation(libs.androidx.activity.compose)
	implementation(libs.androidx.lifecycle.runtime)
	implementation(libs.androidx.lifecycle.compose)
	implementation(libs.androidx.compose.foundation)
	implementation(libs.androidx.compose.animation)
	implementation(libs.androidx.compose.ui)
	implementation(libs.androidx.compose.icons)
	debugImplementation(libs.androidx.compose.ui.tooling)

	implementation(libs.androidx.media3.exoplayer)
	implementation(libs.androidx.media3.exoplayer.hls)
	implementation(libs.androidx.media3.ui)
	implementation(libs.androidx.media3.session)
	implementation(libs.jellyfin.androidx.media3.ffmpeg.decoder)
	implementation(libs.libass.media3)

	// Casting to a Chromecast or a TV with Google Cast
	implementation(libs.google.cast.framework)
	implementation(libs.androidx.mediarouter)

	implementation(libs.coil.compose)
	implementation(libs.coil.network.okhttp)

	implementation(libs.timber)
	implementation(libs.androidx.tvprovider)
	implementation(libs.androidx.work.runtime)
	implementation(libs.slf4j.timber)

	coreLibraryDesugaring(libs.android.desugar)
}

// `gradlew dist` builds the release APK and drops it in dist/ named after its version
tasks.register<Copy>("dist") {
	dependsOn("assembleDirectRelease")
	val version = android.defaultConfig.versionName
	from(layout.buildDirectory.file("outputs/apk/direct/release/app-direct-release.apk"))
	into(rootProject.layout.projectDirectory.dir("dist"))
	rename { "EPYC-Jelly-$version.apk" }
}

// `gradlew distPlay` builds the bundle to upload to Google Play and drops it in dist/
tasks.register<Copy>("distPlay") {
	dependsOn("bundlePlayRelease")
	val version = android.defaultConfig.versionName
	from(layout.buildDirectory.file("outputs/bundle/playRelease/app-play-release.aab"))
	into(rootProject.layout.projectDirectory.dir("dist"))
	rename { "EPYC-Jelly-$version-play.aab" }
}
