# EPHEMERAL TOKEN LIFECYCLE (`TOKEN_LIFECYCLE.md`)

> **Статус документа:** Phase 0.2 (Security & Recovery Hardening)  
> **Основа:** Официальная спецификация `ai.google.dev/gemini-api/docs/ephemeral-tokens` и `ai.google.dev/gemini-api/docs/live`.

---

## 1. Назначение и границы

Мастер-ключ `GEMINI_API_KEY` хранится **исключительно** в `FastAPI` backend. Android-клиент никогда не получает мастер-ключ и подключается к `BidiGenerateContentConstrained` по краткоживущему Ephemeral Token (`auth_tokens/...`).

> **Критическая оговорка Phase 0.2 (`REQUIRES PRACTICAL TEST`):** Механизм `sessionResumption` подтверждён документацией, равно как и ограничения Ephemeral Tokens (`uses`, `expire_time`, `new_session_expire_time`). Однако перенос `sessionResumption.handle` на **новый** Ephemeral Token после истечения старого или при `uses = 1` публично не гарантирован и должен быть проверен на PoC-стенде перед Phase 1 Build. До получения положительного результата архитектура обязана опираться на многоуровневый fallback!

---

## 2. Штатный жизненный цикл токена и сессии

```text
[Android Client]                   [FastAPI Backend]                  [Gemini API (v1beta)]
       |                                   |                                    |
       |-- 1. POST /v1/live/token -------->|                                    |
       |   (JWT + PlayIntegrity +          |-- 2. Verify Auth, Quota, Integrity |
       |    SkillIds + VoicePref)          |-- 3. POST /v1beta/auth_tokens ---->|
       |                                   |   (uses, expire_time=30m,          |
       |                                   |    new_session_expire_time=60s,    |
       |                                   |    live_connect_constraints)       |
       |<-- 4. { tokenName, expiresAt } ---|<-- { name: "auth_tokens/..." } ----|
       |                                   |                                    |
       |-- 5. WSS BidiGenerateContentConstrained?access_token=tokenName ------->|
       |-- 6. Setup (only unlocked fields / resumption handle) ---------------->|
       |<== 7. Bidirectional Audio / Tool Calls / sessionResumptionUpdate =====>|
       |                                   |                                    |
       |-- 8. [~9-10 min: goAway OR 25 min: token expiring] ------------------->|
       |-- 9. POST /v1/live/token -------->| (Request fresh token preemptively) |
       |<-- 10. New tokenName -------------|                                    |
       |-- 11. Open 2nd WSS with New tokenName + sessionResumption.handle ----->|
       |   (If handle accepted -> seamless swap; if rejected -> L1 Snapshot)    |
```

### 2.1 Начальный запрос и ограничения (`live_connect_constraints`)
Когда пользователь инициирует голосовую сессию, Android обращается к `FastAPI` (`POST /v1/live/token`).
На сервере `FastAPI` формирует запрос `auth_tokens.create` со строгой фиксацией:
* **`model`**: `"gemini-4-live"` (клиент не может подменить на дорогую модель).
* **`expire_time`**: `now + 30 minutes` (активное окно использования токена).
* **`new_session_expire_time`**: `now + 60 seconds` (окно только на первичный handshake; украденный после этого токен бесполезен для создания новой сессии).
* **`uses`**: `1` (или проверяемое в PoC значение `N` для ротаций внутри 30 минут — **по умолчанию `uses = 1` для минимизации риска replay**, с выдачей нового токена при каждой ротации).
* **`live_connect_constraints.config`**:
  * Запечатаны на сервере: `response_modalities: ["AUDIO"]`, `system_instruction` (формируется сервером с политикой безопасности), `tools` (белый список деклараций для разрешённых пользователю навыков), `context_window_compression: { sliding_window: {} }`, `session_resumption: {}`.
  * `lock_additional_fields`: оставляет разблокированными **только** безопасные клиентские настройки (например, `speech_config` / `session_resumption.handle` если поддерживается), не позволяя клиенту переписать `system_instruction` или добавить незарегистрированные инструменты.

---

## 3. Ограничения длинных сессий и ротация

1. **Ограничение WebSocket (~10 минут)**: сервер Google присылает `goAway` с `timeLeft` (обычно ~60 секунд до принудительного закрытия сокета).
2. **Ограничение токена (`expire_time = 30 минут`, `new_session_expire_time = 60 секунд`)**:
   * Через `60 секунд` после выпуска токена открыть *первичное* соединение по старому токену уже нельзя.
   * Поэтому при **любой** ротации соединения (из-за `goAway` или сетевого обрыва) клиент запрашивает **свежий** Ephemeral Token у `FastAPI` (если `uses == 1` или прошло > 45 секунд с выпуска).
