# R8 Full Mode keep rules for LokaScan (AGP 9.x)

# Keep ViewModel and AndroidViewModel public constructors
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}

# Keep ML Kit ContentProvider and ComponentRegistrar reflection entry points
-keep class com.google.mlkit.common.internal.MlKitInitProvider { *; }
-keep class com.google.firebase.components.ComponentRegistrar
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}

# Keep ML Kit, VisionKit, and DataTransport classes used via reflection or JNI
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_** { *; }
-keep class com.google.android.libraries.vision.visionkit.** { *; }
-keep class com.google.android.datatransport.** { *; }

# Keep native JNI methods and their descriptor classes
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Suppress compile-only annotation and optional ML Kit reference warnings
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.mlkit.**

# Keep PdfBox-Android classes used via reflection or resource loading
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.pdfbox.pdmodel.encryption.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn com.tom_roush.harmony.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
