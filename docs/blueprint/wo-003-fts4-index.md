# WO-003 spec: on-device search index (FTS4 + content table)

- **Status:** spec-only design document. No code, no PR. Written 7 Dec 2026
  as part of REA pass 2, worker D.
- **Sources (behavioral only — no upstream or decompiled source is
  reproduced here):** REA pass 2 §3.8 (Files by Google, proprietary —
  IDEAS-ONLY), §3.10 (FX File Explorer, proprietary — IDEAS-ONLY).
  Index shapes are described in words from observed schema strings and
  behavior; no decompiled source appears anywhere in this document, and
  nothing was pasted from the pass-2 clean rooms (research workspace,
  not repo content).
- **Target files when built:** a new index store (Room or raw SQLite —
  see open decisions), `FileBrowserViewModel.kt` (search state),
  `ui/FileBrowserScreen.kt` (search UI + filters).

## 1. Current state

Search today is a live recursive filename walk with a case-insensitive
substring filter (`filterByQuery`, single directory, no index). That is
the right WO-001 shape — but it re-walks on every query, cannot search
file *contents*, cannot filter by type/size/date, and has no memory of
past results. The two real on-device indexes found in this REA pass
agree on the overall shape and disagree only on details; this spec
merges them.

## 2. Files by Google pattern (§3.8) — the WO-003 precedent

Files by Google is the only candidate in the batch with a full-text
search index whose structure was recovered:

- **A virtual full-text table** holds the searchable text for each
  file: the file's path plus media metadata (title, artist, album).
  The table is a *virtual* table backed by the master files table —
  i.e. the index stores searchable text, while the master table owns
  the file records.
- **A content table** holds per-file extracted text content, aggregated
  into the index (many content rows combined into one indexed text
  value per file). Filename search first, content second: the index
  covers names and metadata always; the content table is the second
  stage.
- **Sync triggers keep the index in step with the master table.**
  Inserts, updates, and deletes on the master table fire triggers
  that insert, update, or delete the matching index rows, so the index
  never goes stale relative to the table it mirrors.
- **Porter stemming.** The second-generation index tokenizes with the
  Porter stemmer: a query for "running" also matches "run", and
  plurals collapse to their stems. Search is therefore tolerant of
  word-form variation, not exact-token matching.
- **A versioned migration.** The index went from a first version (path
  + media metadata only) to a second version (Porter stemming + a
  content column + a keyword column). The migration rebuilt the index
  table rather than patching it in place — the old table was replaced
  by the new one, and the content table was added alongside it.
- **Search UI:** a dedicated search screen with filter pickers for
  Category, Date, and Location, plus search suggestions. Filters are
  part of the design from the start, not bolted on later.

## 3. FX pattern (§3.10) — the comparison

FX's indexer is the first real on-device file index found via decomp
in either REA pass, and it agrees with Files by Google on the big
axes while adding details FbG does not show:

