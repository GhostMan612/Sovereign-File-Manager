package com.sovereign.filemanager.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sovereign.filemanager.BrowseSource
import com.sovereign.filemanager.ConflictDecision
import com.sovereign.filemanager.ConflictOutcome
import com.sovereign.filemanager.FileBrowserViewModel
import com.sovereign.filemanager.FileEntry
import com.sovereign.filemanager.SafGrant
import com.sovereign.filemanager.SearchMode
import com.sovereign.filemanager.SortOrder
import com.sovereign.filemanager.TermuxIntegration
import com.sovereign.filemanager.TermuxState
import com.sovereign.filemanager.extensionForMimeType
import com.sovereign.filemanager.formatFileSize
import com.sovereign.filemanager.mimeTypeForExtension
import com.sovereign.filemanager.reapplyExtension
import com.sovereign.filemanager.stripExtensionForEdit
import com.sovereign.filemanager.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The WO-001 browser: one screen, no navigation graph yet.
 *
 * - Lists the current directory (directories first, then [SortOrder]).
 * - Search field filters by name; sort menu switches [SortOrder].
 * - Tap a folder to enter it, back arrow to go up.
 * - Tap a file for a details dialog: rename / delete / copy-to / move-to.
 * - Copy/move destination is a SAF folder picked in MainActivity.
 * - When the start dir is unreadable, a banner offers the SAF picker and
 *   the all-files-access Settings screen instead of a blank list.
 * - D1: shows the Pro-trial indicator (free flavor only).
 * - D3: an "AI model folder" button jumps to the shared GGUF store
 *   (`/storage/emulated/0/Documents/.Sovereign_GGUFs`) as an ordinary folder,
 *   visible without turning on hidden files.
 * - WO-002: folders granted in earlier sessions re-appear as re-openable
 *   "Granted folders" (re-derived from persisted Uri permissions at launch
 *   — no stored table); tapping one re-opens it without re-picking.
 * - WO-004: tapping a ZIP archive browses inside it like a folder
 *   (in-archive navigation + up); the details dialog offers Extract for
 *   local archives (sibling folder, fail-closed on unsafe entries).
 * - REA pass 2 (AnExplorer MoveFragment): a staged copy/move shows a
 *   paste bar (Paste / Cancel + progress while running); the entry is
 *   staged from the details dialog and pasted into the current folder.
 * - WO-002: a paste that hits an existing destination entry shows the
 *   conflict dialog (New vs Existing comparison + four outcomes:
 *   Overwrite / Overwrite if newer / Rename to the shown free name /
 *   Skip) instead of failing. Overwrite destroys the replaced file —
 *   there is no recycle bin yet. Directory conflicts offer Rename /
 *   Skip only: merge-or-replace is Glenn's call (open decision 1).
 * - WO-003: typing a query searches the on-device index when one is
 *   built for the current folder (manual "Build search index" refresh);
 *   otherwise the live walk runs. The result count says which mode
 *   produced the results (indexed vs live).
 * - WO-009: "Open terminal here" in the sort menu opens a Termux session
 *   in the current folder; the details dialog offers Termux presets
 *   (user-confirmed exact command line) and "Share to Termux home".
 *   Non-Ready Termux states open the setup checklist (installed /
 *   permission / allow-external-apps) with the F-Droid action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    viewModel: FileBrowserViewModel,
    hasBroadAccess: Boolean,
    /** D1: honest Pro-trial indicator text from MainActivity; null in pro. */
    trialLabel: String?,
    onRequestPermissions: () -> Unit,
    onOpenAllFilesSettings: () -> Unit,
    onOpenFolder: () -> Unit,
    /** D3: jump to the shared GGUF store (browse-only). */
    onOpenGgufStore: () -> Unit,
    /** WO-002: re-open a previously granted SAF folder (no re-pick). */
    onOpenSafGrant: (SafGrant) -> Unit,
    onCopyOrMoveToSaf: (FileEntry, Boolean) -> Unit,
    /** REA pass 2: toggle + persist `showHidden` (MainActivity owns the pref). */
    onToggleShowHidden: () -> Unit,
    /** WO-009: open the F-Droid Termux page (setup checklist action). */
    onInstallTermux: () -> Unit,
    /** WO-009: re-check availability + re-run the probe command. */
    onProbeTermux: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    var sortMenuOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<FileEntry?>(null) }
    var renameTarget by remember { mutableStateOf<FileEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<FileEntry?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.currentPath) },
                navigationIcon = {
                    if (state.canGoUp) {
                        IconButton(onClick = { viewModel.navigateUp() }) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Up")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { searchOpen = !searchOpen }) {
                        Icon(Icons.Filled.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Sort")
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                    ) {
                        for (order in SortOrder.entries) {
                            DropdownMenuItem(
                                text = { Text(sortLabel(order)) },
                                onClick = {
                                    viewModel.setSortOrder(order)
                                    sortMenuOpen = false
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (state.showHidden) "Hide hidden files"
                                    else "Show hidden files",
                                )
                            },
                            onClick = {
                                onToggleShowHidden()
                                sortMenuOpen = false
                            },
                        )
                        // WO-006 (REA pass 2 §3.4, AnExplorer FolderSizeAsyncTask):
                        // per-row folder sizes, opt-in, default off.
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (state.showFolderSizes) "Hide folder sizes"
                                    else "Show folder sizes",
                                )
                            },
                            onClick = {
                                viewModel.toggleShowFolderSizes()
                                sortMenuOpen = false
                            },
                        )
                        // WO-009: "Open terminal here" — a Termux session in
                        // the current folder. Non-Ready states open the
                        // setup checklist instead of dispatching.
                        DropdownMenuItem(
                            text = { Text("Open terminal here") },
                            onClick = {
                                viewModel.openTerminalHere()
                                sortMenuOpen = false
                            },
                        )
                    }
                },
            )
        },
        // REA pass 2 (AnExplorer MoveFragment): paste bar — save/cancel +
        // progress bar + deleteAfter (move) flag. Shown while an entry is
        // staged; Paste runs it into the current folder.
        bottomBar = {
            state.pendingOp?.let { op ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = if (op.move) {
                            stringResource(R.string.paste_bar_move, op.entry.name)
                        } else {
                            stringResource(R.string.paste_bar_copy, op.entry.name)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.paste_destination, state.currentPath),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (op.inProgress) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.executePendingOp() }) {
                                Text(stringResource(R.string.paste_label))
                            }
                            TextButton(onClick = { viewModel.cancelPendingOp() }) {
                                Text(stringResource(R.string.cancel_label))
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 8.dp),
        ) {
            // D1: visible Pro-trial indicator (free flavor only; null in pro).
            // Honest label only — no purchase is verified anywhere in this build.
            trialLabel?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (!hasBroadAccess && state.entries.isEmpty() && !state.isLoading) {
                Text(
                    text = stringResource(R.string.permission_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRequestPermissions) { Text("Grant media access") }
                    Button(onClick = onOpenFolder) {
                        Text(stringResource(R.string.open_folder_label))
                    }
                    Button(onClick = onOpenAllFilesSettings) {
                        Text(stringResource(R.string.all_files_label))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenFolder) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.open_folder_label))
                    }
                    // D3: browse-only shortcut to the shared GGUF store.
                    // Visible without turning on hidden files; the folder
                    // itself stays browsable as an ordinary folder too.
                    Button(onClick = onOpenGgufStore) {
                        Icon(Icons.Filled.Folder, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.gguf_store_label))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // WO-002: re-derived SAF grants — folders the user picked in an
            // earlier session. Tapping re-opens the tree without re-picking.
            // Shown whenever grants exist (including while inside a SAF
            // tree, so the user can switch trees).
            if (state.safGrants.isNotEmpty()) {
                Text(
                    text = "Granted folders",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                for (grant in state.safGrants) {
                    TextButton(onClick = { onOpenSafGrant(grant) }) {
                        Icon(Icons.Filled.Folder, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(grant.displayName ?: grant.treeDocumentId)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (searchOpen) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = { viewModel.setQuery(it) },
                    label = { Text(stringResource(R.string.search_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                // WO-003: indexed vs live — the UI says which mode produced
                // the results, and offers the manual index (re)build. The
                // index is a snapshot (manual refresh only — what
                // re-indexes and when is Glenn's call, spec §6.2), so its
                // build time is shown, not hidden.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = when {
                            state.searchMode == SearchMode.INDEXED ->
                                "Indexed search" +
                                    (state.searchIndexBuiltAtEpochMs?.let {
                                        " • index from ${formatConflictDate(it)}"
                                    } ?: "")
                            state.searchIndexScope != null ->
                                "Live search — index is out of scope here"
                            else -> "Live search — no index built yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { viewModel.rebuildSearchIndex() }) {
                        Text(
                            if (state.searchIndexScope == null) "Build search index"
                            else "Rebuild index",
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            } else if (state.displayEntries.isEmpty()) {
                Text(
                    text = stringResource(R.string.empty_folder),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                Text(
                    text = "${state.displayEntries.size} items" +
                        if (state.source == BrowseSource.SAF_TREE) " (SAF folder)" else "" +
                        if (state.source == BrowseSource.ARCHIVE) " (archive)" else "" +
                        if (state.searchMode == SearchMode.INDEXED) " (indexed)" else "",
                    style = MaterialTheme.typography.bodySmall,
                )
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.displayEntries, key = { it.path }) { entry ->
                        FileRow(
                            entry = entry,
                            folderSize = state.folderSizes[entry.path],
                            showFolderSize = state.showFolderSizes,
                            onOpen = {
                                // WO-004: archives open for browsing like folders.
                                if (entry.isDirectory || entry.isArchive) viewModel.navigateTo(entry)
                                else selected = entry
                            },
                            onDetails = { selected = entry },
                        )
                    }
                }
            }
        }
    }

    state.error?.let { error ->
        AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            confirmButton = {
                TextButton(onClick = { viewModel.clearError() }) {
                    Text(stringResource(R.string.confirm_label))
                }
            },
            text = { Text(error) },
        )
    }

    // WO-002: paste conflict dialog — New vs Existing comparison (FX
    // pattern, spec §3) + the four outcomes (File Manager + pattern,
    // spec §2). Separate copy vs move wording: a move destroys the
    // source on success, a copy does not. The Rename free name was
    // computed when the conflict was found and is shown before the
    // operation runs. No apply-to-all toggle: this is a single-file
    // paste (spec §6.6). Overwrite is disabled for directory conflicts:
    // merge-or-replace is Glenn's call (open decision 1). Overwrite
    // destroys the replaced file — no recycle bin exists yet (spec §6.5).
    state.pendingConflict?.let { info ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelPendingConflict() },
            title = { Text(if (info.isMove) "Move conflict" else "Copy conflict") },
            text = {
                Column {
                    Text(
                        text = if (info.isMove) {
                            "Moving “${info.sourceName}” would replace an existing " +
                                if (info.isDirectory) "folder" else "file" +
                                ". A move destroys the source."
                        } else {
                            "Copying “${info.sourceName}” would replace an existing " +
                                if (info.isDirectory) "folder" else "file" +
                                ". The source is untouched either way."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "New: ${info.sourceName}  •  " +
                            formatFileSize(info.sourceSizeBytes) + "  •  " +
                            formatConflictDate(info.sourceLastModifiedEpochMs),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Existing: ${info.destName}  •  " +
                            formatFileSize(info.destSizeBytes) + "  •  " +
                            formatConflictDate(info.destLastModifiedEpochMs),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (info.isDirectory) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Directory conflicts: merge or replace is undecided " +
                                "(Glenn's call) — Rename or Skip for now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Overwrite destroys the replaced file — " +
                                "there is no recycle bin yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    info.proposedFreeName?.let { freeName ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Rename would use: $freeName",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.cancelPendingConflict() }) {
                    Text(stringResource(R.string.cancel_label))
                }
            },
            dismissButton = {
                Column {
                    TextButton(
                        enabled = !info.isDirectory,
                        onClick = {
                            viewModel.resolvePendingConflict(
                                ConflictDecision(ConflictOutcome.OVERWRITE),
                            )
                        },
                    ) { Text("Overwrite") }
                    TextButton(
                        enabled = !info.isDirectory,
                        onClick = {
                            viewModel.resolvePendingConflict(
                                ConflictDecision(ConflictOutcome.OVERWRITE_IF_NEWER),
                            )
                        },
                    ) { Text("Overwrite if newer") }
                    TextButton(
                        onClick = {
                            viewModel.resolvePendingConflict(
                                ConflictDecision(
                                    ConflictOutcome.RENAME,
                                    freeName = info.proposedFreeName,
                                ),
                            )
                        },
                    ) { Text("Rename to ${info.proposedFreeName ?: "a free name"}") }
                    TextButton(
                        onClick = {
                            viewModel.resolvePendingConflict(
                                ConflictDecision(ConflictOutcome.SKIP),
                            )
                        },
                    ) { Text("Skip") }
                }
            },
        )
    }

    // WO-009: Termux setup checklist — shown instead of dispatching when
    // Termux is not Ready. The three items (installed / permission /
    // allow-external-apps) with an action each, and the two copy-paste
    // lines for the properties file. A dedicated Settings → Termux page
    // is a follow-up; the checklist lives in this dialog for now.
    if (state.termuxShowSetup) {
        AlertDialog(
            onDismissRequest = { viewModel.clearTermuxSetup() },
            title = { Text("Termux setup") },
            text = {
                Column {
                    Text(
                        text = TermuxIntegration.describeSetupGap(state.termuxState),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "In Termux, run these two lines:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "echo '${TermuxIntegration.SETUP_PROPERTY_LINE}' " +
                            ">> ~/.termux/termux.properties",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = TermuxIntegration.SETUP_RELOAD_COMMAND,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Termux runs as its own unprivileged UID — " +
                            "no root, no privileged file access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.clearTermuxSetup() }) {
                    Text(stringResource(R.string.cancel_label))
                }
            },
            dismissButton = {
                Column {
                    if (state.termuxState == TermuxState.ABSENT) {
                        TextButton(onClick = { onInstallTermux() }) {
                            Text("Install Termux from F-Droid")
                        }
                    }
                    TextButton(onClick = { onProbeTermux() }) {
                        Text("Check configuration")
                    }
                }
            },
        )
    }

    // WO-009: preset confirmation — the exact command line first, never
    // silent. Long jobs warn about the phantom-process caveat.
    state.termuxPendingPreset?.let { preset ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelTermuxPreset() },
            title = { Text(preset.name) },
            text = {
                Column {
                    Text(
                        text = state.termuxConfirmCommandLine ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (preset.longRunning) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Long job: Android may kill it (phantom-process " +
                                "limit) and its results may be lost.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Runs in Termux (own unprivileged UID — no root).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmTermuxPreset() }) {
                    Text("Run in Termux")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelTermuxPreset() }) {
                    Text(stringResource(R.string.cancel_label))
                }
            },
        )
    }

    // WO-009: last background preset result (bundle for small outputs).
    // A killed job arrives as a non-success result, never as success.
    state.termuxLastResult?.let { result ->
        AlertDialog(
            onDismissRequest = { viewModel.clearTermuxResult() },
            title = {
                Text(if (result.isSuccess) "Termux: finished" else "Termux: failed")
            },
            text = {
                Column {
                    Text(
                        text = "Exit code: ${result.exitCode}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (result.stdout.isNotEmpty()) {
                        Text(
                            text = "stdout:\n${result.stdout}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (result.stderr.isNotEmpty()) {
                        Text(
                            text = "stderr:\n${result.stderr}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (result.errmsg.isNotEmpty()) {
                        Text(
                            text = "Error: ${result.errmsg}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (result.stdoutOriginalLength > TermuxIntegration.MAX_RESULT_BYTES ||
                        result.stderrOriginalLength > TermuxIntegration.MAX_RESULT_BYTES
                    ) {
                        Text(
                            text = "Output was truncated to 100 KB combined by Termux.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.clearTermuxResult() }) {
                    Text(stringResource(R.string.confirm_label))
                }
            },
        )
    }

    // WO-009: one-shot Termux notice (e.g. the share path).
    state.termuxNotice?.let { notice ->
        AlertDialog(
            onDismissRequest = { viewModel.clearTermuxNotice() },
            confirmButton = {
                TextButton(onClick = { viewModel.clearTermuxNotice() }) {
                    Text(stringResource(R.string.confirm_label))
                }
            },
            text = { Text(notice) },
        )
    }

    selected?.let { entry ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(entry.name) },
            text = { Text(entryDetails(entry, state.folderSizes[entry.path])) },
            confirmButton = {
                TextButton(onClick = { selected = null }) {
                    Text(stringResource(R.string.cancel_label))
                }
            },
            dismissButton = {
                Column {
                    Row {
                        TextButton(onClick = { renameTarget = entry; selected = null }) {
                            Icon(Icons.Filled.Edit, contentDescription = null)
                            Text(stringResource(R.string.rename_label))
                        }
                        TextButton(onClick = { deleteTarget = entry; selected = null }) {
                            Icon(Icons.Filled.Delete, contentDescription = null)
                            Text(stringResource(R.string.delete_label))
                        }
                    }
                    Row {
                        TextButton(onClick = {
                            onCopyOrMoveToSaf(entry, false)
                            selected = null
                        }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null)
                            Text(stringResource(R.string.copy_to_label))
                        }
                        TextButton(onClick = {
                            onCopyOrMoveToSaf(entry, true)
                            selected = null
                        }) {
                            Icon(Icons.Filled.DriveFileMove, contentDescription = null)
                            Text(stringResource(R.string.move_to_label))
                        }
                    }
                    // WO-004: extract a local ZIP into a sibling folder.
                    // Local listings only; the ViewModel refuses the rest.
                    if (entry.isArchive && state.source == BrowseSource.LOCAL) {
                        Row {
                            TextButton(onClick = {
                                viewModel.extractArchive(entry)
                                selected = null
                            }) {
                                Icon(Icons.Filled.Archive, contentDescription = null)
                                Text("Extract")
                            }
                        }
                    }
                    // REA pass 2 (AnExplorer MoveFragment): stage a local
                    // copy/move — the paste bar appears and the entry is
                    // pasted into whichever local folder is current when
                    // the user hits Paste. The SAF "Copy/Move to…" rows
                    // above are unchanged.
                    Row {
                        TextButton(onClick = {
                            viewModel.stageCopyOrMove(entry, false)
                            selected = null
                        }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null)
                            Text(stringResource(R.string.copy_label))
                        }
                        TextButton(onClick = {
                            viewModel.stageCopyOrMove(entry, true)
                            selected = null
                        }) {
                            Icon(Icons.Filled.DriveFileMove, contentDescription = null)
                            Text(stringResource(R.string.move_label))
                        }
                    }
                    // WO-009: Termux hand-off for the selected entry.
                    // "Share to Termux home" copies a local file into
                    // shared storage (~/storage/shared/Download). Presets
                    // run only after the user confirms the exact command
                    // line; presets needing a host (the v1 catalog's
                    // ssh/rsync suggestions — Glenn's call) are disabled
                    // with the reason shown.
                    if (state.source == BrowseSource.LOCAL) {
                        Row {
                            TextButton(
                                enabled = !entry.isDirectory,
                                onClick = {
                                    viewModel.shareToTermuxHome(entry)
                                    selected = null
                                },
                            ) { Text("Share to Termux home") }
                        }
                        for (preset in TermuxIntegration.suggestedV1Catalog().drop(1)) {
                            val runnable = TermuxIntegration.canRun(
                                preset, listOf(entry.path), null,
                            )
                            Row {
                                TextButton(
                                    enabled = runnable,
                                    onClick = {
                                        viewModel.requestTermuxPreset(preset, listOf(entry))
                                        selected = null
                                    },
                                ) {
                                    Text(
                                        preset.name +
                                            if (runnable) ""
                                            else " (needs a host — Glenn's call)",
                                    )
                                }
                            }
                        }
                    }
                }
            },
        )
    }

    renameTarget?.let { entry ->
        // REA pass 2 (AnExplorer RenameFragment + FileUtils, Apache-2.0):
        // files are edited without their extension and the extension is
        // re-applied on save, but only when the extension's MIME matches
        // the file's MIME exactly. Directories are edited whole.
        // Unknown MIME types fall through unchanged (old behaviour).
        val mimeType = remember(entry) {
            if (entry.isDirectory) null
            else mimeTypeForExtension(entry.extension)
        }
        val editableName = remember(entry) {
            if (entry.isDirectory || mimeType == null) entry.name
            else stripExtensionForEdit(entry.name, mimeType, ::mimeTypeForExtension)
        }
        val extensionKept = editableName != entry.name
        var newName by remember(entry) { mutableStateOf(editableName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.rename_label)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.new_name_label)) },
                        singleLine = true,
                    )
                    if (extensionKept) {
                        Text(
                            text = stringResource(
                                R.string.rename_extension_kept, entry.extension,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val finalName = if (entry.isDirectory || mimeType == null) newName
                    else reapplyExtension(newName, mimeType, ::extensionForMimeType)
                    viewModel.rename(entry, finalName)
                    renameTarget = null
                }) { Text(stringResource(R.string.confirm_label)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.cancel_label))
                }
            },
        )
    }

    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_label)) },
            text = { Text(stringResource(R.string.delete_confirm, entry.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(entry)
                    deleteTarget = null
                }) { Text(stringResource(R.string.confirm_label)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel_label))
                }
            },
        )
    }
}

