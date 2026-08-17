package com.feraxhp.tlr.ui.components.cards

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

internal actual fun getClipEntry(string: String): ClipEntry {
    return ClipEntry(ClipData.newPlainText(string, string))
}