package com.feraxhp.tlr.transit.realtime

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.transit.TransitAgency


private val ELECTRIC_GREEN_SITP_PREFIXES = listOf("Z37", "Z63", "Z67", "Z92")
private val EURO_VI_YELLOW_SITP_PREFIXES = listOf("Z93")

/**
 * Physical visual identity and real-world proportions (in meters) for a Bogotá transit
 * vehicle based on its [TransitAgency] and official fleet prefix (`vehicle.label`).
 */
@Immutable
data class BusLivery(
    val bodyColorHex: String,
    val roofColorHex: String?,
    val windshieldColorHex: String,
    val headlightColorHex: String,
    val displayName: String,
    val lengthMeters: Double,
    val widthMeters: Double,
    val heightMeters: Double,
    val isArticulated: Boolean = false,
)

/**
 * Resolves real-world Bogotá bus colors and 3D proportions from [TransitAgency] and the
 * GTFS-Realtime `vehicle.label` fleet code (e.g., `Z93-4010`, `Z37-1204`, `T10620`).
 *
 * SITP Zonal defaults to official blue (`#1565C0`) and overrides with verified 100%-pure
 * operator fleet liveries where known:
 * - `Z37` (La Rolita), `Z63`, `Z67` (Green Móvil), `Z92` (Mueve Usme) -> Electric Green
 * - `Z93` (Gran Américas Usme) -> Euro VI Yellow
 */
object BusLiveryResolver {

    val TRONCAL_RED = BusLivery(
        bodyColorHex = "#D32F2F",
        roofColorHex = null,
        windshieldColorHex = "#111827",
        headlightColorHex = "#FFF59D",
        displayName = "TransMilenio Troncal",
        lengthMeters = 18.0,
        widthMeters = 2.8,
        heightMeters = 3.5,
        isArticulated = true,
    )

    val DUAL_RED_GREY = BusLivery(
        bodyColorHex = "#C62828",
        roofColorHex = "#546E7A",
        windshieldColorHex = "#111827",
        headlightColorHex = "#FFF59D",
        displayName = "Bus Dual",
        lengthMeters = 13.5,
        widthMeters = 2.7,
        heightMeters = 3.4,
    )

    val ALIMENTADOR_GREEN = BusLivery(
        bodyColorHex = "#2E7D32",
        roofColorHex = null,
        windshieldColorHex = "#111827",
        headlightColorHex = "#FFF59D",
        displayName = "Alimentador",
        lengthMeters = 12.5,
        widthMeters = 2.6,
        heightMeters = 3.3,
    )

    val SITP_BLUE = BusLivery(
        bodyColorHex = "#1565C0",
        roofColorHex = null,
        windshieldColorHex = "#111827",
        headlightColorHex = "#FFF59D",
        displayName = "SITP Zonal",
        lengthMeters = 12.0,
        widthMeters = 2.6,
        heightMeters = 3.2,
    )

    val SITP_ELECTRIC_GREEN = BusLivery(
        bodyColorHex = "#2E7D32",
        roofColorHex = "#4CAF50",
        windshieldColorHex = "#111827",
        headlightColorHex = "#E0F2F1",
        displayName = "SITP Eléctrico",
        lengthMeters = 12.0,
        widthMeters = 2.6,
        heightMeters = 3.2,
    )

    val SITP_EURO_VI_YELLOW = BusLivery(
        bodyColorHex = "#F9A825",
        roofColorHex = "#FBC02D",
        windshieldColorHex = "#111827",
        headlightColorHex = "#FFFDE7",
        displayName = "SITP Euro VI",
        lengthMeters = 12.0,
        widthMeters = 2.6,
        heightMeters = 3.2,
    )

    val COMPLEMENTARIO_ORANGE = BusLivery(
        bodyColorHex = "#EF6C00",
        roofColorHex = null,
        windshieldColorHex = "#111827",
        headlightColorHex = "#FFF59D",
        displayName = "Complementario",
        lengthMeters = 11.5,
        widthMeters = 2.5,
        heightMeters = 3.1,
    )

    val ESPECIAL_BURGUNDY = BusLivery(
        bodyColorHex = "#7B1FA2",
        roofColorHex = null,
        windshieldColorHex = "#111827",
        headlightColorHex = "#FFF59D",
        displayName = "Especial",
        lengthMeters = 11.5,
        widthMeters = 2.5,
        heightMeters = 3.1,
    )

    val TRANSMICABLE_CYAN = BusLivery(
        bodyColorHex = "#00ACC1",
        roofColorHex = "#00838F",
        windshieldColorHex = "#0F172A",
        headlightColorHex = "#E0F7FA",
        displayName = "TransMiCable",
        lengthMeters = 4.6,
        widthMeters = 3.2,
        heightMeters = 2.9,
    )

    fun resolve(
        agency: TransitAgency,
        vehicleLabel: String,
    ): BusLivery = when (agency) {
        TransitAgency.TRANSMILENIO   -> TRONCAL_RED
        TransitAgency.DUAL           -> DUAL_RED_GREY
        TransitAgency.ALIMENTADOR    -> ALIMENTADOR_GREEN
        TransitAgency.COMPLEMENTARIO -> COMPLEMENTARIO_ORANGE
        TransitAgency.ESPECIAL       -> ESPECIAL_BURGUNDY
        TransitAgency.TRANSMICABLE   -> TRANSMICABLE_CYAN
        TransitAgency.SITP_URBANO    -> resolveSitpLivery(vehicleLabel)
    }

    private fun resolveSitpLivery(vehicleLabel: String): BusLivery {
        val upper = vehicleLabel.trim().uppercase()
        if (upper.isEmpty()) return SITP_BLUE

        if (ELECTRIC_GREEN_SITP_PREFIXES.any { upper.startsWith(it) }) {
            return SITP_ELECTRIC_GREEN
        }
        if (EURO_VI_YELLOW_SITP_PREFIXES.any { upper.startsWith(it) }) {
            return SITP_EURO_VI_YELLOW
        }
        return SITP_BLUE
    }
}
