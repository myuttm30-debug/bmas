# Preserve all names and debug info for reliable Firestore/Room reflection and stack traces
-dontobfuscate
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Keep all application data models, Room entities/DAOs, Auth, Payment, and Messaging classes intact
-keep class com.example.data.** { *; }
-keepclassmembers class com.example.data.** { *; }
-keep class com.example.offline.** { *; }
-keepclassmembers class com.example.offline.** { *; }
-keep class com.example.payment.** { *; }
-keep class com.example.messaging.** { *; }
-keep class com.example.auth.** { *; }
-keep class com.example.calling.** { *; }
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Keep Firestore @IgnoreExtraProperties and @PropertyName annotated classes/members
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}

-dontwarn okhttp3.**
-dontwarn okio.**
