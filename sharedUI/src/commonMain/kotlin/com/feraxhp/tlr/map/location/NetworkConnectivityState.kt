package com.feraxhp.tlr.map.location

import androidx.compose.runtime.Composable


/**
 * Observes live device internet availability so map offline indicators react immediately
 * when connectivity drops or returns after the screen has already loaded.
 */
@Composable
expect fun rememberIsOnline(): Boolean
