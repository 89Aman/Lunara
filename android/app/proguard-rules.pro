# Keep kotlinx.serialization runtime & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Lunara serialized API & cache models
-keep,includedescriptorclasses class com.lunara.tracker.model.**$$serializer { *; }
-keepclassmembers class com.lunara.tracker.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.lunara.tracker.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers enum com.lunara.tracker.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Sentry
-keep class io.sentry.** { *; }
-dontwarn io.sentry.**

# Keep Coil
-keep class coil.** { *; }
-dontwarn coil.**

# Keep Room & WorkManager database implementations instantiated via reflection
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.** { *; }
-dontwarn androidx.work.**
