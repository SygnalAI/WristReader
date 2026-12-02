# WristReader — Этап 1: минимальный прототип синхронизации. План реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Доказать на реальных Xiaomi 14T Pro + Xiaomi Watch 5, что один текстовый документ уходит с телефона на часы, сохраняется там локально, читается без телефона с прокруткой коронкой, а телефон получает постоянное подтверждение `/ack` и метрики экрана часов `/device`.

**Architecture:** Gradle-проект из трёх модулей: `:shared` (модель WristDoc, кодек, чистая логика синхронизации, отображение в DataMap), `:phone` и `:wear` (два APK с одинаковым `applicationId` и одной подписью). Обмен — Wearable Data Layer: телефон пишет `/doc/{id}` (Asset с gzip-JSON), часы пишут `/ack/{id}` и `/device`. Интерфейс намеренно минимальный; формулы, разметка, Room, удаление, темы — следующие этапы, отдельным планом после успеха этапа 1.

**Tech Stack:** Kotlin, Jetpack Compose (телефон), Compose for Wear OS (часы), `play-services-wearable`, `kotlinx-serialization-json`, `kotlinx-coroutines-play-services`, JUnit 4, Robolectric (только для DataMap-тестов).

**Spec:** `docs/superpowers/specs/2026-12-02-wristreader-design.md` (§5, §7.2, §8, §9, §14 «Этап 1»).

## Global Constraints

- `applicationId` у обоих APK: `com.sygnalai.wristreader`. Обе debug-сборки подписаны одним ключом `keystore/debug.keystore` из репозитория (пароли `android`/`android`, alias `androiddebugkey`).
- Часы: `minSdk 33`; телефон: `minSdk 26`; `compileSdk`/`targetSdk 36`.
- Манифест часов: `<meta-data android:name="com.google.android.wearable.standalone" android:value="false"/>`; capability `wristreader_wear`.
- Пакеты кода: `com.sygnalai.wristreader.shared`, `com.sygnalai.wristreader.phone`, `com.sygnalai.wristreader.wear`.
- Пути Data Layer: `/doc/{id}`, `/ack/{id}`, `/device`.
- Revision: `revision = max(currentTimeMillis(), knownRevision + 1)`; часы принимают документ, только если revision **строго больше** сохранённой и надгробия.
- WristDoc: `format = "wristdoc"`, `formatVersion = 1`, дискриминатор блоков и строчных элементов — поле `"t"`, payload — gzip(JSON UTF-8).
- Ширина колонки = `round(screenWidthPx × 380 / 480)`; размеры текста в **dp**, не sp: ступени `[13, 14.5, 16, 18, 20]` dp (XS…XL, по умолчанию M = 16 dp).
- Приложению на часах не нужно разрешение `INTERNET`.
- Строки интерфейса — в ресурсах: `values` (en), `values-ru`, `values-cs`.
- Сборка в контейнере: `ANDROID_HOME=/opt/android-sdk`, `local.properties` с `sdk.dir` не коммитится.

## Review Focus

1. **Телефон закрыт в момент приёма на часах** → при следующем открытии статус «На часах» (подтверждение читается из постоянных DataItem). Тест: `prepareSend`/`phoneStatus` с ack, полученным «до запуска» (Task 3, Task 8).
2. **Повторная доставка той же revision** (слушатель + сверка при старте) → документ один, без дублей, ack переписан. Тест: `receive_sameRevisionTwice_isIgnoredAndReAcked` (Task 6).
3. **Битый payload или более новый `formatVersion`** → часы не падают, прежняя версия документа остаётся. Тесты: `receive_corruptPayload_keepsPreviousVersion`, `decode_newerFormatVersion_throwsUnsupported` (Task 2, Task 6).
4. **Пустой или пробельный текст** → отправка недоступна. Тест: `canSend_blankText_isFalse` (Task 8).
5. **Большой документ (~1 МБ) с русским и чешским текстом** → проходит кодек без потерь и разбивается на абзацы, а не один гигантский блок. Тест: `roundTrip_largeMixedScriptText` (Task 2).

---

### Task 1: Каркас Gradle-проекта, общий ключ подписи, сборка обоих APK

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, Gradle wrapper (`gradlew`, `gradle/wrapper/*`), `.gitignore`
- Create: `keystore/debug.keystore`
- Create: `shared/build.gradle.kts`, `shared/src/main/AndroidManifest.xml`
- Create: `phone/build.gradle.kts`, `phone/src/main/AndroidManifest.xml`, `phone/src/main/kotlin/com/sygnalai/wristreader/phone/MainActivity.kt` (заглушка «WristReader»)
- Create: `wear/build.gradle.kts`, `wear/src/main/AndroidManifest.xml`, `wear/src/main/res/values/wear.xml`, `wear/src/main/kotlin/com/sygnalai/wristreader/wear/MainActivity.kt` (заглушка)

