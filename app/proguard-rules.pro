# Keep kotlinx.serialization generated serializers used by the backup format.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.cuentascasa.app.data.backup.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
