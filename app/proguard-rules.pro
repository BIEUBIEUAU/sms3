# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Keep line number information for readable crash stack traces
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# Retrofit & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keep interface com.example.data.remote.GroqApiService { *; }

# Moshi codegen & reflection
-keep class com.squareup.moshi.** { *; }
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class com.example.data.remote.*JsonAdapter { *; }
-keep class com.example.data.local.*JsonAdapter { *; }
-keep class com.example.data.local.AllowedNumber { *; }
-keep class com.example.data.local.StoredApiKeyRecord { *; }
-keep class com.example.data.remote.GroqChatMessage { *; }
-keep class com.example.data.remote.GroqChatRequest { *; }
-keep class com.example.data.remote.GroqChatChoice { *; }
-keep class com.example.data.remote.GroqChatResponse { *; }

# Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep class com.example.data.local.SmsHistoryEntity { *; }
-keep interface com.example.data.local.SmsHistoryDao { *; }