**Interfaces:**
- Produces: модули `:shared` (android-library, namespace `com.sygnalai.wristreader.shared`), `:phone`, `:wear` (application, namespace = `applicationId` + `.phone`/`.wear`, `applicationId = "com.sygnalai.wristreader"`); оба app-модуля зависят от `:shared`.

- [ ] **Step 1:** Сгенерировать ключ: `keytool -genkeypair -v -keystore keystore/debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=WristReader Debug"`.
- [ ] **Step 2:** Version catalog с проверенными в этом контейнере стабильными версиями: AGP `9.5.3`, Compose BOM `2026.11.01`, Wear Compose `1.7.2` (`compose-material3`, `compose-foundation`, `compose-navigation`), `play-services-wearable` `20.0.1`, `kotlinx-serialization-json` `1.13.0`, `kotlinx-coroutines-play-services` (последняя стабильная), Robolectric (последняя стабильная 4.x, не beta). Gradle wrapper — последняя версия, совместимая с AGP 9.5. Если пара версий несовместима, взять ближайшую совместимую и записать выбор в `gradle/libs.versions.toml` комментарием.
- [ ] **Step 3:** В `phone` и `wear` — `signingConfigs.getByName("debug")` указывает на `rootProject.file("keystore/debug.keystore")`; манифест часов — `uses-feature android.hardware.type.watch`, meta-data `standalone=false`; `wear.xml` — `<string-array name="android_wear_capabilities"><item>wristreader_wear</item></string-array>`.
- [ ] **Step 4:** Собрать: `./gradlew assembleDebug`. Ожидается: `BUILD SUCCESSFUL`, есть `phone/build/outputs/apk/debug/phone-debug.apk` и `wear/build/outputs/apk/debug/wear-debug.apk`.
- [ ] **Step 5:** Проверить совпадение пакета и подписи:
  `$ANDROID_HOME/build-tools/36.0.0/aapt2 dump packagename <apk>` → у обоих `com.sygnalai.wristreader`;
  `$ANDROID_HOME/build-tools/36.0.0/apksigner verify --print-certs <apk> | grep SHA-256` → одинаковые дайджесты.
- [ ] **Step 6:** Commit: `build: scaffold phone, wear and shared modules with shared debug signing`.

### Task 2: Модель WristDoc, кодек и компилятор простого текста (`:shared`)

**Files:**
- Create: `shared/src/main/kotlin/com/sygnalai/wristreader/shared/model/WristDoc.kt`
- Create: `shared/src/main/kotlin/com/sygnalai/wristreader/shared/model/WristDocCodec.kt`
- Create: `shared/src/main/kotlin/com/sygnalai/wristreader/shared/compile/PlainTextCompiler.kt`
- Test: `shared/src/test/kotlin/com/sygnalai/wristreader/shared/model/WristDocCodecTest.kt`, `shared/src/test/kotlin/com/sygnalai/wristreader/shared/compile/PlainTextCompilerTest.kt`

**Interfaces:**
- Produces:
  - `@Serializable data class WristDoc(format: String = "wristdoc", formatVersion: Int = 1, id: String, revision: Long, metricsVersion: Int, title: String, sentAt: String /* ISO-8601 UTC */, blocks: List<Block>, svgs: Map<String, String> = emptyMap())`
  - `@Serializable sealed interface Block` с `@SerialName("p") data class Paragraph(val inl: List<Inline>) : Block`
  - `@Serializable sealed interface Inline` с `@SerialName("txt") data class Text(val s: String, val b: Boolean = false, val i: Boolean = false) : Inline`
  - `object WristDocCodec { const val SUPPORTED_FORMAT_VERSION = 1; fun encode(doc: WristDoc): ByteArray; fun decode(bytes: ByteArray): WristDoc; fun encodeJson(doc: WristDoc): String; fun decodeJson(json: String): WristDoc }` — `Json { classDiscriminator = "t"; ignoreUnknownKeys = true; encodeDefaults = true }`; `encode` = gzip(JSON).
  - `open class WristDocFormatException(message: String, cause: Throwable? = null) : Exception`; `class UnsupportedFormatVersionException(val version: Int) : WristDocFormatException`
  - `fun compilePlainText(id: String, title: String, text: String, revision: Long, metricsVersion: Int, sentAt: java.time.Instant): WristDoc`

- [ ] **Step 1: Тесты кодека**

```kotlin
@Test fun roundTrip_preservesEverything()      // encode→decode == исходный doc
@Test fun roundTrip_largeMixedScriptText()     // ~1 МБ: "Příliš žluťoučký kůň úpěl ďábelské ódy. Съешь же ещё этих мягких французских булок. " × N, разбитый на абзацы; decode(encode(d)) == d
@Test fun encode_usesTypeDiscriminatorT()      // encodeJson содержит "\"t\":\"p\"" и "\"t\":\"txt\""
@Test fun decode_notGzip_throwsFormatException()     // assertThrows<WristDocFormatException> { decode("hello".toByteArray()) }
@Test fun decode_wrongFormatName_throwsFormatException()
@Test fun decode_newerFormatVersion_throwsUnsupported()  // formatVersion = 2 → UnsupportedFormatVersionException(version = 2)
```

