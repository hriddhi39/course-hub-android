# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.coursehub.hriddhi.lms.data.model.**$$serializer { *; }
-keepclassmembers class com.coursehub.hriddhi.lms.data.model.** { *** Companion; }
-keepclasseswithmembers class com.coursehub.hriddhi.lms.data.model.** { kotlinx.serialization.KSerializer serializer(...); }

# Retrofit & OkHttp
-dontwarn retrofit2.**
-keepattributes Signature, Exceptions, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# YouTube Player
-keep class com.pierfrancescosoffritti.androidyoutubeplayer.** { *; }

# Strip debug logs in Release builds (security requirement)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
