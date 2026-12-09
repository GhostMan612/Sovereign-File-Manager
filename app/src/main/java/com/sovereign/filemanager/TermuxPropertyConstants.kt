package com.sovereign.filemanager

/**
 * Termux property constants — port of the keys this integration needs from
 * upstream `TermuxPropertyConstants.java` (termux-shared).
 *
 * License: MIT (`SPDX-License-Identifier: MIT`, `TermuxPropertyConstants`
 * v0.18.0). Verified live 8 Dec 2026 from `termux/termux-app`
 * (`termux-shared/LICENSE.md` names this file as "released under the
 * `MIT` license"; v0.115 release notes say the same). The standalone
 * `termux/termux-shared` repo no longer exists (404) — the library now
 * lives inside `termux-app` under `termux-shared/`.
 *
 * Verified finding, recorded here so nobody re-derives it: the
 * `allow-external-apps` key is NOT in this file — it is
 * [TermuxConstants.PROP_ALLOW_EXTERNAL_APPS] (in `TermuxConstants`).
 * This file therefore carries only the two keys this integration actually
 * consults: the file-share / file-view receiver switches, which decide
 * whether Termux can appear as an `ACTION_SEND` target (spec §6.7 —
 * whether it does is device-unverified; the share path in this build is
 * shared-storage placement, not the share sheet). The rest of upstream's
 * 839-line file (bell behaviour, cursor style, shortcuts, toolbar, …)
 * is terminal UI configuration our app never touches and is not ported.
 */
object TermuxPropertyConstants {

    /** Defines the key for whether file share receiver of the app is enabled. */
    const val KEY_DISABLE_FILE_SHARE_RECEIVER: String =
        "disable-file-share-receiver" // Default: "disable-file-share-receiver"

    /** Defines the key for whether file view receiver of the app is enabled. */
    const val KEY_DISABLE_FILE_VIEW_RECEIVER: String =
        "disable-file-view-receiver" // Default: "disable-file-view-receiver"
}
