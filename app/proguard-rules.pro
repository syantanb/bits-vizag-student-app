# WorkManager persists the worker class name and uses its public constructor.
-keep class com.example.live.AttendanceSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
