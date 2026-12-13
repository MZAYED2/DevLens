package com.mohamedzayed.devlens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.InternalComposeApi
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.tooling.CompositionData
import androidx.compose.runtime.tooling.LocalInspectionTables

internal class DevLensSession(
    val storage: DevLensStorage,
    val reports: DevLensReportStore,
    val screenshotsAllowed: Boolean,
    val buildInfo: DevLensBuildInfo,
    val config: DevLensConfig,
    val screenName: () -> String?,
    val route: () -> String?,
    val themeMode: () -> String?
) {
    var notes by mutableStateOf(storage.loadNotes())
    var reportGeneration by mutableStateOf(0)
}

internal val LocalDevLensSession = staticCompositionLocalOf<DevLensSession?> { null }

@OptIn(InternalComposeApi::class)
@Composable
internal fun DevLensInspectionContent(
    tables: MutableSet<CompositionData>,
    content: @Composable () -> Unit
) {
    val composer = currentComposer
    composer.collectParameterInformation()
    val data = composer.compositionData
    SideEffect { tables.add(data) }
    CompositionLocalProvider(LocalInspectionTables provides tables, content = content)
}
