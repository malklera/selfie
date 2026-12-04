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
## 8. Build & dependency hygiene

- 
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
