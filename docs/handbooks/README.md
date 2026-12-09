# Sovereign File Manager — Handbooks

Masterbook cheat sheets placed from the Google Drive "coding cheat sheets" folder (Codex Brain). Each section names the set, its Drive source, the placed file, fit notes for this repo, and corrections that override the book. Books are reference, not directives — repo decisions (D1–D6) and the Phase 0 blueprint win over book wording.

## Kotlin & Android — 10-pack masterbook

- **Drive source:** "Kotlin & Android" — https://drive.google.com/drive/folders/1M09owKE8mscHpnDLz_1dbVnfJ8BDLX70
- **Placed file:** `docs/handbooks/kotlin_android_complete_10_pack_masterbook.pdf` — "00 - Kotlin & Android Complete 10-Pack Masterbook (All 10 Packs Combined).pdf", 25 pages, md5 `e90214524dafb4fe43ebe58d840b0f96`, Drive modified 2026-12-05
- **Fit:** Core language + coroutines/Flow (P1), Room/Hilt/WorkManager/Lifecycle (P2), Gradle/flavors/NDK/16 KB/ADB (P3), lifecycle/process death/navigation (P5), Foreground Services (P6), Scoped Storage/MediaStore/SAF/DataStore (P7 — the SAF deep book: SAF pickers, `takePersistableUriPermission`, MediaStore, zero-permission patterns), performance/StrictMode/baseline profiles (P8), testing/Turbine/migrations/Compose QA (P9). The single most load-bearing set for this repo (WO-001/002). Placed as the 10-pack, not the 4-pack — P7 (SAF) only exists in the box-set expansion.
- **Corrections / overrides:** The book's DataStore+Tink guidance is for app-private data; this repo's SAF grants live in the app's own grant store — no conflict, do not conflate them.

## Jetpack Compose — 10-pack masterbook

- **Drive source:** "Jetpack Compose" — https://drive.google.com/drive/folders/1c4EQKG0Huma5ohptBzp-ur1A0UqQhoHQ
- **Placed file:** `docs/handbooks/jetpack_compose_complete_10_pack_masterbook.pdf` — "00 - Master Handbook (All 10 Packs Combined).pdf", 63 pages, md5 `dc292aca4f42a94e3dbac11ccd0f07f5`, Drive modified 2026-12-04
- **Fit:** UI core. P1 screen architecture, P4 StateFlow & offline data (the ViewModel shape already in WO-001), P5 testing/ADB QA & release hardening (the device-QA shape for the Moto G gate), P6 Material 3 theming & adaptive layouts.
- **Corrections / overrides:** None found at title level.

## Android Gradle KTS, NDK & 16 KB Compliance — 10-pack masterbook

- **Drive source:** "Android Gradle KTS, NDK & 16 KB Compliance" — https://drive.google.com/drive/folders/1tMkTndfd_GGvUzeVBnOHwQYeGL6huMCc
- **Placed file:** `docs/handbooks/android_gradle_kts_ndk_16kb_complete_10_pack_masterbook.pdf` — "00 - Android Gradle KTS, NDK & 16 KB Compliance Complete 10-Pack Masterbook (21 Pages).pdf", 21 pages, md5 `3386c59896c9d060942c4e79aba9ab60`, Drive modified 2026-12-05
- **Fit:** P1 version catalogs & lifecycle, P2 build types / product flavors / dual-edition apps (the exact D1 shape), P3 BOMs/KSP/convention plugins, P4 R8/ProGuard, P6 16 KB compliance, P7 APK/AAB signing & bundletool, P9 GitHub Actions Android CI/CD + 16 KB gates + Play tracks.
- **Corrections / overrides:** P2 prints `applicationIdSuffix = ".free"` for the free flavor — this repo's free flavor uses the base applicationId with **no** suffix; Pro takes `.pro`. Pin the repo's convention. P9's CI workflow is the shape for the owed `.github/workflows/*` file (Glenn's browser step).

## Multimedia Tagging, Android MediaStore, FFmpeg & Whisper — 10-pack masterbook

