# Keep JavascriptInterface bridges used in BrowserScreen WebView
-keepattributes *Annotation*
-keepclassmembers class com.example.ui.browser.** {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve Room entities/DAOs and Media3/OkHttp reflection classes
-keep class com.example.data.model.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn java.beans.**
-dontwarn javax.script.**
