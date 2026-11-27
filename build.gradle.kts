import java.util.Properties

plugins {
	alias(libs.plugins.android.application) apply false
}

buildscript {
	dependencies {
		classpath(libs.kotlin.gradle)
	}
}

// Optional: keep build outputs out of the source folder (useful when sources live on a network share).
// Set `epyc.buildRoot=<dir>` in local.properties.
val localProperties = Properties().apply {
	val file = rootProject.file("local.properties")
	if (file.exists()) file.inputStream().use(::load)
}
localProperties.getProperty("epyc.buildRoot")?.let { buildRoot ->
	allprojects {
		layout.buildDirectory.set(File(buildRoot, "out/${project.name}"))
	}
}
