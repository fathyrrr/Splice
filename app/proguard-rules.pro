# Keep Room entities & WorkManager workers
-keep class com.splice.app.data.db.** { *; }
-keep class com.splice.app.worker.** { *; }

# Keep engine models for diagnostics/serialization
-keep class com.splice.app.engine.** { *; }

# NewPipeExtractor + Rhino JS engine (for YouTube signature/n-param decryption)
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.mozilla.javascript.engine.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn org.schabi.newpipe.extractor.**
-keep class org.schabi.newpipe.extractor.** { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