- [ ] **Step 2: Тесты компилятора**

```kotlin
@Test fun splitsParagraphsOnBlankLines()       // "a\n\nb\n \n\nc" → 3 Paragraph: "a","b","c"
@Test fun keepsSingleNewlinesInsideParagraph() // "a\nb" → 1 Paragraph с Text("a\nb")
@Test fun normalizesCrlf()                     // "a\r\n\r\nb" → "a","b"
@Test fun dropsEmptyParagraphs()               // "\n\n\n" → blocks пустой
@Test fun fillsHeader()                        // id, title, revision, metricsVersion, sentAt == Instant.toString()
```

- [ ] **Step 3:** Запустить `./gradlew :shared:testDebugUnitTest` → FAIL (нет классов).
- [ ] **Step 4:** Реализовать файлы по сигнатурам выше. `decode` оборачивает любые ошибки gzip/JSON в `WristDocFormatException`; проверка `format == "wristdoc"`, затем `formatVersion <= SUPPORTED_FORMAT_VERSION`.
- [ ] **Step 5:** `./gradlew :shared:testDebugUnitTest` → PASS.
- [ ] **Step 6:** Commit: `feat(shared): WristDoc v1 model, gzip codec, plain text compiler`.

### Task 3: Ядро логики синхронизации и геометрии (`:shared`, чистый Kotlin)

**Files:**
- Create: `shared/src/main/kotlin/com/sygnalai/wristreader/shared/sync/Revision.kt`
- Create: `shared/src/main/kotlin/com/sygnalai/wristreader/shared/sync/Ack.kt`
- Create: `shared/src/main/kotlin/com/sygnalai/wristreader/shared/sync/PhoneDocStatus.kt`
- Create: `shared/src/main/kotlin/com/sygnalai/wristreader/shared/geometry/Geometry.kt`
- Test: `shared/src/test/kotlin/com/sygnalai/wristreader/shared/sync/RevisionTest.kt`, `.../sync/PhoneDocStatusTest.kt`, `.../geometry/GeometryTest.kt`

**Interfaces:**
- Produces:
  - `fun nextRevision(nowMillis: Long, knownRevision: Long?): Long`
  - `fun shouldAccept(incoming: Long, stored: Long?, tombstone: Long?): Boolean`
  - `enum class AckState(val wire: String) { RECEIVED("received"), DELETED_ON_WATCH("deleted_on_watch"); companion object { fun fromWire(s: String): AckState? } }`
  - `data class AckRecord(val docId: String, val revision: Long, val state: AckState)`
  - `fun maxKnownRevision(localKnown: Long?, docId: String, acks: List<AckRecord>): Long?` — максимум из локального и всех ack этого id
  - `enum class PhoneDocStatus { NOT_SENT, MODIFIED_SINCE_SEND, WAITING_FOR_WATCH, ON_WATCH, DELETED_ON_WATCH }`
  - `fun phoneStatus(sentRevision: Long?, modifiedSinceSend: Boolean, ack: AckRecord?): PhoneDocStatus`
  - `object Geometry { val TEXT_SIZE_STEPS_DP: List<Float> = listOf(13f, 14.5f, 16f, 18f, 20f); const val DEFAULT_STEP = 2; fun columnWidthPx(screenWidthPx: Int): Int; fun fadeBandHalfHeightPx(screenDiameterPx: Int, columnWidthPx: Int): Float }`
  - `data class DeviceMetrics(val screenWidthPx: Int, val screenHeightPx: Int, val density: Float, val isRound: Boolean, val emPx: List<Float>, val columnWidthPx: Int) { val metricsVersion: Int }` — `metricsVersion` = стабильный хеш всех полей (одни и те же значения → одно и то же число); `fun DeviceMetrics.Companion.forScreen(widthPx: Int, heightPx: Int, density: Float, isRound: Boolean): DeviceMetrics` — `emPx = TEXT_SIZE_STEPS_DP × density`, `columnWidthPx = Geometry.columnWidthPx(widthPx)`

- [ ] **Step 1: Тесты**

