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

