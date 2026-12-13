package com.mohamedzayed.devlens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DevLensShareProvider : FileProvider()

internal class DevLensExport(
    val name: String,
    val mime: String,
    val write: (OutputStream) -> Unit
) {
    companion object {
        fun markdown(name: String, content: () -> String) =
            DevLensExport("$name.md", "text/markdown") { it.write(content().toByteArray(Charsets.UTF_8)) }
    }
}

internal fun Context.createDevLensShareIntent(export: DevLensExport): Intent {
    val staging = File(cacheDir, "devlens-share").apply { mkdirs() }
    val share = File(File(staging, UUID.randomUUID().toString()).apply { mkdir() }, export.name)
    share.outputStream().use(export.write)
    val uri = FileProvider.getUriForFile(this, "$packageName.devlens.share", share)
    return Intent(Intent.ACTION_SEND).apply {
        type = if (export.mime == "text/markdown") "application/octet-stream" else export.mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, export.name)
        clipData = ClipData.newRawUri(export.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
