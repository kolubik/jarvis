# ARCHITECTURAL DECISIONS (`ARCHITECTURAL_DECISIONS.md`)

> **Статус документа:** Phase 0.2 (Hardened ADR Registry)  
> **Правило:** Каждое спорное или ключевое решение содержит контекст, рассмотренные альтернативы, аргументацию, последствия, риски и чёткие условия пересмотра.

---

## ADR-001: Гибридная архитектура Ephemeral Tokens (Control Plane + Direct Media Plane)
* **Status:** Proposed (Requires PoC-T1 validation)
* **Context:** Android-клиент должен общаться с `Gemini Live API` с минимальной задержкой, но не может хранить мастер `GEMINI_API_KEY`.
* **Options:**
  1. Мастер-ключ в APK (отвергнуто — фатальная уязвимость).
  2. Полное проксирование аудио через `FastAPI` (дорого по egress/CPU и повышает latency).
  3. Выдача краткоживущих Ephemeral Tokens (`auth_tokens`) сервером `FastAPI` с `live_connect_constraints` + прямое `WSS`-соединение Android к `BidiGenerateContentConstrained`.
* **Decision:** Вариант 3 (Hybrid Ephemeral Token Architecture).
* **Reasons:** Минимальная задержка медиапотока (1 хоп до Google), сохранность мастер-ключа на сервере, серверная блокировка модели/инструкций/инструментов через `live_connect_constraints`, низкая стоимость инфраструктуры `FastAPI`.
* **Consequences:** Клиент зависит от `FastAPI` в момент старта и периодической ротации токена; требуется защита канала выдачи токена (`Play Integrity` + JWT).
* **Risks:** Неподтверждённая публично бесшовность `sessionResumption` при смене Ephemeral Token (PoC-T1).
* **Reconsideration Conditions:** Если PoC-T1 покажет невозможность восстановления длинной сессии через новые Ephemeral Tokens без заметного разрыва, либо для Enterprise-заказчиков с требованием server-side DLP аудио.

---

## ADR-002: Прямой WebSocket-клиент на Android (`OkHttp`/`Ktor`) вместо `google-genai-kotlin` и `Firebase AI Logic`
* **Status:** Proposed
* **Context:** Официальный `google-genai-kotlin` / `java-genai` выбрасывает security runtime exception на Android при передаче ключа, а `Firebase AI Logic` привязывает Live-контур к Firebase-конфигурации вместо нашего `FastAPI` с `live_connect_constraints` и кастомным биллингом.
* **Options:**
  1. `Firebase AI Logic` (`firebase-ai`) + App Check.
  2. Собственный лёгкий Kotlin WebSocket-клиент поверх `OkHttp`/`Ktor` к `BidiGenerateContentConstrained` по Ephemeral Token от `FastAPI`.
  3. Серверный `FastAPI` WebSocket-прокси на `google-genai` Python SDK.
* **Decision:** Вариант 2 в модуле `:core:realtime` (за интерфейсом `RealtimeVoiceTransport`).
* **Reasons:** Полный контроль над `BidiGenerateContentConstrained?access_token=...`, точными таймингами jitter-буфера, `goAway`, `sessionResumption` и независимостью от Firebase как единственного бэкенда.
* **Consequences:** Необходимо вручную описать и тестировать Kotlin DTO-схемы протокола `BidiGenerateContent`.
* **Risks:** Изменения `v1beta` схемы потребуют обновления DTO в `:core:realtime`.
* **Reconsideration Conditions:** Если Google выпустит официальный Android-совместимый Live-клиент под Ephemeral Tokens в `google-genai-kotlin`, или если Firebase станет единственным утверждённым бэкендом проекта.

---

## ADR-003: Роли и ответственность `FastAPI` Backend
* **Status:** Proposed
* **Context:** Нужно чётко ограничить роль `Python + FastAPI`, чтобы сервер не стал узким местом или свалкой дублирующей логики.
* **Options:**
  1. Тонкий сервер только для выдачи токенов.
  2. Полный backend-оркестратор (Control Plane + Thinker + Integrations + Optional L3 Sync).
  3. Без собственного сервера вообще (BYOK на клиенте — неприемлемо для потребительского продукта).
* **Decision:** Вариант 2 (Control & Intelligence Plane, без постоянного проксирования медиапотока).
* **Reasons:** `FastAPI` обеспечивает безопасный биллинг/квоты, `Play Integrity` валидацию, хранение секретов OAuth и `GEMINI_API_KEY`, асинхронный `Thinker` контур (`gemini-4-hydrogen`/`neon`) и облачную L3-память (`PostgreSQL`).
* **Consequences:** При падении `FastAPI` новые сессии не стартуют, но текущие открытые `WSS`-сессии продолжают работать до истечения токена.
* **Risks:** Необходимость поддерживать высокую доступность (HA) эндпоинта `/v1/live/token`.
* **Reconsideration Conditions:** Появление корпоративного требования self-hosted/offline-only сервера без внешней облачной инфраструктуры.