- **Drive source:** "Multimedia Tagging, Android MediaStore, FFmpeg & Whisper" — https://drive.google.com/drive/folders/1Zu3gtx8CNYXHkHQ7yteaRc94vykRB0uS
- **Placed file:** `docs/handbooks/multimedia_mediastore_ffmpeg_whisper_complete_10_pack_masterbook.pdf` — "00_Multimedia_MediaStore_FFmpeg_Whisper_Complete_10_Pack_Masterbook.pdf", 12 pages, md5 `75da5188f0afce65cd31ae10231ac05b`, Drive modified 2026-12-05
- **Fit:** P3 Android Scoped Storage & MediaStore, P4 thumbnails/`loadThumbnail` (WO-006 previews), P2 EXIF/XMP/IPTC, P7 cancellable JNI / model delivery.
- **Corrections / overrides:** **P3's "Avoid MANAGE_EXTERNAL_STORAGE" is written for media-tagging apps. For THIS repo D5 decides the opposite — file managers are a permitted use with a Declaration Form + approval.** Do not let a future builder "fix" D5 from this book. P3's MediaStore/`createWriteRequest` + SAF-tree guidance stands.

## SQL & SQLite — 10-pack masterbook

- **Drive source:** "SQL & SQLite" — https://drive.google.com/drive/folders/1iZeNpQuymw43gyPMzVvoZV8kCYu8Bu9d
- **Placed file:** `docs/handbooks/sql_sqlite_complete_10_pack_masterbook.pdf` — "00 - SQL & SQLite Complete 10-Pack Masterbook (24 Pages).pdf", 24 pages, md5 `41dd8399ea729d8cd154718fcd97a3c4`, Drive modified 2026-12-05
- **Fit:** P2 FTS5/JSONB/sqlite-vec (FTS5 + BM25, external-content FTS5 + sync triggers — the WO-003 search shape), P3 indexing/WAL/migrations, P5 transactions/WAL checkpointing, P8 safe migrations/live backups, P9 Android Room. Placed as the 10-pack — P9 (Android Room) only exists in the box-set expansion.
- **Corrections / overrides:** The repo has no Room dependency yet (WO-003); the book is reference, not a directive to add Room now.

## Google Play Billing & Store Release Engineering — 10-pack masterbook

- **Drive source:** "Google Play Billing & Store Release Engineering" — https://drive.google.com/drive/folders/17yKsyQuE4V0cihKSMqKILMT1rIoPDNNQ
- **Placed file:** `docs/handbooks/google_play_billing_store_release_complete_10_pack_masterbook_v1_1.pdf` — "00 - Google Play Billing & Store Release Engineering Complete 10-Pack Masterbook v1.1 (15 Pages).pdf", 15 pages, md5 `d34794bd22b5b9a924aee0bee58b8e4a`, Drive modified 2026-12-08
- **Fit:** P3 Offline-First Pro Entitlements & Dual Flavors (single `EntitlementRepository`, `FREE | PRO_FLAVOR | PRO_PURCHASED | PRO_GRACE_OFFLINE` tiers, flavor + IAP boundary — the D1 shape), P2 purchase flow / 3-day acknowledgement / restore, P4 subscriptions/grace/RTDN, P5 Play Integrity, P6 App Signing/AAB, P9 release CI gates.
- **Corrections / overrides:** Placed version is **v1.1 (15 pages, Drive 2026-12-08)** — supersedes the 14-page master the 6 Dec audit recorded. **D5 note: v1.1 contains the new Pack 11 addendum material on Play All-Files-Access (`MANAGE_EXTERNAL_STORAGE`) & the Declaration Form** — verified by text extraction (6 "Declaration Form" hits, 3 "MANAGE_EXTERNAL_STORAGE" hits). The D5 policy gap the 6 Dec audit recorded as "no Drive book covers it" is closed by this Drive update; the Declaration Form note no longer needs commissioning as a separate book. Scope note: the book assumes Play Billing purchase verification; the repo's trial is a local clock and billing is a later WO — adopt the entitlement *shape*, not the purchase flow, until that WO lands.

## Metered AI Proxy, Trial Guardrails & Audio FinOps — 10-pack masterbook

- **Drive source:** "Metered AI Proxy, Trial Guardrails & Audio FinOps" — https://drive.google.com/drive/folders/12VEzpGopNSkQkY0EkUqF2brd9RjtiqfH
- **Placed file:** `docs/handbooks/metered_ai_proxy_trial_guardrails_complete_10_pack_masterbook.pdf` — "00_Metered_AI_Proxy_Trial_Guardrails_Audio_FinOps_Complete_10_Pack_Masterbook.pdf", 11 pages, md5 `f65806e8acbd768e2382828780be588d`, Drive modified 2026-12-07
- **Fit:** P2 Ten-Day Trial & Entitlement State Machine (`FREE_READER → TRIAL_ACTIVE → PREMIUM_SUB → GRACE/EXPIRED` — maps to D1 exactly), P3 Play Billing/RTDN webhook verification, P4 trial-abuse prevention + Play Integrity.
- **Corrections / overrides:** The book assumes a **server clock** and Play free-trial offers; this repo's trial is the on-device `TrialClock` (pure-JVM, first-run epoch, no server) — leave the server parts out.

