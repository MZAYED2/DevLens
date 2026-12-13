# Contributing to DevLens

Thank you for your interest in contributing to DevLens!

## Development Setup

1. Clone the repository:
   ```bash
   git clone https://github.com/MZAYED2/DevLens.git
   cd DevLens
   ```
2. Run the unit tests:
   ```bash
   ./gradlew :devlens:testDebugUnitTest
   ```
3. Build or install the interactive demo app (`:sample`):
   ```bash
   ./gradlew :sample:assembleDebug
   ```

## Guidelines

- Keep `:devlens` self-contained with zero dependencies on host design systems or third-party networking/storage libraries.
- Preserve deterministic output in `DevLensBlueprint` and `DevLensMarkdownExporter` so automated diffing and AI-assisted review remain reliable.
- Add or update unit tests in `devlens/src/test` for any changes to inspection, auditing, storage, or export logic.
