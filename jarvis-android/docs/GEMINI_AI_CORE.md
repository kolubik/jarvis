# JARVIS — Phase 1.3: Gemini AI Core Architecture

## 1. Overview
Phase 1.3 introduces a provider-independent **AI Gateway** (`:core:ai`) and connects the Android **Assistant** and **Settings** screens (`:app` + `:core:state`) to the official **Google Gemini API (`v1beta`)** over HTTPS REST and Server-Sent Events (SSE).

The React + Three.js Web Preview in the root workspace remains strictly untouched as a separate visual reference.

## 2. Official Gemini API & Model Alignment
Because the legacy Android SDK (`com.google.ai.client.generativeai`) was deprecated on November 30, 2025, `:core:ai` implements a lightweight, coroutine-native `v1beta` REST + SSE adapter (`GeminiProviderAdapter` + `GeminiPayloadCodec`) with zero deprecated dependencies:

- **Supported Models (`GeminiModelCatalog`)**:
  - `gemini-4-hydrogen` (Default — low-latency reasoning & text)
  - `gemini-4-neon` (Complex reasoning, STEM & coding)
  - `gemini-4-carbon` (Deep reasoning; `thinkingLevel` capped at `HIGH`)
  - `gemini-3.5-flash-lite` (Lightweight high-throughput; supports `MINIMAL`–`HIGH`)
- **Supported Generation Settings**:
  - `generationConfig.thinkingConfig.thinkingLevel` (validated against the selected model's `supportedThinkingLevels`)
  - `generationConfig.maxOutputTokens`
  - SSE streaming (`streamGenerateContent?alt=sse`) vs unary (`generateContent`)
  - Request timeout (`5s`–`120s`)
  - Deprecated Gemini 1.5/2.0 models and legacy Gemini 4 parameters (`thinkingBudget`, `temperature`, `topP`, `topK`) are intentionally **never sent**.

## 3. Security & Transport Modes
No permanent Gemini API key is ever hardcoded into source files, APKs, or UI input fields:

1. **Backend-Mediated Gateway (Production Recommended)**:
   - Configure in `jarvis-android/local.properties` or environment variables:
     ```properties
     JARVIS_AI_BACKEND_URL=https://your-jarvis-gateway.example.com
     JARVIS_AI_BACKEND_TOKEN=optional-bearer-session-token
     ```
   - Sends requests to `POST {JARVIS_AI_BACKEND_URL}/v1/ai/stream` (SSE) or `/v1/ai/generate` (unary) with `Authorization: Bearer ...` and `X-Jarvis-Model` headers.
2. **Debug-Only Direct Local Dev Mode**:
   - Configure in `jarvis-android/local.properties` (git-ignored):
     ```properties
     JARVIS_LOCAL_DEV_GEMINI_KEY=your_debug_only_gemini_key
     ```
   - `app/build.gradle.kts` injects `BuildConfig.JARVIS_LOCAL_DEV_GEMINI_KEY` **only** in the `debug` buildType and forces `""` in `release` builds.
   - `ConversationContextManager.sanitizeSecrets` redacts accidental `AIza...`, `Bearer ...`, and `x-goog-api-key` strings from conversation history and normalized provider error messages.

## 4. Module Responsibilities
- **`:core:ai`**:
  - `AiGateway` / `DefaultAiGateway`: validates empty prompts, enforces timeouts (`withTimeout`), drives `ModelManager` connection status, and commits turns to `ConversationContextManager` only on success.
  - `GeminiProviderAdapter` & `GeminiPayloadCodec`: builds `v1beta` JSON payloads, streams SSE `data:` chunks via `HttpUrlConnectionGeminiTransport`, skips internal `thought` summaries from visible text, and normalizes HTTP `400`/`401`/`403`/`404`/`429`/`5xx`, `SocketTimeoutException`, and `IOException` into `AiGatewayError`.
  - `ConversationContextManager`: enforces bounded `maxTurns` and `maxContextChars`, separates `systemInstruction`, strips secrets, and exposes `LongTermMemoryProvider` for future Phase 2 encrypted memory recall.
  - `ModelManager`: manages active model, valid `ThinkingLevelOption` clamping, streaming toggle, timeout, usage metadata, and redacted transport diagnostics.
- **`:core:state`**:
  - `JarvisStateController`: streams `aiGateway.streamTurn(...)` into `JarvisAppUiState.messages`, updates `CoreState` (`THINKING` → `SPEAKING` → `IDLE`, or `ERROR`), supports `cancelAiGeneration()`, `retryLastFailedPrompt()`, `clearConversation()`, and live model settings updates.
- **`:app`**:
  - `AssistantScreen`: model/connection header, empty conversation state, live streaming indicator, Cancel button, Copy response action, error banner with Retry, and auto-scroll.
  - `SettingsScreen`: model selector, supported thinking-level chips, streaming toggle, context turn limit, timeout selector, and connection diagnostics (without any API key input UI).
