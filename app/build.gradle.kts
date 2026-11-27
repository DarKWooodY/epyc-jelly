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
		versionCode = 30
		versionName = "0.16.1"

		val defaultServer = localProperties.getProperty("epyc.defaultServer", "")
		buildConfigField("String", "DEFAULT_SERVER", "\"$defaultServer\"")

		// GitHub repository ("owner/name") whose releases feed the in-app updater; empty disables it
		val updateRepo = providers.gradleProperty("epyc.updateRepo").getOrElse("")
		buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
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
	}

	buildTypes {
		release {
			// Removes the code and resources nothing uses: the APK is several times smaller
			isMinifyEnabled = true
			isShrinkResources = true
			// TVs, sticks and phones are ARM; x86_64 stays for the emulator, 32-bit x86 has no device left
			ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
			proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
			signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
	dependsOn("assembleRelease")
	val version = android.defaultConfig.versionName
	from(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
	into(rootProject.layout.projectDirectory.dir("dist"))
	rename { "EPYC-Jelly-$version.apk" }
}
