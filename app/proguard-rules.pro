# Keep kotlinx.serialization runtime & metadata under R8
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.costcogoldalerts.app.model.** { *; }

# Keep WorkManager worker classes
-keep class com.costcogoldalerts.app.worker.** { *; }

# Jsoup optional JDK annotations
-dontwarn org.jsoup.**
-dontwarn javax.annotation.**
-dontwarn org.jspecify.**
