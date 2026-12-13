# Changelog

## Unreleased
- Much smoother: the downloadable APK is now an optimised release build; folder loading, thumbnails, the sidebar and dialogs no longer block animation.
- New folder transition and press feedback on rows; a thin loading bar for slow folders.
- Large text files open instantly in a fast read-only view.

## 0.1.0 — first public build
- Finder-inspired file manager: tabs, sidebar, breadcrumbs, list / compact / grid, selection, color tags, favorites, Trash with undo.
- Archives: browse, extract (all or selected), test, create — ZIP (AES-256), 7z, TAR, TAR.GZ/BZ2/XZ/LZ4, GZ/BZ2/XZ/LZ4, raw split volumes.
- Safe extraction (Zip-Slip, zip-bomb guard, free-space checks), conflict dialog with "apply to all".
- Operation queue with real progress, speed, ETA, cancel and retry; foreground-service notification.
- Text/code editor with syntax colouring, find/replace, undo/redo, encodings; image viewer; storage analyzer; duplicate finder; checksums.
- System integration: "Open with" for archives, document-picker source (DocumentsProvider), share via FileProvider.
- Not yet verified on a device — see `docs/BUILD_STATUS.md`.
