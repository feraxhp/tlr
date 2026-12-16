package com.feraxhp.tlr.map.style

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


/**
 * Central visual configuration for TransMilenio and SITP map overlays.
 *
 * All zoom thresholds, dot sizes, outline widths, 3D footprint opacities, trunk corridor
 * strokes, zone badges, amenity badge offsets, and SITP zone overlay opacities live here
 * so visual density can be tuned in one place.
 */
object TransitOverlayConfig {

    /**
     * TransMilenio trunk corridors, stations, architectural areas, and zone badges.
     *
     * Shown as official trunk-colored lines and overview dots at mid zoom, dissolving into
     * multi-colored 3D architectural footprints (and flat dashed tunnels) at [Footprint.appearAtZoom].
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

        /** Official TransMilenio trunk corridor polylines (`A`..`M`). */
        object TrunkLines {
            /** Lowest zoom level where trunk corridor lines begin fading in. */
            const val minZoom = 8.5f

            /** Zoom span over which trunk lines fade from transparent to [opacity]. */
            const val fadeInOverZoomLevels = 0.8f

            /** Soft official-color line opacity (`0f..1f`). */
            const val opacity = 0.50f

            val widthAtCityZoom         = 2.2.dp
            val widthAtNeighborhoodZoom = 4.0.dp
            val widthAtStreetZoom       = 6.4.dp
        }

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

        /** Compact official-color trunk-zone letter badge (`A`..`M`) attached to close-up stations. */
        object ZoneBadges {
            /** Zoom level where station trunk-zone badges begin fading in. */
            const val appearAtZoom = 14.6f

            /** Zoom span over which trunk-zone badges fade from transparent to full opacity. */
            const val fadeInOverZoomLevels = 0.5f

            val badgeRadiusMin = 6.4.dp
            val badgeRadiusMax = 7.8.dp
            val strokeWidth    = 1.1.dp
            val textSizeMin    = 8.6.sp
            val textSizeMax    = 10.sp

            /** Offset cleanly below wagon letters so it never covers wagon labels or amenities. */
            val verticalOffset = 21.dp
        }

        /** Station amenity badges (Bike Parking and Wi-Fi). */
        object Amenities {
            /** Zoom level where station amenity badges begin fading in. */
            const val appearAtZoom = 14.6f

            /** Zoom span over which amenity badges fade from transparent to full opacity. */
            const val fadeInOverZoomLevels = 0.5f

            /** Size of the monochrome Material vector icon rendered inside each badge. */
            val iconSize = 12.dp

            /** Circular badge radius and border thickness. */
            val badgeRadiusMin   = 7.2.dp
            val badgeRadiusMax   = 8.6.dp
            val badgeStrokeWidth = 1.1.dp

            /** Screen-space offsets keeping badges cleanly above wagon letters and non-overlapping. */
            val verticalOffset = (-21).dp
            val pairedOffsetX  = 9.5.dp
        }
    }

    /**
     * SITP zonal bus stops (harmonized blue) and toggleable official SITP zone areas.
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

        /** Official 9 SITP zonal area polygons toggled from the top-right map control. */
        object Zones {
            /** Official-color polygon fill opacity at city zoom, fading toward transparent as zoom increases. */
            const val fillOpacity      = 0.30f
            const val fillMinOpacity   = 0.0f
            const val fadeOutStartZoom = 11.5f
            const val fadeOutEndZoom   = 16.0f

            /** Zone boundary stroke opacity (also fading as zoom increases) and zoom-scaled widths. */
            const val outlineOpacity    = 0.65f
            const val outlineMinOpacity = 0.08f
            val outlineWidthMin         = 1.2.dp
            val outlineWidthMax         = 2.4.dp

            /** Centered zone label zoom range (visible at city/district zoom, fades out at street zoom). */
            const val labelMinZoom          = 9.5f
            const val labelFadeOutStartZoom = 13.8f
            const val labelFadeOutEndZoom   = 14.6f
            const val labelMaxOpacity       = 0.82f
            val labelTextSizeMin            = 10.sp
            val labelTextSizeMax            = 12.sp
            val labelHaloWidth              = 1.4.dp
            val labelHaloBlur               = 0.8.dp
        }
    }

    /** Subtle halo drawn around every dot (tinted with map land color) to separate nearby markers. */
    object DotOutline {
        val widthAtCityZoom         = 0.6.dp
        val widthAtNeighborhoodZoom = 1.1.dp
        val widthAtStreetZoom       = 1.6.dp
    }

    /**
     * Active selection overlays: route trajectories, route stop highlights, transfer
     * intersection beacons, and selected station rings.
     */
    object Selection {
        /** Distinct high-visibility accent for transfer intersection stations. */
        val transferHighlightSeed = Color(0xFFF59E0B)

        /** Distinct emerald accent for point-to-point origin pins and walking circles. */
        val originZoneSeed = Color(0xFF10B981)

        object Routes {
            const val directOpacity   = 0.92f
            const val transferOpacity = 0.78f
            const val casingOpacity   = 0.85f

            val casingWidthAtCity   = 5.6.dp
            val casingWidthAtStreet = 9.0.dp

            val directWidthAtCity   = 3.4.dp
            val directWidthAtStreet = 5.6.dp

            val transferWidthAtCity   = 2.6.dp
            val transferWidthAtStreet = 4.4.dp
        }

        object Stops {
            val routeStopRadiusAtCity   = 3.2.dp
            val routeStopRadiusAtStreet = 5.6.dp
            val routeStopStrokeWidth    = 1.4.dp

            val transferHaloRadiusAtCity   = 10.5.dp
            val transferHaloRadiusAtStreet = 15.0.dp
            const val transferHaloOpacity  = 0.34f
            val transferCoreRadiusAtCity   = 5.6.dp
            val transferCoreRadiusAtStreet = 8.4.dp
            val transferCoreStrokeWidth    = 2.2.dp

            val selectedHaloRadiusAtCity   = 11.5.dp
            val selectedHaloRadiusAtStreet = 16.0.dp
            const val selectedHaloOpacity  = 0.28f
            val selectedCoreRadiusAtCity   = 6.2.dp
            val selectedCoreRadiusAtStreet = 9.0.dp
            val selectedCoreStrokeWidth    = 2.4.dp
        }
    }

    /**
     * Live user location dot and subtle translucent halo, scaled with the same exponential
     * zoom curve as transit stations so it stays compact at city zoom and crisp up close.
     */
    object UserLocation {
        val colorSeed = Color(0xFF2979FF)

        const val radiusScaleCurve = 1.35f
        const val haloOpacity      = 0.24f

        val coreRadiusAtCity   = 2.6.dp
        val coreRadiusAtZoom13 = 3.8.dp
        val coreRadiusAtZoom16 = 5.4.dp
        val coreRadiusAtStreet = 7.4.dp

        val haloRadiusAtCity   = 5.4.dp
        val haloRadiusAtZoom13 = 7.8.dp
        val haloRadiusAtZoom16 = 11.2.dp
        val haloRadiusAtStreet = 15.0.dp

        val strokeWidthAtCity   = 1.0.dp
        val strokeWidthAtMid    = 1.6.dp
        val strokeWidthAtStreet = 2.2.dp
    }
}
