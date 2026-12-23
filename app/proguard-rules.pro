-keepclassmembers class app.bela.rhythm.MainActivity$BelaNativeBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface, *Annotation*

# Fix R8 missing optional annotation referenced by kotlinx-datetime (inside adhan2)
-dontwarn kotlinx.serialization.**