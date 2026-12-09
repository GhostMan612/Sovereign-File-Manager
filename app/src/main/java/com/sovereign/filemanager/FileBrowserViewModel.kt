package com.sovereign.filemanager

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which backing store the current listing comes from. */
enum class BrowseSource {
    LOCAL,
    SAF_TREE,
    /** Browsing inside a ZIP archive (WO-004); see [BrowserUiState.archivePath]. */
    ARCHIVE,
}

data class BrowserUiState(
    val currentPath: String,
    val entries: List<FileEntry> = emptyList(),
    val source: BrowseSource = BrowseSource.LOCAL,
    val sortOrder: SortOrder = SortOrder.NAME_ASC,
    val query: String = "",
    /**
     * WO-003: indexed-search results for the current query, or null for
     * the live path. When non-null the list shows these (subtree) results
     * instead of the live current-directory filter.
     */
    val searchResults: List<FileEntry>? = null,
    /** WO-003: which mode produced the results the UI shows. */
    val searchMode: SearchMode = SearchMode.LIVE,
    /** WO-003: scope the index was built from (absolute path), or null. */
    val searchIndexScope: String? = null,
    /** WO-003: epoch ms the index was built, or null when never built. */
    val searchIndexBuiltAtEpochMs: Long? = null,
    val canGoUp: Boolean = false,
    val isLoading: Boolean = false,
    /** Last operation failure, shown once as a snackbar/dialog by the UI. */
    val error: String? = null,
    val showHidden: Boolean = false,
    /**
     * Persisted SAF tree grants, re-derived at launch (WO-002, no stored
     * table — see [SafGrantRehydration]). The UI offers them as re-openable
     * folders so the user does not have to re-pick after every restart.
     */
    val safGrants: List<SafGrant> = emptyList(),
    /**
     * WO-004: while [source] is [BrowseSource.ARCHIVE], the archive file
     * being browsed (absolute local path) and the directory inside it
     * (`""` = archive root, otherwise a `/`-joined path, no trailing
     * slash). Null / empty outside archive browsing.
     */
    val archivePath: String? = null,
    val archiveDir: String = "",
    /**
     * REA pass 2 (AnExplorer `model/DocumentStack.java`): the back-stack of
     * visited local directories. Back pops it; the top is the current dir.
     */
    val navStack: NavigationStack = NavigationStack(),
    /**
     * REA pass 2 (AnExplorer `fragment/MoveFragment.java`): the staged
     * copy/move awaiting a paste. Null when nothing is staged.
     */
    val pendingOp: PendingOp? = null,
    /**
     * WO-002: the conflict the paste hit, awaiting the user's decision.
     * Null when no paste is waiting on an answer. The dialog shows the
     * New-vs-Existing comparison; answering runs [FileBrowserViewModel.resolvePendingConflict],
     * dismissing runs [FileBrowserViewModel.cancelPendingConflict] (the
     * staged op stays, so the user can retry or cancel). Single-file
     * pastes never show an apply-to-all toggle (nothing else to apply
     * to); the [ConflictSession] memory is the multi-file engine's hook.
     */
    val pendingConflict: ConflictInfo? = null,
    /**
     * WO-009: Termux hand-off state. [termuxState] is the availability
     * probe state (Absent / InstalledUnconfigured / Ready); [termuxShowSetup]
     * opens the setup checklist dialog; [termuxPendingPreset] +
     * [termuxConfirmCommandLine] hold a preset awaiting the user's
     * confirmation of the exact command line (never silent);
     * [termuxLastResult] is the last background preset's result bundle;
     * [termuxNotice] is one-shot guidance (e.g. the share path).
     */
    val termuxState: TermuxState = TermuxState.ABSENT,
    val termuxShowSetup: Boolean = false,
    val termuxPendingPreset: TermuxPreset? = null,
    val termuxPendingSelection: List<String> = emptyList(),
    val termuxConfirmCommandLine: String? = null,
    val termuxLastResult: TermuxCommandResult? = null,
    val termuxNotice: String? = null,
    /**
     * Per-row folder sizes, opt-in (default off — like upstream AnExplorer
     * `showFolderSize`, REA pass 2 §3.4). Keyed by entry path: upstream
     * caches by adapter position, but LazyColumn rows reorder on sort, so
     * the Compose port keys by path and re-checks the path is still in
     * the listing before applying each result (the stale-result guard).
     */
    val showFolderSizes: Boolean = false,
    /** Folder sizes in bytes, by entry path; only filled while enabled. */
    val folderSizes: Map<String, Long> = emptyMap(),
) {
    /** Entries after sort + query filter + hidden-file filter. */
    val visibleEntries: List<FileEntry>
        get() {
            val filtered = entries.filterByQuery(query)
            return if (showHidden) filtered else filtered.filterNot { it.isHidden }
        }

    /**
     * WO-003: entries the list shows — indexed (subtree) results when a
     * query ran against a ready index, else the live current-directory
     * filter ([visibleEntries]).
     */
    val displayEntries: List<FileEntry>
        get() = searchResults ?: visibleEntries
}

