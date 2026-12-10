# Keep Kotlinx Serialization generated serializers
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.healthsync.app.network.**$$serializer { *; }
-keepclassmembers class com.healthsync.app.network.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.healthsync.app.data.**$$serializer { *; }
-keepclassmembers class com.healthsync.app.data.** {
    *** Companion;
}
# Keep Health Connect client & widget / notification receivers
-keep class com.healthsync.app.widget.** { *; }
-keep class com.healthsync.app.notification.** { *; }
-keep class com.healthsync.app.worker.** { *; }
