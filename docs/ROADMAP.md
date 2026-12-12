# Roadmap & honest gaps

**Needs doing before calling it stable**
- First compile/CI pass, run on real devices (phone, tablet, desktop-mode), fix what breaks.
- Real screenshots in the README; Macrobenchmark for large folders (10k+ files).
- Instrumented tests for the document provider and the gesture layer.

**Not implemented yet**
- RAR/RAR5 extraction (libarchive via NDK), ISO/CAB/zstd.
- Encrypted 7z creation, native `.z01` split ZIP, editing an existing archive in place.
- Localisation (UI is English; strings are not yet in `strings.xml`).
- Shizuku/root file access, cloud providers, SFTP/SMB, widgets, quick-settings tile.
- Column view / gallery view; drag-and-drop between tabs; keyboard shortcut layer; double-click-to-open for mouse.
- Mouse right-click opens the context menu; other pointer niceties are not done.
