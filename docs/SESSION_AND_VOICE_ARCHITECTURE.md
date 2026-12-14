# SESSION AND VOICE ARCHITECTURE (`SESSION_AND_VOICE_ARCHITECTURE.md`)

> **Статус документа:** Phase 0.2 (Session & Voice Hardening)  
> **Ключевой принцип:** Чёткое разграничение того, что выполняется нативно **Gemini Live API (API-Supported Behavior)**, и того, что реализуется **собственной логикой приложения JARVIS (Application Logic)**.

---

## 1. Участники контура и границы владения

1. **`SessionOrchestrator` (`:core:session`)** — единственный владелец `CoreState` (9 состояний). Принимает события от UI, `VoiceEngine`, `RealtimeVoiceTransport`, `NetworkMonitor`, `ToolExecutionEngine` и публикует единый `StateFlow<SessionSnapshot>`.
2. **`VoiceEngine` (`:core:voice`)** — владелец аудио-железа (`AudioRecord`, `AudioTrack`, AEC/NS, `AudioFocus`, маршрутизация BT/Speaker/Earpiece), локального VAD-gate и `AudioEnvelopeBus`. Ничего не знает о JSON и моделях.
3. **`RealtimeVoiceTransport` (`:core:realtime`)** — владелец `WSS`-сессии (`BidiGenerateContentConstrained`), сериализации, обработки `goAway` / `sessionResumption` и retry.
4. **`AiGateway` (`:core:ai`)** — выбирает режим (`Live` vs `REST Fallback`), собирает L1+L2 контекст, санитизирует входящие внешние данные (`PromptSanitizer`) и преобразует сырые `toolCall` в доменные `ToolInvocationRequest`.
5. **`SafetyPolicy` (`:core:domain` + `:core:security`)** — чистый детерминированный оценщик рисков `T0–T3` + taint-tracking правило (подозрительная цепочка из `UNTRUSTED_EXTERNAL` контента эскалируется до `CONFIRMATION`).
6. **`ToolExecutionEngine` (`:core:ai` + `:core:platform`)** — асинхронный исполнитель разрешённых вызовов с изоляцией ошибок и обязательной проверкой токена подтверждения для `T2/T3`.
7. **`AudioEnvelopeBus` (`:core:voice` -> `:core:neuralcore`)** — lock-free структура из 4 примитивов (`rms`, `lowBand`, `midBand`, `highBand`, `source: MIC|SPEAKER`), обновляемая вне `AudioCaptureThread` на worker-потоке.
8. **`MemoryEngine` (`:core:memory`)** — управление L1 (кольцевой буфер последних 10–15 реплик для recovery), L2 (`Room` + шифрование + FTS5) и L3 (`PostgreSQL` sync в V1.1+).

---

## 2. Разделение: API-Supported Behavior vs Application Logic