/**
 * Owns the browser state. File I/O runs on Dispatchers.IO; the UI only
 * collects [state]. SAF-tree listings need a [ContentResolver] and are
 * driven from MainActivity, which owns the tree Uri permission.
 */
class FileBrowserViewModel : ViewModel() {

    private val _state = MutableStateFlow(
        BrowserUiState(currentPath = DEFAULT_START_DIR),
    )
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()

    /** The SAF tree root, while the user is browsing a picked folder. */
    private var safTreeUri: Uri? = null
    private var safTreePath: String = ""

    /** WO-004: LRU cache of opened ZIP archives (max 4, upstream constant). */
    private val archiveCache = ArchiveCache()

    /**
     * REA pass 2 (AnExplorer `DocumentsActivity.saveStackBlocking()`:
     * "Remember location for next app launch"): called after every
     * successful local navigation with the current path and the serialized
     * back-stack. MainActivity persists both; the ViewModel itself stays
     * free of `SharedPreferences`. SAF listings never call this — resume
     * is local-only (a stored SAF grant list is WO-002).
     */
    var onNavigationChanged: ((String, String) -> Unit)? = null

    /**
     * WO-009: MainActivity owns the Android dispatch (it builds the real
     * `Intent` and calls `startService`); the ViewModel only builds the
     * pure [RunCommandRequest] and hands it over, like
     * [onNavigationChanged] hands navigation to MainActivity for
     * persistence. Null until MainActivity attaches it.
     */
    var onRunTermuxCommand: ((RunCommandRequest) -> Unit)? = null

    /**
     * Seeds the back-stack restored from persistence, before the first
     * load. A bad/missing serial form is ignored (fresh stack).
     */
    fun restoreNavigation(serializedStack: String?) {
        val stack = NavigationStack.deserialize(serializedStack) ?: return
        _state.update { it.copy(navStack = stack) }
    }

    /** WO-003: the on-device search index (in-memory v1 engine). */
    private val searchIndex = SearchIndex()

    /** In-flight folder-size walk; cancelled on every reload / toggle-off. */
    private var folderSizeJob: Job? = null

    /**
     * WO-002: apply-to-all memory for the running paste. Created per
     * operation (cleared in [executePendingOp]) and discarded at its end;
     * a remembered "overwrite all" never leaks into the next paste.
     * Single-file pastes never fill it (the dialog hides apply-to-all);
     * the multi-file paste engine will.
     */
    private val conflictSession = ConflictSession()

    fun loadDirectory(dir: File) {
        loadDirectoryInternal(dir, push = true)
    }

