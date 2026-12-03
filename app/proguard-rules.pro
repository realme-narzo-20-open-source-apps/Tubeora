# NewPipeExtractor & Rhino JS engine
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.mozilla.javascript.optimizer.**
-dontwarn jdk.dynalink.**
-dontwarn java.lang.invoke.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn org.jsoup.**
-dontwarn com.grack.nanojson.**

# Kotlin Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.opentube.app.**$$serializer { *; }
-keepclassmembers class com.opentube.app.** { *** Companion; }

# Room & Media3
-keep class androidx.room.** { *; }
-dontwarn androidx.media3.**
