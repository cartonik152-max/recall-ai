# Recall AI uses no reflection-based serialization; default optimize rules are sufficient.
# Keep the JavaScript bridge used by the video teacher WebView.
-keepclassmembers class com.recallai.app.ui.teacher.VideoBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep the JavaScript bridge used by the paywall coins WebView.
-keepclassmembers class com.recallai.app.ui.settings.CoinBridge {
    @android.webkit.JavascriptInterface <methods>;
}
# Credential Manager (Sign in with Google) loads its Play Services provider by reflection.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
