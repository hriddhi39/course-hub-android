# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.coursehub.hriddhi.lms.**$$serializer { *; }
-keepclassmembers class com.coursehub.hriddhi.lms.** { *** Companion; }
-keepclasseswithmembers class com.coursehub.hriddhi.lms.** { kotlinx.serialization.KSerializer serializer(...); }

# Retrofit & OkHttp
-dontwarn retrofit2.**
-keepattributes Signature, Exceptions, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# Strip debug logs in Release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