| Механизм | Что делает Gemini Live API (API-Supported) | Что обязана делать наша система (Application Logic) |
| :--- | :--- | :--- |
| **Обнаружение речи (VAD)** | Серверный VAD (`automaticActivityDetection` с `startOfSpeechSensitivity`, `endOfSpeechSensitivity`, `silenceDurationMs`) в `BidiGenerateContent`. | Локальный энергетический/VAD gate в `VoiceEngine` перед отправкой байтов в сокет (чтобы не слать фоновую тишину и не тратить `$0.005/мин`), плюс ручной режим `activityStart`/`activityEnd` для Push-to-Talk (`disabled: true`). |
| **Прерывание (Barge-in)** | Сервер прекращает генерацию оставшихся аудиочанков и присылает `serverContent.interrupted: true`. | `VoiceEngine` должен мгновенно остановить воспроизведение уже буферизованного звука в `AudioTrack` (`pause()` + `flush()` за `< 150 ms`) и переключить `SessionOrchestrator` в `LISTENING`. |
| **Аудио-формат и синхронизация** | Принимает raw `16-bit PCM LE` (`16 kHz` или `8 kHz` mono), отдаёт raw `16-bit PCM LE` (`24 kHz` mono). | Чтение `AudioRecord` в нативном rate устройства (если `16 kHz` не поддерживается аппаратно — детерминированный ресемплер), адаптивный jitter buffer на воспроизведение `24 kHz` PCM, обработка смены Bluetooth SCO/HFP. |
| **Эхоподавление (AEC)** | Не управляет микрофоном и динамиком пользователя. | Включение `AudioManager.MODE_IN_COMMUNICATION`, `AudioAttributes.USAGE_VOICE_COMMUNICATION`, привязка аппаратных `AcousticEchoCanceler` и `NoiseSuppressor` по `audioSessionId`. |
| **Лимиты сессии и реконнект** | Ограничивает одиночный `WSS` (~10 мин) с отправкой `goAway` (`timeLeft`), хранит контекст через `sessionResumption` (`handle`) и сжимает окно через `contextWindowCompression`. | Превентивный запрос нового Ephemeral Token (при необходимости), double-buffered открытие нового `WSS` с `handle`, а при отказе resumption — инъекция `L1ContextSnapshot`. |
| **Вызов инструментов** | Отправляет `toolCall` (`functionCalls`) и ждёт `sendToolResponse` (`functionResponses`); в non-blocking режиме продолжает диалог. | Оценка риска `T0–T3`, показ UI-карточки `CONFIRMATION` с `ConfirmationChallenge`, тайм-аут подтверждения, фактический запуск Android-интента или FastAPI-запроса. |
| **Офлайн-режим** | Недоступен (облачный API). | Детекция через `NetworkMonitor`, закрытие `WSS`, переключение в `OFFLINE` и маршрутизация локальных команд (таймер/поиск в `Room`) без вызова LLM. |

---

## 3. Контракты событий (Event Contracts)

### Входящие команды от пользователя (`UserIntent`)
* `StartVoiceSession(mode: CONTINUOUS | PUSH_TO_TALK)`
* `HoldToTalkPressed` / `HoldToTalkReleased`
* `SendTextMessage(text: String, attachments: List<AttachmentRef>)`
* `ToggleMute(muted: Boolean)`
* `InterruptSpeaking` (ручной тап по ядру во время ответа)
* `SubmitConfirmation(challengeId: String, approved: Boolean, biometricVerified: Boolean)`
* `StopVoiceSession`

### Внутренние события (`SessionEvent`)
* `VoiceEvent.SpeechFrame(pcm16k: ByteArray, isSpeech: Boolean, timestampMs: Long)`
* `VoiceEvent.BargeInDetected` (локальный триггер речи поверх воспроизведения)
* `VoiceEvent.HardwareFault(reason: FocusLost | PermissionRevoked | DeviceError)`
* `TransportEvent.Connected(resumptionHandle: String?)`
* `TransportEvent.AudioChunkReceived(pcm24k: ByteArray)`
* `TransportEvent.TranscriptReceived(role: USER | MODEL, text: String, isFinal: Boolean)`
* `TransportEvent.ToolCallReceived(callId: String, name: String, argsJson: String)`
* `TransportEvent.TurnStateChanged(interrupted: Boolean, turnComplete: Boolean, interactionStatus: IN_PROGRESS | IDLE?)`
* `TransportEvent.GoAwayReceived(timeLeftSeconds: Int)`
* `TransportEvent.Disconnected(error: TransportError?)`
* `ToolEvent.Completed(callId: String, resultJson: String, riskTier: RiskTier)`
* `ToolEvent.Failed(callId: String, errorCode: String, safeMessage: String)`
* `SystemEvent.NetworkChanged(status: ONLINE | BACKEND_UNREACHABLE | OFFLINE)`

---

## 4. Модель состояний и матрица переходов

Единственный владелец: `SessionOrchestrator`. Все 9 состояний (`CoreState`):