    private fun loadDirectoryInternal(dir: File, push: Boolean) {
        safTreeUri = null
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                FileRepository.listLocalDirectory(dir, _state.value.sortOrder, _state.value.showHidden)
            }
            _state.update {
                val stack = if (push) it.navStack.push(dir.absolutePath) else it.navStack
                it.copy(
                    currentPath = dir.absolutePath,
                    entries = entries,
                    source = BrowseSource.LOCAL,
                    canGoUp = stack.canGoBack ||
                        parentPathOf(dir.absolutePath) != null,
                    isLoading = false,
                    archivePath = null,
                    archiveDir = "",
                    navStack = stack,
                )
            }
            onNavigationChanged?.invoke(dir.absolutePath, _state.value.navStack.serialize())
            refreshFolderSizes(entries)
            refreshIndexedSearch()
        }
    }

    fun loadSafTree(context: Context, treeUri: Uri, displayPath: String) {
        safTreeUri = treeUri
        safTreePath = displayPath
        // SAF trees have no java.io.File to walk: cancel any folder-size
        // walk and drop the local cache while browsing a SAF listing.
        folderSizeJob?.cancel()
        folderSizeJob = null
        _state.update { it.copy(isLoading = true, error = null, folderSizes = emptyMap()) }
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                SafRepository.listSafDirectory(
                    context,
                    treeUri,
                    displayPath,
                    _state.value.sortOrder,
                    _state.value.showHidden,
                )
            }
            _state.update {
                it.copy(
                    currentPath = displayPath,
                    entries = entries,
                    source = BrowseSource.SAF_TREE,
                    canGoUp = false, // SAF tree root has no parent inside the grant
                    isLoading = false,
                    archivePath = null,
                    archiveDir = "",
                    // WO-003: the index covers on-device files only — a SAF
                    // listing falls back to the live walk.
                    searchResults = null,
                    searchMode = SearchMode.LIVE,
                )
            }
        }
    }

    fun reload() {
        val current = _state.value
        if (current.source == BrowseSource.SAF_TREE) {
            // SAF listings are re-driven by MainActivity (it owns the tree
            // Uri permission). Nothing to refresh from here.
            return
        }
        if (current.source == BrowseSource.ARCHIVE) {
            // Re-listing re-opens through the cache, whose staleness check
            // re-opens the archive if the file changed on disk.
            val archiveFile = current.archivePath?.let(::File) ?: return
            loadArchiveDir(archiveFile, current.archiveDir)
            return
        }
        loadDirectory(File(current.currentPath))
    }

    /**
     * WO-004: lists [dirPath] inside [archiveFile] (`""` = archive root).
     * The [ArchiveCache] opens the archive lazily and re-opens it when the
     * file changed; a corrupt/unreadable archive surfaces as an error.
     */
    private fun loadArchiveDir(archiveFile: File, dirPath: String) {
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    archiveCache.getOrOpen(archiveFile)
                        .listChildren(dirPath, _state.value.sortOrder)
                }
            }
            result.onSuccess { entries ->
                _state.update {
                    it.copy(
                        currentPath = archiveDisplayPath(archiveFile, dirPath),
                        entries = entries,
                        source = BrowseSource.ARCHIVE,
                        canGoUp = true,
                        isLoading = false,
                        archivePath = archiveFile.absolutePath,
                        archiveDir = dirPath,
                        // WO-003: the index covers on-device files only.
                        searchResults = null,
                        searchMode = SearchMode.LIVE,
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = "Cannot open archive: ${e.message ?: e.javaClass.simpleName}",
                    )
                }
            }
        }
    }

    /** Display path for archive browsing: `/path/to.zip!/inner/dir`. */
    private fun archiveDisplayPath(archiveFile: File, dirPath: String): String =
        archiveFile.absolutePath + "!/" + dirPath

    fun navigateTo(entry: FileEntry) {
        val current = _state.value
        // WO-004: an archive opens for browsing like a directory — local
        // archives only (a SAF entry has no java.io.File; SAF archives are
        // a later WO). An archive inside an archive is refused explicitly.
        if (entry.isArchive) {
            if (current.source == BrowseSource.ARCHIVE) {
                _state.update { it.copy(error = "Nested archives are not supported.") }
                return
            }
            if (current.source == BrowseSource.SAF_TREE) {
                _state.update { it.copy(error = "Browsing archives inside a SAF folder is a later WO.") }
                return
            }
            loadArchiveDir(File(entry.path), "")
            return
        }
        if (!entry.isDirectory) return
        if (current.source == BrowseSource.ARCHIVE) {
            // In-archive directory: the entry path is an archive id —
            // split it back to archive file + in-archive path.
            val parsed = parseArchiveId(entry.path)
            if (parsed?.entryPath == null) {
                _state.update { it.copy(error = "Cannot resolve archive entry: ${entry.path}") }
                return
            }
            loadArchiveDir(File(parsed.archivePath), parsed.entryPath)
            return
        }
        if (current.source == BrowseSource.SAF_TREE) {
            // WO-001: SAF navigation stays at the picked root; descending into
            // SAF subfolders is WO-002 (tree-grant navigation). Local works now.
            _state.update { it.copy(error = "SAF subfolder navigation lands in WO-002.") }
            return
        }
        loadDirectory(File(entry.path))
    }

    fun navigateUp() {
        val current = _state.value
        if (current.source == BrowseSource.ARCHIVE) {
            val archiveFile = current.archivePath?.let(::File) ?: return
            if (current.archiveDir.isNotEmpty()) {
                // Parent directory inside the archive ("a/b" -> "a", "a" -> root).
                loadArchiveDir(archiveFile, current.archiveDir.substringBeforeLast('/', ""))
            } else {
                // Archive root: back to the local folder holding the file.
                loadDirectory(archiveFile.parentFile ?: File(DEFAULT_START_DIR))
            }
            return
        }
        if (current.source == BrowseSource.SAF_TREE) return
        // Back pops the visited-stack first (upstream DocumentStack
        // behaviour: Back returns to where you came from, not necessarily
        // the parent). With no stack history, fall back to the parent and
        // make it the stack top so a second Back keeps working.
        val stack = current.navStack
        if (stack.canGoBack) {
            val next = stack.pop()
            _state.update { it.copy(navStack = next) }
            loadDirectoryInternal(File(next.current!!), push = false)
            return
        }
        val parent = parentPathOf(current.currentPath) ?: return
        _state.update { it.copy(navStack = stack.replaceTop(parent)) }
        loadDirectoryInternal(File(parent), push = false)
    }

    fun setSortOrder(order: SortOrder) {
        _state.update { it.copy(sortOrder = order, entries = it.entries.sortedByOrder(order)) }
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        refreshIndexedSearch()
    }

    /**
     * WO-003: runs the current query against the index when it is ready
     * for the current folder (the index scope covers it), and falls back
     * to the live walk otherwise — the UI says which mode produced the
     * results ([BrowserUiState.searchMode]), never silently mixing them.
     * A blank query clears indexed results. Stale keystrokes are
     * discarded (the query must still match when the IO search lands).
     */
    private fun refreshIndexedSearch() {
        val query = _state.value.query
        val scope = _state.value.searchIndexScope
        val current = _state.value.currentPath
        if (query.isBlank() || scope == null || !isPathWithin(current, scope)) {
            if (_state.value.searchResults != null || _state.value.searchMode != SearchMode.LIVE) {
                _state.update { it.copy(searchResults = null, searchMode = SearchMode.LIVE) }
            }
            return
        }
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                searchIndex.search(query, SearchFilter(scopePath = current))
            }
            if (_state.value.query != query) return@launch // typed on meanwhile
            _state.update {
                it.copy(
                    searchResults = results.map { row -> row.toEntry() },
                    searchMode = SearchMode.INDEXED,
                )
            }
        }
    }

    /**
     * WO-003: builds (or rebuilds) the search index for the current local
     * folder, on Dispatchers.IO. Manual refresh only: what re-indexes and
     * when is Glenn's call (spec §6.2), so no automatic trigger is wired
     * — the index is a snapshot and the UI shows its build time. SAF and
     * archive listings are not indexed (on-device files only, spec §4.2).
     * A fresh build re-runs the active query against it, if any.
     */
    fun rebuildSearchIndex() {
        if (_state.value.source != BrowseSource.LOCAL) {
            _state.update { it.copy(error = "Search indexing covers local folders only.") }
            return
        }
        val dir = File(_state.value.currentPath)
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) { indexDirectory(dir, searchIndex) }
            _state.update {
                it.copy(
                    searchIndexScope = report.scopePath,
                    searchIndexBuiltAtEpochMs = searchIndex.builtAtEpochMs,
                )
            }
            refreshIndexedSearch()
        }
    }

    /**
     * WO-003: search suggestions as the user types (prefix match on
     * indexed names). The Screen does not render a suggestions row yet —
     * the seam is here for it; the UI half is a follow-up.
     */
    fun searchSuggestions(prefix: String, limit: Int = 8): List<String> =
        searchIndex.suggest(prefix, limit)

    /** Flips `showHidden`; returns the new value so the caller can persist it. */
    fun toggleShowHidden(): Boolean {
        _state.update { it.copy(showHidden = !it.showHidden) }
        // Turning hidden files ON needs a reload: the listing-time filter
        // dropped the dot-prefixed entries, so they are not in `entries`
        // to be un-hidden by the UI filter alone. Turning OFF needs no
        // reload — the UI filter hides them immediately. SAF listings are
        // re-driven by MainActivity, so reload() is a local-only no-op there.
        if (_state.value.showHidden) reload()
        return _state.value.showHidden
    }

    /**
     * REA pass 2 (AnExplorer, `1hakr/AnExplorer` @ `e856926`, Apache-2.0):
     * `showHidden` is a persistent setting upstream
     * (`provider/ExternalStorageProvider.updateSettings()` reads it from
     * settings on every listing), default off. Ours was transient — lost on
     * every process death. MainActivity now restores it at launch and
     * persists each toggle; the ViewModel itself stays Context-free.
     * Turning hidden files ON reloads a local listing so the dot-prefixed
     * entries (dropped at listing time) come back; a SAF listing picks the
     * change up on its next load (MainActivity re-drives SAF listings).
     */
    fun setShowHidden(showHidden: Boolean) {
        _state.update { it.copy(showHidden = showHidden) }
    }

    /**
     * Opt-in per-row folder sizes (WO-006; REA pass 2 §3.4, AnExplorer
     * `directory/FolderSizeAsyncTask.java` + `misc/Utils.java`). Default
     * off, like upstream `showFolderSize`. Turning it on starts one
     * cancellable walk per directory in the current local listing;
     * turning it off cancels the walk and clears the cache. SAF listings
     * are skipped: a SAF tree has no `java.io.File` to walk.
     */
    fun toggleShowFolderSizes() {
        val enabled = !_state.value.showFolderSizes
        _state.update { it.copy(showFolderSizes = enabled) }
        if (enabled && _state.value.source == BrowseSource.LOCAL) {
            refreshFolderSizes(_state.value.entries)
        } else {
            folderSizeJob?.cancel()
            folderSizeJob = null
            _state.update { it.copy(folderSizes = emptyMap()) }
        }
    }

    /**
     * Walks each directory in [entries] on Dispatchers.IO, one at a time,
     * and records each result in [BrowserUiState.folderSizes] keyed by
     * path. Cancellation: the previous walk is cancelled on every reload
     * and on toggle-off, and [directorySize] aborts mid-walk when the job
     * is cancelled (upstream `CancellationSignal` equivalent). Stale
     * guard: a result is applied only if its path is still in the current
     * listing — the Compose equivalent of upstream's `mSizeView.getTag()
     * == this` check, which stops a recycled row from showing another
     * folder's size.
     */
    private fun refreshFolderSizes(entries: List<FileEntry>) {
        folderSizeJob?.cancel()
        folderSizeJob = null
        if (!_state.value.showFolderSizes) {
            _state.update { it.copy(folderSizes = emptyMap()) }
            return
        }
        val dirs = entries.filter { it.isDirectory }
        if (dirs.isEmpty()) return
        folderSizeJob = viewModelScope.launch {
            for (entry in dirs) {
                val size = withContext(Dispatchers.IO) {
                    directorySize(File(entry.path)) { !isActive }
                } ?: break // cancelled mid-walk
                if (_state.value.entries.none { it.path == entry.path }) break
                _state.update { it.copy(folderSizes = it.folderSizes + (entry.path to size)) }
            }
        }
    }

    fun rename(entry: FileEntry, newName: String) {
        if (isSafListing()) {
            _state.update { it.copy(error = "Renaming inside a SAF folder lands in WO-002.") }
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                renameEntry(File(entry.path), newName)
            }
            when (result) {
                FileOpResult.Success -> reload()
                is FileOpResult.Failure -> _state.update { it.copy(error = result.reason) }
            }
        }
    }

    fun delete(entry: FileEntry) {
        if (isSafListing()) {
            _state.update { it.copy(error = "Deleting inside a SAF folder lands in WO-002.") }
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { deleteEntry(File(entry.path)) }
            when (result) {
                FileOpResult.Success -> reload()
                is FileOpResult.Failure -> _state.update { it.copy(error = result.reason) }
            }
        }
    }

    /** Copies a local entry into a SAF destination folder picked by the user. */
    fun copyToSaf(resolver: ContentResolver, entry: FileEntry, destDir: DocumentFile) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SafOperations.copyLocalFileToSaf(resolver, File(entry.path), destDir)
            }
            when (result) {
                FileOpResult.Success -> _state.update { it.copy(error = null) }
                is FileOpResult.Failure -> _state.update { it.copy(error = result.reason) }
            }
        }
    }

    /** Moves a local entry into a SAF destination folder picked by the user. */
    fun moveToSaf(resolver: ContentResolver, entry: FileEntry, destDir: DocumentFile) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SafOperations.moveLocalFileToSaf(resolver, File(entry.path), destDir)
            }
            when (result) {
                FileOpResult.Success -> reload()
                is FileOpResult.Failure -> _state.update { it.copy(error = result.reason) }
            }
        }
    }

    /**
     * WO-004: extracts a local ZIP archive into a sibling folder named
     * after the archive without its extension (`photos.zip` ->
     * `photos/`). The extractor is fail-closed: a single unsafe entry or
     * an existing destination folder fails the whole extraction and
     * nothing is written. Local listings only — SAF archives are a later
     * WO, and archives inside archives are refused.
     */
    fun extractArchive(entry: FileEntry) {
        if (!entry.isArchive || _state.value.source != BrowseSource.LOCAL) {
            _state.update { it.copy(error = "Only local ZIP archives can be extracted.") }
            return
        }
        val archiveFile = File(entry.path)
        val destDir = File(archiveFile.parentFile, archiveFile.nameWithoutExtension)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ArchiveExtractor.extractArchive(archiveFile, destDir)
            }
            when (result) {
                FileOpResult.Success -> reload()
                is FileOpResult.Failure -> _state.update { it.copy(error = result.reason) }
            }
        }
    }

    /** Copies/moves a local entry into a local destination folder. */
    fun copyOrMoveLocal(entry: FileEntry, destDir: File, move: Boolean) {
        if (isSafListing()) {
            _state.update { it.copy(error = "Local copy/move needs a local listing.") }
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (move) moveEntry(File(entry.path), destDir)
                else copyEntry(File(entry.path), destDir)
            }
            when (result) {
                FileOpResult.Success -> reload()
                is FileOpResult.Failure -> _state.update { it.copy(error = result.reason) }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    /**
     * WO-002: replaces the re-derived grant list (from MainActivity, which
     * owns the `ContentResolver`). Called on launch and after every new
     * tree pick; the grants are never stored by us.
     */
    fun setSafGrants(grants: List<SafGrant>) {
        _state.update { it.copy(safGrants = grants) }
    }

    /**
     * WO-002: re-opens a previously granted SAF tree without re-picking.
     * The grant's Uri is already persisted, so this is just [loadSafTree]
     * with the stored Uri; the display name falls back to the tree
     * document id when the provider gives none.
     */
    fun openSafGrant(context: Context, grant: SafGrant) {
        loadSafTree(context, SafGrantRehydration.parseGrantUri(grant), grant.displayName ?: grant.treeDocumentId)
    }

    /**
     * REA pass 2 (AnExplorer `fragment/MoveFragment.java` +
     * `DocumentsActivity.MoveTask`): stages [entry] for a paste into
     * whichever directory the user navigates to next. [move] is upstream's
     * `deleteAfter` flag (true = move, false = copy). Staging a second
     * entry replaces the first. SAF listings cannot stage: the paste
     * target must be a local directory (local copy/move is
     * [copyOrMoveLocal]).
     */
    fun stageCopyOrMove(entry: FileEntry, move: Boolean) {
        if (isSafListing()) {
            _state.update { it.copy(error = "Staging a copy/move needs a local listing.") }
            return
        }
        _state.update { it.copy(pendingOp = stagePendingOp(entry, move), error = null) }
    }

    /** Cancels a staged (not yet running) paste; the entry is untouched. */
    fun cancelPendingOp() {
        _state.update { it.copy(pendingOp = null, pendingConflict = null) }
    }

    /**
     * WO-002: pastes the staged entry into the current local directory.
     * While the run is in progress the paste bar shows progress instead of
     * Paste (upstream `MoveFragment.setPending`). Success clears the op and
     * reloads; failure keeps the staged op (so the user can retry or
     * cancel) and reports the reason. A running paste cannot be
     * cancelled — upstream has no cancellation either.
     *
     * Conflict path: when the destination entry already exists, the paste
     * does NOT fail — it posts the conflict to [BrowserUiState.pendingConflict]
     * and waits for the user's decision ([resolvePendingConflict] /
     * [cancelPendingConflict]). The job never blocks on the dialog; the
     * dialog is state, answered asynchronously (spec §5). A staged copy
     * pasted into the folder it already lives in takes the Duplicate
     * path ([duplicateEntry]) with no dialog at all (spec §3).
     */
    fun executePendingOp() {
        val op = _state.value.pendingOp ?: return
        if (op.inProgress) return
        if (isSafListing()) {
            _state.update { it.copy(error = "Pasting into a SAF folder lands in WO-002.") }
            return
        }
        val destDir = File(_state.value.currentPath)
        val source = File(op.entry.path)
        conflictSession.clear()
        // Same-destination Duplicate path (spec §3): a staged copy pasted
        // into the folder it already lives in duplicates under a free
        // name — not a conflict, no dialog.
        if (!op.move && source.parentFile?.absolutePath == destDir.absolutePath) {
            _state.update { it.copy(pendingOp = op.markInProgress(), error = null) }
            viewModelScope.launch {
                val result = withContext(Dispatchers.IO) { duplicateEntry(source) }
                when (result) {
                    FileOpResult.Success -> {
                        _state.update { it.copy(pendingOp = null) }
                        reload()
                    }
                    is FileOpResult.Failure -> _state.update {
                        it.copy(pendingOp = op.markFailed(), error = result.reason)
                    }
                }
            }
            return
        }
        _state.update { it.copy(pendingOp = op.markInProgress(), error = null) }
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                conflictInfoFor(source, destDir, op.move)
            }
            if (info == null) {
                // No conflict: the plain fail-closed path, unchanged.
                val result = withContext(Dispatchers.IO) {
                    if (op.move) moveEntry(source, destDir)
                    else copyEntry(source, destDir)
                }
                when (result) {
                    FileOpResult.Success -> {
                        _state.update { it.copy(pendingOp = null) }
                        reload()
                    }
                    is FileOpResult.Failure -> _state.update {
                        it.copy(pendingOp = op.markFailed(), error = result.reason)
                    }
                }
                return@launch
            }
            // A remembered apply-to-all decision answers without asking.
            // Single-file pastes clear the session above, so this branch
            // is the multi-file engine's hook, not a live path today.
            val remembered = conflictSession.decisionFor(info)
            if (remembered != null) {
                applyConflictDecision(
                    op, destDir,
                    ConflictDecision(remembered, applyToAll = true),
                )
                return@launch
            }
            // Ask the user: dialog state; the op stays staged (not running).
            _state.update { it.copy(pendingOp = op.markFailed(), pendingConflict = info) }
        }
    }

    /**
     * WO-002: runs the user's answer to a pending paste conflict. The
     * decision is recorded in the apply-to-all memory ([conflictSession])
     * when it carries apply-to-all; the dialog closes immediately and the
     * decision executes on Dispatchers.IO. Applied/Skipped clears the op
     * and reloads; a failed decision keeps the staged op and reports why.
     */
    fun resolvePendingConflict(decision: ConflictDecision) {
        if (_state.value.pendingConflict == null) return
        val op = _state.value.pendingOp ?: return
        conflictSession.remember(decision)
        val destDir = File(_state.value.currentPath)
        _state.update {
            it.copy(pendingConflict = null, pendingOp = op.markInProgress(), error = null)
        }
        applyConflictDecision(op, destDir, decision)
    }

    /** WO-002: executes one decided conflict outcome for a staged paste. */
    private fun applyConflictDecision(op: PendingOp, destDir: File, decision: ConflictDecision) {
        val source = File(op.entry.path)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                executeConflictDecision(source, destDir, decision, op.move)
            }
            when (result) {
                ConflictApplyResult.Applied, ConflictApplyResult.Skipped -> {
                    _state.update { it.copy(pendingOp = null) }
                    reload()
                }
                is ConflictApplyResult.Failed -> _state.update {
                    it.copy(pendingOp = op.markFailed(), error = result.reason)
                }
            }
        }
    }

    /**
     * WO-002: dismisses the conflict dialog without deciding. The staged
     * paste stays (the user can retry or cancel it from the paste bar);
     * nothing is copied, moved, or overwritten.
     */
    fun cancelPendingConflict() {
        _state.update { it.copy(pendingConflict = null) }
    }

    // -- WO-009: Termux shell hand-off (spec docs/blueprint/wo-009-termux-shell.md). --
    // Termux does NOT give root (own UID, no rooting) — this is a hand-off,
    // not a D2-root decision, and grants no privileged file access.

    /**
     * Records Termux availability from MainActivity's package/permission
     * probe. A Ready state survives a re-probe (only a probe answer moves
     * it); anything else is Absent / InstalledUnconfigured.
     */
    fun setTermuxAvailability(installed: Boolean, permissionGranted: Boolean) {
        _state.update {
            it.copy(
                termuxState = when {
                    !installed -> TermuxState.ABSENT
                    !permissionGranted -> TermuxState.INSTALLED_UNCONFIGURED
                    it.termuxState == TermuxState.READY -> TermuxState.READY
                    else -> TermuxState.INSTALLED_UNCONFIGURED
                },
            )
        }
    }

    /**
     * Receives a RUN_COMMAND result (via [TermuxResultBus]). Probe results
     * drive the availability state machine; preset results land in
     * [BrowserUiState.termuxLastResult] for the result dialog.
     */
    fun setTermuxResult(requestCode: Int, result: TermuxCommandResult) {
        if (requestCode == TermuxIntegration.PROBE_REQUEST_CODE) {
            _state.update { it.copy(termuxState = TermuxIntegration.parseProbeResult(result)) }
            return
        }
        _state.update { it.copy(termuxLastResult = result) }
    }

    /** Reports a dispatch failure (e.g. `SecurityException` on `startService`). */
    fun reportTermuxDispatchFailure(message: String) {
        _state.update { it.copy(error = "Termux dispatch failed: $message") }
    }

    /** Closes the Termux setup checklist dialog. */
    fun clearTermuxSetup() {
        _state.update { it.copy(termuxShowSetup = false) }
    }

    /** Clears the last preset result dialog. */
    fun clearTermuxResult() {
        _state.update { it.copy(termuxLastResult = null) }
    }

    /** Clears a one-shot Termux notice. */
    fun clearTermuxNotice() {
        _state.update { it.copy(termuxNotice = null) }
    }

    /**
     * "Open terminal here" (spec §2.1): a foreground RUN_COMMAND whose
     * workdir is the current local folder and whose command is the shell.
     * Non-Ready states open the setup checklist instead of dispatching —
     * never a crash, never a silent no-op (spec §6.2). SAF/archive
     * listings are refused (Termux needs a local path it can see).
     */
    fun openTerminalHere() {
        if (_state.value.source != BrowseSource.LOCAL) {
            _state.update { it.copy(error = "Open terminal here needs a local folder.") }
            return
        }
        if (_state.value.termuxState != TermuxState.READY) {
            _state.update { it.copy(termuxShowSetup = true) }
            return
        }
        val workdir = _state.value.currentPath
        TermuxIntegration.openTerminalHereRequest(workdir)
            .onSuccess { request ->
                onRunTermuxCommand?.invoke(request)
                    ?: _state.update {
                        it.copy(error = "Termux dispatcher is not attached (MainActivity).")
                    }
            }
            .onFailure { e ->
                _state.update { it.copy(error = e.message ?: "Could not open terminal here.") }
            }
    }

    /**
     * Stages a preset for user confirmation: the dialog shows the exact
     * command line first; nothing runs until [confirmTermuxPreset].
     * A preset that needs a host (the v1 catalog's ssh/rsync suggestions —
     * Glenn's call) fails here with that reason instead of running.
     * Non-Ready states open the setup checklist instead.
     */
    fun requestTermuxPreset(preset: TermuxPreset, selection: List<FileEntry>) {
        if (_state.value.termuxState != TermuxState.READY) {
            _state.update { it.copy(termuxShowSetup = true) }
            return
        }
        val paths = selection.map { it.path }
        TermuxIntegration.previewCommandLine(preset, paths)
            .onSuccess { line ->
                _state.update {
                    it.copy(
                        termuxPendingPreset = preset,
                        termuxPendingSelection = paths,
                        termuxConfirmCommandLine = line,
                    )
                }
            }
            .onFailure { e ->
                _state.update { it.copy(error = e.message ?: "Preset cannot run.") }
            }
    }

    /** Runs the confirmed preset (exact command line already shown). */
    fun confirmTermuxPreset() {
        val preset = _state.value.termuxPendingPreset ?: return
        val selection = _state.value.termuxPendingSelection
        val workdir = TermuxIntegration.resolveWorkdir(
            preset.workdirRule, _state.value.currentPath, selection,
        )
        _state.update {
            it.copy(
                termuxPendingPreset = null,
                termuxPendingSelection = emptyList(),
                termuxConfirmCommandLine = null,
            )
        }
        TermuxIntegration.buildRunCommandRequest(preset, selection, workdir)
            .onSuccess { request ->
                onRunTermuxCommand?.invoke(request)
                    ?: _state.update {
                        it.copy(error = "Termux dispatcher is not attached (MainActivity).")
                    }
            }
            .onFailure { e ->
                _state.update { it.copy(error = e.message ?: "Preset cannot run.") }
            }
    }

    /** Cancels a preset confirmation; nothing runs. */
    fun cancelTermuxPreset() {
        _state.update {
            it.copy(
                termuxPendingPreset = null,
                termuxPendingSelection = emptyList(),
                termuxConfirmCommandLine = null,
            )
        }
    }

    /**
     * Share-to-Termux-home (spec §2.3): copies a local file into the
     * public Downloads folder, which Termux reaches as
     * `~/storage/shared/Download/<name>` (after `termux-setup-storage`).
     * Whether Termux appears as an `ACTION_SEND` target is unverified
     * (spec §6.7) — the share sheet is NOT the mechanism here. Local
     * files only; directories and SAF entries are refused. Fail-closed
     * on an existing destination file.
     */
    fun shareToTermuxHome(entry: FileEntry) {
        if (entry.isDirectory || _state.value.source != BrowseSource.LOCAL) {
            _state.update { it.copy(error = "Only local files can be shared to Termux home.") }
            return
        }
        val sharedDir = File(DEFAULT_START_DIR, "Download")
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (!sharedDir.isDirectory) sharedDir.mkdirs()
                copyEntry(File(entry.path), sharedDir)
            }
            when (result) {
                FileOpResult.Success -> _state.update {
                    it.copy(
                        termuxNotice = "Shared to Termux home via " +
                            TermuxIntegration.termuxSharedPath(
                                TermuxIntegration.sharedStoragePathFor(entry.name),
                            ) + " — in Termux, run termux-setup-storage first " +
                            "if ~/storage is missing.",
                    )
                }
                is FileOpResult.Failure -> _state.update { it.copy(error = result.reason) }
            }
        }
    }

    /**
     * D3 (decided 6 Dec 2026, re-pointed to Documents 6 Dec 2026 ~22:13
     * after Glenn reversed the root lock): jump to the shared GGUF store
     * ([GGUF_STORE_DIR], Documents/.Sovereign_GGUFs, canonical).
     * Browse-only entry point: the folder opens as an ordinary local
     * folder, and the shortcut is visible without turning on hidden
     * files. NO model management — no listing models specially, no
     * load/delete/verify/download; that is the AI apps' job.
     */
    fun openGgufStore() {
        val dir = File(GGUF_STORE_DIR)
        if (dir.isDirectory && dir.canRead()) {
            loadDirectory(dir)
        } else {
            _state.update { it.copy(error = GGUF_STORE_MISSING) }
        }
    }

    // PRO-GATE STUB (D1, decided 6 Dec 2026). Free + 10-day trial of Pro,
    // two flavors (free / pro, see app/build.gradle.kts). The trial clock
    // is TrialClock.kt (pure JVM, unit-tested); MainActivity renders the
    // indicator from it. NO Pro feature is gated on anything yet, and no
    // purchase is verified anywhere in this build: Play Billing / license
    // verification is a later WO. When a Pro feature lands, its check goes
    // here (flavor == pro OR trial active) — not inline in the UI.

    private fun isSafListing(): Boolean = _state.value.source == BrowseSource.SAF_TREE

    companion object {
        /** Start at shared internal storage root when it is readable. */
        const val DEFAULT_START_DIR = "/storage/emulated/0"

        /** Shared GGUF store (D3): Documents/.Sovereign_GGUFs, canonical (root withdrawn 6 Dec 2026 ~22:13). */
        const val GGUF_STORE_DIR = "/storage/emulated/0/Documents/.Sovereign_GGUFs"

        /** Shown when the GGUF store folder does not exist (yet). */
        const val GGUF_STORE_MISSING =
            "Shared GGUF store folder not found — AI apps create it on first model download."
    }
}
