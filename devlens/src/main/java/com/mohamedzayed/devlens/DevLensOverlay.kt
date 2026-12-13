@file:OptIn(androidx.compose.ui.tooling.data.UiToolingDataApi::class)

package com.mohamedzayed.devlens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.tooling.CompositionData
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.util.Collections
import java.util.UUID
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Reusable DEV-only DevLens overlay host.
 * When [enabled] is false, renders [content] directly with zero inspection overhead.
 */
@Composable
fun DevLensHost(
    enabled: Boolean = true,
    screenshotsAllowed: Boolean = true,
    buildInfo: DevLensBuildInfo = rememberDevLensBuildInfo(),
    screenNameProvider: () -> String? = { DevLensScreenTracker.currentScreen },
    routeProvider: () -> String? = { DevLensScreenTracker.currentRoute },
    themeModeProvider: () -> String? = { null },
    config: DevLensConfig = DevLensConfig(),
    content: @Composable () -> Unit
) {
    if (!enabled) {
        content()
        return
    }

    val context = LocalContext.current
    val storage = remember(context) { DevLensStorage(context) }
    val session = remember(storage, screenshotsAllowed, buildInfo, config, screenNameProvider, routeProvider, themeModeProvider) {
        DevLensSession(storage, DevLensReportStore(context), screenshotsAllowed, buildInfo, config, screenNameProvider, routeProvider, themeModeProvider)
    }
    val inspectSurface: @Composable (String, @Composable () -> Unit) -> Unit = { name, body ->
        DevLensModalHost(name, body)
    }
    CompositionLocalProvider(
        LocalDevLensSession provides session,
        LocalDevLensSurface provides inspectSurface
    ) {
        DevLensOverlay(session, surfaceName = null, content = content)
    }
}

/** Attach inspection to content composed in its own dialog or sheet window. */
@Composable
fun DevLensModalHost(surfaceName: String, content: @Composable () -> Unit) {
    val session = LocalDevLensSession.current
    if (session == null) {
        content()
    } else {
        DevLensOverlay(session, surfaceName, content)
    }
}

@Composable
private fun DevLensDecoration(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier, content = content)
}

private enum class SelectionMode(val instruction: String) {
    Element("Tap an element"), Parent("Tap an element to select its parent"), Area("Tap the first corner")
}