```kotlin
// RevisionTest
@Test fun nextRevision_noHistory_isNow()                   // nextRevision(1000, null) == 1000
@Test fun nextRevision_clockWentBack_stillIncreases()      // nextRevision(500, 1000) == 1001
@Test fun nextRevision_sameMillisecond_increases()         // nextRevision(1000, 1000) == 1001
@Test fun shouldAccept_newerThanStored_true()              // (5, 4, null) → true
@Test fun shouldAccept_equalToStored_false()               // (5, 5, null) → false
@Test fun shouldAccept_notAboveTombstone_false()           // (5, null, 5) → false; (6, null, 5) → true
@Test fun maxKnownRevision_takesMaxOfLocalAndAcks()           // local 10, acks [id=a rev 12, id=b rev 99] → 12 для "a"
@Test fun maxKnownRevision_afterReinstall_usesAcks()          // local null, acks [a:12 DELETED_ON_WATCH] → 12
// PhoneDocStatusTest
@Test fun status_neverSent_notSent()                       // (null, false, null)
@Test fun status_modified_winsOverAck()                    // (5, true, ack 5 RECEIVED) → MODIFIED_SINCE_SEND
@Test fun status_noAck_waiting()                           // (5, false, null)
@Test fun status_olderAck_waiting()                        // (5, false, ack 4 RECEIVED)
@Test fun status_matchingReceived_onWatch()                // (5, false, ack 5 RECEIVED)
@Test fun status_matchingDeleted_deletedOnWatch()          // (5, false, ack 5 DELETED_ON_WATCH)
@Test fun status_newerAckThanSent_modifiedSinceSend()      // (5, false, ack 7 RECEIVED) — телефон восстановлен из старой копии
@Test fun ackState_fromWire_unknown_isNull()
// GeometryTest
@Test fun columnWidth_xiaomiWatch5()                       // columnWidthPx(480) == 380
@Test fun fadeBand_xiaomiWatch5()                          // fadeBandHalfHeightPx(480, 380) ≈ 146.63 (±0.01)
@Test fun metrics_forScreen()                              // forScreen(480,480,2f,true): emPx == [26,29,32,36,40], columnWidthPx == 380
@Test fun metricsVersion_stableAndSensitive()              // одинаковые входы → равны; другой density → отличается
```

- [ ] **Step 2:** `./gradlew :shared:testDebugUnitTest` → FAIL.
- [ ] **Step 3:** Реализовать. `phoneStatus` проверяет по порядку: `sentRevision == null` → NOT_SENT; `modifiedSinceSend` → MODIFIED_SINCE_SEND; `ack == null || ack.revision < sent` → WAITING_FOR_WATCH; `ack.revision > sent` → MODIFIED_SINCE_SEND; иначе по `ack.state`. `fadeBandHalfHeightPx` = `sqrt(R² − (W/2)²)`, `R = d/2`; если `W ≥ d` → 0.
- [ ] **Step 4:** `./gradlew :shared:testDebugUnitTest` → PASS.
- [ ] **Step 5:** Commit: `feat(shared): monotonic revisions, ack states, phone status, screen geometry`.

### Task 4: Отображение в Data Layer (`:shared`)

**Files:**
- Create: `shared/src/main/kotlin/com/sygnalai/wristreader/shared/datalayer/Paths.kt`
- Create: `shared/src/main/kotlin/com/sygnalai/wristreader/shared/datalayer/DataMaps.kt`
- Test: `shared/src/test/kotlin/com/sygnalai/wristreader/shared/datalayer/DataMapsTest.kt` (Robolectric)

**Interfaces:**
- Consumes: `AckRecord`, `AckState`, `DeviceMetrics` (Task 3).
- Produces:
  - `object Paths { const val DOC_PREFIX = "/doc/"; const val ACK_PREFIX = "/ack/"; const val DEVICE = "/device"; const val CAPABILITY_WEAR = "wristreader_wear"; fun doc(id: String): String; fun ack(id: String): String; fun idFrom(path: String, prefix: String): String? }`
  - `object Keys { const val ID = "id"; const val REVISION = "revision"; const val TITLE = "title"; const val PAYLOAD = "payload"; const val STATE = "state" }` (+ ключи полей метрик)
  - `fun AckRecord.writeTo(map: DataMap)`; `fun DataMap.readAck(docId: String): AckRecord?`
  - `fun DeviceMetrics.writeTo(map: DataMap)`; `fun DataMap.readDeviceMetrics(): DeviceMetrics?`

- [ ] **Step 1: Тесты** (`@RunWith(RobolectricTestRunner::class)`)

```kotlin
@Test fun paths_roundTrip()                 // idFrom(doc("abc"), DOC_PREFIX) == "abc"; idFrom("/other/x", DOC_PREFIX) == null; idFrom("/doc/", DOC_PREFIX) == null
@Test fun ack_roundTrip()                   // AckRecord("a", 7, DELETED_ON_WATCH) → DataMap → то же
@Test fun ack_unknownState_isNull()         // state = "zzz" → readAck == null
@Test fun ack_missingRevision_isNull()
@Test fun deviceMetrics_roundTrip()         // forScreen(480,480,2f,true) → DataMap → равно, metricsVersion совпадает
```

