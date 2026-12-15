package com.feraxhp.tlr.map.style

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


/**
 * Central visual configuration for TransMilenio and SITP map overlays.
 *
 * All zoom thresholds, dot sizes, outline widths, 3D footprint opacities, wagon label scales,
 * amenity badge offsets, and seed colors live here so visual density can be tuned in one place.
 */
object TransitOverlayConfig {


    /**
     * TransMilenio trunk stations and architectural areas.
     *
     * Shown as a single overview dot per station at mid zoom, fading in smoothly at
     * [stationDotMinZoom] and dissolving into multi-colored 3D architectural footprints
     * (and flat dashed tunnels) at [Footprint.appearAtZoom].
     */
    object TransMilenio {
        /** Harmonized seed colors for each TransMilenio architectural area type. */
        val colorSeed         = Color(0xFFD32F2F) // Boarding wagons (red)
        val platformColorSeed = Color(0xFFEF6C00) // Portal/feeder platforms (amber)
        val buildingColorSeed = Color(0xFF5E35B1) // Main portal buildings (indigo)
        val tunnelColorSeed   = Color(0xFF00838F) // Transfer tunnels & inter-trunk links (teal)

        /** Lowest zoom level where TransMilenio station overview dots begin fading in. */
        const val stationDotMinZoom = 11.5f

        /** Zoom span over which overview dots fade from transparent to full opacity. */
        const val dotFadeInOverZoomLevels = 0.5f

        /** Exponential growth curve for dot radius (> 1 grows faster at close zoom). */
        const val radiusScaleCurve = 1.35f

        // Overview dot radius (city view -> neighborhood view before dissolving into footprints).
        val stationRadiusAtMinZoom        = 2.2.dp
        val stationRadiusAtZoom13         = 3.4.dp
        val stationRadiusBeforeFootprint  = 4.6.dp
        val fallbackStationRadiusAtStreet = 6.8.dp

        /** Real architectural footprints of TransMilenio stations and Portales. */
        object Footprint {
            /** Zoom level where station footprints begin fading in (and overview dots begin fading out). */
            const val appearAtZoom = 14.2f

            /** Zoom span over which footprints fade in and overview dots fade out. */
            const val fadeInOverZoomLevels = 0.6f

            /** Extrusion opacity for elevated main structures (wagons, platforms, portal buildings). */
            const val structureOpacityLight = 0.72f
            const val structureOpacityDark  = 0.80f

            /** Extrusion opacity for station entrances (`Entrada` + `Conexa`, tinted with `tertiary`). */
            const val entranceOpacityLight = 0.82f
            const val entranceOpacityDark  = 0.88f

            /** Extrusion opacity for low internal walkways connecting wagons (`Transicion`). */
            const val walkwayOpacityLight = 0.60f
            const val walkwayOpacityDark  = 0.68f

            /** Flat 2D fill & dashed outline styling for underground transfer tunnels (`Conexion`). */
            const val tunnelFillOpacityLight = 0.34f
            const val tunnelFillOpacityDark  = 0.44f
            const val tunnelOutlineOpacity   = 0.90f
            val tunnelDashPattern            = listOf(3f, 2f)

            /** Base ground outline opacity and stroke widths around the real station geometry. */
            const val outlineOpacity = 0.88f
            val outlineWidthMin      = 0.9.dp
            val outlineWidthMax      = 1.6.dp

            /** Highlight styling applied to all sections of a selected station. */
            const val selectedExtrusionOpacity = 0.92f
            val selectedOutlineWidth           = 2.6.dp
        }

        /** Centered wagon letter labels (`A`, `B`, `C`...) on regular station wagons. */
        object WagonLabels {
            /** Zoom level where wagon letters begin fading in on top of station footprints. */
            const val appearAtZoom = 15.0f

            /** Zoom span over which wagon letters fade from transparent to full opacity. */
            const val fadeInOverZoomLevels = 0.4f

            val textSizeMin = 10.sp
            val textSizeMid = 12.sp
            val textSizeMax = 14.sp
            val haloWidth   = 1.5.dp
        }

        /** Station amenity badges (Bike Parking and Wi-Fi). */
        object Amenities {
            /** Zoom level where station amenity badges begin fading in. */
            const val appearAtZoom = 14.6f

            /** Zoom span over which amenity badges fade from transparent to full opacity. */
            const val fadeInOverZoomLevels = 0.5f

            /** Size of the monochrome Material vector icon rendered inside each badge. */
            val iconSize = 13.dp

            /** Circular badge radius and border thickness. */
            val badgeRadiusMin   = 8.5.dp
            val badgeRadiusMax   = 10.5.dp
            val badgeStrokeWidth = 1.dp

            /** Screen-space offsets keeping badges cleanly above wagon letters and non-overlapping. */
            val verticalOffset = (-18).dp
            val pairedOffsetX  = 11.dp
        }
    }

    /**
     * SITP zonal bus stops (harmonized blue).
     *
     * Hidden at city zoom to avoid clutter and faded in smoothly starting at [appearAtZoom].
     */
    object Sitp {
        val colorSeed = Color(0xFF1976D2)

        /** Zoom level where SITP stops begin appearing (higher = must zoom in closer). */
        const val appearAtZoom = 13.5f

        /** Zoom span over which SITP stops fade from transparent to [maxOpacity]. */
        const val fadeInOverZoomLevels = 0.5f

        /** Final opacity once fully faded in (`0f..1f`). */
        const val maxOpacity = 0.95f

        /** Exponential growth curve for dot radius (> 1 grows faster at close zoom). */
        const val radiusScaleCurve = 1.35f

        // Stop dot radius (neighborhood view -> street view).
        val radiusWhenAppearing = 1.8.dp
        val radiusAtZoom16      = 3.2.dp
        val radiusAtZoom17_5    = 5.5.dp
        val radiusAtZoom19      = 8.0.dp
    }

    /** Subtle halo drawn around every dot (tinted with map land color) to separate nearby markers. */
    object DotOutline {
        val widthAtCityZoom         = 0.6.dp
        val widthAtNeighborhoodZoom = 1.1.dp
        val widthAtStreetZoom       = 1.6.dp
    }
}
