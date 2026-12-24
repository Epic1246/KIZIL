# R8 Optimization & Keep Rules for Kızıl Kılıç (Release APK)

# Preserve readable stack traces without leaking full file paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Strip low-priority debug/verbose logging in Release builds for zero-overhead 120Hz frame loops
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep Kotlin intrinsics & Compose runtime / ViewModel reflective entrypoints safely
-keep class com.example.MainActivity { *; }
-keep class com.example.ui.CombatViewModel {
    public <init>(android.app.Application);
}

# Keep raw audio and drawable resources referenced by SoundPool / BitmapFactory
-keepclassmembers class com.example.R$raw {
    public static final int *;
}
-keepclassmembers class com.example.R$drawable {
    public static final int *;
}
-keepclassmembers class com.example.R$font {
    public static final int *;
}
