# CineStream ProGuard / R8 Rules
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

# Keep MovieBox Gson response models
-keep class com.example.data.model.** { *; }
-keep class com.example.data.local.** { *; }

# Retrofit & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
