# Add project specific ProGuard rules here.
-keepattributes *Annotation*
-keepclassmembers class * {
    @javax.inject.* *;
}
-keep class com.seve.app.data.** { *; }
