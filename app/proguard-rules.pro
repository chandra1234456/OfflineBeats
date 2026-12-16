# R8 keep rules for OfflineBeats release builds.
# Libraries (Media3, WorkManager, Compose, Play services Nearby, CameraX) ship their own rules;
# these cover what only this app knows about.

# Readable crash reports in Play Console (with the mapping file in the bundle).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- Audio Enhancer: JNI ---
# libobmp3.so looks these up by exact name: Java_com_chandra_offlinebeats_enhancer_Mp3Encoder_native*.
# Renaming the class or its native methods would crash the encoder at runtime.
-keep class com.chandra.offlinebeats.enhancer.Mp3Encoder { native <methods>; }
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }

# --- WorkManager creates the worker by class name (also after the app restarts) ---
-keep class com.chandra.offlinebeats.enhancer.EnhanceWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# --- Enums saved by name (Enhancer queue state.json, settings) ---
# valueOf(name) must still find the same names after shrinking.
-keepclassmembers enum com.chandra.offlinebeats.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# --- Media playback service and activity are declared in the manifest (kept automatically) ---
