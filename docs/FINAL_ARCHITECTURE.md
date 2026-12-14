# FINAL ARCHITECTURE (`FINAL_ARCHITECTURE.md`)

> **Статус документа:** Phase 0.2 (Final Reference Architecture)  
> **Стек:** Kotlin, Jetpack Compose, Google Filament, Blender (`.glb` + `KTX2`), Gemini Live API (`gemini-4-live`), Gemini API (`gemini-4-hydrogen`), Python + FastAPI, Room/SQLite, PostgreSQL (V1.1+).

---

## 1. Архитектурная концепция и топология (Hybrid Ephemeral Token Architecture)

JARVIS строится по **гибридной клиент-серверной архитектуре** с чётким разделением на:
1. **Data / Realtime Media Plane (Прямой низколатентный канал)**: Android-клиент передаёт `16 kHz` PCM-аудио (прошедшее локальный VAD-gate) напрямую в `Gemini Live API` (`BidiGenerateContentConstrained`) и получает `24 kHz` PCM-ответы с минимальной сетевой задержкой.
2. **Control & Intelligence Plane (`Python + FastAPI`)**: Сервер аутентифицирует устройство/пользователя, хранит мастер `GEMINI_API_KEY`, выдаёт краткоживущие `Ephemeral Tokens` с запечатанными на сервере `live_connect_constraints`, выполняет тяжёлый `Thinker`-анализ (`gemini-4-hydrogen`/`neon`), внешние API-интеграции и хранит опциональную облачную память (`PostgreSQL`).

### Схема потоков высокого уровня

```text
+=============================================================================+
|                         ANDROID DEVICE (Kotlin Client)                      |
|                                                                             |
|  [UI Layer: Jetpack Compose] <====> [3D Stage: Filament / SurfaceView]      |
|   (Home, Dialog, Centers)            ^  (Obsidian Gyro-Matrix + 4 Tiers)    |
|             |                        |                                      |
|             v                        | AudioEnvelopeBus (lock-free 60Hz)    |
|  +-----------------------------------+-----------------------------------+  |
|  |                :core:session (SessionOrchestrator)                    |  |
|  |       Single Source of Truth: 9-State Machine & Recovery Engine       |  |
|  +------+----------------------------+----------------------------+------+  |
|         |                            |                            |         |
|         v                            v                            v         |
|  +------+-------------+    +---------+----------+    +------------+------+  |
|  | :core:voice        |    | :core:ai           |    | :core:platform    |  |
|  | AudioRecord 16k    |    | AiGateway (SPI)    |    | FGS (microphone)  |  |
|  | AudioTrack 24k     |    | SafetyPolicy T0-T3 |    | Intents / Tiles   |  |
|  | Local VAD Gate     |    | PromptSanitizer    |    | Thermal / Network |  |
|  | AEC / NS / Focus   |    +---------+----------+    +-------------------+  |
|  +--------------------+              |                                      |
|                                      v                                      |
|                        +-------------+--------------+                       |
|                        | :core:realtime             |                       |
|                        | RealtimeVoiceTransport     |                       |
|                        +---+--------------------+---+                       |
+============================|====================|===========================+
                             |                    |
  WSS (Direct Media Stream)  |                    | HTTPS (Control / Tools / Auth)
  BidiGenerateContent        |                    | TLS 1.3 + JWT + Play Integrity
  Constrained?access_token=  |                    |
                             v                    v
+----------------------------+---+   +------------+---------------------------+
|     Google Gemini Live API     |   |       FastAPI Backend (Control)        |
| (v1beta / gemini-4-live)       |   | - POST /v1/live/token (auth_tokens)    |
| - 16kHz In / 24kHz Out PCM     |   | - Thinker API (gemini-4-hydrogen/neon) |
| - VAD & Barge-in (interrupted) |   | - External Integrations (Calendar/Web) |
| - Non-blocking Tool Calls      |   | - Optional Cloud Memory (PostgreSQL)   |
| - Context Compression & Resume |   +----------------------------------------+
+--------------------------------+
```

---

## 2. Сравнение и обоснование выбора топологии транспорта

| Параметр | Direct (Raw Key / Firebase AI Logic) | Full Backend Proxy (`FastAPI` WSS Relay) | Hybrid Ephemeral Token (Выбранная) |
| :--- | :--- | :--- | :--- |
| **Задержка медиа (Latency)** | Минимальная | Повышенная (+2-й TLS/WS хоп через наш сервер) | **Минимальная** (прямой канал Android ↔ Google edge) |
| **Безопасность ключей** | Raw Key — **критично опасно**; Firebase AI Logic — привязка к Firebase в обход нашего Control Plane | Максимальная | **Высокая**: мастер-ключ на сервере, `live_connect_constraints` не позволяют клиенту менять модель и инструкции |
| **Стоимость сервера** | Нулевая (но нет единого биллинг-контроля на своём backend) | Высокая (stateful proxy на `256+384 kbps` PCM на пользователя) | **Низкая**: `FastAPI` обслуживает только короткие REST/SSE вызовы |
| **Корпоративный DLP / Полный аудит аудио** | Невозможен | Полный | Отсутствует для сырого аудио (остаётся на стороне Google API) |
| **Гибкость смены** | Жёсткая привязка к SDK | Скрыта за нашим протоколом | **Сохранена** через интерфейс `RealtimeVoiceTransport` в `:core:domain` |

