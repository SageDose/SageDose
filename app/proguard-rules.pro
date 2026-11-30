# SageDose Release R8 / ProGuard Keep Rules
# Preserves stacktrace metadata, Moshi JSON backup DTOs/adapters, Room schema entities,
# and Kotlin reflection/serialization structures when isMinifyEnabled = true.

# Preserve readable stacktraces for bug reports
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,*Annotation*

# Moshi KSP-generated JsonAdapters and Backup DTOs (Schema v1–v4)
-keep class com.example.export.*JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-keep class com.example.export.Backup*Dto { *; }
-keep class com.example.export.SageDoseBackupPayload { *; }
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}

# Room Database, DAOs, and Entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Enums serialized by name into Room and JSON backups
-keepclassmembers enum com.example.data.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Wear OS Sync Moshi DTOs and KSP-generated JsonAdapters
-keep class com.example.wear.*JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-keep class com.example.wear.Wear* { *; }

# Kotlin Metadata (used by Moshi KotlinJsonAdapterFactory fallback)
-keep class kotlin.Metadata { *; }