@Composable
private fun FileRow(
    entry: FileEntry,
    /** Computed folder size in bytes, null while still calculating. */
    folderSize: Long?,
    /** True while the opt-in folder-size column is enabled. */
    showFolderSize: Boolean,
    onOpen: () -> Unit,
    onDetails: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (entry.isDirectory) Icons.Filled.Folder
            else if (entry.isArchive) Icons.Filled.Archive
            else Icons.Filled.InsertDriveFile,
            contentDescription = if (entry.isDirectory) "Folder"
            else if (entry.isArchive) "Archive" else "File",
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = entry.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = entryDetails(entry, folderSize, showFolderSize),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDetails) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Details")
        }
    }
}

/** "yyyy-MM-dd HH:mm" in the device timezone, shared by rows and dialogs. */
private fun formatConflictDate(epochMs: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))

private fun entryDetails(
    entry: FileEntry,
    folderSize: Long? = null,
    showFolderSize: Boolean = false,
): String {
    val date = formatConflictDate(entry.lastModifiedEpochMs)
    if (!entry.isDirectory) return "${formatFileSize(entry.sizeBytes)}  •  $date"
    // Directories: show the computed size when known, a placeholder while
    // the opt-in walk is still running, and just the date when off.
    return when {
        folderSize != null -> "${formatFileSize(folderSize)}  •  $date"
        showFolderSize -> "…  •  $date"
        else -> date
    }
}

private fun sortLabel(order: SortOrder): String = when (order) {
    SortOrder.NAME_ASC -> "Name (A–Z)"
    SortOrder.NAME_DESC -> "Name (Z–A)"
    SortOrder.SIZE_ASC -> "Size (small first)"
    SortOrder.SIZE_DESC -> "Size (large first)"
    SortOrder.DATE_NEWEST -> "Newest first"
    SortOrder.DATE_OLDEST -> "Oldest first"
}
