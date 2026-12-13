package com.mohamedzayed.devlens.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mohamedzayed.devlens.DevLensColors
import com.mohamedzayed.devlens.DevLensConfig
import com.mohamedzayed.devlens.DevLensHost
import com.mohamedzayed.devlens.DevLensScreenTracker
import com.mohamedzayed.devlens.InspectableDevSurface

private enum class DemoTab(val title: String, val route: String) {
    Overview("Overview", "demo/overview"),
    Components("Components", "demo/components"),
    Theming("Theming", "demo/theming")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DevLensDemoApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevLensDemoApp() {
    val systemDark = isSystemInDarkTheme()
    var darkMode by remember { mutableStateOf(systemDark) }
    var matchHostTheme by remember { mutableStateOf(false) }
    var devLensEnabled by remember { mutableStateOf(true) }
    var activeTab by remember { mutableStateOf(DemoTab.Overview) }
    var showSheet by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab) {
        DevLensScreenTracker.update(screen = activeTab.title, route = activeTab.route)
    }

    val hostScheme = if (darkMode) {
        darkColorScheme(
            primary = Color(0xFF7C4DFF),
            secondary = Color(0xFF03DAC6)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF5E35B1),
            secondary = Color(0xFF00897B)
        )
    }

    MaterialTheme(colorScheme = hostScheme) {
        val devLensConfig = DevLensConfig(
            enableBlueprints = true,
            enableFunctionalFeedback = true,
            darkTheme = darkMode,
            colors = if (matchHostTheme) {
                DevLensColors.fromColorScheme(MaterialTheme.colorScheme, isDark = darkMode)
            } else {
                null
            }
        )

        DevLensHost(
            enabled = devLensEnabled,
            screenshotsAllowed = true,
            themeModeProvider = { if (darkMode) "dark" else "light" },
            config = devLensConfig
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(title = { Text("DevLens Demo — ${activeTab.title}") })
                },
                bottomBar = {
                    NavigationBar {
                        DemoTab.entries.forEach { tab ->
                            val icon = when (tab) {
                                DemoTab.Overview -> Icons.Outlined.Home
                                DemoTab.Components -> Icons.Outlined.Widgets
                                DemoTab.Theming -> Icons.Outlined.Palette
                            }
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(icon, contentDescription = tab.title) },
                                label = { Text(tab.title) }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (activeTab) {
                        DemoTab.Overview -> OverviewSection(onOpenSheet = { showSheet = true })
                        DemoTab.Components -> ComponentsSection(onOpenSheet = { showSheet = true })
                        DemoTab.Theming -> ThemingSection(
                            darkMode = darkMode,
                            onDarkModeChange = { darkMode = it },
                            matchHostTheme = matchHostTheme,
                            onMatchHostThemeChange = { matchHostTheme = it },
                            devLensEnabled = devLensEnabled,
                            onDevLensEnabledChange = { devLensEnabled = it }
                        )
                    }
                }
            }

            if (showSheet) {
                ModalBottomSheet(onDismissRequest = { showSheet = false }) {
                    InspectableDevSurface("Component Details Sheet") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Modal Surface Inspection", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Because this sheet is wrapped in InspectableDevSurface, DevLens attaches " +
                                    "its own overlay inside the modal window so you can inspect elements or capture Blueprints.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(onClick = { showSheet = false }, modifier = Modifier.fillMaxWidth()) {
                                Text("Close Sheet")
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewSection(onOpenSheet: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tap the floating DevLens button", style = MaterialTheme.typography.titleMedium)
            Text(
                "Use Element, Parent, or Area selection to inspect Compose bounds, source file/line, " +
                    "and semantics. Use Screen Blueprint to capture a deterministic layout + audit report.",
                style = MaterialTheme.typography.bodyMedium
            )
            Button(onClick = onOpenSheet) {
                Text("Open Inspectable Modal Sheet")
            }
        }
    }
}

@Composable
private fun ComponentsSection(onOpenSheet: () -> Unit) {
    var selectedChip by remember { mutableStateOf("Tokens") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Interactive Components", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Tokens", "Semantics", "Audit").forEach { label ->
                    FilterChip(
                        selected = selectedChip == label,
                        onClick = { selectedChip = label },
                        label = { Text(label) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenSheet) { Text("Primary Action") }
                OutlinedButton(onClick = onOpenSheet) { Text("Secondary") }
            }
            // Deliberately compact 28dp target to demonstrate DevLens touch-target audit findings
            OutlinedButton(
                onClick = {},
                modifier = Modifier.height(28.dp)
            ) {
                Text("Compact 28dp Target (Audit Demo)")
            }
        }
    }
}

@Composable
private fun ThemingSection(
    darkMode: Boolean,
    onDarkModeChange: (Boolean) -> Unit,
    matchHostTheme: Boolean,
    onMatchHostThemeChange: (Boolean) -> Unit,
    devLensEnabled: Boolean,
    onDevLensEnabledChange: (Boolean) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Design System Integration", style = MaterialTheme.typography.titleMedium)
            ToggleRow("Dark Mode", darkMode, onDarkModeChange)
            ToggleRow("Match Host MaterialTheme", matchHostTheme, onMatchHostThemeChange)
            ToggleRow("Enable DevLens Overlay", devLensEnabled, onDevLensEnabledChange)
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
