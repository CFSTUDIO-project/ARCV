# Manual test plan (run on a device after the first successful build)

Tick only what you actually ran.

**Permissions & first run** — open without access → explanation screen; grant All files access → list appears; revoke → gate returns.
**Browsing** — open folders, back/forward, tabs, breadcrumbs, all three views, rotate, large folder (5k+ items), hidden files toggle, sort modes, search with `*.zip`.
**File ops** — new folder/file, rename (invalid chars, duplicate), copy/cut/paste, conflict dialog (Replace/Keep both/Skip/Merge, apply-to-all), cancel mid-copy, move across SD card, Trash → undo → restore → empty.
**Archives** — create ZIP/7z/TAR.GZ with each level; AES-256 ZIP then extract with wrong/right password; browse inside; extract selected; test a damaged file (truncate it); open a `.zip` from another app; split into volumes and extract `.001`; try a Zip-Slip sample and confirm it is blocked; low-storage extraction fails cleanly.
**Editor/viewer** — open large text, edit, undo/redo, find/replace, save, external-change warning, image zoom/pan.
**Tools** — storage analyzer, duplicate finder (and Trash), checksum compare.
**Integration** — share, open with, document picker shows ARCV, notification progress with the app in background.
**Motion & a11y** — Reduced/Off animation modes, TalkBack labels on icon buttons, 200% font scale, light theme.