- **A plain SQLite `file` table** (not a virtual table) is the index:
  one row per file, parent-linked into a tree (each row carries its
  parent's id), with columns for path, file name, type, kind, name,
  extension, media type, size, last-modified time, an index-state
  column, a metrics blob, an **md5 column**, and a timestamp.
- **Parent-linked tree.** The index mirrors the filesystem hierarchy
  (parent id per row), so "search inside this folder" is a subtree
  query, not a path-prefix string match.
- **Index state per row.** An `index_state` column tracks each entry's
  indexing state, which implies incremental updates: the indexer knows
  which rows are fresh, stale, or pending, instead of rebuilding the
  whole index on every scan.
- **Names lowercased before storage.** Index entries are built as
  objects with names lowercased at index time, so search is
  case-insensitive by construction rather than by query-time
  lowercasing.
- **Hidden files excluded at index time.** A hidden-file check runs
  during indexing; hidden files never enter the index at all (they are
  not filtered out at query time — they are absent).
- **MD5 column.** Duplicate detection is a hash-group query over the
  index, not a re-walk: files sharing an md5 are duplicates (WO-006
  reuses this column — see §5).
- **Search filters:** find by name, type, size, and kind, or any
  combination — the same multi-axis shape as FbG's Category / Date /
  Location pickers.
- **Indexed vs live search are distinct modes.** Device search is
  explicitly indexed; other locations (root, cloud) are searched live.
  The index covers the device only.

## 4. Merged design (what to build)

### 4.1 Tables

- **`files` (master table, FX shape):** one row per indexed file —
  parent id (tree link), path, name (lowercased at index time),
  extension, type, kind, media type, size, last-modified, md5,
  index state, timestamp. This is the table the UI reads; it is also
  the WO-006 duplicate source (group by md5).
- **`file_search_fts` (virtual full-text table, FbG shape):** the
  searchable text per file — relative path, name, media metadata
  (title / artist / album where known), content, keyword — backed by
  the master table, tokenized with the Porter stemmer. Content is the
  aggregated text from the content table.
- **`file_content` (content table, FbG shape):** per-file extracted
  text, one or more rows per file, aggregated into the index. Populated
  second, after the filename index works — content extraction is a
  stretch goal, not a day-one requirement.
- **Sync triggers (FbG shape):** insert / update / delete triggers on
  the master table keep the full-text table in step. The index is never
  rebuilt wholesale except on migration.

### 4.2 Indexing rules (carried over from both)

- Names are lowercased at index time (FX); search is
  case-insensitive by construction.
- Hidden files are excluded at index time (FX) — they never enter the
  index. This matches our dot-prefix hidden rule (`FileEntry.isHidden`).
- The index covers on-device files only (FX). SAF trees, root, and any
  future cloud location are searched live, not indexed, until a
  decision says otherwise.
- Indexing is incremental via the per-row index state (FX), not a
  full re-walk per query. What re-indexes a folder and when is an open
  decision (§6) — the state column is the mechanism, the trigger
  policy is undecided.
- Stemming is Porter (FbG), applied at index time in the second
  generation of the index (see §4.3).

### 4.3 Versioned migration (FbG shape)

- **v1:** filename + metadata index only (path, name, media metadata;
  no stemming, no content table). Ship this first — it replaces the
  live walk for name search.
- **v2:** Porter stemming + content column + keyword column + content
  table. The migration rebuilds the virtual table (drop and recreate
  with the new tokenizer and columns) and creates the content table;
  the master table is untouched (its rows survive; only the index is
  rebuilt).
- The migration path is part of the v1 design: the index must be
  rebuildable from the master table at any time, because v2 rebuilds
  it and because a corrupt index must be recoverable the same way.

### 4.4 Search behavior

- Query path: full-text match against the virtual table, ranked
  (match quality first), with results resolved back to master-table
  rows for display (path, size, date, type).
- Filters (both upstreams agree): name × type × size × kind, plus
  Category / Date / Location pickers in the search UI. Minimum viable:
  name + type + location scope ("search inside this folder" via the
  parent-linked tree).
- Suggestions: search suggestions as the user types (FbG) — cheap
  once the index exists (prefix match on indexed names).
- Live fallback: while the index is building, or for locations outside
  it, search falls back to the current live walk. The UI must say
  which mode produced the results (indexed vs live), not silently mix
  them.

## 5. WO-006 reuse (recorded here so the index is built once)

- The **md5 column** (FX) makes duplicate detection a hash-group query
  over the index — the WO-006 duplicate finder should read it, not
  re-walk the tree hashing files. Hashing happens at index time.
- The **parent-linked tree** (FX) makes "largest files in this folder"
  and per-folder usage rollups subtree queries.
- The **content table** (FbG) is out of WO-006 scope, but its
  aggregation shape (many rows → one indexed value) is the same shape
  a per-folder rollup would use.

## 6. Decisions left open (Glenn's call — do not guess)

1. **Store: Room or raw SQLite?** FbG and FX both use raw SQLite with
   hand-written triggers. Our codebase has no Room dependency yet.
   Room gives migrations and compile-time query checks; raw SQLite
   gives direct control of virtual tables and triggers (Room's FTS4
   support exists but the trigger/migration shape needs verifying).
   Recommendation: decide on the store before writing the indexer —
   the trigger and migration code differs completely between the two.
2. **What re-indexes, and when?** The `index_state` column implies
   incremental updates, but neither upstream's trigger policy was
   fully recovered (FX: what re-indexes a folder and when is
   unverified). Options: file-observer-driven (index on change),
   scan-on-browse (index the folder being viewed), scheduled rescan,
   or manual refresh. This is the biggest open design question.
3. **Content-table scope:** does the content table index all text
   files, or a subset (size-capped? type allowlist?)? FbG's population
   scope was not traced. Indexing every file's full text is a storage
   and battery cost; an allowlist (text, documents, code) with a size
   cap is the likely shape, but it needs a call.
4. **Stemmer: Porter only, or Porter + something else?** Porter is
   the verified precedent. Whether to also keep exact-token matching
   alongside stemming (so "run" does not also match "running" when the
   user wants exact) is undecided.
5. **What counts as "hidden" for exclusion:** dot-prefix only (our
   current rule), or also the stored per-path hidden list (FX has a
   per-item hidden list; FMP hides by action)? Dot-prefix first; the
   list question belongs with the hidden-folders work.
6. **Index location and lifecycle:** where the database file lives
   (app-private storage), what happens on uninstall/reinstall (index
   rebuilds from scratch — acceptable), and whether the user can clear
   or disable the index (a privacy control worth offering, since the
   index is a searchable copy of their filenames).
7. **Media metadata columns:** title / artist / album are media
   columns in both upstreams. Our indexer needs a metadata source
   (MediaStore) for those columns, or it ships them empty in v1 and
   fills them in v2.

## 7. What NOT to adopt

- Amaze's "Indexed" search (§3.2, pass 1) — it is MediaStore, not a
  custom index; do not present it as an index precedent.
- Solid Explorer's "indexed search" claim (§3.5): no index table,
  Room database, or index file was found in the binary — the mechanism
  is unverified, so Solid contributes nothing to this design.
- MiXplorer (§3.6) and Total Commander (§3.7): live recursive walk
  only, no index — they confirm the walk-first fallback, not the
  index.
- Any decompiled SQL text: the schema shapes above are described in
  words (column purposes, not statements). The actual `CREATE TABLE`
  statements are ours to write.
- Whole-file-in-memory text search (Total Commander §3.7 reads whole
  files into memory and fails on large files) — content extraction
  must stream, with a size cap (see open decision 3).

## 8. Unverified items carried from the pass (do not assert)

- FbG: the duplicates detection algorithm; the exact full-text query
  path (match syntax, ranking); whether the content table indexes all
  text files or a subset.
- FX: the index update triggers (what re-indexes a folder, and when);
  whether the conflict dialog batches or repeats per file (not this
  spec, but adjacent — see the WO-002 spec).
