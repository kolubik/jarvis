# Known Limitations & Phase 1.3 Scope Boundaries

## 1. Environment Build Verification Status
- **Standalone JVM Compilation & Unit Tests**: `:core:domain`, `:core:ai`, and `:core:state` (including `GeminiAiCoreTest` and `JarvisStateControllerTest`) are compiled and executed in JVM inside the sandbox where JDK 17 + `kotlinc` + test JARs are available.
- **Full Android APK / Emulator Runtime**: Full Android Gradle APK bundling (`:app:assembleDebug`), Filament runtime rendering, and Android device/emulator execution require Android Studio / CI with Android SDK 35 & NDK/Filament native binaries.

## 2. Active Phase 1.3 Scope & Deferrals
- **Gemini Text Core Live**: Text conversations in `AssistantScreen` and `QuickPromptModalSheet` route through `DefaultAiGateway` → `GeminiProviderAdapter` (`v1beta` backend-mediated proxy or debug-only `local.properties` key). If neither is configured, the gateway cleanly reports `ConnectionStatus.UNCONFIGURED` without fabricating responses.
- **Voice Capture & TTS (Deferred to Phase 1.4)**: `SimulatedAudioEngine` and the Home `"Simulate Voice Turn"` demo remain simulated until Gemini Live bidirectional WebSocket voice (`VoiceEngine` / `AudioRecord` / `AudioTrack`) is implemented.
- **Long-Term Memory Persistence**: `LongTermMemoryProvider` interface is wired into `ConversationContextManager` (`NoOpLongTermMemoryProvider` by default), while `MemoryScreen` still uses in-memory sample entries pending encrypted Room + SQLCipher storage.
- **Android Tools & Automation**: Tool triggers and `T0–T3` confirmation gates remain dry-run simulated without calling real privileged Android APIs.

## 3. Rendering & Asset Notes
- **Runtime Shader Compilation (`filamat-android`)**: Used for zero-asset startup; production releases should pre-compile `.mat` shaders via `matc` (see `ASSET_PIPELINE.md`).
- **Optional Blender `.glb` File**: `app/src/main/assets/models/neural_core.glb` is optional; procedural 3D Filament meshes drive the Obsidian Gyro-Matrix core when absent.
