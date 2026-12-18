# R8 Full Mode keep rules for LokaScan (AGP 9.x)

# ViewModel and AndroidViewModel public constructors instantiated by ViewModelProvider reflection
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}

# ML Kit ContentProvider, discovery service, and ComponentRegistrar reflection entry points
-keep class com.google.mlkit.common.internal.MlKitInitProvider { *; }
-keep class com.google.mlkit.common.internal.MlKitComponentDiscoveryService { *; }
-keep class com.google.firebase.components.ComponentRegistrar
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}

# ML Kit Dynamite descriptors and bundled OCR creator (R8 Full Mode requires explicit <init>)
-keep @com.google.android.gms.common.util.DynamiteApi public class * {
    public <init>();
    public <fields>;
    public <methods>;
}

# Native JNI methods, descriptor classes, and @UsedByNative/@UsedByReflection callbacks/exceptions
-keepattributes RuntimeVisible*Annotation*
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keep @com.google.android.apps.common.proguard.UsedBy* class * {
    <init>(...);
}
-keepclassmembers class * {
    @com.google.android.apps.common.proguard.UsedBy* *;
}

# ML Kit bundled text-recognition protobuf message fields accessed via reflection
-keepclassmembers class * extends com.google.android.gms.internal.mlkit_vision_text_bundled_common.zbuf {
    <fields>;
}

# DataTransport backend factory instantiated via reflection from manifest metadata
-keep class * implements com.google.android.datatransport.runtime.backends.BackendFactory {
    public <init>();
}

# PdfBox-Android encryption handlers and protection policies instantiated by SecurityHandlerFactory
-keep,allowobfuscation class * extends com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler {
    public <init>(...);
}
-keep,allowobfuscation class * extends com.tom_roush.pdfbox.pdmodel.encryption.ProtectionPolicy {
    public <init>(...);
}

# BouncyCastle JCA provider instantiated via Class.forName in PdfBox SecurityProvider
-keep class org.bouncycastle.jce.provider.BouncyCastleProvider {
    public <init>();
}
-keepclassmembers class * extends org.bouncycastle.jcajce.provider.util.AlgorithmProvider {
    public <init>();
}

# PdfBox PDNumberTreeNode value types instantiated via reflection during PDF merge and page-label parsing
-keep,allowobfuscation class com.tom_roush.pdfbox.pdmodel.common.PDPageLabelRange {
    public <init>(...);
}
-keep,allowobfuscation class com.tom_roush.pdfbox.pdmodel.documentinterchange.logicalstructure.PDParentTreeValue {
    public <init>(...);
}

# Suppress compile-only annotation, desktop AWT/ImageIO, and optional reference warnings
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.mlkit.**
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn com.tom_roush.harmony.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn com.gemalto.jp2.**
