# The code is open (GPL): names are kept, only what is never used gets removed.
-dontobfuscate

# Native libraries call back into these classes by name
-keep class io.github.peerless2012.ass.** { *; }
-keep class androidx.media3.decoder.ffmpeg.** { *; }

# Logging bridge of the Jellyfin SDK, found by name at run time
-keep class org.slf4j.** { *; }
-keep class com.spiral_root.android.slf4j_timber.** { *; }

# Optional parts of libraries that are not on Android
-dontwarn **