## Git & GitHub Actions CI-CD — 10-pack masterbook

- **Drive source:** "Git & GitHub Actions CI-CD" — https://drive.google.com/drive/folders/1y8gyAXj3V853N3rt7jC6aTOmfOits8Dh
- **Placed file:** `docs/handbooks/git_github_actions_ci_cd_complete_10_pack_masterbook_v1_1.pdf` — "00 - Master Git & GitHub Actions CI-CD Handbook (10-Pack Complete Edition v1.1).pdf", 20 pages, md5 `9c15679d3dc4001dbda83037da31b947`, Drive modified 2026-12-07
- **Fit:** P2 workflows/matrix/caching, P3 security/OIDC/releases, P5 40-char SHA pinning, P6 release engineering/checksums/attestations, P8 rulesets/CODEOWNERS/PR hygiene.
- **Corrections / overrides:** Placed version is **v1.1 (20 pages, Drive 2026-12-07)** — supersedes the box-set 20-page master the 6 Dec audit recorded (audit rule: take the newer combined file). P8's draft-PR lifecycle command chains the branch delete after the merge — that violates Glenn's rule (verify the merge commit on main first, delete as a separate step). The book itself states the workflow-scope token limit — keep that. The CI workflow itself is still owed (token 403 on workflow files — Glenn's browser step).

## Testing & QA Master — 10-pack masterbook

- **Drive source:** "Testing & QA Master" — https://drive.google.com/drive/folders/1fEr0NIRXGyTwZlttvvFeg4X3j-zjM4hG
- **Placed file:** `docs/handbooks/testing_qa_master_complete_10_pack_masterbook_v1_2.pdf` — "00_Testing_QA_Master_Complete_10_Pack_Masterbook_v1.2.pdf", 21 pages, md5 `67d5233d15131df1e54061de19281eea`, Drive modified 2026-12-06
- **Fit:** P1 test pyramid/unit/doubles, P2 integration/contract/DB/flow, P3 E2E/Compose UI/ADB device QA/CI gates (the device-gate shape, Moto G 2025, untested), P4 property/fuzz/mutation, P9 flaky-test triage & coverage.
- **Corrections / overrides:** Placed version is **v1.2 (21 pages, Drive 2026-12-06)** — supersedes the box-set 21-page master and v1.1 (audit rule: take the newest combined file). QA D15 (one JSON run record per run at `docs/qa/runs/`) governs run records over the book's single-file shape.

## Android Security Hardening — 10-pack masterbook

- **Drive source:** "Android Security Hardening" — https://drive.google.com/drive/folders/1HMnOkGtlSX8VpE2CMjBFmPcBqHLeG5ZS
- **Placed file:** `docs/handbooks/android_security_hardening_complete_10_pack_masterbook.pdf` — "00 - Android Security Hardening Complete 10-Pack Masterbook (21 Pages).pdf", 21 pages, md5 `6702bb1544df9f34380dbc94aba2e74c`, Drive modified 2026-12-05
- **Fit:** P1 Keystore/crypto, P3 manifest/IPC/storage/R8 (canonical-path containment snippet — the WO-004 ZipSlip guard shape, adopt verbatim and test it), P4 BiometricPrompt/StrongBox, P5 SQLCipher/scoped storage/FileProvider (WO-008), P9 security testing/APK self-audit/R8 CI. Placed as the 10-pack — P5 only exists in the box-set expansion.
- **Corrections / overrides:** None found at title level.

## Offline Backup, Restore, Encrypted Portability & Schema Migration — 10-pack masterbook

- **Drive source:** "Offline Backup, Restore, Encrypted Portability & Schema Migration" — https://drive.google.com/drive/folders/1zRF9LAsIUU-_cLMgyL7Cl05VedbWPTr-
- **Placed file:** `docs/handbooks/offline_backup_restore_portability_complete_10_pack_masterbook.pdf` — "00_Offline_Backup_Restore_Portability_Complete_10_Pack_Masterbook.pdf", 12 pages, md5 `5b4ce0e1893d32cefa6481a8fdaf1a63`, Drive modified 2026-12-05
- **Fit:** P1 archive format/manifest/ZipSlip (canonical Zip-Slip check + SHA-256 per entry — the WO-004 shape), P2 SQLite hot backup, P3 encrypted archives (Argon2id/AEAD), P4 Android SAF streaming bundles ("zero READ_EXTERNAL_STORAGE or MANAGE_EXTERNAL_STORAGE" SAF export/import — the WO-002/WO-005 shape), P5 atomic staged restore, P8 Auto Backup rules.
- **Corrections / overrides:** `content://` URIs are opaque handles, not filesystem paths — the repo's `FileEntry` model must never assume a path for SAF entries (already the design: `DocumentFile` → `FileEntry` mapping).

## On-Device AI & Local LLMs — 10-pack masterbook

- **Drive source:** "On-Device AI & Local LLMs" — https://drive.google.com/drive/folders/1KK10EqoQ9SOvA7ILh5f4-6vBswAgTwNT
- **Placed file:** `docs/handbooks/on_device_ai_local_llms_complete_10_pack_masterbook.pdf` — "00 - On-Device AI & Local LLMs Complete 10-Pack Masterbook (24 Pages).pdf", 24 pages, md5 `11ea26d4268c0cd3dd56bea8ccee759d`, Drive modified 2026-12-05
- **Fit:** D3 context only. P1 GGUF/quantization/RAM math, P2 runtimes/Android JNI, P8 offline model delivery / SHA-256 / storage hygiene, P5 NDK llama.cpp/thermal/OOM.
- **Corrections / overrides:** **Authority note: this book does NOT document the shared GGUF store path.** `SPEC.md` D2 + blueprint §5 are authoritative (`Documents/.Sovereign_GGUFs`); do not "correct" the repo from this book.

## Android Graphics — Filament, Lottie & Compose Canvas — 10-pack masterbook

- **Drive source:** "Android Graphics — Filament, Lottie & Compose Canvas" — https://drive.google.com/drive/folders/1vS1M-Z3UaqHlfYe51CmOpHUFCMe7UZd6
- **Placed file:** `docs/handbooks/android_graphics_complete_10_pack_masterbook.pdf` — "00 - Android Graphics, Filament, Lottie & JankStats Complete 10-Pack Masterbook (21 Pages).pdf", 21 pages, md5 `1513be7e4c0964b826032f74c743109e`, Drive modified 2026-12-05
- **Fit:** Pack 2 Lottie & dotLottie in Jetpack Compose (the splash Layer-3 launch-composable reference — PR #14 follow-up), Pack 3 Compose Canvas/DrawScope/AGSL, Pack 1 Filament/.filamat PBR, Pack 4 JankStats/FrameMetrics. Placed as the 10-pack from the box-set expansion. 13th set per the 8 Dec check-in (splash Layer 3 needs the Lottie reference); the 6 Dec audit had marked this set not relevant before the splash brief landed.
- **Corrections / overrides:** None found at title level.

## Windows OpenSSH Server, Hardened SFTP & Termux Client Administration — 10-pack masterbook

- **Drive source:** "Windows OpenSSH Server, Hardened SFTP & Termux Client Administration" — https://drive.google.com/drive/folders/1NXxpwo8rvNpf8WH2Q1QY2xstvT65a0ZC
- **Placed file:** `docs/handbooks/windows_openssh_termux_complete_10_pack_masterbook.pdf` — "00 - Master Windows OpenSSH, Hardened SFTP & Termux Handbook (All 10 Packs Combined).pdf", 12 pages, md5 `e43e406aea3b069dbf80bd4910a2ae33`, Drive modified 2026-12-06
- **Fit:** P6 Termux client setup & Ed25519 key management, P7 Termux ssh config, SFTP batch & Wi-Fi keepalives (ServerAliveInterval 15, BatchMode, atomic .part + rename uploads), P8 loopback rehearsal vs live Termux pairing checklist — the WO-009 reference (RUN_COMMAND hand-off, ssh/sftp via Termux packages). Packs 1–5 are the Windows Win32-OpenSSH server side (hardened sshd_config, Match User + ForceCommand internal-sftp, chroot, restrict keys, NTFS ACLs) — reference only for this repo; the phone is the client, not the server.
- **Corrections / overrides:** The book's Windows-server packs assume a Windows host running OpenSSH Server; this repo targets the Moto G (2025) as a Termux *client* — adopt the client packs (P6–P8), not the server build. Termux runs as its own unprivileged UID and grants no root — WO-009 is a hand-off, not a D2-root decision.
