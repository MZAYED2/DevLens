package com.mohamedzayed.devlens

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * Configuration options for [DevLensHost].
 *
 * @property enableBlueprints Enables Screen Blueprint capture, autonomous UI audit, and Saved Reports.
 * @property enableFunctionalFeedback Enables functional bug-report fields (Expected / Actual / Observed result) and semantics capture.
 * @property darkTheme Optional override for the DevLens HUD theme; `null` follows [androidx.compose.foundation.isSystemInDarkTheme].
 * @property colors Optional custom [DevLensColors] to align the DevLens HUD with your host app's design system.
 */
@Immutable
data class DevLensConfig(
    val enableBlueprints: Boolean = true,
    val enableFunctionalFeedback: Boolean = true,
    val darkTheme: Boolean? = null,
    val colors: DevLensColors? = null
)

/**
 * Optional lightweight tracker for active screen name and route.
 * Host apps can call [update] on navigation changes instead of wiring custom providers.
 */
object DevLensScreenTracker {
    var currentScreen: String? by mutableStateOf(null)
        private set
    var currentRoute: String? by mutableStateOf(null)
        private set

    fun update(screen: String?, route: String? = null) {
        currentScreen = screen
        currentRoute = route
    }
}

/**
 * CompositionLocal that wraps modal/sheet/dialog content with [DevLensModalHost]
 * when [DevLensHost] is active, and passes through directly otherwise.
 */
val LocalDevLensSurface = staticCompositionLocalOf<@Composable (String, @Composable () -> Unit) -> Unit> {
    { _, content -> content() }
}

/**
 * Marks a modal sheet, dialog, or detached surface as inspectable by DevLens.
 */
@Composable
fun InspectableDevSurface(name: String, content: @Composable () -> Unit) {
    LocalDevLensSurface.current(name, content)
}

/**
 * Reads [DevLensBuildInfo] from [Context.getPackageManager] with sensible fallbacks.
 */
fun DevLensBuildInfo.Companion.fromContext(
    context: Context,
    buildType: String? = null
): DevLensBuildInfo {
    val pkg = context.packageName
    val info = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(pkg, 0)
        }
    }.getOrNull()
    return DevLensBuildInfo(
        applicationId = pkg,
        versionName = info?.versionName ?: "unknown",
        versionCode = info?.longVersionCode ?: 0L,
        buildType = buildType
    )
}

/**
 * Remembers [DevLensBuildInfo] for the current [LocalContext].
 */
@Composable
fun rememberDevLensBuildInfo(buildType: String? = null): DevLensBuildInfo {
    val context = LocalContext.current
    return remember(context, buildType) {
        DevLensBuildInfo.fromContext(context, buildType)
    }
}
