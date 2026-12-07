# Keep ML Kit and OkHttp classes if minification is later enabled
-keep class com.google.mlkit.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
