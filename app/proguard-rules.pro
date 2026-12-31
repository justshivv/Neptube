# NewPipeExtractor runs JavaScript through Rhino and parses with jsoup/nanojson.
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.mozilla.javascript.**
-dontwarn javax.script.**
-dontwarn java.beans.**
-dontwarn org.jsoup.**
-dontwarn com.google.re2j.**

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class app.neptube.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
