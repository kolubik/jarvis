# JARVIS Android — Build & Run Guide (Phase 1.1)

## 1. Prerequisites
- **IDE**: Android Studio Ladybug (2024.2+) or Meerkat (2024.3+)
- **JDK**: Java 17 (embedded JetBrains Runtime in Android Studio or Temurin 17)
- **Android SDK**:
  - `compileSdk = 35`
  - `targetSdk = 35`
  - `minSdk = 26`
- **Gradle**: `8.9` (configured in `gradle/wrapper/gradle-wrapper.properties`)
- **AGP / Kotlin**: `8.7.3` / `2.0.21`

> **Note on Gradle Wrapper JAR**: Only `gradle/wrapper/gradle-wrapper.properties` is committed in source. Open the project in Android Studio (which provisions Gradle 8.9 automatically) or run `gradle wrapper --gradle-version 8.9` locally before invoking `./gradlew`.

---

## 2. Opening & Building in Android Studio
1. Open `/jarvis-android` as an existing Android Studio project.
2. Allow Gradle Sync to resolve `filament-android:1.81.2`, `gltfio-android:1.81.2`, `filament-utils-android:1.81.2`, and `filamat-android:1.81.2` from `mavenCentral()`.
3. Select a physical Android device (`arm64-v8a`, recommended for smooth 60–120fps Filament rendering) or an `x86_64` Android Emulator with **Hardware OpenGL ES 3.0+ / ANGLE** enabled.
4. Build & run the `:app` configuration (`MainActivity`), or run CLI commands:

```bash
./gradlew :core:domain:test :core:neuralcore:testDebugUnitTest :core:state:test
./gradlew :app:assembleDebug
```

---

## 3. ABI & Emulator Notes for Google Filament
- `app/build.gradle.kts` enables `arm64-v8a`, `armeabi-v7a`, and `x86_64` ABIs so both physical phones and desktop emulators load Filament JNI `.so` libraries cleanly.
- On Android Emulators, set **Graphics = Hardware - GLES 2.0/3.0** in AVD Manager; software SwiftShader rendering works at reduced frame rates (`QualityTier.LOW` recommended on emulators).

---

## 4. What to Verify Visually on Launch
1. **Home Screen**: Confirm the real 3D **Obsidian Gyro-Matrix** renders against `#07090D`, responds to finger drag inspection, and smoothly transitions across all **9 CoreStates** (`IDLE`, `LISTENING`, `THINKING`, `SPEAKING`, `EXECUTING`, `CONFIRMATION`, `OFFLINE`, `ERROR`, `MUTED`) via the state chips or `CYCLE 9`.
2. **Assistant Screen**: Confirm the compact orb animates at the top while simulated voice/text prompts stream in the sheet below.
3. **Tools & Confirmation Gate**: Trigger `Toggle Hotspot / Wi-Fi Bridge` (`T2`) or `Dispatch Verified Message` (`T3`) and confirm the Core shifts to `CONFIRMATION` (amber elevated pose) and logs the decision in `Activity`.
4. **Memory / Automation / Activity / Settings**: Test search, `Ready`/`Loading`/`Empty`/`Error` view toggles, rule switches, `QualityTier`, `Reduced Motion`, and `High-Contrast HUD`.