- [ ] **Step 2:** `./gradlew :shared:testDebugUnitTest` → FAIL.
- [ ] **Step 3:** Реализовать (`emPx` как `FloatArray`).
- [ ] **Step 4:** `./gradlew :shared:testDebugUnitTest` → PASS.
- [ ] **Step 5:** Commit: `feat(shared): data layer paths and DataMap mapping`.

### Task 5: Локальная библиотека на часах (`:wear`)

**Files:**
- Create: `wear/src/main/kotlin/com/sygnalai/wristreader/wear/library/WatchLibrary.kt`
- Test: `wear/src/test/kotlin/com/sygnalai/wristreader/wear/library/WatchLibraryTest.kt` (обычный JUnit, `TemporaryFolder`)

**Interfaces:**
- Consumes: `WristDoc`, `WristDocCodec.encodeJson/decodeJson` (Task 2).
- Produces:
  - `data class LibraryEntry(val id: String, val title: String, val revision: Long, val lastOpenedAt: Long)`
  - `class WatchLibrary(rootDir: java.io.File) { fun save(doc: WristDoc); fun load(id: String): WristDoc?; fun list(): List<LibraryEntry>; fun storedRevision(id: String): Long?; fun markOpened(id: String, atMillis: Long) }`
  - Раскладка: `rootDir/docs/{id}.json` (распакованный WristDoc), `rootDir/index.json`. Каждая запись — во временный файл в той же папке, затем `renameTo`. Все методы `@Synchronized`.

- [ ] **Step 1: Тесты**

```kotlin
@Test fun save_thenLoad_returnsDoc()
@Test fun save_newRevision_replacesOldAndKeepsSingleEntry()   // list().size == 1, revision == новая
@Test fun list_sortedByLastOpenedDesc()                         // новые/неоткрытые: lastOpenedAt = время сохранения
@Test fun storedRevision_unknown_isNull()
@Test fun survivesReopen()                                      // новый WatchLibrary на том же rootDir видит те же документы
@Test fun leftoverTmpFile_isIgnored()                           // мусорный docs/x.json.tmp не попадает в list() и не ломает load()
@Test fun corruptDocFile_loadReturnsNull_listStillWorks()
```

- [ ] **Step 2:** `./gradlew :wear:testDebugUnitTest` → FAIL.
- [ ] **Step 3:** Реализовать.
- [ ] **Step 4:** `./gradlew :wear:testDebugUnitTest` → PASS.
- [ ] **Step 5:** Commit: `feat(wear): atomic file-backed watch library`.

### Task 6: Приём документов на часах: приёмник, сервис, сверка при старте, `/ack`, `/device`

**Files:**
- Create: `wear/src/main/kotlin/com/sygnalai/wristreader/wear/sync/DocReceiver.kt`
- Create: `wear/src/main/kotlin/com/sygnalai/wristreader/wear/sync/WatchDataLayer.kt`
- Create: `wear/src/main/kotlin/com/sygnalai/wristreader/wear/sync/WearDataListenerService.kt`
- Create: `wear/src/main/kotlin/com/sygnalai/wristreader/wear/WearApp.kt` (Application: синглтоны `WatchLibrary(filesDir)`, `DocReceiver`)
- Modify: `wear/src/main/AndroidManifest.xml` (Application, сервис)
- Test: `wear/src/test/kotlin/com/sygnalai/wristreader/wear/sync/DocReceiverTest.kt`

**Interfaces:**
- Consumes: `WatchLibrary` (Task 5), `WristDocCodec`, `shouldAccept`, `AckRecord` (Tasks 2–3), `Paths`, `Keys`, `writeTo`, `DeviceMetrics.forScreen` (Tasks 3–4).
- Produces:
  - `fun interface AckWriter { suspend fun write(ack: AckRecord) }`
  - `class DocReceiver(library: WatchLibrary, ackWriter: AckWriter) { suspend fun receive(payload: ByteArray): ReceiveResult }` — сериализовано `Mutex`
  - `sealed interface ReceiveResult { data class Accepted(val id: String, val revision: Long); data class Ignored(val id: String, val revision: Long); data class Rejected(val reason: String) }`
  - `class WatchDataLayer(context: Context) : AckWriter { suspend fun reconcile(receiver: DocReceiver); suspend fun publishDeviceMetrics(metrics: DeviceMetrics); suspend fun readPayload(item: DataItem): ByteArray? }`

- [ ] **Step 1: Тесты приёмника** (фейковый `AckWriter`, собирающий записи в список; `WatchLibrary` на `TemporaryFolder`)

```kotlin
@Test fun receive_newDoc_savesAndAcksReceived()        // Accepted; library.load != null; acks == [AckRecord(id, rev, RECEIVED)]
@Test fun receive_sameRevisionTwice_isIgnoredAndReAcked() // второй вызов → Ignored; list().size == 1; ack записан снова (2 записи, обе RECEIVED с той же rev)
@Test fun receive_olderRevision_isIgnored_keepsNewer()
@Test fun receive_corruptPayload_keepsPreviousVersion() // Rejected; load(id).revision == прежняя; новых ack нет
@Test fun receive_newerFormatVersion_isRejected()
@Test fun receive_concurrentCalls_singleEntry()          // 10 параллельных receive одного doc → list().size == 1
```

