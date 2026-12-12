# Contributing

1. Fork, create a branch, keep changes focused.
2. Core logic (`core`, `fs`, `archive`) must stay free of Android APIs so it remains unit-testable on the JVM — add a test in `app/src/test` for every behaviour change.
3. Before opening a PR: `gradle testDebugUnitTest assembleDebug` (CI runs the same) and `python3 tools/static_check.py`.
4. UI work: use the tokens in `ui/theme`, the components in `ui/kit` and the icons in `ArcvIcons` (regenerate with `python3 tools/gen_icons.py`). No hard-coded colours, no new icon packs.
5. Never claim a feature works unless you ran it. Mark gaps honestly in `docs/ROADMAP.md`.

Commit style: short imperative subject, e.g. `Fix 7z password retry`.
