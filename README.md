# DevLens

**DevLens** is a self-contained, reusable Jetpack Compose UI inspection, Screen Blueprint, autonomous audit, and structured feedback overlay for Android apps.

Drop `DevLensHost` around your root Compose content to inspect live `CompositionData` trees, capture deterministic Screen Blueprints with WCAG/touch-target audits, annotate UI or functional issues, export Markdown/ZIP bundles, and pull reports over ADB in CI/CD.

---

## Features

- **Live Compose Tree Inspection** — Tap any **Element**, **Parent** container, or **Area** to capture exact root-pixel bounds, `dp` dimensions, source file & line number, Compose hierarchy path, and Accessibility Semantics.
- **Screen Blueprints** — Capture a full screen's layout hierarchy, semantics tree, observed Material 3 theme palette, display density/locale, and optional screenshot into a deterministic Markdown + JSONL report (`DevLensBlueprint`).
- **Autonomous UI Audit** — Automatically checks captured Blueprints for WCAG 2.1 color contrast (`4.5:1` / `3.0:1`), touch-target sizing (`44dp` / `48dp`), and viewport overflow, generating a structured score and actionable findings.
- **Modal & Sheet Inspection** — Attach inspection to `ModalBottomSheet`, `Dialog`, or detached Compose windows using `InspectableDevSurface` or `DevLensModalHost`.
- **Saved Reports & Export** — Filter, edit, archive, copy, share via `FileProvider`, or export ZIP bundles with screenshots from the built-in Saved Reports library.
- **Design System Ready** — Ships with an isolated, Apple-inspired developer HUD (`DevLensTokens`), or derive `DevLensColors` from your own Material 3 `ColorScheme` in one line.
- **Zero Overhead When Disabled** — `DevLensHost(enabled = false)` renders your `content()` directly with zero inspection or overlay overhead.
- **Automation & CI/CD** — Includes ADB pull scripts (`automation/devlens-pull.ps1`, `automation/devlens-pull.sh`) and a Maestro Blueprint capture flow (`automation/maestro/capture-blueprint.yaml`).

---

## Installation

### Option 1: JitPack (Gradle Kotlin DSL)

Add JitPack to your `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

Add the dependency in your app's `build.gradle.kts` (recommended for `debug` / `dev` builds):

```kotlin
dependencies {
    debugImplementation("com.github.MZAYED2:DevLens:0.1.0")
}
```

### Option 2: Local Composite / Subproject

Clone or copy the `devlens/` module and include it in `settings.gradle.kts`:

```kotlin
include(":devlens")
```

```kotlin
dependencies {
    debugImplementation(project(":devlens"))
}
```

> **Requirements:** `minSdk 28+`, `compileSdk 35+` (tested on `37`), Jetpack Compose BOM, Java 17.

---

## Quick Start

Wrap your root Compose content with `DevLensHost`:

```kotlin
import com.mohamedzayed.devlens.DevLensHost
import com.mohamedzayed.devlens.DevLensScreenTracker

@Composable
fun MyApp() {
    DevLensHost(
        enabled = BuildConfig.DEBUG,
        screenshotsAllowed = true
    ) {
        MyNavGraph()
    }
}
```

### Tracking Screen Names & Routes

Update `DevLensScreenTracker` when your active route changes (or pass custom `screenNameProvider` / `routeProvider` lambdas to `DevLensHost`):

```kotlin
LaunchedEffect(currentRoute) {
    DevLensScreenTracker.update(
        screen = currentScreenTitle,
        route = currentRoute
    )
}
```

### Inspecting Modal Bottom Sheets & Dialogs

Compose `Dialog` and `ModalBottomSheet` render in separate Android windows. Wrap their inner content with `InspectableDevSurface`:

```kotlin
ModalBottomSheet(onDismissRequest = onDismiss) {
    InspectableDevSurface("Filter Sheet") {
        FilterSheetContent()
    }
}
```

---

## Integrating With Your Design System

By default, DevLens uses an isolated dark/light developer HUD (`DevLensTokens`) so it stays visually distinct from your app. If you want the DevLens HUD to match your project's own design system, pass `DevLensConfig`:

```kotlin
val customColors = DevLensColors.fromColorScheme(
    colorScheme = MaterialTheme.colorScheme,
    isDark = isSystemInDarkTheme()
)

DevLensHost(
    enabled = BuildConfig.DEBUG,
    config = DevLensConfig(
        enableBlueprints = true,
        enableFunctionalFeedback = true,
        darkTheme = isDark,
        colors = customColors // or construct DevLensColors(...) with your own tokens
    )
) {
    AppContent()
}
```

---

## Demo App

This repository includes an interactive `:sample` app demonstrating:
- Multi-screen navigation with `DevLensScreenTracker`
- Live toggling between **Default DevLens HUD** and **Host Design System HUD** (`DevLensColors.fromColorScheme`)
- Modal inspection with `InspectableDevSurface`
- Intentional compact touch-target demo to trigger Autonomous Audit findings

Run it from Android Studio or the command line:

```bash
./gradlew :sample:installDebug
```

---

## Automation & CI/CD

### Pull Reports & Screenshots via ADB

PowerShell (Windows):
```powershell
.\automation\devlens-pull.ps1 -Package com.mohamedzayed.devlens.sample -IncludeScreenshots
```

Bash (macOS / Linux):
```bash
./automation/devlens-pull.sh com.mohamedzayed.devlens.sample ./devlens-reports
```

### Maestro Screen Blueprint Capture

Use `automation/maestro/capture-blueprint.yaml` in your UI automation pipeline:

```bash
maestro test -e APP_ID=com.mohamedzayed.devlens.sample automation/maestro/capture-blueprint.yaml
```

---

## Running Tests

```bash
./gradlew :devlens:testDebugUnitTest
```

---

## License

DevLens is released under the [MIT License](LICENSE).
