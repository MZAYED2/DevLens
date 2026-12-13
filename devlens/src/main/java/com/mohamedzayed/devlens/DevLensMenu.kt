package com.mohamedzayed.devlens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

internal enum class DevLensCommand {
    BLUEPRINT, ELEMENT, PARENT, AREA, INSPECT, PROBLEM, SCREEN, REPORTS
}

@Composable
internal fun DevLensLauncher(
    expanded: Boolean,
    modifier: Modifier,
    reports: Int,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
    onCommand: (DevLensCommand) -> Unit
) {
    val palette = LocalDevLensColors.current
    Box(modifier.size(DevLensTokens.LauncherSize)) {
        Surface(
            shape = CircleShape,
            color = palette.hudSurface,
            contentColor = palette.hudText,
            shadowElevation = 4.dp,
            border = BorderStroke(DevLensTokens.HairlineWidth, palette.hairline),
            modifier = Modifier.fillMaxSize().clickable(role = Role.Button, onClick = onToggle)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.BugReport, "DevLens", Modifier.size(20.dp), tint = palette.hudAccent)
            }
        }
        var design by remember { mutableStateOf(true) }
        val visibility = remember { MutableTransitionState(false) }
        visibility.targetState = expanded
        if (visibility.currentState || visibility.targetState) {
            val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
            Popup(
                popupPositionProvider = remember(gap) { DevLensMenuPosition(gap) },
                onDismissRequest = onDismiss,
                properties = PopupProperties(focusable = expanded)
            ) {
                AnimatedVisibility(
                    visibleState = visibility,
                    enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.96f),
                    exit = fadeOut(tween(100))
                ) {
                    BoxWithConstraints(Modifier.widthIn(max = 280.dp)) {
                        DevLensMenu(Modifier.width(minOf(280.dp, maxWidth)).heightIn(max = (maxHeight - 16.dp).coerceAtLeast(0.dp)), reports, design, { design = it }, onCommand)
                    }
                }
            }
        }
    }
}

private class DevLensMenuPosition(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val left = anchorBounds.left - gap - popupContentSize.width
        val right = anchorBounds.right + gap
        val x = when {
            layoutDirection == LayoutDirection.Rtl && right + popupContentSize.width <= windowSize.width - gap -> right
            left >= gap -> left
            right + popupContentSize.width <= windowSize.width - gap -> right
            layoutDirection == LayoutDirection.Rtl -> anchorBounds.left
            else -> anchorBounds.right - popupContentSize.width
        }
        val beside = x == left || x == right
        val y = when {
            beside -> anchorBounds.top
            anchorBounds.bottom + gap + popupContentSize.height <= windowSize.height - gap -> anchorBounds.bottom + gap
            else -> anchorBounds.top - gap - popupContentSize.height
        }
        return IntOffset(
            x.coerceIn(gap, (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap)),
            y.coerceIn(gap, (windowSize.height - popupContentSize.height - gap).coerceAtLeast(gap))
        )
    }
}

private data class MenuItem(
    val command: DevLensCommand, val icon: ImageVector, val title: String, val detail: String
)

private val designItems = listOf(
    MenuItem(DevLensCommand.BLUEPRINT, Icons.Outlined.CenterFocusStrong, "Screen Blueprint", "Capture & audit screen (Studio V4.1)"),
    MenuItem(DevLensCommand.ELEMENT, Icons.Outlined.TouchApp, "Select Element", "Inspect a component"),
    MenuItem(DevLensCommand.PARENT, Icons.Outlined.Layers, "Select Parent", "Inspect a container"),
    MenuItem(DevLensCommand.AREA, Icons.Outlined.CropFree, "Select Area", "Inspect multiple components")
)
private val functionItems = listOf(
    MenuItem(DevLensCommand.INSPECT, Icons.Outlined.TouchApp, "Inspect Element", "Inspect actions and behavior"),
    MenuItem(DevLensCommand.PROBLEM, Icons.Outlined.ErrorOutline, "Report a problem", "Broken or incorrect behavior"),
    MenuItem(DevLensCommand.SCREEN, Icons.Outlined.ChatBubbleOutline, "Screen Feedback", "General functional feedback")
)

@Composable
private fun DevLensMenu(
    modifier: Modifier,
    reports: Int,
    design: Boolean,
    setDesign: (Boolean) -> Unit,
    onCommand: (DevLensCommand) -> Unit
) {
    val palette = LocalDevLensColors.current
    Surface(
        modifier = modifier, shape = DevLensTokens.MenuShape, color = palette.surface,
        shadowElevation = 8.dp, border = BorderStroke(DevLensTokens.HairlineWidth, palette.hairline)
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
            Row(Modifier.heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.BugReport, null, Modifier.size(18.dp), tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text("DevLens", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                Surface(shape = DevLensTokens.CapsuleShape, color = palette.surfaceControl) {
                    Text(
                        "DEV",
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Surface(shape = DevLensTokens.CapsuleShape, color = palette.surfaceControl) {
                Row(Modifier.fillMaxWidth().heightIn(min = 38.dp).padding(3.dp)) {
                    listOf(true to "Design", false to "Function").forEach { (mode, label) ->
                        val selected = mode == design
                        Surface(
                            selected = selected, onClick = { setDesign(mode) },
                            modifier = Modifier.weight(1f).heightIn(min = 32.dp),
                            shape = DevLensTokens.CapsuleShape,
                            color = if (selected) palette.surfaceElevated else palette.surfaceControl,
                            contentColor = if (selected) palette.accent else palette.textSecondary
                        ) {
                            Box(Modifier.padding(horizontal = 6.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                                Text(label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Crossfade(design, animationSpec = tween(140), label = "DevLens mode") { isDesign ->
                Column { (if (isDesign) designItems else functionItems).forEach { item ->
                    MenuRow(item.icon, item.title, item.detail) { onCommand(item.command) }
                } }
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(thickness = DevLensTokens.HairlineWidth, color = palette.hairline)
            Spacer(Modifier.height(6.dp))
            MenuRow(Icons.Outlined.FolderCopy, "Saved Reports", count = reports) { onCommand(DevLensCommand.REPORTS) }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, detail: String? = null, count: Int? = null, onClick: () -> Unit) {
    val palette = LocalDevLensColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = DevLensTokens.MinTouchTarget).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = palette.accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
            detail?.let { Text(it, fontSize = 11.sp, lineHeight = 14.sp, color = palette.textSecondary) }
        }
        count?.let { Text("$it", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.textSecondary) }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(14.dp), tint = palette.textSecondary)
    }
}
