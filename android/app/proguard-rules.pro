# Recall AI uses no reflection-based serialization; default optimize rules are sufficient.
# Keep the JavaScript bridge used by the video teacher WebView.
-keepclassmembers class com.recallai.app.ui.teacher.VideoBridge {
    @android.webkit.JavascriptInterface <methods>;
}
