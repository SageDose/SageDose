# SageDose Wear OS Companion ProGuard / R8 Keep Rules
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,*Annotation*

# Moshi KSP-generated JsonAdapters and Wear Sync DTOs
-keep class com.example.wear.sync.*JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-keep class com.example.wear.sync.Wear* { *; }
-keep class kotlin.Metadata { *; }