---

## ADR-004: Единое владение состоянием сессии в `SessionOrchestrator` (`:core:session`)
* **Status:** Accepted (Phase 0.2 Hardening)
* **Context:** В Phase 0.0–0.1 наблюдалось дублирование состояний между UI, `Voice Engine` и `AI Core`.
* **Options:**
  1. Распределённое управление состоянием в UI ViewModel + Voice Service.
  2. Единый детерминированный конечный автомат (FSM 9 состояний) в `:core:session` (`SessionOrchestrator`).
* **Decision:** Вариант 2.
* **Reasons:** Исключает рассинхронизацию (например, `Filament` показывает `SPEAKING`, когда `AudioRecord` уже в `MUTED`, или `CONFIRMATION` не блокирует следующий `toolCall`). Упрощает unit-тестирование на чистом JVM JUnit.
* **Consequences:** Все события от железа, сети и пользователя преобразуются в единую очередь событий `SessionOrchestrator`.
* **Risks:** Необходимость строгого non-blocking кода внутри цикла обработки событий, чтобы не тормозить переходы.
* **Reconsideration Conditions:** Не ожидаются; фундаментальный инвариант архитектуры.

---

## ADR-005: Строгая изоляция `VoiceEngine` (`:core:voice`) от AI и протоколов
* **Status:** Accepted (Phase 0.2 Hardening)
* **Context:** Аудиопайплайн (`AudioRecord`/`AudioTrack`/AEC/VAD/Resampling) сложен сам по себе и чувствителен к задержкам потоков.
* **Options:**
  1. Смешать аудиозахват с WebSocket-клиентом в одном модуле.
  2. Выделить `:core:voice` в изолированный модуль, работающий исключительно с сырыми PCM-потоками, локальным VAD-gate и `AudioEnvelopeBus`.
* **Decision:** Вариант 2 + обязательный локальный VAD gate с `300 ms` pre-roll (см. ADR-006/оптимизация стоимости).
* **Reasons:** Позволяет тестировать аудио-движок, ресемплинг и 3D `AudioEnvelope` независимо от сети и API-ключей, а также снижает трафик и расходы на молчании в `continuous` режиме.
* **Consequences:** Требуется явная оркестрация потоков в `:core:session`.
* **Risks:** Ошибка настройки порога локального VAD может отрезать тихое начало фразы (компенсируется `300 ms` pre-roll буфером).
* **Reconsideration Conditions:** Если потребуется аппаратный offloaded аудио-стриминг на специфичном HAL.

---

## ADR-006: Гибридная память (L1 RAM + L2 `Room`/Keystore Primary + L3 `PostgreSQL` Opt-in)
* **Status:** Proposed
* **Context:** Персональный ассистент должен помнить контекст и факты, но пользователи чувствительны к облачному хранению личных разговоров, а в `OFFLINE` память тоже должна открываться.
* **Options:**
  1. Только облачная БД `PostgreSQL`.
  2. Только локальная БД `Room`.
  3. L1 (сессионный буфер recovery) + L2 `Room` (шифрованная локальная БД как Primary Source of Truth) + L3 `PostgreSQL` (Opt-in кросс-девайсная синхронизация в V2).
* **Decision:** Вариант 3 (в `MVP` реализуются L1 + L2; L3 добавляется в `V2`).
* **Reasons:** Нулевая зависимость `Memory Center` от сети, максимальная приватность по умолчанию (`Privacy Mode` вообще отключает запись), чёткий путь к синхронизации между смартфоном и планшетом в будущем.
* **Consequences:** Необходимость решать конфликты слияния при добавлении L3 sync в V2 (использовать immutable event/version timestamps).
* **Risks:** Рост размера `Room` + векторного индекса на бюджетных устройствах (требуется политика архивации/квот).
* **Reconsideration Conditions:** Требование 100% stateless тонкого клиента.

---

## ADR-007: Единый хост `SurfaceView` для `Google Filament` + `4 QualityTiers` + `Reduced Motion`
* **Status:** Proposed
* **Context:** Пересоздание `SurfaceView` при навигации вызывает чёрные вспышки и долгую перекомпиляцию шейдеров, а тяжёлый PBR + `Bloom` тормозят на слабых GPU.
* **Options:**
  1. Отдельный `TextureView` на каждом экране.
  2. Замена 3D на 2D Compose Canvas на слабых устройствах (запрещено требованиями).
  3. Постоянный `SurfaceView` в корневом хосте (с `EngineHolder` на scope Activity), управление камерой/viewport при смене экранов, 4 профиля `QualityTier` и 3D-режим `Reduced Motion`.
