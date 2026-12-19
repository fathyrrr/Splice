# Keep Room entities & WorkManager workers
-keep class com.splice.app.data.db.** { *; }
-keep class com.splice.app.worker.** { *; }

# Keep engine models for diagnostics/serialization
-keep class com.splice.app.engine.** { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
