# Filament is accessed through JNI; keep its public Java API intact.
-keep class com.google.android.filament.** { *; }
-dontwarn com.google.android.filament.**