- [ ] **Step 2:** `./gradlew :wear:testDebugUnitTest` → FAIL.
- [ ] **Step 3:** Реализовать `DocReceiver`: decode (ошибка → `Rejected`, ничего не меняется) → `shouldAccept(rev, library.storedRevision(id), tombstone = null)` → если нет, `Ignored` и повторная запись ack `RECEIVED` для **сохранённой** revision, если она равна входящей → иначе `save` и ack `RECEIVED`. Надгробия появятся на этапе удаления, сейчас всегда `null`.
- [ ] **Step 4:** `./gradlew :wear:testDebugUnitTest` → PASS.
- [ ] **Step 5:** Реализовать `WatchDataLayer` и сервис (без юнит-тестов, проверка на устройстве в Task 9):
  - `write(ack)` — `PutDataMapRequest.create(Paths.ack(id))`, `ack.writeTo(dataMap)`, `.setUrgent()`, `putDataItem(...).await()`.
  - `readPayload` — `dataMap.getAsset(Keys.PAYLOAD)` → `getFdForAsset(asset).await().inputStream.readBytes()`.
  - `reconcile` — `getDataItems(Uri.Builder().scheme("wear").path(Paths.DOC_PREFIX).build(), DataClient.FILTER_PREFIX)` → для каждого `readPayload` → `receiver.receive`; буфер освобождается `release()`.
  - `publishDeviceMetrics` — `PutDataMapRequest.create(Paths.DEVICE)`.
  - `WearDataListenerService.onDataChanged` — для `TYPE_CHANGED` с путём на `/doc/` → `runBlocking { receiver.receive(payload) }`. Манифест: `intent-filter` с `com.google.android.gms.wearable.DATA_CHANGED`, `<data android:scheme="wear" android:host="*" android:pathPrefix="/doc/"/>`.
- [ ] **Step 6:** `./gradlew :wear:assembleDebug` → BUILD SUCCESSFUL.
- [ ] **Step 7:** Commit: `feat(wear): receive documents, reconcile on start, persistent acks`.

### Task 7: Интерфейс часов: библиотека и чтение с коронкой

**Files:**
- Modify: `wear/src/main/kotlin/com/sygnalai/wristreader/wear/MainActivity.kt`
- Create: `wear/src/main/kotlin/com/sygnalai/wristreader/wear/ui/LibraryScreen.kt`
- Create: `wear/src/main/kotlin/com/sygnalai/wristreader/wear/ui/ReaderScreen.kt`
- Create: `wear/src/main/kotlin/com/sygnalai/wristreader/wear/ui/LibraryViewModel.kt`
- Create: `wear/src/main/res/values/strings.xml`, `values-ru/strings.xml`, `values-cs/strings.xml`

**Interfaces:**
- Consumes: `WatchLibrary`, `WatchDataLayer.reconcile`, `publishDeviceMetrics`, `DeviceMetrics.forScreen`, `Geometry` (Tasks 3, 5, 6).
- Produces: `@Composable fun LibraryScreen(entries: List<LibraryEntry>, onOpen: (String) -> Unit)`; `@Composable fun ReaderScreen(doc: WristDoc)`.

- [ ] **Step 1:** `MainActivity.onCreate`: в `lifecycleScope` — `publishDeviceMetrics(DeviceMetrics.forScreen(widthPx, heightPx, density, resources.configuration.isScreenRound))` (размеры из `WindowManager.currentWindowMetrics.bounds`), затем `reconcile(receiver)`, затем обновить список. Список также обновляется в `onResume` (сервис мог принять документ в фоне).
- [ ] **Step 2:** Навигация `SwipeDismissableNavHost`: `library` → `reader/{id}`; назад — системный свайп.
- [ ] **Step 3:** `LibraryScreen` — Wear-список кнопок с названиями; пустое состояние — строка `empty_library` (en «Send a document from your phone», ru «Отправьте документ с телефона», cs «Pošlete dokument z telefonu»). При открытии — `markOpened`.
- [ ] **Step 4:** `ReaderScreen` — `LazyColumn` (без масштабирования у краёв), по элементу на `Paragraph`; горизонтальные поля = `(screenWidthPx − Geometry.columnWidthPx(screenWidthPx)) / 2` в dp; вертикальные поля = половина высоты экрана минус строка, чтобы первую и последнюю строку можно было довести до центра; размер шрифта `TEXT_SIZE_STEPS_DP[DEFAULT_STEP].dp` переведён через `with(LocalDensity.current) { …dp.toSp() }`; коронка — `Modifier.rotaryScrollable(RotaryScrollableDefaults.behavior(listState), focusRequester)` + `focusRequester.requestFocus()` в `LaunchedEffect`.
- [ ] **Step 5:** `./gradlew :wear:assembleDebug` → BUILD SUCCESSFUL; `./gradlew :wear:lintDebug` без ошибок уровня error.
- [ ] **Step 6:** Commit: `feat(wear): library and reader screens with crown scrolling`.

