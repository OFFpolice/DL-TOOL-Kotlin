# Keep Chaquopy Python bridge classes & progress callback invoked from downloader.py
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**
-keep class com.offpolice.dltool.ui.PyDownloadProgressListener { *; }
-keepclassmembers class * extends com.offpolice.dltool.ui.PyDownloadProgressListener {
    public void onProgress(long, long, float, long);
    public boolean isCancelled();
}

# Room Database preservation
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.offpolice.dltool.data.** { *; }
-keep @androidx.room.Dao interface com.offpolice.dltool.data.** { *; }

# Strip verbose debug/info logging under R8
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static boolean isLoggable(...);
}
