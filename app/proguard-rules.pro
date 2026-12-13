# R8 Full Mode Optimization, Dead-Code Elimination & Essential Library Keep Rules

# Keep native JNI entry points cleanly while stripping unreferenced Java/Kotlin code
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# kotlinx.serialization (used across ProjectModels, SubtitleStyleSpec, ModelCatalog)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.kimo.**$$serializer { *; }
-keepclassmembers class com.kimo.** {
    *** Companion;
}
-keepclasseswithmembers class com.kimo.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Neural / Native Audio & Vision Runtimes (ONNX Runtime, MediaPipe, DeepFilterNet, ML Kit)
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**
-keep class com.deepfilternet.** { *; }
-dontwarn com.deepfilternet.**
-keep class com.rikorose.** { *; }
-dontwarn com.rikorose.**

# Room Persistence
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Media3 / CameraX / Secrets BuildConfig reflection guards
-keepclassmembers class * implements androidx.media3.common.Bundleable { *; }
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# Firebase Firestore @Keep Models & Cloud Sync
-keep @androidx.annotation.Keep class com.kimo.core.cloud.** { *; }
-keepclassmembers class com.kimo.core.cloud.** { *; }

# OkHttp / Okio / Coil GIF (R8 safe guards)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-keep class coil.decode.** { *; }

# Compile-time annotation processor guards (e.g., transitive AutoValue from MediaPipe)
-dontwarn javax.lang.model.**
-dontwarn com.google.auto.value.processor.**
-dontwarn autovalue.shaded.**