1. **`IDLE`** — сеть есть, микрофон выключен, активной речи нет.
   * -> `LISTENING` (по `StartVoiceSession` или `HoldToTalkPressed`)
   * -> `THINKING` (по `SendTextMessage`)
   * -> `MUTED` (по `ToggleMute(true)`)
   * -> `OFFLINE` (по `NetworkChanged(OFFLINE)`)
2. **`LISTENING`** — `ForegroundService(microphone)` активен, `AudioRecord` работает.
   * -> `THINKING` (конец фразы в Push-to-Talk или серверный/локальный endpointing перед ответом)
   * -> `SPEAKING` (если Live API сразу начал отдавать `AudioChunkReceived`)
   * -> `MUTED` (при `ToggleMute(true)` или `FocusLost`)
   * -> `IDLE` (при `StopVoiceSession` или таймауте тишины `60s` без речи)
   * -> `OFFLINE` / `ERROR`
3. **`THINKING`** — обработка запроса / выполнение серверной генерации или ожидание ответа модели.
   * -> `SPEAKING` (получен первый аудиочанк)
   * -> `EXECUTING` (получен допустимый `T0/T1` `ToolCallReceived`)
   * -> `CONFIRMATION` (получен `T2/T3` `ToolCallReceived` или tainted `T1`)
   * -> `IDLE` (если ответ модели только текстовый в chat-only режиме и `turnComplete`)
   * -> `ERROR` / `OFFLINE`
4. **`SPEAKING`** — `AudioTrack` воспроизводит `24 kHz` PCM.
   * -> `LISTENING` (получен `interrupted: true`, или `BargeInDetected`, или завершён ответ в `CONTINUOUS` режиме)
   * -> `IDLE` (ответ завершён в `PUSH_TO_TALK` или сессия одноразовая)
   * -> `EXECUTING` / `CONFIRMATION` (при асинхронном/отложенном `ToolCallReceived`)
   * -> `MUTED` (`ToggleMute(true)` / входящий звонок)
   * -> `ERROR`
5. **`EXECUTING`** — выполнение доверенного локального/серверного инструмента.
   * -> `THINKING` / `SPEAKING` (после отправки `sendToolResponse`, когда модель готовит или озвучивает итог)
   * -> `CONFIRMATION` (если цепочка инструментов запросила следующий `T2/T3` шаг)
   * -> `ERROR` / `IDLE`
6. **`CONFIRMATION`** — жёсткая блокировка исполнения до решения пользователя; воспроизведение поставлено на паузу/завершено.
   * -> `EXECUTING` (только при валидном `SubmitConfirmation(approved=true)` в пределах TTL `20s`)
   * -> `THINKING` (при `approved=false` или истечении TTL: в модель уходит `{ status: "rejected_by_user" }`)
   * -> `IDLE` (при `StopVoiceSession`)
   * -> `ERROR`
7. **`OFFLINE`** — отсутствие интернета на устройстве.
   * -> `IDLE` (при восстановлении сети `NetworkChanged(ONLINE)`)
   * -> `LISTENING` (только если активирован локальный offline fallback для базовых команд/заметок)
8. **`ERROR`** — невосстанавливаемая ошибка сокета/аудио/авторизации.
   * -> `IDLE` (после подтверждения сброса / восстановления сети)
   * -> `LISTENING` (при явном нажатии «Повторить» пользователем)
   * -> `OFFLINE` (если причина ошибки — потеря сети)
9. **`MUTED`** — аппаратный захват `AudioRecord` остановлен; текстовый чат доступен.
   * -> `LISTENING` (по `ToggleMute(false)` при активной сессии)
   * -> `THINKING` (по `SendTextMessage`)
   * -> `IDLE` (по `StopVoiceSession`)
   * -> `OFFLINE`

---

## 5. Детализация аудиопайплайна, VAD, буферизации и Barge-in

