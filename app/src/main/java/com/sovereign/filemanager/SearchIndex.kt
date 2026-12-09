package com.sovereign.filemanager

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * WO-003 on-device search index (spec `docs/blueprint/wo-003-fts4-index.md`,
 * REA pass 2 worker D). Pure JVM — no Android imports — so the index and
 * query logic are covered by the JVM gate.
 *
 * Merged design (Files by Google §3.8 + FX §3.10, both ideas-only):
 * - `files` (master table, FX shape): one row per indexed file — parent id
 *   (tree link), path, name (lowercased at index time), extension, type,
 *   kind, media type, size, last-modified, md5, index state, timestamp.
 *   The UI reads this table; it is also the WO-006 duplicate source
 *   (group by md5).
 * - `file_search_fts` (virtual full-text table, FbG shape): the searchable
 *   text per file — relative path, name, media metadata (title / artist /
 *   album where known), content, keyword — backed by the master table.
 * - `file_content` (content table, FbG shape): per-file extracted text,
 *   aggregated into the index. Populated second, after the filename index
 *   works — content extraction is a stretch goal, not a day-one
 *   requirement, and is NOT built here.
 * - Sync triggers (FbG shape): insert / update / delete triggers on the
 *   master table keep the full-text table in step.
 *
 * Two layers in this file:
 * 1. [SearchIndexSchema] — the SQLite DDL for the Android store (v1 + the
 *    v2 migration). Strings only: there is no SQLite on this VM, so the
 *    store itself is NOT built here.
 * 2. [SearchIndex] — the in-memory engine implementing the same v1
 *    semantics (lowercased names, hidden excluded at index time,
 *    parent-linked tree, per-row index state, md5 column, filters,
 *    suggestions, rebuildable from the master rows). This is what the
 *    ViewModel wires into the search path today; the SQLite store
 *    replaces this engine behind the same query seams when it lands.
 *
 * Versioned migration (spec §4.3):
 * - v1 (this build): filename + metadata index only (path, name, media
 *   metadata columns present but empty — no MediaStore source yet, spec
 *   open decision 7); no stemming, no content table rows. Replaces the
 *   live walk for name search when the index is ready.
 * - v2 (not built): Porter stemming + content column + keyword column +
 *   content table. The migration rebuilds the virtual table (drop and
 *   recreate with the new tokenizer and columns) and creates the content
 *   table; the master table is untouched. The migration path is part of
 *   the v1 design: the index must be rebuildable from the master table at
 *   any time ([SearchIndex.rebuild]) — because v2 rebuilds it and because
 *   a corrupt index must be recoverable the same way.
 *
 * Indexing rules (spec §4.2, carried over from both upstreams):
 * - Names are lowercased at index time (FX); search is case-insensitive
 *   by construction.
 * - Hidden files are excluded at index time (FX) — they never enter the
 *   index. This matches our dot-prefix hidden rule ([FileEntry.isHidden]).
 * - The index covers on-device files only (FX). SAF trees, root, and any
 *   future cloud location are searched live, not indexed.
 * - Indexing is incremental via the per-row index state (FX), not a full
 *   re-walk per query.
 * - Live fallback: while the index is building, or for locations outside
 *   it, search falls back to the current live walk. The UI says which mode
 *   produced the results ([SearchMode]), never silently mixing them.
 *
 * OPEN DECISIONS (Glenn's call — not settled here, see spec §6):
 * 1. Store: Room or raw SQLite? The DDL below is the contract either
 *    store implements; the trigger/migration code differs completely
 *    between the two. The in-memory engine is the v1 stand-in.
 * 2. What re-indexes, and when? The shipped trigger is MANUAL refresh
 *    only (the user taps "Build search index"); file-observer-driven,
 *    scan-on-browse, scheduled, or manual-refresh-as-policy is undecided.
 *    The index is a snapshot: it goes stale after copies/moves/deletes
 *    until rebuilt, and the UI shows its build time so staleness is
 *    visible instead of silent.
 * 3. Content-table scope: all text files, or a subset (size-capped?
 *    type allowlist?)? Not built; content extraction must stream, with a
 *    size cap — whole-file-in-memory search (Total Commander §3.7) is
 *    explicitly not adopted.
 * 4. Stemmer: Porter only (v2), or Porter + exact-token matching? v1 has
 *    no stemming at all.
 * 5. What counts as "hidden" for exclusion: dot-prefix only (our current
 *    rule) — shipped. The stored per-path hidden list question belongs
 *    with the hidden-folders work.
 * 6. Index location and lifecycle: app-private storage; rebuilds from
 *    scratch on reinstall; whether the user can clear or disable the
 *    index (a privacy control worth offering) is undecided.
 * 7. Media metadata columns: title / artist / album ship empty in v1
 *    (no MediaStore source wired); filled in v2 or when a source lands.
 */

/** Which mode produced the search results shown in the UI. */
enum class SearchMode {
    /** Results came from the index ([SearchIndex]). */
    INDEXED,

    /** Results came from the live walk (index not ready / out of scope). */
    LIVE,
}

/** Per-row indexing state (FX `index_state` column). */
enum class IndexState {
    /** Row is queued for (re-)indexing. */
    PENDING,

    /** Row is indexed and fresh as of the last build. */
    INDEXED,

    /** Row is known-stale (file changed since it was indexed). */
    STALE,
}

/**
 * One master-table row. The name is stored lowercased ([name]); the
 * original-case name survives in [displayName] for display and for
 * suggestions. [parentId] links into the tree (`0` = no parent / scope
 * root). [md5] is null for directories and for files above
 * [MD5_MAX_BYTES] (see below).
 */
data class IndexedFile(
    val id: Long,
    val parentId: Long,
    val path: String,
    /** Lowercased at index time — search is case-insensitive by construction. */
    val name: String,
    /** Original-case name, for display and suggestions. */
    val displayName: String,
    val extension: String,
    /** MIME major type (`image`, `video`, `audio`, `text`, …) or `directory`. */
    val type: String,
    /** File kind: the lowercase extension ("" for directories). */
    val kind: String,
    /** Media metadata (title / artist / album) — empty in v1 (open decision 7). */
    val mediaTitle: String? = null,
    val mediaArtist: String? = null,
    val mediaAlbum: String? = null,
    val sizeBytes: Long,
    val lastModifiedEpochMs: Long,
    val md5: String?,
    val indexState: IndexState = IndexState.INDEXED,
    val indexedAtEpochMs: Long = 0L,
) {
    companion object {
        fun fromEntry(
            entry: FileEntry,
            id: Long,
            parentId: Long,
            md5: String?,
            indexedAtEpochMs: Long,
        ): IndexedFile = IndexedFile(
            id = id,
            parentId = parentId,
            path = entry.path,
            name = entry.name.lowercase(Locale.US),
            displayName = entry.name,
            extension = entry.extension,
            type = if (entry.isDirectory) "directory"
            else entry.mimeType?.substringBefore('/') ?: "unknown",
            kind = entry.extension,
            sizeBytes = entry.sizeBytes,
            lastModifiedEpochMs = entry.lastModifiedEpochMs,
            md5 = md5,
            indexState = IndexState.INDEXED,
            indexedAtEpochMs = indexedAtEpochMs,
        )
    }

    /** Resolves an indexed row back to a displayable entry (spec §4.4). */
    fun toEntry(): FileEntry = FileEntry(
        name = displayName,
        path = path,
        isDirectory = type == "directory",
        sizeBytes = sizeBytes,
        lastModifiedEpochMs = lastModifiedEpochMs,
    )
}

/** Search filters (both upstreams agree): name × type × size × kind + scope. */
data class SearchFilter(
    /** "Search inside this folder": only rows under this path (subtree). */
    val scopePath: String? = null,
    /** MIME major type (`image`, `video`, …) or null for any. */
    val type: String? = null,
    /** File kind (extension, lowercase) or null for any. */
    val kind: String? = null,
    val minSizeBytes: Long? = null,
    val maxSizeBytes: Long? = null,
    val modifiedAfterEpochMs: Long? = null,
    val modifiedBeforeEpochMs: Long? = null,
)

/** One indexed-search response: the ranked rows plus the mode that produced them. */
data class SearchResponse(
    val results: List<IndexedFile>,
    val mode: SearchMode,
    /** Epoch ms the index was built, or null for a live response. */
    val indexBuiltAtEpochMs: Long?,
    val scopePath: String?,
)

/** Result of one [indexDirectory] run. */
data class IndexReport(
    val indexed: Int,
    /** Rows under the scope that no longer exist on disk and were removed. */
    val removed: Int,
    /** Hidden files/dirs skipped (never enter the index). */
    val skippedHidden: Int,
    val scopePath: String,
)

/**
 * Files at or above this size get no md5 at index time (their [IndexedFile.md5]
 * stays null, so they never join a duplicate group). Streaming a hash of a
 * multi-GB video on every rebuild is a battery/storage cost with no
 * duplicate-finding payoff at that scale. Tuning knob, not a spec decision:
 * raise it, or hash lazily, when the duplicate finder (WO-006) lands.
 */
const val MD5_MAX_BYTES: Long = 512L * 1024L * 1024L

/** Lowercase alphanumeric-ish tokens of [text] (Unicode letters + digits). */
fun tokenize(text: String): List<String> =
    text.lowercase(Locale.US)
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.isNotEmpty() }

