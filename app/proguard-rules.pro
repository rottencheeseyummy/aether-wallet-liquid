# Aether Wallet - Hardened R8 / ProGuard Rules
-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'aether.internal'
-flattenpackagehierarchy 'aether.obf'

# Strip all Android logging in release builds for anti-reversing & zero secret leakage
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.aether.wallet.domain.model.**$$serializer { *; }
-keepclassmembers class com.aether.wallet.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.aether.wallet.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# CameraX & ZXing
-keep class androidx.camera.** { *; }
-dontwarn com.google.zxing.**
