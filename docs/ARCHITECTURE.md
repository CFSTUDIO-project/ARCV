# Architecture

Single Gradle module (`:app`) on purpose: the MVP is small enough that module boundaries would add build risk without benefit. Layers are separated by package, and the lower three are **pure Kotlin/JVM** so they can be unit-tested without a device.

```mermaid
flowchart TD
  UI[ui.browser · ui.kit · ui.theme] --> VM[BrowserViewModel]
  VM --> OPS[ops: OperationManager · OpScope · OperationService]
  VM --> DATA[data: Prefs · Library]
  OPS --> ENG
  VM --> ENG
  subgraph ENG[Pure JVM engines]
    FS[fs: FileOps · Trash · Searcher · Analyzer · Duplicates · Hashing]
    ARC[archive: Formats · Sessions · ArchiveExtractor · ArchiveWriter · Splitter]
    CORE[core: Names · Fmt · Kinds · Progress · Conflicts]
  end
  ARC --> LIBS[zip4j · Commons Compress · XZ]
  INT[integration: DocumentsProvider · Shares] --> FS
```

**Key decisions**
- *Progress is real.* Engines take a `Progress` and call `bytes()/itemDone()` only for work they performed; `OpScope` throttles UI updates to ~10 Hz and derives speed/ETA from an exponential moving average. ETA is hidden when it can't be trusted.
- *Cancellation* is cooperative: every copy loop calls `Progress.check()` (`Job.ensureActive()`); partial output is deleted.
- *Conflicts* are asked through `Conflicts.ask()`; `OperationManager` shows one dialog at a time and supports "apply to all".
- *Archives* are opened as an `ArchiveSession` (full entry index + sequential streaming). ZIP uses random access via zip4j; 7z and TAR-family are streamed. One extractor enforces all safety rules for every format.
- *Trash* is a per-volume `.ARCV_Trash` directory: metadata first, then an atomic rename — no data-loss window.
- *UI state* lives in `BrowserViewModel` as Compose snapshot state; dialogs/sheets/menus are in-hierarchy overlays (no extra windows) so they animate consistently and respect insets/IME.
- *Motion* is tokenised (`Motion.tw/sp`) and honours the in-app setting and the system animator scale.
