# Sovereign File Manager — Handbooks

Masterbook cheat sheets placed from the Google Drive "coding cheat sheets" folder (Codex Brain). Each section names the set, its Drive source, the placed file, fit notes for this repo, and corrections that override the book. Books are reference, not directives — repo decisions (D1–D6) and the Phase 0 blueprint win over book wording.

## Kotlin & Android — 10-pack masterbook

- **Drive source:** "Kotlin & Android" — https://drive.google.com/drive/folders/1M09owKE8mscHpnDLz_1dbVnfJ8BDLX70
- **Placed file:** `docs/handbooks/kotlin_android_complete_10_pack_masterbook.pdf` — "00 - Kotlin & Android Complete 10-Pack Masterbook (All 10 Packs Combined).pdf", 25 pages, md5 `e90214524dafb4fe43ebe58d840b0f96`, Drive modified 2026-12-05
- **Fit:** Core language + coroutines/Flow (P1), Room/Hilt/WorkManager/Lifecycle (P2), Gradle/flavors/NDK/16 KB/ADB (P3), lifecycle/process death/navigation (P5), Foreground Services (P6), Scoped Storage/MediaStore/SAF/DataStore (P7 — the SAF deep book: SAF pickers, `takePersistableUriPermission`, MediaStore, zero-permission patterns), performance/StrictMode/baseline profiles (P8), testing/Turbine/migrations/Compose QA (P9). The single most load-bearing set for this repo (WO-001/002). Placed as the 10-pack, not the 4-pack — P7 (SAF) only exists in the box-set expansion.
- **Corrections / overrides:** The book's DataStore+Tink guidance is for app-private data; this repo's SAF grants live in the app's own grant store — no conflict, do not conflate them.