* **Decision:** Вариант 3.
* **Reasons:** `SurfaceView` даёт минимальный overhead композитора Android и лучшую батарею; единый `Engine` устраняет фризы при навигации; `QualityTier` сохраняет честное 3D даже на слабых GPU.
* **Consequences:** Требуется аккуратная вёрстка Compose-оверлеев поверх единого `SurfaceView` и проверка `split-screen` / `foldable` resize.
* **Risks:** Графические баги драйверов на редких старых GPU (потребуется тестирование в Phase 1).
* **Reconsideration Conditions:** Если на конкретном OEM `SurfaceView` при сложной Compose-анимации поверх ядра даст неустранимый z-order артефакт, допустим fallback на `TextureView` через единый интерфейс `RenderSurfaceHost`.

---

## ADR-008: Непробиваемая граница безопасности (Trusted Boundary & RiskTier `T0–T3`)
* **Status:** Accepted (Phase 0.2 Hardening)
* **Context:** LLM уязвимы к Prompt Injection через внешние тексты и к ошибкам распознавания голоса.
* **Options:**
  1. Полагаться на системный промпт («никогда не вызывай опасные функции без спроса»).
  2. Жёсткий детерминированный `SafetyPolicy` перехватчик в Kotlin-коде (`T0–T3`, `PromptSanitizer`, taint-эскалация, immutable `ConfirmationChallenge`, `BiometricPrompt` для `T3`).
* **Decision:** Вариант 2.
* **Reasons:** Промпт не является механизмом безопасности. Только детерминированный код вне LLM гарантирует, что действие не выполнится без реального согласия пользователя.
* **Consequences:** Дополнительный шаг `CONFIRMATION` в UX для всех `T2/T3` операций.
* **Risks:** Излишнее количество подтверждений раздражает пользователя (решается гибкими настройками `T1` в `Skills Center`, но `T2/T3` всегда защищены).
* **Reconsideration Conditions:** Не подлежит ослаблению; только уточнению классификации новых инструментов.

---

## ADR-009: Foreground-First голосовой запуск и строгие границы фоновой работы на Android 8–17
* **Status:** Accepted (Phase 0.2 Hardening)
* **Context:** Android 14–17 запрещают фоновый старт микрофона (`RECORD_AUDIO` WIU), вводят `onTimeout` для FGS и `AUDIOFOCUS_REQUEST_FAILED` при невалидном фоновом аудио; Google Play жёстко пресекает фальшивые `AccessibilityService` / скрытую запись.
* **Options:**
  1. Постоянный фоновый сервис прослушивания в MVP.
  2. Активация только из видимой `Activity` (в т.ч. запускаемой из `TileService` через `PendingIntent` или `AppWidget` в V1.1), отказ от `AccessibilityService`, вынос `ROLE_ASSISTANT` / `HotwordDetectionService` в `EXPERIMENTAL`.
* **Decision:** Вариант 2.
* **Reasons:** Гарантирует отсутствие `SecurityException`/`ForegroundServiceStartNotAllowedException` на Android 14–17 и соответствие требованиям Google Play.
* **Consequences:** Нет «магического» отклика из кармана по голосу в MVP — пользователь нажимает иконку/виджет/плитку.
* **Risks:** Ожидания пользователей «как в кино» требуют честной коммуникации в онбординге.
* **Reconsideration Conditions:** Принято решение о выделении ресурсов на прохождение комплаенса `ROLE_ASSISTANT` и тестирование OEM `SoundTrigger` в Phase 3+.

---

## ADR-010: Абстракция AI-провайдеров (`RealtimeVoiceTransport` & `ReasoningEngine`)
* **Status:** Proposed
* **Context:** Проект использует `Gemini Live API` и `Gemini API`, но архитектура должна пережить смену моделей, переход на Vertex AI или подключение локального/альтернативного провайдера в будущем без переписывания ядра.
* **Options:**
  1. Протянуть типы `BidiGenerateContent` и Gemini SDK по всему приложению.
  2. Инкапсулировать протокол в `:core:realtime` и `:core:ai` за чистыми интерфейсами в `:core:domain`.
* **Decision:** Вариант 2.
* **Reasons:** Защищает бизнес-логику от смены версий `v1beta` -> `v1`, смены моделей (`gemini-4-live` -> будущие поколения) и позволяет переключать транспорт (Direct WSS vs FastAPI Proxy) за один PR.
* **Consequences:** Небольшой слой маппинга между доменными событиями и сетевыми DTO.
* **Risks:** Потеря доступа к специфичным фичам конкретного провайдера (решается через типизированные `ProviderCapability` флаги, без протечки деталей протокола наружу).
* **Reconsideration Conditions:** Не ожидаются.
