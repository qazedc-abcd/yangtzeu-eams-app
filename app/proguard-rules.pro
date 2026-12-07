# WebView JavaScript bridge
-keepclassmembers class com.zichen.yueams.ui.LoginBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-dontwarn org.jspecify.**
-dontwarn com.google.re2j.**
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
