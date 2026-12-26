# JNI entry points called directly between Rust and Kotlin.
-keepclasseswithmembernames class org.sonora.app.core.SonoraCore {
    native <methods>;
}
-keep class org.sonora.app.core.SonoraCore { *; }

# Native Rust TLS certificate verifier called over JNI from rustls-platform-verifier.
-keep class org.rustls.platformverifier.** { *; }

# Preserve kotlinx.serialization generated serializers and Companion fields.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.sonora.app.**$$serializer { *; }
-keepclassmembers class org.sonora.app.** {
    *** Companion;
}
-keepclasseswithmembers class org.sonora.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Media3 session/service entry points and custom command classes.
-keep class org.sonora.app.playback.SonoraPlaybackService { *; }

# Suppress harmless warnings from optional desktop/JDK references.
-dontwarn java.lang.management.**

