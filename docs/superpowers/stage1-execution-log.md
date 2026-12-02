# SDD ledger — plan: docs/superpowers/plans/2026-12-02-wristreader-stage1-prototype.md
Spec: docs/superpowers/specs/2026-12-02-wristreader-design.md
Plan amendment: user success criteria added to Task 9 (restart both devices; no duplicates on repeated sends).

## Pre-flight
- T2→T5: WristDocCodec.encodeJson/decodeJson used by WatchLibrary — consistent.
- T3→T4: AckRecord/AckState/DeviceMetrics consumed by DataMaps — consistent.
- T3→T8: maxKnownRevision(localKnown, docId, acks) — consistent after rename.
- T5→T6: WatchLibrary.storedRevision/save — consistent.
- T6→T7: WatchDataLayer.reconcile(receiver)/publishDeviceMetrics — consistent.
- T4→T6/T8: Paths/Keys/readAck/readDeviceMetrics/writeTo — consistent.
Task 1: Ruling: compileSdk 36 → 37.2 (targetSdk stays 36) — Compose BOM 2026.11.01 AARs require compileSdk ≥ 37.1; spec only pins target — cost if wrong: none at runtime, compileSdk does not change device behavior.
Task 1: Ruling: Kotlin 2.4.21, Gradle 9.9.3 with AGP 9.5.3 (built-in Kotlin, no kotlin-android plugin) — built successfully — cost if wrong: version bump later.
Task 1: complete (commits 4e59fd3..b554148, tests: ./gradlew assembleDebug --console=plain -q → Picked up _JAVA_OPTIONS: -XX:+UnlockDiagnosticVMOptions -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock)
Task 2: Ruling: Robolectric removed from the build — Maven Central returns persistent 429 for its native runtime jar; only Task 4 DataMap tests planned to use it, they will run as plain JVM tests if DataMap works without Android runtime — cost if wrong: Task 4 needs another approach (fakes) for DataMap mapping tests.
Task 2: complete (commits b554148..54f3006, tests: .superpowers/sdd/2026-12-02-wristreader-stage1-prototype/run-tests.sh :shared:testDebugUnitTest → BUILD OK)
Task 3: Ruling: DeviceMetrics placed in package shared.geometry (plan named the file Geometry.kt only) — keeps metric math together — cost if wrong: an import path.
Task 3: complete (commits 54f3006..4f704c6, tests: .superpowers/sdd/2026-12-02-wristreader-stage1-prototype/run-tests.sh :shared:testDebugUnitTest → BUILD OK)
Task 4: Ruling: DataMap tests run as plain JVM tests (no Robolectric) — DataMap works without Android runtime, all 6 pass; also /device carries metricsVersion key for the phone's convenience — cost if wrong: none.
Task 4: complete (commits 4f704c6..d5edc48, tests: .superpowers/sdd/2026-12-02-wristreader-stage1-prototype/run-tests.sh :shared:testDebugUnitTest → BUILD OK)
Task 5: Ruling: WatchLibrary takes an optional clock parameter (default System::currentTimeMillis) — needed to test ordering deterministically — cost if wrong: none.
Task 5: Ruling: missing/corrupt index.json is rebuilt from docs/*.json instead of starting empty — spec anti-goal "no data loss" — cost if wrong: rebuilt entries get lastOpenedAt from file mtime.
Task 5: complete (commits d5edc48..a9d279f, tests: .superpowers/sdd/2026-12-02-wristreader-stage1-prototype/run-tests.sh :wear:testDebugUnitTest → BUILD OK)
Task 6: Ruling: WearApp exposes libraryVersion StateFlow bumped by the listener service — the UI must refresh when a doc arrives while the app is open (plan only said onResume) — cost if wrong: none.
Task 6: Ruling: older revision (< stored) is ignored without re-ack; equal revision re-acks — matches plan wording — cost if wrong: phone may show "Waiting" for a stale send, which is correct since the watch holds a newer one.
Task 6: complete (commits a9d279f..b5aa7c0, tests: .superpowers/sdd/2026-12-02-wristreader-stage1-prototype/run-tests.sh :wear:testDebugUnitTest :wear:assembleDebug → BUILD OK)
Task 7: Ruling: watch UI has no automated tests (no emulator/KVM, Robolectric unavailable) — plan specified build + lint; behavior verified on device in Task 9 — cost if wrong: UI bugs surface only on device. Lint: 0 errors, 2 warnings (icon, taskAffinity) left for later stages.
Task 7: complete (commits b5aa7c0..14fb9d6, tests: .superpowers/sdd/2026-12-02-wristreader-stage1-prototype/run-tests.sh :wear:testDebugUnitTest :wear:assembleDebug → BUILD OK)
Task 8: Ruling: PrototypeDoc gains contentHash(); unreadable store file is copied to <name>.corrupt before a fresh doc is created — spec anti-goal "no text loss" — cost if wrong: a stray backup file.
Task 8: Ruling: PreparedSend is a plain class, not a data class (holds ByteArray) — avoids misleading equals — cost if wrong: none.
Task 8: Ruling: send bookkeeping (sentRevision, sentContentHash) is saved only after putDataItem succeeds; text typed during sending is kept — cost if wrong: a failed put leaves status unchanged, user retries.
Task 8: Ruling: acks are re-read on every onStart, not only at launch — catches acks written while the app was in background — cost if wrong: one extra local Data Layer query.
Task 8: complete (commits 14fb9d6..43bda37, tests: .superpowers/sdd/2026-12-02-wristreader-stage1-prototype/run-tests.sh testDebugUnitTest assembleDebug → BUILD OK)
Task 9: steps 1-3 done (checklist committed 19da655); steps 4-5 wait for the user's device run — stage 2 blocked until all scenarios pass.
Final review: fresh reviewer (opus) — verdict "With fixes": 0 critical, 4 important, 10 minor.
Final: Ruling: re-graded minor #1 (Data Layer failure invisible on phone) to Important — stage 1 exists to diagnose Data Layer on HyperOS; an eternal "Reading watch state…" hides the cause — cost if wrong: small UI change.
Final: Ruling: re-graded minor #3 (empty/missing doc file after power loss → Ignored forever) to Important — permanent unreadable document is data loss for the user; fixed by treating a missing/empty doc file as absent — cost if wrong: one extra re-download.
Final: Ruling: declined "no DocumentTransport interface" — not in stage 1 plan, stage 2 — cost: none now.
Final: Ruling: declined "newer formatVersion not labeled in library" — only v1 exists in stage 1 — cost: none now.
Final: Ruling: declined TYPE_DELETED/tombstones — deletion is stage 2; TYPE_DELETED is now logged (reviewer recommendation) to inform stage 2 — cost: none.
Final: Ruling: declined "equal revision re-acked" — plan specifies it, self-healing — cost: none.
Final: Ruling: declined phone editor performance with 1 MB paste — editor is a stage 1 placeholder; noted for stage 2 — cost: lag on huge paste during device test.
Final: Ruling: declined multiple paired watches, 32-bit content hash, payload id vs path id — single target watch, negligible risk — cost: none for prototype.
Final: Ruling: declined reader polish and lint warnings — stage 2 — cost: none.
Final: fixed I1 listener exceptions crash app/skip batch — receiveAll_failingItem_doesNotStopOthers RED→GREEN, suite 80/80; service + reconcile use receiveAll, notifyLibraryChanged in finally.
Final: fixed I2 reconcile on main thread + full decode each launch — receiveItem_knownRevision_skipsPayloadDownloadAndReAcks, receiveItem_newerRevision_loadsPayload RED→GREEN, suite 80/80; reconcile runs on Dispatchers.IO.
Final: fixed I3 stale snapshot / bookkeeping persisted after put — withSendBookkeeping_keepsCurrentTextTakesBookkeeping RED→GREEN, suite 80/80; merged doc saved before put, reverted on failure.
Final: fixed I4 giant single paragraph not virtualized — ReaderChunksTest (3 tests) RED→GREEN, suite 80/80; reader splits long paragraphs into ≤2000-char items.
Final: fixed (re-graded) Data Layer failure invisible on phone — DataLayerErrorTest (2 tests) RED→GREEN, suite 80/80; watchError shown on screen.
Final: fixed (re-graded) missing/empty doc file ignored forever — receiveItem_missingDocFile_redownloads RED→GREEN (mutation-checked), suite 80/80.
Final: checklist gained scenarios 9b (large text without blank lines), 9c (reinstall phone app + watch log), reopen note in 3 — reviewer recommendations.
Final: minor (deferred): startup ack snapshot can overwrite a fresher observer ack until next onStart.
Final: minor (deferred): no fsync before rename (mitigated by missing/empty-file repair).
Final: minor (deferred): redundant focusRequester/focusable in ReaderScreen.
Final: minor (deferred): library list briefly shows empty state on start; markOpened does not reorder until onResume.
Final: minor (deferred): open document not refreshed when a new revision arrives.
Final: minor (deferred): DocReceiver concurrency test is single-threaded.
Final: minor (deferred): libraryVersion += 1 not atomic.
Final: minor (deferred): metrics line uses locale decimal comma in ru/cs.
Final: minor (deferred): .corrupt backup overwritten on second corruption; recovery creates a new UUID.
