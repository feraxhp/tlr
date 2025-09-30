package com.feraxhp.tlr.ui.components

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

internal actual fun getClipboard(string: String): ClipEntry {
    return ClipEntry(ClipData.newPlainText(string, string))
}