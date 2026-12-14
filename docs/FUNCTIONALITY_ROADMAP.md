# FUNCTIONALITY ROADMAP (`FUNCTIONALITY_ROADMAP.md`)

> **Статус документа:** Phase 0.2 (Scope & Milestone Hardening)  
> **Принцип отбора:** Жёсткая разгрузка `MVP` от второстепенных подсистем. В `MVP` входят только критически важные функции, обеспечивающие стабильный голосовой дуплекс, настоящее 3D-ядро, безопасное исполнение базовых системных действий и локальную память.

---

## 1. Сводная карта развития по релизам

* **MVP (Release 1.0)** — надёжный дуплексный голосовой + текстовый ассистент с настоящим `Filament` 3D-ядром, базовой локальной памятью, защищённым контуром `T0–T3` и безопасными системными действиями.
* **V1.1 (Stability & Intelligence Upgrade)** — быстрый вызов через `TileService`/`Widget`, семантический поиск по знаниям (`gemini-embedding-2`), Thinker–Talker делегирование (`gemini-4-hydrogen`), первые облачные навыки (`Skills Center` + `Activity Center` полные).
* **V2 (Ecosystem & Multimodal Expansion)** — облачная синхронизация памяти (`PostgreSQL`), `Automation Center`, камерный/мультимодальный анализ в реальном времени (`1 FPS`), планшетный Two-Pane HUD, `NotificationListenerService`.
* **EXPERIMENTAL (R&D Track)** — системная роль `RoleManager.ROLE_ASSISTANT` (`VoiceInteractionService`), аппаратный `Wake Word`, стриминг экрана (`MediaProjection`), потоковый перевод (`gemini-4-live-translate`).

---

## 2. Детальная матрица возможностей

### 2.1 MVP — Абсолютно необходимо для запуска

| Возможность | Зависимости | Сложность | Основные риски | Критерии приёмки (Acceptance Criteria) |
| :--- | :--- | :--- | :--- | :--- |
| **Natural Voice Interaction** (дуплекс `16/24 kHz`, Push-to-Talk + Continuous с локальным VAD gate, barge-in) | `:core:voice`, `:core:realtime`, `:core:session`, `FastAPI` Ephemeral Tokens, `gemini-4-live` | Высокая | Эхоподавление на дешёвых OEM, разрывы `goAway`, стоимость тишины без VAD | Успешный диалог ≥ 15 мин с ротацией `goAway`; barge-in глушит звук за `≤ 150 ms`; локальный VAD gate не стримит фоновую тишину. |
| **Text Conversations** (гибридный экран диалога с живыми транскриптами и вводом текста в `MUTED`/тишине) | `inputAudioTranscription`, `outputAudioTranscription`, `:feature:dialog`, REST fallback (`gemini-4-hydrogen`) | Средняя | Рассинхронизация текстового ввода и активного голосового сокета | Переключение голос ↔ текст внутри одной сессии без потери истории; отображение транскриптов в реальном времени. |
| **3D Neural Core** (`Obsidian Gyro-Matrix` в Filament: 9 состояний, аудио-реакция, `QualityTier` + `Reduced Motion`) | `:core:neuralcore`, Blender `.glb` + `KTX2`, `AudioEnvelopeBus`, `ThermalMonitor` | Высокая | Чёрные мигания `SurfaceView`, перегрев GPU на 120Hz | Стабильные `60 FPS` на `MEDIUM/HIGH` (`≥ 30 FPS` на `LOW`), 0 крашей при повороте экрана, авто-downgrade при перегреве. |
| **Adaptive UI (Smartphones Portrait/Landscape)** | `:core:designsystem`, `WindowSizeClass`, `WindowInsets` | Средняя | Наложение HUD на 3D-ядро или системные вырезы на мелких экранах | Корректная вёрстка на 360dp–600dp в portrait/landscape с учётом edge-to-edge и safe areas. |
| **Contextual Memory (L1 + Basic L2)** (рабочее окно диалога + локальное хранение фактов о пользователе в `Room`) | `:core:memory` (`Room` + `Android Keystore`), `Memory Center` (базовый просмотр/удаление), Privacy Mode | Средняя | Утечка PII, медленная запись, десинхронизация при удалении | Факты сохраняются между перезапусками, доступны в `Memory Center`, полностью стираются за 1 транзакцию; в Privacy Mode не сохраняются. |
| **Android System Actions (Safe Subset)** (таймеры, будильники, набор номера `ACTION_DIAL`, черновик сообщения, открытие приложений/настроек) | `:core:platform` (`IntentLauncher`), `:core:ai` (`SafetyPolicy T0–T3`), `Confirmation UI` | Средняя | Блокировка в Play Store из-за лишних разрешений, галлюцинация параметров | 100% `T2` действий требуют `ConfirmationChallenge` с точным превью параметров; ни один `toolCall` не обходит `SafetyPolicy`. |
| **Offline Functionality (Graceful Degradation)** | `NetworkMonitor`, локальный парсер базовых интентов + локальный `Room` кэш + `OFFLINE` состояние | Низкая/Средняя | Неконсистентное состояние при мигающем интернете | При потере сети приложение за `≤ 2s` переходит в `OFFLINE`, позволяет просматривать память/историю и ставить локальный таймер без падения. |

---

### 2.2 V1.1 — После стабилизации ядра

