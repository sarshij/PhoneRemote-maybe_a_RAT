# Phone Remote ProGuard Rules
-keep class com.remotecontrol.model.** { *; }
-keep class com.remotecontrol.** { *; }
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Ktor
-dontwarn io.ktor.**
-dontwarn org.slf4j.**

# CameraX
-dontwarn androidx.camera.**