3. **Восстановление контекста (Двухуровневое)**:
   * *Уровень 1 (API `sessionResumption`)*: клиент передаёт последний закэшированный `sessionResumptionUpdate.handle` (валиден до 2 ч на Gemini Developer API).
   * *Уровень 2 (`L1ContextSnapshot` Fallback)*: если сервер отклоняет `handle` при смене токена или по истечении 2 ч, клиент запрашивает токен с коротким `context_summary` (последние 10–15 реплик + активные факты из `L1` буфера `MemoryEngine`), который `FastAPI` безопасно зашивает в `live_connect_constraints` новой сессии.

---

## 4. Сценарии сбоев и стратегии восстановления (Failure Playbooks)

### Сценарий F1: Штатное `goAway` на ~10-й минуте диалога
* **Триггер:** Получен `ServerGoAway(timeLeft = 60s)`.
* **Стратегия:**
  1. Текущая сессия продолжает говорить/слушать без прерывания пользователя.
  2. В фоне `SessionOrchestrator` запрашивает новый Ephemeral Token у `FastAPI` (запрос занимает ~150 ms).
  3. Открывается резервный `WSS` к `BidiGenerateContentConstrained` с новым токеном и текущим `resumptionHandle`.
  4. Как только приходит пауза (`InteractionStatus.IDLE` или `turnComplete` и `AudioTrack` пуст), аудиопоток переключается на новый `WSS`, старый закрывается кодом `1000`.
  5. *Замечание*: пока в PoC-T1 не подтверждено обратное, при ошибке `handle` на новом токене переключение выполняется через `L1ContextSnapshot` с кратким уведомлением в UI («Сессия обновлена»).

### Сценарий F2: Истечение `expire_time` (30 мин) или `1008` (Invalid / Used Token)
* **Триггер:** Сокет закрывается с кодом `1008` / ошибкой авторизации, либо локальный таймер фиксирует остаток `< 120s` до `expire_time`.
* **Стратегия:**
  1. Проактивное обновление: на `25-й` минуте (за 5 мин до `expire_time`) клиент заранее запрашивает новый токен и выполняет процедуру ротации как в F1, не дожидаясь жёсткого обрыва на 30-й минуте.
  2. Реактивный случай (`1008` при внезапном реконнекте): клиент **не** повторяет подключение со старым токеном (это вызовет цикл ошибок), а сбрасывает кэшированный токен, запрашивает новый у `FastAPI` (макс. 2 попытки) и переоткрывает соединение с `resumptionHandle` / `L1ContextSnapshot`.

### Сценарий F3: Недоступность `FastAPI` при запросе токена / ротации
* **Триггер:** `FastAPI` возвращает `502/503/504` или timeout (при том, что интернет на телефоне есть).
* **Стратегия:**
  1. Если обрыв произошёл **до старта** сессии: `SessionOrchestrator` применяет jittered exponential backoff (3 попытки: `0.5s, 1.5s, 3s`), открывает Circuit Breaker на `30s`, переводит UI в `ERROR` («Сервер управления временно недоступен») с сохранением доступа к `Memory Center` (L2) и локальному `OFFLINE` режиму команд.
  2. Если `FastAPI` недоступен **во время активного** `WSS`, текущая сессия **не прерывается** до момента необходимости ротации. При подходе `goAway`/`expire_time` и сохранении недоступности `FastAPI` пользователь получает мягкое предупреждение за 30 секунд до завершения текущей сессии («Соединение завершится через 30 сек — сервер недоступен»).

### Сценарий F4: Исчерпание квоты (`429 RESOURCE_EXHAUSTED` / Project Concurrency Limit)
* **Триггер:** `FastAPI` при вызове `auth_tokens.create` получает `429`, либо Gemini закрывает `WSS` по лимиту TPM / concurrent sessions, либо пользователь превысил свой персональный лимит минут на `FastAPI`.
* **Стратегия:**
  1. `FastAPI` различает лимит пользователя (биллинг/тариф) и глобальный лимит проекта Google API.
  2. При лимите проекта `FastAPI` возвращает структурированный `503 / Retry-After` и не выдаёт новые токены (предотвращая шторм ретраев).
  3. Android переходит в `ERROR` (или `IDLE` с диалогом выбора: переключиться на экономичный текстовый режим через `generateContent` / `gemini-4-hydrogen` при наличии квоты, либо подождать `Retry-After`).

### Сценарий F5: Внезапный сетевой обрыв (`Wi-Fi -> LTE`) с потерей `WSS`
* **Триггер:** `IOException` / `EOFException` на `WSS`, `NetworkMonitor` фиксирует смену интерфейса.
* **Стратегия:**
  1. `VoiceEngine` буферизует до 2 сек речи, приостанавливает стриминг.
  2. Когда `NetworkMonitor` сигнализирует `AVAILABLE`: если с момента создания текущего токена прошло `< 45 сек` и допустимы переподключения (проверить в PoC), или через запрос нового токена к `FastAPI` с тем же `sessionResumption.handle` — восстановление сессии в пределах `3–5 сек`.
  3. При неудаче за `8 сек` — переход в `OFFLINE` (если сети нет) или `ERROR` с кнопкой быстрого перезапуска и сохранением контекста `L1`.
