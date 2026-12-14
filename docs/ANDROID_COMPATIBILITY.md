# ANDROID COMPATIBILITY AND BACKGROUND OPERATION (`ANDROID_COMPATIBILITY.md`)

> **Статус документа:** Phase 0.2 (Platform Reality Matrix)  
> **Целевой диапазон:** `minSdk = 26` (Android 8.0 Oreo — широкое покрытие с Vulkan/GLES3 и `NotificationChannel`), `targetSdk = 35+` (с учётом требований Android 14, 15, 16 и подтверждённых изменений Android 17).  
> **Принцип:** Никаких обещаний постоянного фонового прослушивания, обходов разрешений и небезопасных системных хаков.

---

## 1. Эволюция платформенных ограничений (Android 8 – 17+)

### Android 12–13 (API 31–33)
* Запрет старта `ForegroundService` из фона без узких исключений (`ForegroundServiceStartNotAllowedException`).
* Индикатор использования микрофона в статус-баре (Privacy Indicator) и системные переключатели отключения микрофона на всём устройстве.
* `POST_NOTIFICATIONS` (API 33+) — обязательное runtime-разрешение для показа уведомления активного `ForegroundService`.

### Android 14 (API 34)
* **While-In-Use (WIU) правило для микрофона**: разрешение `RECORD_AUDIO` действует только пока приложение видимо. Запуск `ForegroundService` с типом `microphone` из фона бросает `SecurityException`, даже если у приложения есть общие исключения фонового старта!
* Обязательное объявление `FOREGROUND_SERVICE_MICROPHONE` в манифесте + `android:foregroundServiceType="microphone"` у сервиса.
* **`TileService` breaking change**: `startActivityAndCollapse(Intent)` устарел и **бросает исключение** на `targetSdk 34+` — обязательно использовать `TileService.startActivityAndCollapse(PendingIntent)` (с `FLAG_IMMUTABLE` и при необходимости `unlockAndRun` на экране блокировки).
* **`MediaProjection` (захват экрана)**: обязательный системный запрос согласия пользователя на **каждую** сессию захвата (нельзя сохранить токен навсегда).

### Android 15 (API 35)
* **Таймауты Foreground Service (`Service.onTimeout(int, int)`)**: для сервисов `dataSync` и `mediaProcessing` введён жёсткий лимит 6 часов за 24 часа; при таймауте приложение обязано вызвать `stopSelf()`, иначе система генерирует ANR. *Решение для JARVIS*: не использовать FGS `dataSync` для фоновой синхронизации/суммаризации памяти — использовать `WorkManager`.
* Ограничения старта FGS из `BOOT_COMPLETED` (для `microphone` запрещено полностью).

### Android 16 (API 36)
* Дальнейшее ужесточение Background Activity Launch (BAL) и требований к явному согласию для `PendingIntent` (`MODE_BACKGROUND_ACTIVITY_START_ALLOWED` при передаче прав запуска).
* Адаптивные требования к edge-to-edge и изменяемым размерам окон (`large screen resizability` / игнорирование жёстких ограничений ориентации на больших экранах). *Решение для JARVIS*: вся компоновка Compose + Filament обязана поддерживать portrait, landscape, split-screen и foldables без блокировки ориентации.

### Android 17+ (API 37+ — только подтверждённые документацией изменения)
* **Background Audio & WIU Hardening**: официальная документация подтверждает, что в Android 17 фоновые приложения, пытающиеся запрашивать `AudioFocus`, менять громкость или управлять аудиопотоками без валидного активного `ForegroundService` (кроме `shortService`), получают жёсткий отказ (`AUDIOFOCUS_REQUEST_FAILED`). Кроме того, FGS, запущенные из фона, не получают WIU-прав доступа к микрофону и аудио-фреймворкам.
* *Следствие для JARVIS*: **любой** аудиозахват и воспроизведение должны запускаться исключительно в связке с видимой `Activity` пользователя и корректным `ForegroundService(microphone | mediaPlayback — по контексту)`.

---

## 2. Матрица совместимости возможностей

### A. Supported MVP Functionality (Официально поддерживается, стабильно в Phase 1)
1. **Голосовая сессия из открытого приложения**: пользователь открывает экран -> проверка `RECORD_AUDIO` -> старт `JarvisVoiceService` (`foregroundServiceType="microphone"`) + постоянное уведомление «JARVIS слушает». При сворачивании **уже начатой** сессии она продолжает работать до завершения или нажатия «Стоп» в уведомлении/шторке.
2. **Системные интенты (через `IntentLauncher`)**:
   * Установка будильника/таймера (`AlarmClock.ACTION_SET_ALARM` / `SET_TIMER` — требуется `com.android.alarm.permission.SET_ALARM`).
   * Открытие набора номера (`ACTION_DIAL` — без опасного `CALL_PHONE`) или звонок с явным разрешением/подтверждением `T2`.
   * Создание черновика SMS/Email/сообщения (`ACTION_SENDTO`, `ACTION_SEND`) — пользователь сам видит финальный экран отправки или подтверждает в приложении.
   * Открытие настроек устройства (`Settings.Panel.*` / `ACTION_*_SETTINGS`).
   * Запуск установленных приложений по точечным `<queries>` и `PackageManager`.
