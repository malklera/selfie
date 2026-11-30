# Selfie Mirror — Performance, Resource & Security Review

**Date:** 2026-11-20
**Scope:** whole app (`app/src/main`), with priority on the unattended loop:

> **cover → countdown → capture → save → back to cover**

Everything inside `config` (printing, templates, queue, printer status) is treated as secondary
but still reviewed where it can freeze, crash, or exhaust memory on the tablet while the
capture loop is running. **Image quality is treated as a hard requirement, not a trade-off
against speed.**

This document is analysis only. No application code was changed.

---
## 5. Resource utilization & lifecycle

| Resource | Observation | Recommendation |
|---|---|---|
| Coil | Default caches; no explicit sizing/limit | Set an explicit `ImageLoader` with a memory cache sized to the device and `diskCache(null)` (or small) — only 2–3 local images are ever shown |
| `getNativeSizes` | Runs on Main during composition (`MainActivity.kt:147`, `ConfigurationScreen.kt:107`) | Move to `Dispatchers.IO` behind a cached repository; it calls the camera service binder |
| Recomposition | `SelfieApp` always collects `activeTemplateFlow` (`MainActivity.kt:145`) even on the cover | Collect only inside config screens |
| Camera executor | Created and shut down with the screen | Use one app-scoped single-thread executor |
| Build | `org.gradle.jvmargs=-Xmx2048m` with AGP 9 + KSP | `-Xmx4g`, enable `org.gradle.parallel=true` |

### Kiosk hardening (relevant to both "resource" and "security")

- Call `startLockTask()` behind a PIN/device-owner check, and add
  `android:lockTaskMode="if_whitelisted"` to the activity; otherwise Home/Recents/back can
  leave the app.
- Register a crash handler that logs to `ErrorLogger` and restarts the activity after a
  short delay; a kiosk should recover without an operator.
- Add an optional `BOOT_COMPLETED` receiver if the tablet must come back after a power cut.
- Keep `FLAG_KEEP_SCREEN_ON` only while resumed (it is per-window, so this is automatic).
- The window currently cannot be rotated before config loads; consider a fixed default
  orientation matching the mount.

---

## 6. Security & privacy

2. **`allowBackup="true"`** (`AndroidManifest.xml:53`) with empty
   `backup_rules.xml`/`data_extraction_rules.xml` lets the system back up DataStore
   (folder path, print counters, config) and the Room DB (print queue, photo URIs, error
   logs with paths) to the user's cloud backup — **the app's lack of `INTERNET` does not
   prevent this**, the backup agent does it. For a kiosk, set `allowBackup="false"` (and
   `dataExtractionRules`/`fullBackupContent` accordingly), or exclude both stores.
3. **Release signing silently degrades to debug.** `app/build.gradle.kts:66-71`: if the
   keystore is missing, the release variant is signed with the **debug** key. Also the
   default keystore path is an absolute developer path (`:47`). Distribute such an APK and
   any future update from a real key becomes impossible. Make `assembleRelease` fail when
   `RELEASE_STORE_*` is absent, and read only from environment/CI (no fallback path).
4. **Unnecessary storage permissions.** `READ_EXTERNAL_STORAGE` (`maxSdkVersion=32`) is not
   needed: the app uses SAF (`OpenDocument`/`OpenDocumentTree`) and persisted grants.
   `WRITE_EXTERNAL_STORAGE` is only needed for the legacy raw-path destination. Removing
   them shrinks the permission surface and Play review questions.
5. **Information disclosure in the UI.** Toasts/logs print real filesystem paths
   (`"Sin permiso de escritura en $path"`, `CaptureScreen.kt:982-987`) on a screen the
   public can see. Keep path detail in the log; show a generic message on the kiosk UI.
   `Log.d` calls also include folder paths in release builds — gate them with
   `BuildConfig.DEBUG`.
6. **`file://` intents.** `openFolder` builds `file://` `ACTION_VIEW` intents
   (`ConfigurationScreen.kt:1270-1282`). On API 24+ these throw `FileUriExposedException`;
   they are caught and the loop moves on, but the behavior is undefined and the URI
   handling is dead weight. Remove them, or expose a `FileProvider` path if a file manager
   really must be opened.
7. **Reflection on hidden APIs.** `PrinterInfoHelper.getPrintServices` and
   `Settings.Secure.getString("enabled_print_services")` (`:288-345`) use hidden APIs /
   restricted settings. They are wrapped in `try/catch`, so the failure mode is "no
   printer list", not a crash — but this can break with any OS update and should not be
   on the critical path. Keep it inside the printer config screen only (it is).
8. **Debuggable/dev options.** For deployment: verify the shipping APK is not debuggable
   (`assembleRelease` is), disable developer options and USB debugging on the tablet, and
   lock the launcher via device-owner provisioning if the venue is untrusted.
9. **No encryption at rest for the queue.** For a photo booth, customer photos in a shared
   `Pictures` folder are readable by any app with storage access. That may be acceptable
   (customers want to share them), but it should be a conscious decision. If not, write to
   app-private storage and export on demand.
10. **Error history integrity.** `error_logs` stores `lastAction` (Spanish UI strings) and
    `screen` routes; no PII beyond paths. Consider a "clear logs" action and a retention
    limit (also in §5).
---

## 8. Build & dependency hygiene

- `androidx.room:2.7.0-alpha01` (`gradle/libs.versions.toml`) is an alpha in a kiosk app.
  Move to a stable Room release; schema/migration bugs here lose the print queue.
- `fallbackToDestructiveMigration(dropAllTables = true)` (`AppDatabase.kt:50`) wipes the
  queue on any schema mismatch. Acceptable for a queue, but pair it with a log entry so
  operators know why the queue emptied. Real migrations are cheap for four tables.
- `exportSchema = false` (`AppDatabase.kt:23`) leaves no schema history. Enable schema
  export + Room migration tests, especially once the indices below are added.
- Add `@Index`es (see §4.11) — this requires a version bump and a migration.
- `material-icons-extended` is pinned at 1.7.8 outside the BOM; it is a very large
  dependency for a handful of icons. Shrinking handles it in release, but debug builds and
  build time pay for it. Consider vendoring the 5–8 icons used.
- Release minify is on, but there are **no keep rules** (`proguard-rules.pro` is empty,
  `rules.keep` is a template). R8 + Room/Compose consumer rules cover the app today; add a
  smoke test of the release APK (capture + print) to the release checklist.
- No baseline profile / profile installer. Startup is once per shift, so low priority, but
  a macrobenchmark of the priority loop is worthwhile before/after the fixes.
- `compileSdk/targetSdk 37`, `minSdk 23`, Java 11: fine; remember `MediaStore`/`ImageDecoder`
  branches need API guards for 23–28.
- Tests exist for geometry, templates, queue planning, resolution filtering — good.
  The orientation/mirror matrix in `loadProcessAndDecorateImageProxy` is **not** covered;
  extract the matrix computation into a pure function and unit-test all 8 EXIF
  orientations × mirroring.