/** Distinct query tokens, lowercased. */
fun searchTokens(query: String): List<String> = tokenize(query).distinct()

/** Streaming MD5 hex of [file] (never reads the whole file into memory). */
fun md5Hex(file: File): String {
    val digest = MessageDigest.getInstance("MD5")
    FileInputStream(file).use { input ->
        val buffer = ByteArray(64 * 1024)
        var read: Int
        while (input.read(buffer).also { read = it } != -1) {
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/**
 * The SQLite DDL for the Android store (v1 + the v2 migration) — the
 * contract either store (Room or raw SQLite, open decision 1) implements.
 * Strings only: there is no SQLite on this VM, so this DDL is NOT executed
 * here and NOT covered by the JVM gate beyond the shape assertions in
 * [SearchIndexTest]; the laptop/CI Gradle gate must confirm it against a
 * real SQLite. The schema shapes are described in words in the spec (§4.1);
 * the actual `CREATE TABLE` statements below are ours to write.
 */
object SearchIndexSchema {
    /** Schema version of this DDL (v1: filename + metadata, no stemming). */
    const val VERSION: Int = 1

    /** Master table (FX shape). */
    val CREATE_FILES: String = """
        CREATE TABLE IF NOT EXISTS files (
          id INTEGER PRIMARY KEY,
          parent_id INTEGER NOT NULL DEFAULT 0,
          path TEXT NOT NULL UNIQUE,
          name TEXT NOT NULL,
          extension TEXT NOT NULL DEFAULT '',
          type TEXT NOT NULL DEFAULT 'unknown',
          kind TEXT NOT NULL DEFAULT '',
          media_title TEXT,
          media_artist TEXT,
          media_album TEXT,
          size_bytes INTEGER NOT NULL DEFAULT 0,
          last_modified_ms INTEGER NOT NULL DEFAULT 0,
          md5 TEXT,
          index_state TEXT NOT NULL DEFAULT 'INDEXED',
          indexed_at_ms INTEGER NOT NULL DEFAULT 0
        )
    """.trimIndent()

    /**
     * Virtual full-text table, v1 (FbG shape, external-content: the index
     * stores searchable text, the master table owns the file records).
     * v1 tokenizes with `unicode61` (no stemming); v2 switches to
     * `porter` (see [CREATE_FTS_V2]) and adds the content + keyword
     * columns.
     */
    val CREATE_FTS_V1: String = """
        CREATE VIRTUAL TABLE IF NOT EXISTS file_search_fts USING fts4(
          content="files",
          relative_path, name, media_title, media_artist, media_album,
          tokenize=unicode61
        )
    """.trimIndent()

    /** v2 migration: rebuild the virtual table with Porter stemming + content/keyword. */
    val CREATE_FTS_V2: String = """
        CREATE VIRTUAL TABLE IF NOT EXISTS file_search_fts USING fts4(
          content="files",
          relative_path, name, media_title, media_artist, media_album,
          content, keyword,
          tokenize=porter
        )
    """.trimIndent()

    /** Content table (FbG shape, v2): per-file extracted text, aggregated into the index. */
    val CREATE_CONTENT: String = """
        CREATE TABLE IF NOT EXISTS file_content (
          id INTEGER PRIMARY KEY,
          file_id INTEGER NOT NULL REFERENCES files(id) ON DELETE CASCADE,
          chunk_index INTEGER NOT NULL DEFAULT 0,
          text TEXT NOT NULL DEFAULT ''
        )
    """.trimIndent()

    /** Sync triggers (FbG shape): the index never goes stale relative to the master table. */
    val TRIGGER_INSERT: String = """
        CREATE TRIGGER IF NOT EXISTS files_ai AFTER INSERT ON files BEGIN
          INSERT INTO file_search_fts(docid, relative_path, name, media_title, media_artist, media_album)
          VALUES (new.id, new.path, new.name, new.media_title, new.media_artist, new.media_album);
        END
    """.trimIndent()

    val TRIGGER_UPDATE: String = """
        CREATE TRIGGER IF NOT EXISTS files_au AFTER UPDATE ON files BEGIN
          UPDATE file_search_fts SET relative_path = new.path, name = new.name,
            media_title = new.media_title, media_artist = new.media_artist,
            media_album = new.media_album WHERE docid = new.id;
        END
    """.trimIndent()

    val TRIGGER_DELETE: String = """
        CREATE TRIGGER IF NOT EXISTS files_ad AFTER DELETE ON files BEGIN
          DELETE FROM file_search_fts WHERE docid = old.id;
        END
    """.trimIndent()

    /** All v1 statements, in creation order. */
    val v1Statements: List<String> =
        listOf(CREATE_FILES, CREATE_FTS_V1, TRIGGER_INSERT, TRIGGER_UPDATE, TRIGGER_DELETE)
}

/**
 * The in-memory v1 index: master rows + FTS token matching with the same
 * semantics the SQLite store will implement ([SearchIndexSchema]). Not
 * thread-safe; the ViewModel confines it to Dispatchers.IO.
 */
class SearchIndex {

    private val rows = LinkedHashMap<String, IndexedFile>()
    private var nextId = 1L

    /** Number of indexed rows. */
    val rowCount: Int get() = rows.size

    /** Epoch ms the index was last (re)built, or null when never built. */
    var builtAtEpochMs: Long? = null
        private set

    /** Records a (re)build time (used by [indexDirectory] after a walk). */
    fun markBuilt(epochMs: Long = System.currentTimeMillis()) {
        builtAtEpochMs = epochMs
    }

    /** True when [path] has an indexed row. */
    fun contains(path: String): Boolean = rows.containsKey(path)

    /** Rows in each index state (FX `index_state` column). */
    fun countByState(state: IndexState): Int = rows.values.count { it.indexState == state }

    /** All indexed paths (scope bookkeeping for the ViewModel). */
    fun paths(): Set<String> = rows.keys.toSet()

    /**
     * Indexes one entry. Hidden entries (dot-prefix names) never enter the
     * index — they return null instead of a row. Re-indexing the same path
     * updates the row in place (same id, fresh values); the row count does
     * not grow.
     */
    fun upsertEntry(entry: FileEntry, parentId: Long = 0L, md5: String? = null): IndexedFile? {
        if (entry.isHidden) return null
        val existing = rows[entry.path]
        val id = existing?.id ?: nextId++
        val row = IndexedFile.fromEntry(
            entry, id, parentId, md5,
            indexedAtEpochMs = System.currentTimeMillis(),
        )
        rows[entry.path] = row
        return row
    }

    /** Indexes one file on disk (streams its md5 when it fits under [MD5_MAX_BYTES]). */
    fun upsertFile(file: File, parentId: Long = 0L): IndexedFile? {
        if (file.name.startsWith(".")) return null
        val md5 = if (file.isDirectory || file.length() > MD5_MAX_BYTES) null
        else runCatching { md5Hex(file) }.getOrNull()
        return upsertEntry(FileRepository.toEntry(file), parentId, md5)
    }

    /** Removes one row (trigger-equivalent for a delete). */
    fun remove(path: String): Boolean = rows.remove(path) != null

    /** Removes every row under [dirPath] (subtree delete, path-boundary aware). */
    fun removeUnder(dirPath: String): Int {
        val clean = dirPath.trimEnd('/')
        val doomed = rows.keys.filter { it == clean || it.startsWith("$clean/") }
        doomed.forEach { rows.remove(it) }
        return doomed.size
    }

    /** Marks one row stale (file changed since it was indexed). */
    fun markStale(path: String) {
        rows[path]?.let { rows[path] = it.copy(indexState = IndexState.STALE) }
    }

    /** Drops every row (migration / corrupt-index recovery starts here). */
    fun clear() {
        rows.clear()
        nextId = 1L
        builtAtEpochMs = null
    }

    /**
     * Rebuilds the index from the master rows: drops all rows and
     * re-indexes [entries] (the v2 migration path and the corrupt-index
     * recovery path — the master table is untouched, only the index is
     * rebuilt). Hidden entries are skipped, as at index time.
     */
    fun rebuild(entries: List<FileEntry>, builtAtEpochMs: Long = System.currentTimeMillis()) {
        clear()
        entries.forEach { upsertEntry(it) }
        this.builtAtEpochMs = builtAtEpochMs
    }

    /**
     * Full-text search over the index. Every query token must match
     * (AND) the row's indexed text (name tokens, path tokens, media
     * metadata tokens). Ranked: rows whose NAME matches all tokens first,
     * then rows matching via path/metadata; ties break by display name
     * (locale-aware, dirs first via [sortedByOrder] order is NOT applied
     * here — ranking is match quality first, per spec §4.4). Filters are
     * applied after matching. A blank query returns every row in scope
     * (filters only).
     */
    fun search(query: String, filter: SearchFilter = SearchFilter()): List<IndexedFile> {
        val tokens = searchTokens(query)
        val scoped = rows.values.filter { row -> inScope(row, filter.scopePath) }
        val matched = if (tokens.isEmpty()) scoped else scoped.filter { row ->
            val text = indexedText(row)
            tokens.all { token -> text.any { word -> word.contains(token) } }
        }
        val filtered = matched.filter { row -> passesFilter(row, filter) }
        if (tokens.isEmpty()) return filtered.sortedByDisplayName()
        val (nameHits, pathHits) = filtered.partition { row ->
            val nameTokens = tokenize(row.name)
            tokens.all { token -> nameTokens.any { word -> word.contains(token) } }
        }
        return nameHits.sortedByDisplayName() + pathHits.sortedByDisplayName()
    }

    /**
     * Search suggestions as the user types (FbG): distinct display names
     * starting with [prefix] (case-insensitive), most recent first by
     * name, at most [limit].
     */
    fun suggest(prefix: String, limit: Int = 8): List<String> {
        val clean = prefix.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return emptyList()
        return rows.values
            .map { it.displayName }
            .filter { it.lowercase(Locale.US).startsWith(clean) }
            .distinct()
            .sorted()
            .take(limit)
    }

    /**
     * Duplicate detection (WO-006 reuse): groups of 2+ rows sharing an
     * md5 — a hash-group query over the index, not a re-walk. Rows with a
     * null md5 (directories, oversized files) never join a group.
     */
    fun findDuplicates(): List<List<IndexedFile>> =
        rows.values
            .filter { it.md5 != null }
            .groupBy { it.md5 }
            .values
            .filter { it.size >= 2 }

    private fun indexedText(row: IndexedFile): List<String> {
        val words = mutableListOf<String>()
        words += tokenize(row.name)
        words += tokenize(row.path)
        row.mediaTitle?.let { words += tokenize(it) }
        row.mediaArtist?.let { words += tokenize(it) }
        row.mediaAlbum?.let { words += tokenize(it) }
        return words
    }

    private fun inScope(row: IndexedFile, scopePath: String?): Boolean {
        if (scopePath == null) return true
        return isPathWithin(row.path, scopePath)
    }

    private fun passesFilter(row: IndexedFile, filter: SearchFilter): Boolean {
        if (filter.type != null && row.type != filter.type) return false
        if (filter.kind != null && row.kind != filter.kind) return false
        if (filter.minSizeBytes != null && row.sizeBytes < filter.minSizeBytes) return false
        if (filter.maxSizeBytes != null && row.sizeBytes > filter.maxSizeBytes) return false
        if (filter.modifiedAfterEpochMs != null &&
            row.lastModifiedEpochMs <= filter.modifiedAfterEpochMs
        ) return false
        if (filter.modifiedBeforeEpochMs != null &&
            row.lastModifiedEpochMs >= filter.modifiedBeforeEpochMs
        ) return false
        return true
    }

    private fun List<IndexedFile>.sortedByDisplayName(): List<IndexedFile> =
        sortedWith(compareBy({ it.displayName.lowercase(Locale.US) }))
}

/**
 * Indexes [dir] (recursive) into [index]: upserts every visible entry,
 * removes rows under [dir] that no longer exist on disk (trigger-equivalent
 * sync), and never indexes hidden files or descends into hidden
 * directories. Returns the counts. The caller runs this on
 * Dispatchers.IO; the walk itself is synchronous.
 */
fun indexDirectory(
    dir: File,
    index: SearchIndex,
    includeHidden: Boolean = false,
): IndexReport {
    var indexed = 0
    var skippedHidden = 0
    val seen = mutableSetOf<String>()
    val parentIds = mutableMapOf<String, Long>()

    fun walk(current: File, parentId: Long) {
        val children = current.listFiles() ?: return
        for (child in children) {
            if (child.name.startsWith(".") && !includeHidden) {
                skippedHidden++
                continue
            }
            val row = index.upsertFile(child, parentId)
            if (row != null) {
                indexed++
                seen += child.absolutePath
                parentIds[child.absolutePath] = row.id
                if (child.isDirectory) walk(child, row.id)
            }
        }
    }

    val rootRow = if (dir.name.startsWith(".") && !includeHidden) null
    else index.upsertFile(dir, 0L)
    if (rootRow != null) {
        seen += dir.absolutePath
        parentIds[dir.absolutePath] = rootRow.id
        walk(dir, rootRow.id)
    }
    // Sync: drop rows under the scope that the walk did not see.
    val scope = dir.absolutePath.trimEnd('/')
    val stale = index.paths().filter { path ->
        path != dir.absolutePath && isPathWithin(path, scope) && path !in seen
    }
    var removed = 0
    stale.forEach { if (index.remove(it)) removed++ }
    index.markBuilt()
    return IndexReport(indexed = indexed, removed = removed, skippedHidden = skippedHidden, scopePath = dir.absolutePath)
}
