# JARVIS Android — Phase 1.1: Neural Core 3D & Visual Foundation

Modular Kotlin + Jetpack Compose + Google Filament (`1.81.2`) Android application implementing the **Obsidian Gyro-Matrix** 3D Neural Core and a coherent 7-screen Material 3 HUD shell with simulated AI, audio, memory, tools, automation, and audit flows.

## Modules
- `:core:domain` — Pure Kotlin models, 9 `CoreState`s, `QualityTier`, `RiskTier (T0–T3)`, `SimulatedAudioEngine`
- `:core:designsystem` — Material 3 dark obsidian theme, high-contrast HUD support, typography, reusable components
- `:core:neuralcore` — Google Filament 3D engine (`ObsidianGeometryFactory`, `ObsidianMaterialFactory`, `GlbAssetLoaderBridge`, `NeuralCoreRenderer`, `NeuralCoreStage`)
- `:core:state` — Reactive `JarvisStateController` (`StateFlow<JarvisAppUiState>`) and simulated interaction pipeline
- `:app` — `JarvisApplication`, `MainActivity`, adaptive `JarvisAppShell`, and 7 distinct screens (`Home`, `Assistant`, `Memory`, `Tools`, `Automation`, `Activity`, `Settings`)

See `docs/BUILD_AND_RUN.md`, `docs/ASSET_PIPELINE.md`, and `docs/KNOWN_LIMITATIONS.md` for details.
