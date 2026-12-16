package com.feraxhp.tlr.map


/**
 * Preloads the underlying native map runtime library on a background thread so opening the
 * map screen for the first time does not stall the UI thread on dynamic library loading.
 */
expect fun preloadMapRuntime()