### Точка переключения транспорта (`RealtimeVoiceTransport`)
Вся система обращается к голосовому шлюзу исключительно через интерфейс `RealtimeVoiceTransport`:
* В текущей архитектуре основной реализацией является `GeminiConstrainedWsTransport` (прямой `WSS` по Ephemeral Token).
* При необходимости (например, для Enterprise-редакции с обязательным проксированием трафика или при выявлении в Phase 1 PoC ограничений `sessionResumption` через Ephemeral Token) подключается альтернативный адаптер `FastApiProxyWsTransport` без изменения ни одной строки в `:core:session`, `:core:ai`, `:core:voice` и UI.

---

## 3. Ключевые контуры архитектуры

### 3.1 Контур 1 — Голос и реальное время (`VoiceEngine` + `RealtimeVoiceTransport`)
* **Вход**: `AudioRecord` (`16 kHz`, 16-bit PCM mono, `VOICE_COMMUNICATION`) → аппаратный `AcousticEchoCanceler` + `NoiseSuppressor` → локальный **VAD-gate** (с кольцевым pre-roll `300 ms`, чтобы не резать начало фразы и не слать тишину по `$0.005/мин`).
* **Выход**: `WSS` чанки `24 kHz` PCM → jitter buffer (`60–100 ms` адаптивно) → `AudioTrack` → параллельный расчёт `AudioEnvelope` для `Neural Core`.
* **Прерывание (`Barge-in`)**: при получении `serverContent.interrupted` от Live API (или при уверенном локальном voice trigger во время воспроизведения в режиме continuous) `AudioTrack` сбрасывается командой `pause()/flush()` за `< 50–150 ms`.

### 3.2 Контур 2 — Двухскоростной интеллект (`Thinker–Talker`)
* **Быстрый контур (Talker)**: `gemini-4-live` (в fast-режиме без тяжёлого `thinkingLevel` в MVP) обеспечивает живую речь, короткие ответы и простые системные инструменты (`T0`/`T1`).
* **Глубокий контур (Thinker — V1.1+)**: для многошаговых исследований, анализа документов или планирования Live-модель вызывает `Behavior.NON_BLOCKING` инструмент, который уходит в `FastAPI` (`gemini-4-hydrogen` / `gemini-4-neon`), пока `gemini-4-live` продолжает общаться с пользователем, и возвращает структурированный результат после завершения.

### 3.3 Контур 3 — Память (`L1 + L2 + L3`)
* **L1 (Working Memory)**: активное окно Live-сессии + локальный `L1ContextSnapshot` (последние 10–15 реплик и активные факты) в RAM для восстановления при падении WebSocket.
* **L2 (Local Persistent Memory — MVP)**: `Room / SQLite` с шифрованием чувствительных данных через `Android Keystore` + FTS5 поиск. Это основной источник правды пользователя, работающий и в `OFFLINE`.
* **L3 (Cloud Memory — V1.1+ Opt-in)**: `PostgreSQL` + векторные эмбеддинги (`gemini-embedding-2`) на `FastAPI` для синхронизации между смартфоном и планшетом.

### 3.4 Контур 4 — Безопасный контур исполнения (`SafetyPolicy` + `ToolExecutionEngine`)
* Разделение на **Недоверенный AI-план** и **Доверенное исполнение**.
* Входящие данные из внешних источников (уведомления, веб-ответы) помечаются флагом `UNTRUSTED_EXTERNAL` и санитизируются (`PromptSanitizer`) до передачи модели.
* Каждый `ToolCall` классифицируется по `RiskTier (T0–T3)`. Инструменты `T2` требуют immutable `ConfirmationChallenge` (в UI показываются точные параметры), `T3` — дополнительно `BiometricPrompt`.

### 3.5 Контур 5 — Пространственный 3D-интерфейс (`Compose` + `Filament`)
* `Compose` отвечает за адаптивный макет (`WindowSizeClass`), безопасные зоны (`WindowInsets`), карточки подтверждений и доступность.
* `Filament` рендерит настоящее 3D-ядро (**Obsidian Gyro-Matrix**) в едином постоянном `SurfaceView`, не пересоздающемся при навигации, с 4 профилями качества (`ULTRA`, `HIGH`, `MEDIUM`, `LOW`) и режимом `Reduced Motion`.

---

## 4. Изоляция отказов (Failure Domains)

| Отказ компонента | Как изолируется | Что продолжает работать |
| :--- | :--- | :--- |
| Падение / перезагрузка `FastAPI` во время активного диалога | Текущий `WSS` к Google остаётся открытым до истечения `expire_time` / `goAway`. | Активный голосовой диалог, локальные инструменты `T0–T2`, локальная память L2. |
| Разрыв интернет-соединения | `SessionOrchestrator` переводит систему в `OFFLINE` без краша. | История диалогов, Memory Center, офлайн-просмотр, локальные команды (если включён системный fallback). |
| Перегрев или нехватка GPU под 3D | `ThermalMonitor` + `FrameMetrics` снижают `QualityTier` (`ULTRA -> HIGH -> MEDIUM -> LOW`). | Весь функционал ассистента и 3D-рендеринг на сниженном разрешении без падения FPS. |
| Ошибка отдельного `Skill` / внешнего API | Возвращается безопасный JSON `{ status: "error" }` в модель; сессия не рвётся. | Голосовой диалог продолжается, модель сообщает о проблеме пользователю. |
