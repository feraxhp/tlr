# Keep rules for TLR Android release builds.
# Library consumer rules (kotlinx.serialization, Room, Ktor, OkHttp, MapLibre, AndroidX)
# are merged automatically by R8. Keep this file strictly surgical.

# Reflective cold-start native library preload in MapRuntimeWarmup.android.kt
-keep class org.maplibre.nativeffi.MaplibreNative {
    public static void loadNativeLibrary();
}
