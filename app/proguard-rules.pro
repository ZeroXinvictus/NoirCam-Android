# NoirCam ProGuard Rules
-keepattributes *Annotation*
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**
-keep class androidx.datastore.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