### Task 8: Телефон: хранение, отправка, статус, метрики часов

**Files:**
- Create: `phone/src/main/kotlin/com/sygnalai/wristreader/phone/data/PhoneDocStore.kt`
- Create: `phone/src/main/kotlin/com/sygnalai/wristreader/phone/sync/SendPreparation.kt`
- Create: `phone/src/main/kotlin/com/sygnalai/wristreader/phone/sync/PhoneDataLayer.kt`
- Create: `phone/src/main/kotlin/com/sygnalai/wristreader/phone/ui/PrototypeScreen.kt`, `.../ui/PrototypeViewModel.kt`
- Modify: `phone/src/main/kotlin/com/sygnalai/wristreader/phone/MainActivity.kt`
- Create: `phone/src/main/res/values/strings.xml`, `values-ru/strings.xml`, `values-cs/strings.xml`
- Test: `phone/src/test/kotlin/com/sygnalai/wristreader/phone/data/PhoneDocStoreTest.kt`, `.../sync/SendPreparationTest.kt`

**Interfaces:**
- Consumes: `compilePlainText`, `WristDocCodec` (Task 2); `nextRevision`, `maxKnownRevision`, `phoneStatus`, `AckRecord`, `DeviceMetrics` (Task 3); `Paths`, `Keys`, `readAck`, `readDeviceMetrics` (Task 4).
- Produces:
  - `@Serializable data class PrototypeDoc(val id: String, val title: String, val text: String, val sentRevision: Long? = null, val knownRevision: Long? = null, val sentContentHash: Int? = null) { val modifiedSinceSend: Boolean }` — хеш от `title + "\u0000" + text`
  - `class PhoneDocStore(file: java.io.File) { fun load(): PrototypeDoc; fun save(doc: PrototypeDoc) }` — при отсутствии файла создаёт документ с новым UUID и пустыми полями; запись атомарная.
  - `fun canSend(doc: PrototypeDoc, acksLoaded: Boolean): Boolean` — `acksLoaded && text.isNotBlank()`
  - `data class PreparedSend(val updatedDoc: PrototypeDoc, val wristDoc: WristDoc, val payload: ByteArray)`
  - `fun prepareSend(doc: PrototypeDoc, acks: List<AckRecord>, nowMillis: Long, metricsVersion: Int, sentAt: Instant): PreparedSend`
  - `enum class WatchConnection { CONNECTED_WITH_APP, CONNECTED_WITHOUT_APP, NOT_CONNECTED }`
  - `class PhoneDataLayer(context: Context) { suspend fun loadAcks(): List<AckRecord>; suspend fun loadDeviceMetrics(): DeviceMetrics?; suspend fun send(prepared: PreparedSend); suspend fun watchConnection(): WatchConnection; fun observe(onAck: (AckRecord) -> Unit, onDevice: (DeviceMetrics) -> Unit): AutoCloseable }`

- [ ] **Step 1: Тесты**

```kotlin
// PhoneDocStoreTest
@Test fun load_noFile_createsDocWithUuid()             // id парсится как UUID; повторный load() даёт тот же id
@Test fun save_thenLoad_roundTrip()                    // включая "Příliš žluťoučký" и "ёжик"
@Test fun modifiedSinceSend_detectsTextAndTitleChange()
// SendPreparationTest
@Test fun canSend_blankText_isFalse()                  // "   \n" → false
@Test fun canSend_beforeAcksLoaded_isFalse()
@Test fun prepareSend_firstSend_revisionIsNow()        // revision == nowMillis; updatedDoc.sentRevision == knownRevision == nowMillis
@Test fun prepareSend_afterReinstall_exceedsWatchAck() // doc без истории, acks [id: 5_000 DELETED_ON_WATCH], now = 1_000 → revision == 5_001
@Test fun prepareSend_clockBehindLastSend_increases()  // sentRevision 9_000, now 1_000 → 9_001
@Test fun prepareSend_payloadDecodesToSameDoc()        // WristDocCodec.decode(payload) == wristDoc; metricsVersion передан
@Test fun prepareSend_clearsModifiedFlag()             // updatedDoc.modifiedSinceSend == false
@Test fun status_ackReadAtStartup_showsOnWatch()       // phoneStatus(updatedDoc.sentRevision, false, ack(rev = sentRevision, RECEIVED)) == ON_WATCH
```