@Composable
private fun DevLensOverlay(
    session: DevLensSession,
    surfaceName: String?,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val storage = session.storage
    val screenshotsAllowed = session.screenshotsAllowed
    val buildInfo = session.buildInfo
    val screenNameProvider = { surfaceName ?: session.screenName() }
    val routeProvider = session.route
    val themeModeProvider = session.themeMode
    val displayDensity = LocalDensity.current
    val density = displayDensity.density
    val direction = LocalLayoutDirection.current
    val palette = MaterialTheme.colorScheme
    val blueprintsEnabled = session.config.enableBlueprints
    val functionalFeedbackEnabled = session.config.enableFunctionalFeedback
    val config = LocalConfiguration.current
    val isDark = session.config.darkTheme ?: isSystemInDarkTheme()
    val inspectionTables = remember {
        Collections.newSetFromMap(WeakHashMap<CompositionData, Boolean>())
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<SelectionMode?>(null) }
    val selecting = selection != null
    var firstCorner by remember { mutableStateOf<Offset?>(null) }
    var pendingTarget by remember { mutableStateOf<DevLensTarget?>(null) }
    var showReview by remember { mutableStateOf(false) }
    var blueprint by remember { mutableStateOf<DevLensBlueprint?>(null) }
    val reportStore = session.reports
    val blueprints = remember(session, session.reportGeneration, blueprintsEnabled) {
        if (blueprintsEnabled) reportStore.list() else emptyList()
    }
    var editingBlueprint by remember { mutableStateOf<SavedBlueprint?>(null) }
    var captureAction by remember { mutableStateOf(DevLensAction.EDIT) }
    var editingNote by remember { mutableStateOf<DevLensNote?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var overlayCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    var launcherSize by remember { mutableStateOf(IntSize.Zero) }
    var fabOffsetX by remember { mutableFloatStateOf(-24f) }
    var fabOffsetY by remember(density, surfaceName) {
        mutableFloatStateOf((if (surfaceName == null) 160f else 4f) * density)
    }

    fun currentThemeInfo(): DevLensThemeInfo = DevLensThemeInfo(
        isDark = isDark,
        fontScale = config.fontScale,
        densityDpi = config.densityDpi,
        locale = config.locales.get(0)?.toLanguageTag(),
        themeMode = themeModeProvider()
    )

    Box(
        modifier = if (surfaceName == null) Modifier.fillMaxSize() else Modifier,
        propagateMinConstraints = true
    ) {
        DevLensInspectionContent(inspectionTables, content)
        DevLensTheme(darkTheme = isDark, colors = session.config.colors) {
            val hudColors = LocalDevLensColors.current
            DevLensDecoration(Modifier.matchParentSize().testTag(devLensControlsTag).onGloballyPositioned { overlayCoords = it }) {
            val mode = selection
            if (mode != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(inspectionTables, density, mode) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val up = waitForUpOrCancellation()
                                up?.let { upChange ->
                                    upChange.consume()
                                    val rootPoint = overlayCoords?.localToRoot(upChange.position)
                                        ?: upChange.position
                                    if (mode == SelectionMode.Area && firstCorner == null) {
                                        firstCorner = rootPoint
                                        statusBanner = "Tap the opposite corner"
                                        return@awaitEachGesture
                                    }
                                    val hit = if (mode == SelectionMode.Area) {
                                        val anchor = firstCorner ?: return@awaitEachGesture
                                        val bounds = DevLensBounds(
                                            minOf(anchor.x, rootPoint.x).roundToInt(),
                                            minOf(anchor.y, rootPoint.y).roundToInt(),
                                            maxOf(anchor.x, rootPoint.x).roundToInt(),
                                            maxOf(anchor.y, rootPoint.y).roundToInt()
                                        )
                                        if (bounds.area == 0L) null else DevLensTarget(
                                            isScreenLevel = false,
                                            screenName = screenNameProvider(),
                                            route = routeProvider(),
                                            componentName = "Area",
                                            boundsPx = bounds,
                                            sizeDp = DevLensTreeInspector.formatSizeDp(bounds, density),
                                            themeInfo = currentThemeInfo(),
                                            buildInfo = buildInfo
                                        )
                                    } else DevLensTreeInspector.hitTest(
                                        tables = inspectionTables,
                                        tapX = rootPoint.x,
                                        tapY = rootPoint.y,
                                        density = density,
                                        screenName = screenNameProvider(),
                                        route = routeProvider(),
                                        themeInfo = currentThemeInfo(),
                                        buildInfo = buildInfo,
                                        selectParent = mode == SelectionMode.Parent,
                                        viewport = overlayCoords?.takeIf { it.isAttached }?.let { coords ->
                                            val origin = coords.localToRoot(Offset.Zero)
                                            val x = origin.x.roundToInt()
                                            val y = origin.y.roundToInt()
                                            DevLensBounds(x, y, x + coords.size.width, y + coords.size.height)
                                        }
                                    )
                                    if (hit != null) {
                                        val semantics = if (mode == SelectionMode.Area || !functionalFeedbackEnabled) null else
                                            view.captureDevLensSemantics()?.nearestActionable(rootPoint.x, rootPoint.y)
                                        pendingTarget = hit.copy(
                                            displayText = semantics?.labels.orEmpty(),
                                            registeredActions = semantics?.actions.orEmpty(),
                                            semanticId = semantics?.tag ?: semantics?.id
                                        )
                                        selection = null
                                        firstCorner = null
                                        statusBanner = null
                                    } else {
                                        statusBanner = if (mode == SelectionMode.Area) "Choose a different corner"
                                        else if (mode == SelectionMode.Parent) "No larger parent here"
                                        else "No element found; tap another one"
                                    }
                                }
                            }
                        }
                ) {
                    Surface(
                        color = hudColors.hudSurface,
                        shape = DevLensTokens.CapsuleShape,
                        border = androidx.compose.foundation.BorderStroke(DevLensTokens.HairlineWidth, hudColors.hairline),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = statusBanner ?: mode.instruction,
                                color = hudColors.hudText,
                                style = MaterialTheme.typography.labelMedium
                            )
                            TextButton(onClick = {
                                val size = overlayCoords?.size
                                pendingTarget = DevLensTreeInspector.captureScreenTarget(
                                    screenName = screenNameProvider(),
                                    route = routeProvider(),
                                    widthPx = size?.width ?: 0,
                                    heightPx = size?.height ?: 0,
                                    density = density,
                                    themeInfo = currentThemeInfo(),
                                    buildInfo = buildInfo
                                )
                                selection = null
                                firstCorner = null
                                statusBanner = null
                            }) {
                                Text("This Screen", color = hudColors.hudAccent)
                            }
                            IconButton(
                                onClick = { selection = null; firstCorner = null; statusBanner = null },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel", tint = hudColors.hudText, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            pendingTarget?.takeUnless { it.isScreenLevel }?.boundsPx?.let { b ->
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val rootPoint = Offset(b.left.toFloat(), b.top.toFloat())
                    val origin = overlayCoords?.takeIf { it.isAttached }?.localToRoot(Offset.Zero) ?: Offset.Zero
                    val topLeft = rootPoint - origin
                    val boxSize = Size(b.widthPx.toFloat(), b.heightPx.toFloat())
                    drawRect(
                        color = hudColors.selectionFill,
                        topLeft = topLeft,
                        size = boxSize
                    )
                    drawRect(
                        color = hudColors.accent,
                        topLeft = topLeft,
                        size = boxSize,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            if (!selecting && pendingTarget == null && blueprint == null && editingBlueprint == null && !showReview) {
                val launcherModifier = Modifier
                    .align(AbsoluteAlignment.TopRight)
                    .onSizeChanged { launcherSize = it }
                    .absoluteOffset {
                        val viewport = overlayCoords?.size ?: IntSize.Zero
                        val travelX = (viewport.width - launcherSize.width).coerceAtLeast(0)
                        val travelY = (viewport.height - launcherSize.height).coerceAtLeast(0)
                        IntOffset(fabOffsetX.roundToInt().coerceIn(-travelX, 0), fabOffsetY.roundToInt().coerceIn(0, travelY))
                    }
                    .pointerInput(menuExpanded) {
                        if (!menuExpanded) detectDragGestures { change, amount ->
                            change.consume()
                            val viewport = overlayCoords?.size ?: return@detectDragGestures
                            val travelX = (viewport.width - launcherSize.width).coerceAtLeast(0).toFloat()
                            val travelY = (viewport.height - launcherSize.height).coerceAtLeast(0).toFloat()
                            fabOffsetX = (fabOffsetX + amount.x).coerceIn(-travelX, 0f)
                            fabOffsetY = (fabOffsetY + amount.y).coerceIn(0f, travelY)
                        }
                    }
                fun handle(command: DevLensCommand) {
                    menuExpanded = false
                    captureAction = when (command) {
                        DevLensCommand.PROBLEM -> DevLensAction.BROKEN
                        DevLensCommand.BLUEPRINT, DevLensCommand.ELEMENT, DevLensCommand.PARENT,
                        DevLensCommand.AREA -> if (blueprintsEnabled) DevLensAction.DESIGN else DevLensAction.EDIT
                        else -> DevLensAction.EDIT
                    }
                    when (command) {
                        DevLensCommand.ELEMENT, DevLensCommand.INSPECT, DevLensCommand.PROBLEM -> selection = SelectionMode.Element
                        DevLensCommand.PARENT -> selection = SelectionMode.Parent
                        DevLensCommand.AREA -> selection = SelectionMode.Area
                        DevLensCommand.REPORTS -> showReview = true
                        DevLensCommand.SCREEN -> pendingTarget = DevLensTreeInspector.captureScreenTarget(
                            screenNameProvider(), routeProvider(), overlayCoords?.size?.width ?: 0,
                            overlayCoords?.size?.height ?: 0, density, currentThemeInfo(), buildInfo
                        )
                        DevLensCommand.BLUEPRINT -> {
                        val coords = overlayCoords?.takeIf { it.isAttached }
                        val origin = coords?.localToRoot(Offset.Zero) ?: Offset.Zero
                        val screen = DevLensTreeInspector.captureScreenTarget(
                            screenNameProvider(), routeProvider(), coords?.size?.width ?: 0,
                            coords?.size?.height ?: 0, density, currentThemeInfo(), buildInfo
                        )
                        val target = screen.copy(boundsPx = screen.boundsPx?.let {
                            val x = origin.x.roundToInt()
                            val y = origin.y.roundToInt()
                            DevLensBounds(x, y, x + it.widthPx, y + it.heightPx)
                        })
                        blueprint = captureDevLensBlueprint(
                            view, inspectionTables, target, displayDensity, direction.name,
                            listOf(
                                "primary" to palette.primary, "onPrimary" to palette.onPrimary,
                                "surface" to palette.surface, "onSurface" to palette.onSurface,
                                "background" to palette.background, "onBackground" to palette.onBackground,
                                "surfaceVariant" to palette.surfaceVariant, "onSurfaceVariant" to palette.onSurfaceVariant,
                                "secondary" to palette.secondary, "tertiary" to palette.tertiary,
                                "outline" to palette.outline, "outlineVariant" to palette.outlineVariant,
                                "error" to palette.error
                            ).mapNotNull { (key, value) -> value.devLensArgb()?.let { key to it } }.toMap()
                        )
                        editingBlueprint = null
                        }
                    }
                }
                DevLensLauncher(
                    menuExpanded, launcherModifier, session.notes.size + blueprints.size,
                    onToggle = { menuExpanded = !menuExpanded },
                    onDismiss = { menuExpanded = false },
                    onCommand = ::handle
                )
            }

            if (blueprint != null || editingBlueprint != null) DevLensBlueprintDialog(
                blueprint, editingBlueprint, reportStore, view, screenshotsAllowed,
                onChanged = { session.reportGeneration++ },
                onDismiss = { blueprint = null; editingBlueprint = null }
            )

            pendingTarget?.let { target ->
                DevLensCaptureDialog(
                    target = target,
                    initialAction = captureAction,
                    initialComment = "",
                    functionalFeedback = functionalFeedbackEnabled,
                    allowScreenshotToggle = screenshotsAllowed,
                    onDismiss = { pendingTarget = null },
                    onSave = { action, comment, attachScreenshot, expected, actual, result ->
                        val noteId = UUID.randomUUID().toString()
                        val shotPath = if (screenshotsAllowed && attachScreenshot) {
                            storage.captureScreenshot(view, noteId)
                        } else null
                        session.notes = storage.addNote(
                            DevLensNote(
                                id = noteId,
                                action = action,
                                comment = comment,
                                target = target.copy(screenshotPath = shotPath),
                                expected = expected,
                                actual = actual,
                                observedResult = result
                            )
                        )
                        pendingTarget = null
                    }
                )
            }

            editingNote?.let { note ->
                DevLensCaptureDialog(
                    target = note.target,
                    initialAction = note.action,
                    initialComment = note.comment,
                    functionalFeedback = functionalFeedbackEnabled,
                    initialExpected = note.expected,
                    initialActual = note.actual,
                    initialResult = note.observedResult,
                    allowScreenshotToggle = false,
                    onDismiss = { editingNote = null },
                    onSave = { action, comment, _, expected, actual, result ->
                        if (action != note.action || comment != note.comment || expected != note.expected ||
                            actual != note.actual || result != note.observedResult) {
                            session.notes = storage.updateNote(note.id, action, comment, expected, actual, result)
                            if (blueprintsEnabled) {
                                reportStore.update(note.id) { it.edit() }
                                session.reportGeneration++
                            }
                        }
                        editingNote = null
                    }
                )
            }

            if (showReview && editingNote == null && editingBlueprint == null) {
                DevLensSavedReports(
                    store = reportStore,
                    blueprints = blueprints,
                    notes = session.notes,
                    generation = session.reportGeneration,
                    onChanged = { session.reportGeneration++ },
                    onEditBlueprint = { editingBlueprint = it },
                    onEditNote = { editingNote = it },
                    onDeleteNote = { session.notes = storage.deleteNote(it.id) },
                    onDismiss = { showReview = false }
                )
            }
        }
        }
    }
}
