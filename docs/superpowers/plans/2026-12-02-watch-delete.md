# Удаление на часах: план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Удалять документ из библиотеки часов долгим нажатием с подтверждением, без его возврата старой версией.

**Architecture:** Надгробия хранятся в `WatchLibrary` (`tombstones.json`). `DocReceiver` учитывает их в правиле приёма и пишет `/ack` `deleted_on_watch`. UI добавляет долгое нажатие и экран подтверждения в `SwipeDismissableNavHost`.

**Tech Stack:** Kotlin, Wear Compose Material 3 1.7.2, kotlinx.serialization, JUnit 4 + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-02-watch-delete-design.md` (основа: спецификация WristReader §9, §10.2)

## Global Constraints

- Текст подтверждения (§10.2): ru «Удалить „{title}“ с часов? На телефоне документ останется.»
- Правило приёма (§9): revision строго больше и сохранённой, и revision надгробия.
- Все записи на диск атомарные (временный файл + rename), как в `WatchLibrary`.
- Сборка: JDK 17 (Unity OpenJDK), `local.properties` с `sdk.dir`.

## Review Focus

- Удаление, потом перезапуск приложения: надгробие читается с диска и сверка не возвращает документ → `WatchLibrary` тест `tombstone_survivesReload`.
- Удаление, потом повторная доставка той же revision (сверка на старте) → Ignored и повторный `deleted_on_watch` → тест `receive_afterDelete_sameRevision_ignoredAndAcksDeleted`.
- Новая отправка после удаления → Accepted, надгробие снято → тест `receive_afterDelete_newerRevision_acceptedAndTombstoneCleared`.
- Удаление неизвестного id (двойное нажатие, гонка с приёмом) → `null`, без `/ack` → тест `delete_unknownId_returnsNull_noAck`.
- Повреждённый `tombstones.json` → считается пустым, библиотека работает → тест `corruptTombstones_treatedAsEmpty`.

---

### Task 1: Надгробия и удаление в `WatchLibrary`

**Files:** Modify `wear/src/main/kotlin/com/sygnalai/wristreader/wear/library/WatchLibrary.kt`; Test `wear/src/test/kotlin/com/sygnalai/wristreader/wear/library/WatchLibraryTest.kt`

**Interfaces — Produces:** `fun delete(id: String): Long?` (revision удалённого или `null`); `fun tombstoneRevision(id: String): Long?`; `save()` снимает надгробие.

- [ ] Тесты: `delete_removesFileAndEntry_writesTombstone`, `delete_unknownId_returnsNull`, `tombstone_survivesReload`, `save_clearsTombstone`, `corruptTombstones_treatedAsEmpty`.
- [ ] Прогнать → FAIL (нет `delete`).
- [ ] Реализовать: `tombstones.json` = `Map<String, Long>`, атомарная запись.
- [ ] Прогнать `:wear:testDebugUnitTest` → PASS. Commit.

### Task 2: Приём с надгробиями и удаление в `DocReceiver`

**Files:** Modify `wear/src/main/kotlin/com/sygnalai/wristreader/wear/sync/DocReceiver.kt`; Test `.../sync/DocReceiverTest.kt`

**Interfaces — Consumes:** Task 1. **Produces:** `suspend fun delete(id: String): Boolean` (под мьютексом; `true` и `/ack` `{revision, DELETED_ON_WATCH}`, если документ был).

- [ ] Тесты: `delete_existing_removesAndAcksDeleted`, `delete_unknownId_returnsFalse_noAck`, `receive_afterDelete_sameRevision_ignoredAndAcksDeleted`, `receive_afterDelete_newerRevision_acceptedAndTombstoneCleared`, `receiveItem_afterDelete_sameRevision_skipsDownload`.
- [ ] Прогнать → FAIL.
- [ ] Реализовать: `shouldAccept(..., tombstone = library.tombstoneRevision(id))` в обоих путях; если отказ и `tombstone >= incoming` — `/ack` `DELETED_ON_WATCH` с revision надгробия.
- [ ] PASS. Commit.

### Task 3: UI удаления

**Files:** Modify `LibraryScreen.kt`, `LibraryViewModel.kt`, `MainActivity.kt`; Create `wear/.../ui/DeleteConfirmScreen.kt`; strings en/ru/cs.

- [ ] `LibraryScreen(entries, onOpen, onLongPress: (String) -> Unit)` — `Button(onLongClick = …)`.
- [ ] Маршрут `delete/{id}`: заголовок документа, текст подтверждения, кнопки «Удалить» / «Отмена»; «Удалить» → `viewModel.delete(id)` → `popBackStack()`.
- [ ] `LibraryViewModel.delete(id)` → `app.receiver.delete(id)` на IO, затем `notifyLibraryChanged()`.
- [ ] `./gradlew :wear:assembleRelease :wear:lintRelease` без error. Commit.

### Task 4: Проверка на устройстве

- [ ] Установить release на часы; удалить «Прокрутка · 40 абзацев»; на телефоне статус «Удалён на часах»; перезапустить приложение часов — документ не вернулся; отправить с правкой — вернулся, статус «На часах».
- [ ] Добавить сценарий в `docs/stage1-device-checklist.md`. Commit.
