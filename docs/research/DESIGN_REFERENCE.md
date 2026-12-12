# Design reference: the four Finder screenshots

The supplied screenshots are **macOS Finder** (dark mode), not ZArchiver. What ARCV borrows, and how it adapts it to a phone:

| Finder element | ARCV adaptation |
|---|---|
| Sidebar: Locations / Favorites / Tags | Sidebar (drawer on phones, persistent ≥ 720 dp) with Locations (storage + free space bar), Favorites, **color Tags**, Tools |
| Segmented icon / list / column / gallery switch | One-tap view cycle (detailed → compact → grid); sliding segmented controls elsewhere |
| Folder names with blue item counts | Grid cells show the item count in the accent color; list rows show "N items · date" |
| Colored tag dots beside names | Same, up to seven tags per item |
| Status line "49 items, 349 GB available" | Bottom status bar; swaps with the paste bar and the selection bar |
| Translucent dark chrome, rounded selection | Graphite-blue tokens (`#101318 / #202630 / #303B49`, accent `#568BFF`), 12 dp rounded selection |
| Icon-size slider | Three grid sizes in Settings |

Deliberately **not** copied: Apple's icons, SF fonts, traffic-light window buttons, Mac gestures. All ARCV icons are original (`tools/gen_icons.py`).
