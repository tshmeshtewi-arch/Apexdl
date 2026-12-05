# Release builds are not minified (isMinifyEnabled = false), so these rules are only
# a safety net in case you enable R8 later.
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