| Возможность | Зависимости | Сложность | Основные риски | Критерии приёмки |
| :--- | :--- | :--- | :--- | :--- |
| **Personal Knowledge Retrieval (Semantic L2 Search)** | `Room` + FTS5 + векторные эмбеддинги (`gemini-embedding-2` через `FastAPI` batch/on-demand) | Средняя/Высокая | Задержка индексации, рост размера локальной БД | Релевантные факты из истории диалогов находятся по смысловому запросу за `≤ 150 ms` локально (и встраиваются в контекст старта сессии). |
| **Thinker–Talker Deep Reasoning** (фоновые сложные запросы через `gemini-4-hydrogen`/`neon`) | `FastAPI` orchestrator, `Behavior.NON_BLOCKING` tools, `InteractionStatus` | Высокая | Сложная синхронизация `goAway` при долгом фоновом инструменте | При сложном запросе Live-модель отвечает за `< 1s`, запускает асинхронный инструмент и корректно докладывает итог после завершения. |
| **Quick Launch Surfaces** (`TileService` с `PendingIntent`, `Glance` Widget, `AppShortcuts`) | `:core:platform`, прозрачная/sheet `VoiceOverlayActivity` | Средняя | Ограничения BAL и Lock-screen на Android 14–17 | Тап по плитке шторки или виджету легально открывает foreground-окно и запускает микрофон без `SecurityException`. |
| **Skills & Integrations (Wave 1)** (Google Calendar, Tasks, Web Search Grounding, расширенный `Skills Center` & `Activity Center`) | `FastAPI` OAuth2 connectors, `PromptSanitizer` | Высокая | Верификация OAuth scopes Google, prompt injection из веб/событий | Внешние тексты изолируются тегами `UNTRUSTED_EXTERNAL`; любые изменения календаря с участниками требуют `T2` подтверждения. |

---

### 2.3 V2 — Расширенная функциональность

| Возможность | Зависимости | Сложность | Основные риски | Критерии приёмки |
| :--- | :--- | :--- | :--- | :--- |
| **Cloud Memory Sync (L3 `PostgreSQL`)** | `FastAPI`, `PostgreSQL` + `pgvector`, `PrivacyErasureCoordinator` | Высокая | Конфликты синхронизации, комплаенс удаления данных | Opt-in синхронизация заметок и памяти между смартфоном и планшетом; `DELETE /v1/user/data` полностью стирает L3. |
| **Multimodal Interaction (Camera & Image Analysis)** (`1 FPS` видео-стрим + фото) | `CameraX`, `PhotoPicker`, Live `sendRealtimeInput(video)` + `contextWindowCompression` | Средняя/Высокая | 2-минутный лимит без сжатия, нагрев камеры + Filament + модема | Стабильная передача `≤ 1 FPS` JPEG при активном сжатии контекста, автоматическая остановка камеры при сворачивании. |
| **Automation Center** (пользовательские сценарии и утренние брифинги) | `WorkManager`, `FastAPI` scheduler + FCM push-триггеры | Высокая | Запрет фонового старта микрофона (уведомление открывает `Activity`, а не стартует mic само) | Сценарии запускаются по расписанию/триггеру в `FastAPI`, приходят как интерактивные карточки/брифинги, не нарушая FGS-правил. |
| **Adaptive UI: Tablets & Foldables (Two-Pane Command Center)** | `WindowSizeClass` (`Medium`/`Expanded`), `Jetpack WindowManager` | Средняя | Потеря/пересоздание `SurfaceView` при раскрытии сгиба | Бесшовное переключение между single-pane и two-pane (3D слева + Центры справа) с сохранением активной сессии. |
| **Notification Briefing (`NotificationListenerService`)** | Специальное разрешение уведомлений, строгий `PromptSanitizer` + taint-политика | Средняя | Высокий риск Prompt Injection через входящие сообщения из мессенджеров | После чтения уведомлений любые последующие действия с внешним эффектом принудительно эскалируются до `CONFIRMATION`. |

---

### 2.4 EXPERIMENTAL — Только R&D

| Возможность | Зависимости | Сложность | Основные риски | Критерии приёмки (Условия перехода в продукт) |
| :--- | :--- | :--- | :--- | :--- |
| **Системный ассистент (`RoleManager.ROLE_ASSISTANT` + `VoiceInteractionService`)** | Эксклюзивная системная роль, выделенный процесс взаимодействия | Очень высокая | Вытеснение штатного ассистента пользователя, отказ на модерации Play Store | Прохождение внутреннего Security/Play Policy аудита и стабильная работа на тестовом пуле Pixel/Samsung/Xiaomi. |
| **Аппаратный `Wake Word` (`HotwordDetectionService`)** | `SoundTrigger HAL`, DSP производителя, изолированный sandbox без прямого интернета | Очень высокая | Несовместимость на 70%+ устройств без OEM DSP, риск батареи | Доказанный расход батареи в standby `< 1%/час` на целевых сертифицированных устройствах. |
| **Real-time Screen Assistant (`MediaProjection`)** | FGS `mediaProjection`, согласие пользователя на каждую сессию | Высокая | Приватность паролей/банковских приложений на экране | Автоматическая пауза захвата при детекции `FLAG_SECURE` / системных клавиатур и чёткий индикатор записи. |
| **Dedicated Live Translation (`gemini-4-live-translate`)** | Отдельная сессия без `tools`/`thinkingConfig` | Низкая/Средняя | Невозможность вызывать навыки внутри переводчика | Выделенный режим «Переводчик» с переключением обратно в основной режим JARVIS. |
