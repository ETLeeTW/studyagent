# Keep stack trace line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Application, Room & Data models
-keep class com.example.StudyPlannerApplication { *; }
-keep class com.example.data.local.** { *; }

# Preserve enum values() / valueOf() for DataStore and Room TypeConverters
-keepclassmembers enum com.example.data.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# WorkManager workers (reflection-instantiated)
-keep class com.example.data.calendar.CalendarSyncWorker { <init>(...); }
-keep class com.example.data.backup.AutoBackupWorker { <init>(...); }
-keep class com.example.data.reminder.TaskReminderWorker { <init>(...); }
-keepnames class * extends androidx.work.ListenableWorker
-keepclassmembers class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepclassmembers class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Services, BroadcastReceivers & Glance AppWidget
-keep class com.example.ui.pomodoro.PomodoroTimerService { *; }
-keep class com.example.ui.pomodoro.PomodoroTileService { *; }
-keep class com.example.ui.pomodoro.PomodoroRecoveryReceiver { *; }
-keep class com.example.data.reminder.TaskReminderAlarmReceiver { *; }
-keep class com.example.data.reminder.TaskReminderActionReceiver { *; }
-keep class com.example.widget.StudyPlannerWidgetReceiver { *; }
-keep class com.example.widget.StudyPlannerWidget { *; }
