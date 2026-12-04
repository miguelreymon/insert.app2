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

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# Keep LibretroDroid JNI & native bridge
-keep class com.swordfish.libretrodroid.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keep class com.example.model.** { *; }
-keep class com.example.data.** { *; }
-keep class com.example.dashboard.** { *; }
-keep class io.ktor.server.cio.** { *; }
-keep class io.ktor.server.websocket.** { *; }
-keep class io.ktor.websocket.** { *; }
-keep class org.slf4j.** { *; }
-dontwarn io.ktor.**
-dontwarn kotlinx.atomicfu.**
-dontwarn okhttp3.**
-dontwarn org.slf4j.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
