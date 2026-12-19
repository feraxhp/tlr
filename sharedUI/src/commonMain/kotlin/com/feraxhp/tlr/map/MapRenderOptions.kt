package com.feraxhp.tlr.map

import androidx.compose.ui.graphics.Color

import org.maplibre.compose.map.MapUiOptions


/**
 * Builds platform-tuned [MapUiOptions] so the map surface participates cleanly in Compose
 * clipping, rounded corners, alpha transitions, and Predictive Back animations.
 */
expect fun buildMapUiOptions(loadColor: Color): MapUiOptions
