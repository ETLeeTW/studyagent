# Keep stack trace line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room & WorkManager reflection-instantiated classes
-keep class com.example.data.local.** { *; }
-keep class com.example.data.calendar.CalendarSyncWorker { <init>(...); }

# Preserve enum values() / valueOf() for DataStore and Room TypeConverters
-keepclassmembers enum com.example.data.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# AndroidX WorkManager & Coroutines
-keepnames class * extends androidx.work.ListenableWorker
-keepclassmembers class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepclassmembers class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
