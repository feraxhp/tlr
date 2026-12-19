package com.feraxhp.tlr.ui.components.settings

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.ktheme.components.common.ExpressiveSettingGroup


private val OuterCorner = 24.dp
private val InnerCorner = 8.dp

private data class CreditAttribution(
    val title: String,
    val subtitle: String,
    val licenseBadge: String,
    val icon: ImageVector,
)

private val MapCredits = listOf(
    CreditAttribution(
        title = "MapLibre",
        subtitle = "Motor de mapas vectoriales de código abierto utilizado para renderizar la cartografía y las capas interactivas.",
        licenseBadge = "BSD-2",
        icon = Icons.Rounded.Map,
    ),
    CreditAttribution(
        title = "OpenStreetMap",
        subtitle = "© OpenStreetMap contributors. Malla vial, parques, cuerpos de agua y etiquetas urbanas colaborativas.",
        licenseBadge = "ODbL",
        icon = Icons.Rounded.Public,
    ),
    CreditAttribution(
        title = "OpenFreeMap",
        subtitle = "Infraestructura abierta de teselas vectoriales (tiles.openfreemap.org) generadas a partir de OpenStreetMap.",
        licenseBadge = "Abierto",
        icon = Icons.Rounded.Layers,
    ),
)

private val TransitDataCredits = listOf(
    CreditAttribution(
        title = "TransMilenio S.A.",
        subtitle = "Cartografía oficial de estaciones, vagones, troncales, zonas y paraderos SITP, además del feed GTFS y GTFS-Realtime (Datos Abiertos Bogotá).",
        licenseBadge = "CC BY-SA 4.0",
        icon = Icons.Rounded.DirectionsTransit,
    ),
)

private val SoftwareCredits = listOf(
    CreditAttribution(
        title = "Geist & Indie Flower",
        subtitle = "Familias tipográficas usadas en la interfaz y las tarjetas de saldo.",
        licenseBadge = "SIL OFL 1.1",
        icon = Icons.Rounded.FontDownload,
    ),
    CreditAttribution(
        title = "TLR (TuLlave Reader)",
        subtitle = "Aplicación de código abierto para consultar tarjetas TuLlave y explorar el transporte público de Bogotá.",
        licenseBadge = "GNU GPLv3",
        icon = Icons.Rounded.Code,
    ),
)

/**
 * Modal bottom sheet presenting legal attributions and open-source/open-data credits for
 * MapLibre, OpenStreetMap, OpenFreeMap, TransMilenio S.A., fonts, and TLR itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsBottomSheet(
    onDismissRequest: () -> Unit,
) {
    val sheetState  = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colorScheme.surface,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Créditos y atribuciones",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = "Cartografía, datos abiertos y licencias",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onDismissRequest()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar",
                    )
                }
            }

            ExpressiveSettingGroup(title = "Cartografía y mapa base") {
                MapCredits.forEachIndexed { index, credit ->
                    CreditRowCard(
                        credit = credit,
                        shape = creditCardShape(index, MapCredits.size),
                    )
                }
            }

            ExpressiveSettingGroup(title = "Datos de transporte") {
                TransitDataCredits.forEachIndexed { index, credit ->
                    CreditRowCard(
                        credit = credit,
                        shape = creditCardShape(index, TransitDataCredits.size),
                    )
                }
            }

            ExpressiveSettingGroup(title = "Tipografía y licencia") {
                SoftwareCredits.forEachIndexed { index, credit ->
                    CreditRowCard(
                        credit = credit,
                        shape = creditCardShape(index, SoftwareCredits.size),
                    )
                }
            }
        }
    }
}

@Composable
private fun CreditRowCard(
    credit: CreditAttribution,
    shape: RoundedCornerShape,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colorScheme.surfaceContainerLow,
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colorScheme.secondaryContainer),
            ) {
                Icon(
                    imageVector = credit.icon,
                    contentDescription = null,
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = credit.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = credit.licenseBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = credit.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun creditCardShape(index: Int, count: Int): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(OuterCorner)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = OuterCorner,
            topEnd = OuterCorner,
            bottomStart = InnerCorner,
            bottomEnd = InnerCorner,
        )
        count - 1 -> RoundedCornerShape(
            topStart = InnerCorner,
            topEnd = InnerCorner,
            bottomStart = OuterCorner,
            bottomEnd = OuterCorner,
        )
        else -> RoundedCornerShape(InnerCorner)
    }
}
