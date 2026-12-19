package com.feraxhp.tlr.map


actual fun preloadMapRuntime() {
    runCatching {
        val loaderClass = Class.forName("org.maplibre.nativeffi.MaplibreNative")
        loaderClass.getMethod("loadNativeLibrary").invoke(null)
    }
}