- [ ] **Step 2:** `./gradlew :phone:testDebugUnitTest` → FAIL.
- [ ] **Step 3:** Реализовать `PhoneDocStore`, `PrototypeDoc`, `canSend`, `prepareSend` (`known = maxKnownRevision(наибольшее из ненулевых doc.sentRevision и doc.knownRevision, doc.id, acks)`; `revision = nextRevision(nowMillis, known)`).
- [ ] **Step 4:** `./gradlew :phone:testDebugUnitTest` → PASS.
- [ ] **Step 5:** Реализовать `PhoneDataLayer`:
  - `loadAcks` — `getDataItems(wear:/ack/ , FILTER_PREFIX)` → `readAck`; `loadDeviceMetrics` — аналогично по `/device`.
  - `send` — `PutDataMapRequest.create(Paths.doc(id))`: `ID`, `REVISION`, `TITLE`, `PAYLOAD = Asset.createFromBytes(payload)`; `.setUrgent()`.
  - `watchConnection` — `NodeClient.connectedNodes` пуст → `NOT_CONNECTED`; иначе `CapabilityClient.getCapability(CAPABILITY_WEAR, FILTER_REACHABLE)` содержит подключённый узел → `CONNECTED_WITH_APP`, иначе `CONNECTED_WITHOUT_APP`.
  - `observe` — `DataClient.addListener` на `/ack/` и `/device`; `close()` снимает слушатель.
- [ ] **Step 6:** `PrototypeViewModel` + `PrototypeScreen`: поля «Название» и «Текст» (автосохранение через 500 мс после правки и в `onStop`); кнопка «Отправить на часы» (`enabled = canSend`); строка статуса по `phoneStatus` (ru: «Не отправлен», «Изменён после отправки», «Ждёт часов», «На часах», «Удалён на часах»; en/cs — переводы); строка подключения; блок «Метрики часов»: `screenWidthPx×screenHeightPx`, `density`, `isRound`, `columnWidthPx`, `emPx`, `metricsVersion` или «нет данных». Порядок при старте: `loadAcks()` → обновить `knownRevision` в store → `acksLoaded = true` → `loadDeviceMetrics()`; `observe` между `onStart`/`onStop`. При отправке `metricsVersion` берётся из полученных метрик, иначе `0`.
- [ ] **Step 7:** `./gradlew assembleDebug` и `./gradlew :phone:lintDebug` → без ошибок.
- [ ] **Step 8:** Commit: `feat(phone): prototype editor, send to watch, ack status, watch metrics`.

### Task 9: Проверка на реальных устройствах (выполняет пользователь)

**Files:**
- Create: `docs/stage1-device-checklist.md`
- Modify (по результатам): `docs/superpowers/specs/2026-12-02-wristreader-design.md` §2 / §7.2 — реальные метрики часов

- [ ] **Step 1:** Написать `docs/stage1-device-checklist.md`: включение режима разработчика и отладки на телефоне и часах; установка `adb install phone/build/outputs/apk/debug/phone-debug.apk`; для часов — беспроводная отладка (`adb pair <ip:port>`, `adb connect <ip:port>`, `adb -s <watch> install wear/build/outputs/apk/debug/wear-debug.apk`); где взять APK (артефакты из ветки или собрать локально `./gradlew assembleDebug`).
- [ ] **Step 2:** Внести в чеклист сценарии §14 «Этап 1» с ожидаемым результатом каждого:
  1. Текст с русскими и чешскими буквами отправлен → документ появился на часах, буквы верные.
  2. Режим полёта на часах (и телефон выключен) → документ открывается и читается.
  3. Приложение на телефоне закрыто (смахнуто из недавних) во время приёма → при открытии статус «На часах».
  4. Bluetooth на часах выключен → «Отправить» → статус «Ждёт часов» → Bluetooth включён → документ пришёл, статус «На часах».
  5. Блок «Метрики часов» на телефоне заполнен; записать значения в чеклист.
  6. Коронка плавно листает документ из 30+ абзацев; первую и последнюю строку можно довести до центра.
  7. Повторная отправка изменённого текста → на часах новая версия, в библиотеке одна запись.
  8. Перезагрузить и телефон, и часы → документ на месте, статус «На часах»; новая отправка после перезагрузки доходит и подтверждается.
  9. Отправить один и тот же документ 3 раза подряд (с правками и без) → на часах одна запись, последняя версия, текст не потерян.
  10. Скриншот часов (`adb -s <watch> exec-out screencap -p > watch.png`) приложить к результатам.
- [ ] **Step 3:** Commit чеклиста: `docs: stage 1 device checklist`.
- [ ] **Step 4:** Передать пользователю APK и чеклист, дождаться результатов. **Этап 2 не начинается, пока все сценарии не пройдены.** Если Data Layer не работает на паре Xiaomi — остановиться и вернуться к пользователю (спец §9, §14).
- [ ] **Step 5:** Записать реальные метрики в дизайн-документ, commit: `docs: record Xiaomi Watch 5 metrics from stage 1`.