### 5.1 Входной тракт (Capture Pipeline)
1. **Захват**: `AudioRecord` в `MediaRecorder.AudioSource.VOICE_COMMUNICATION`, `ENCODING_PCM_16BIT`, `CHANNEL_IN_MONO`, target `16000 Hz`. Если устройство/драйвер не поддерживает нативно `16 kHz`, захватывается нативный `48 kHz` с лёгким 3:1 FIR-дециматором в `16 kHz`.
2. **Аудиоэффекты**: при инициализации `AudioRecord` привязываются `AcousticEchoCanceler.create(audioSessionId)` и `NoiseSuppressor.create(audioSessionId)` (если `isAvailable() == true`). На устройствах без аппаратного AEC в настройках и UI выводится мягкая рекомендация использовать гарнитуру в шумной обстановке.
3. **Локальный VAD Gate и Pre-roll (`Application Logic`)**:
   * *Continuous Mode*: `AudioCaptureThread` (тайм-слайс `20 ms`, 640 байт при 16 kHz) постоянно пишет в **кольцевой pre-roll буфер на 300 ms** (15 фреймов). На отдельном `AudioAnalysisDispatcher` лёгкий VAD оценивает энергию/речь. Пока речи нет — байты **не отправляются** по `WSS` (экономия трафика и токенов). Как только обнаружена речь — в `WSS` отправляется весь pre-roll (300 ms) + текущий поток чанками по `100 ms` (5 фреймов = 3200 байт), и ещё `400 ms` hangover после окончания фразы, чтобы серверный VAD Gemini Live корректно зафиксировал паузу (`silenceDurationMs`).
   * *Push-to-Talk Mode*: при настройке Live-сессии `automaticActivityDetection.disabled = true`. Нажатие кнопки шлёт `activityStart`, удерживание стримит `100 ms` PCM-чанки, отпускание шлёт `activityEnd`.
4. **Анализ для 3D (`AudioEnvelopeBus`)**: не реже 60 Hz вычисляются `rms` и 3 частотные полосы (3 упрощённых IIR-фильтра без тяжёлого FFT) и пишутся в atomic-структуру, которую `Filament` читает в `Choreographer.doFrame`.

### 5.2 Выходной тракт (Playback & Jitter Buffer)
1. Приём чанков `24 kHz`, 16-bit PCM mono из `WSS`.
2. **Jitter Buffer**: стартовая буферизация `60–80 ms` (2–3 чанка) перед запуском `AudioTrack` (`USAGE_VOICE_COMMUNICATION`, `CONTENT_TYPE_SPEECH`, `MODE_STREAM`) для сглаживания сетевого джиттера мобильного LTE без слышимых щелчков.
3. **Barge-in (Прерывание)**:
   * *Серверный путь*: при приходе `serverContent.interrupted == true` от Live API немедленно вызывается `audioTrack.pause()`, `audioTrack.flush()`, очищается очередь декодированных чанков, `SessionOrchestrator` переходит в `LISTENING`.
   * *Локальная подстраховка*: если пользователь нажал кнопку прерывания вручную, локальный `AudioTrack` глушится мгновенно, а в сокет отправляется сигнал активности / новый ввод, синхронизирующий состояние модели.

### 5.3 Сетевые сбои, ротация, offline и завершение
* **Потеря сети посреди сессии**: `VoiceEngine` ставит отправку в сокет на паузу и буферизует до 2 секунд текущей фразы; если связь не восстановилась за `3 сек`, транзакция помечается прерванной, при восстановлении сети используется `sessionResumption` (если токен и handle валидны) либо `L1ContextSnapshot`. Если сеть пропала надолго — переход в `OFFLINE`.
* **Завершение пользователем**: `StopVoiceSession` мгновенно останавливает `AudioRecord` и `AudioTrack`, отправляет `close(1000)` в `WSS`, останавливает `ForegroundService`, сбрасывает `L1` в `WorkManager` для извлечения долговременных фактов в `Room` (если не включён Privacy Mode) и переводит состояние в `IDLE`.