3. **Audio Focus Management**: корректный запрос `AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE` (или `MAY_DUCK` для коротких ответов) с мгновенным переходом в `MUTED` при `AUDIOFOCUS_LOSS` (например, входящий звонок).
4. **Адаптивный UI под любые экраны и плотность**: `WindowSizeClass`, `WindowInsets` (status bar, navigation bar, display cutout), поддержка `60/90/120 Hz` и динамический `QualityTier` Filament под GPU и `PowerManager.getCurrentThermalStatus()` (API 29+).

### B. Conditional Functionality (Работает при выполнении условий / в V1.1+)
1. **Quick Settings Tile (`TileService`) и App Widget (`Glance`)**:
   * *Условие*: нажатие на плитку или виджет **не** запускает микрофон «втихую» в фоне. Вместо этого через `startActivityAndCollapse(PendingIntent)` открывается компактная foreground `VoiceOverlayActivity` (bottom-sheet Activity), что легально даёт WIU-контекст и позволяет запустить `JarvisVoiceService(microphone)`.
2. **Поведение на экране блокировки (Lock Screen)**:
   * *Условие*: при заблокированном экране `TileService.unlockAndRun` или `KeyguardManager.requestDismissKeyguard` запрашивает разблокировку перед открытием чувствительных действий (`T1–T3`). Голосовой запуск без разблокировки для доступа к персональной памяти запрещён политикой безопасности.
3. **Агрессивная оптимизация батареи OEM (Xiaomi HyperOS, Samsung OneUI, Oppo/Realme, Vivo)**:
   * *Условие*: в длинных сессиях при свёрнутом экране ОС может замораживать сокет. Приложение не использует скрытые хаки, а честно показывает в `System Dashboard` статус `PowerManager.isIgnoringBatteryOptimizations` и при необходимости направляет пользователя в системные настройки (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` допустим только при соблюдении политики Play Store для voice-assistant/communication).
4. **Чтение и фильтрация уведомлений (`NotificationListenerService`)**:
   * *Условие*: подключается только в V1.1+, требует явного ручного включения пользователем в системных настройках доступа к уведомлениям, обрабатывается как `UNTRUSTED_EXTERNAL` с защитой от prompt injection.

### C. Experimental Functionality (Только R&D / Phase 3+)
1. **Системная роль ассистента (`RoleManager.ROLE_ASSISTANT` + `VoiceInteractionService`)**:
   * *Статус*: эксклюзивная роль (один ассистент на смартфон — заменяет системный Google Assistant/Gemini). Требует отдельной верификации Google Play.
2. **Wake Word («Привет, Джарвис»)**:
   * *Статус*: легально и без разряда батареи реализуется только через `HotwordDetectionService` + `AlwaysOnHotwordDetector` (изолированный процесс без прямого доступа к сети) и зависит от аппаратного `SoundTrigger HAL` / DSP производителя смартфона. На большинстве устройств без OEM-интеграции недоступен.
3. **Демонстрация экрана в реальном времени (`MediaProjection` -> 1 FPS в Live API)**:
   * *Статус*: требует FGS типа `mediaProjection`, отдельного диалога согласия при каждом запуске и жёсткого контроля приватности (автоматическая пауза при вводе паролей / банковских приложениях).

### D. Unsupported or Prohibited Assumptions (Запрещено проектировать и обещать)
1. **Постоянное фоновое прослушивание через обычный `ForegroundService(microphone)` при закрытом приложении** — прямо нарушает политику Google Play и ломается о WIU/BAL ограничения Android 14–17.
2. **Тихий старт микрофона из `BOOT_COMPLETED`, `WorkManager` или Push-уведомления** — блокируется ОС (`ForegroundServiceStartNotAllowedException` / `SecurityException`).
3. **Использование `AccessibilityService` для имитации нажатий в чужих приложениях** — высокий риск немедленной блокировки аккаунта в Google Play (разрешено только реальным инструментам доступности для людей с нарушениями).
4. **Использование `QUERY_ALL_PACKAGES` без веской причины** — заменяется точечными `<queries>` или `LauncherApps` / интентами.
5. **Обещание работы без уведомления активного микрофона** — на Android 8+ `ForegroundService` обязан показывать системное уведомление, а на Android 12+ система всегда рисует зелёный индикатор микрофона.
