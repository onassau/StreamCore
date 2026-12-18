# Keep persisted WorkManager worker class names stable across obfuscated releases.
# Libraries provide their own consumer rules for Room, Media3, Compose and OkHttp.
-keepnames class * extends androidx.work.ListenableWorker
