package com.feraxhp.tlr.map.style

import tlr.sharedui.generated.resources.Res


/**
 * Bundled Geist SDF glyph fontstack names and URI resolver for MapLibre map labels.
 *
 * Pre-generated `.pbf` glyph ranges live under `composeResources/files/map_glyphs/` so map
 * typography renders completely offline using Geist without relying on an external glyph server.
 */
object MapFonts {
    const val REGULAR   = "Geist-Regular"
    const val MEDIUM    = "Geist-Medium"
    const val SEMI_BOLD = "Geist-SemiBold"
    const val BOLD      = "Geist-Bold"
    const val ITALIC    = "Geist-Italic"

    private const val GLYPH_SENTINEL_FILE = "$REGULAR/0-255.pbf"
    private const val GLYPH_SENTINEL_PATH = "files/map_glyphs/$GLYPH_SENTINEL_FILE"

    /**
     * Resolves the bundled Geist SDF glyph URL template for MapLibre's `"glyphs"` style field.
     *
     * Rewrites Android's `file:///android_asset/` prefix from Compose Resources into MapLibre's
     * native `asset://` scheme while preserving the `{fontstack}` and `{range}` placeholders.
     */
    fun bundledGlyphsUrl(): String {
        val sentinelUri = Res.getUri(GLYPH_SENTINEL_PATH)
        val baseUri = sentinelUri
            .replace("file:///android_asset/", "asset://")
            .substringBeforeLast("/$GLYPH_SENTINEL_FILE")
        return "$baseUri/{fontstack}/{range}.pbf"
    }
}
