# Keep Room Database Entities, DAOs, and generated classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep ML Kit bundled Barcode Scanning classes
-keep class com.google.mlkit.vision.barcode.** { *; }
-keep class com.google.mlkit.vision.common.** { *; }
-keepclassmembers class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Keep ZXing Core classes
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# Keep Biometric Prompt
-keep class androidx.biometric.** { *; }

# Keep Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Preserve line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
