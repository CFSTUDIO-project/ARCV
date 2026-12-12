#!/usr/bin/env python3
"""ARCV icon + branding generator.

Single source of truth for:
  * the in-app vector icon family  -> app/.../ui/icons/ArcvIcons.kt
  * the launcher icon (adaptive + monochrome) -> app/src/main/res/drawable + mipmap-anydpi-v26
  * brand SVGs + icon sheet        -> assets/branding, assets/readme
Run:  python3 tools/gen_icons.py
"""
import os, math

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
def w(path, text):
    full = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w", encoding="utf-8") as f:
        f.write(text)

# ---------------------------------------------------------------- UI icon family (24x24, 1.8 stroke, round caps)
# name -> (stroke paths, fill paths)
I = {}
def s(name, *paths): I[name] = (list(paths), [])
def sf(name, strokes, fills): I[name] = (list(strokes), list(fills))

CIRCLE = "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z"
PAGE = "M7 3.5h6.5L18 8v11a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 6 19V5A1.5 1.5 0 0 1 7.5 3.5z"
FOLD = "M13.5 3.5V8H18"
FOLDER = "M3.5 7.5a2 2 0 0 1 2-2h4l2 2.2h7a2 2 0 0 1 2 2V17.5a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z"
BOXTOP = "M3.5 5.5h17V9h-17z"
BOXBODY = "M5 9v9.5A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.5V9"

s("Back", "M15 5l-7 7 7 7")
s("Forward", "M9 5l7 7-7 7")
s("Up", "M5 15l7-7 7 7")
s("Down", "M5 9l7 7 7-7")
s("Menu", "M4 7h16M4 12h16M4 17h16")
s("Search", "M10.5 3a7.5 7.5 0 1 0 0 15 7.5 7.5 0 0 0 0-15zM16 16l5 5")
s("Close", "M6 6l12 12M18 6L6 18")
s("Check", "M5 12.5l4.5 4.5L19 7.5")
s("Plus", "M12 5v14M5 12h14")
s("More", "M12 5.5v.01M12 12v.01M12 18.5v.01")
s("Sort", "M4 7h9M4 12h6M4 17h3M17 6v12M17 18l-3-3M17 18l3-3")
s("ViewDetailed", "M4 6h2M9 6h11M4 12h2M9 12h11M4 18h2M9 18h11")
s("ViewCompact", "M4 5.5h16M4 9.5h16M4 13.5h16M4 17.5h16")
s("ViewGrid", "M4.5 4.5h5v5h-5zM14.5 4.5h5v5h-5zM4.5 14.5h5v5h-5zM14.5 14.5h5v5h-5z")
s("Folder", FOLDER)
s("FolderPlus", FOLDER, "M12 11v5M9.5 13.5h5")
s("File", PAGE, FOLD)
s("FilePlus", PAGE, FOLD, "M12 12v5M9.5 14.5h5")
s("Copy", "M8.5 8.5h10a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1h-10a1 1 0 0 1-1-1v-10a1 1 0 0 1 1-1zM15.5 8.5v-2a1 1 0 0 0-1-1h-10a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h2")
s("Cut", "M6 9a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM6 21a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM8.1 7.9L20 19M8.1 16.1L20 5")
s("Paste", "M9.5 3h5a1 1 0 0 1 1 1v1.5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zM8.5 5H7a1.5 1.5 0 0 0-1.5 1.5v12A1.5 1.5 0 0 0 7 20h10a1.5 1.5 0 0 0 1.5-1.5v-12A1.5 1.5 0 0 0 17 5h-1.5")
s("Trash", "M4.5 7h15M9.5 7V4.5h5V7M6.5 7l.8 12a1.5 1.5 0 0 0 1.5 1.4h6.4a1.5 1.5 0 0 0 1.5-1.4l.8-12M10 11v6M14 11v6")
s("Restore", "M4 12a8 8 0 1 0 2.6-5.9L4 8.5M4 4v4.5h4.5")
s("Share", "M12 15V4M8 8l4-4 4 4M6 12.5v5.5a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2v-5.5")
s("Info", CIRCLE, "M12 11v5.5M12 7.6v.01")
s("Star", "M12 3.8l2.4 5 5.4.7-4 3.8 1 5.4-4.8-2.6-4.8 2.6 1-5.4-4-3.8 5.4-.7z")
sf("StarFilled", ["M12 3.8l2.4 5 5.4.7-4 3.8 1 5.4-4.8-2.6-4.8 2.6 1-5.4-4-3.8 5.4-.7z"], ["M12 3.8l2.4 5 5.4.7-4 3.8 1 5.4-4.8-2.6-4.8 2.6 1-5.4-4-3.8 5.4-.7z"])
s("Tag", "M3.5 12.2V5.5a2 2 0 0 1 2-2h6.7l8.3 8.3a2 2 0 0 1 0 2.8l-6.4 6.4a2 2 0 0 1-2.8 0z", "M8 8v.01")
s("Sliders", "M4 7h9M17 7h3M4 17h3M11 17h9M15 4.5v5M9 14.5v5")
s("Refresh", "M20 12a8 8 0 1 1-2.3-5.7L20 8.5M20 4v4.5h-4.5")
s("Home", "M4 11l8-7 8 7M6 9.5V19a1 1 0 0 0 1 1h3.5v-5.5h3V20H17a1 1 0 0 0 1-1V9.5")
s("Storage", "M4 14.5V6.5a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v8M4 14.5h16v3a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2zM8 17v.01")
s("SdCard", "M8 3.5h7.5l3 3V19a1.5 1.5 0 0 1-1.5 1.5H8A1.5 1.5 0 0 1 6.5 19V5A1.5 1.5 0 0 1 8 3.5zM10 7v3M13 7v3")
s("Download", "M12 4v11M7.5 10.5L12 15l4.5-4.5M5 19.5h14")
s("Document", PAGE, FOLD, "M9 12.5h6M9 16h4")
s("Image", "M5.5 4.5h13A1.5 1.5 0 0 1 20 6v12a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 18V6a1.5 1.5 0 0 1 1.5-1.5zM8.5 10a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3zM4.5 17l4.5-4.5 3 3 3-3.5 4.5 5")
s("Video", "M4.5 6h10A1.5 1.5 0 0 1 16 7.5v9a1.5 1.5 0 0 1-1.5 1.5h-10A1.5 1.5 0 0 1 3 16.5v-9A1.5 1.5 0 0 1 4.5 6zM16 10.5l5-3v9l-5-3")
s("Music", "M9 17.5V6l10-2v11.5M9 17.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0zM19 15.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0z")
s("Archive", BOXTOP, BOXBODY, "M10 12.5h4")
s("Package", "M12 3l8 4.2v9.6L12 21l-8-4.2V7.2zM4.2 7.4L12 11.5l7.8-4.1M12 11.5V21")
s("Code", "M8.5 7.5L4 12l4.5 4.5M15.5 7.5L20 12l-4.5 4.5M13.5 5.5l-3 13")
s("Lock", "M6.5 10.5h11a1.5 1.5 0 0 1 1.5 1.5v6.5a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 18.5V12a1.5 1.5 0 0 1 1.5-1.5zM8 10.5V8a4 4 0 0 1 8 0v2.5")
s("Unlock", "M6.5 10.5h11a1.5 1.5 0 0 1 1.5 1.5v6.5a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 18.5V12a1.5 1.5 0 0 1 1.5-1.5zM8 10.5V8a4 4 0 0 1 7.6-1.7")
s("Eye", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12zM12 14.7a2.7 2.7 0 1 0 0-5.4 2.7 2.7 0 0 0 0 5.4z")
s("EyeOff", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12zM12 14.7a2.7 2.7 0 1 0 0-5.4 2.7 2.7 0 0 0 0 5.4zM4 4l16 16")
s("Undo", "M8.5 6.5L4 11l4.5 4.5M4.5 11h9.5a5 5 0 0 1 0 10h-3")
s("Redo", "M15.5 6.5L20 11l-4.5 4.5M19.5 11H10a5 5 0 0 0 0 10h3")
s("Save", "M5.5 4h10.2L20 8.3V18.5a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 18.5v-13A1.5 1.5 0 0 1 5.5 4zM8 4v5h7V4M8 20v-6h8v6")
s("Wrap", "M4 6h16M4 12h13a3 3 0 0 1 0 6h-4M15 15.5l-2.5 2.5 2.5 2.5M4 18h5")
s("Pause", "M8 5v14M16 5v14")
s("Stop", "M7 7h10v10H7z")
s("Alert", "M12 4l9 15.5H3zM12 10v4.5M12 17.2v.01")
s("CheckCircle", CIRCLE, "M8 12.5l2.8 2.8L16.3 9.5")
s("ErrorCircle", CIRCLE, "M9 9l6 6M15 9l-6 6")
s("Clock", CIRCLE, "M12 7.5V12l3 2")
s("Hash", "M9.5 4L8 20M16 4l-1.5 16M4.5 9h16M3.5 15h16")
s("Pie", "M12 3a9 9 0 1 0 9 9h-9zM15 3.5A9 9 0 0 1 20.5 9H15z")
s("Edit", "M4 20l1-4.5L16.5 4a2.1 2.1 0 0 1 3 3L8 18.5zM14.5 6l3.5 3.5")
s("Open", "M14 4h6v6M20 4l-9 9M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4")
s("Extract", BOXTOP, BOXBODY, "M12 17v-5.5M9.5 14l2.5-2.5 2.5 2.5")
s("Compress", BOXTOP, BOXBODY, "M12 11v5.5M9.5 14l2.5 2.5 2.5-2.5")
s("SelectAll", "M5.5 4h13A1.5 1.5 0 0 1 20 5.5v13a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 18.5v-13A1.5 1.5 0 0 1 5.5 4zM8 12.3l2.8 2.8L16 9.5")
s("Shield", "M12 3l7 3v5.5c0 4.5-3 8-7 9.5-4-1.5-7-5-7-9.5V6z", "M9 12l2.2 2.2L15.2 10")
s("Bell", "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15zM10 20.5h4")
s("Layout", "M5.5 4.5h13A1.5 1.5 0 0 1 20 6v12a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 18V6a1.5 1.5 0 0 1 1.5-1.5zM4 10h16M10 10v9.5")
s("List", "M8.5 6h11.5M8.5 12h11.5M8.5 18h11.5M4 6v.01M4 12v.01M4 18v.01")
s("Duplicate", "M4.5 4.5h8v8h-8zM11.5 11.5h8v8h-8z")
s("Tabs", "M4 8a2 2 0 0 1 2-2h3.5l1.5 2H18a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z")
s("Swap", "M7 4L3.5 7.5 7 11M3.5 7.5h14M17 13l3.5 3.5L17 20M20.5 16.5h-14")

def kotlin_icons():
    out = ["// GENERATED by tools/gen_icons.py -- do not edit by hand.",
           "package app.arcv.files.ui.icons", "",
           "import androidx.compose.ui.graphics.Color",
           "import androidx.compose.ui.graphics.SolidColor",
           "import androidx.compose.ui.graphics.StrokeCap",
           "import androidx.compose.ui.graphics.StrokeJoin",
           "import androidx.compose.ui.graphics.vector.ImageVector",
           "import androidx.compose.ui.graphics.vector.addPathNodes",
           "import androidx.compose.ui.unit.dp", "",
           "/** ARCV's original vector icon family: 24x24 grid, 1.8 stroke, round caps and joins. */",
           "object ArcvIcons {"]
    for name, (st, fl) in I.items():
        st_s = ", ".join('"%s"' % p for p in st)
        fl_s = ", ".join('"%s"' % p for p in fl)
        out.append(f'    val {name}: ImageVector by lazy {{ icon("{name}", listOf({st_s}), listOf({fl_s})) }}')
    out += ["}", "",
            "private fun icon(name: String, strokes: List<String>, fills: List<String>): ImageVector {",
            "    val b = ImageVector.Builder(",
            "        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,",
            "        viewportWidth = 24f, viewportHeight = 24f,",
            "    )",
            "    for (d in strokes) {",
            "        b.addPath(",
            "            pathData = addPathNodes(d),",
            "            stroke = SolidColor(Color.Black),",
            "            strokeLineWidth = 1.8f,",
            "            strokeLineCap = StrokeCap.Round,",
            "            strokeLineJoin = StrokeJoin.Round,",
            "        )",
            "    }",
            "    for (d in fills) {",
            "        b.addPath(pathData = addPathNodes(d), fill = SolidColor(Color.Black))",
            "    }",
            "    return b.build()",
            "}", ""]
    return "\n".join(out)

w("app/src/main/kotlin/app/arcv/files/ui/icons/ArcvIcons.kt", kotlin_icons())

# ---------------------------------------------------------------- Launcher icon geometry (108x108 adaptive grid)
def f(x): return ("%.2f" % x).rstrip("0").rstrip(".")
FOLDER_D = "M36,34 H45 L51,40 H72 A6,6 0 0 1 78,46 V68 A6,6 0 0 1 72,74 H36 A6,6 0 0 1 30,68 V40 A6,6 0 0 1 36,34 Z"
cx, top, bot, a, wd, t, y1, y2 = 54.0, 45.5, 69.2, 5.4, 24.0, 6.2, 59.2, 64.4
p2x = cx + a/2; p3x = cx + wd/2
m = (p3x - p2x) / (bot - top)
inner_r = lambda y: p2x + m * (y - top) - t
P = [(cx - a/2, top), (p2x, top), (p3x, bot), (p3x - t, bot), (inner_r(y2), y2), (2*cx - inner_r(y2), y2), (2*cx - (p3x - t), bot), (2*cx - p3x, bot)]
A_OUTER = "M" + " L".join(f"{f(x)},{f(y)}" for x, y in P) + " Z"
ytip = top + (cx - (p2x - t)) / m
A_COUNTER = f"M{f(cx)},{f(ytip)} L{f(inner_r(y1))},{f(y1)} L{f(2*cx - inner_r(y1))},{f(y1)} Z"
MARK_D = f"{FOLDER_D} {A_OUTER} {A_COUNTER}"

NS = 'xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"'
w("app/src/main/res/drawable/ic_launcher_background.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<vector {NS}
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="54" android:startY="0" android:endX="54" android:endY="108">
                <item android:offset="0" android:color="#FF263040"/>
                <item android:offset="1" android:color="#FF0F1319"/>
            </gradient>
        </aapt:attr>
    </path>
</vector>
''')
w("app/src/main/res/drawable/ic_launcher_foreground.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<vector {NS}
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillType="evenOdd" android:pathData="{MARK_D}">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="54" android:startY="34" android:endX="54" android:endY="74">
                <item android:offset="0" android:color="#FF7CA3FF"/>
                <item android:offset="1" android:color="#FF4F82F7"/>
            </gradient>
        </aapt:attr>
    </path>
</vector>
''')
w("app/src/main/res/drawable/ic_launcher_monochrome.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FF000000" android:fillType="evenOdd" android:pathData="{MARK_D}"/>
</vector>
''')
LAUNCHER = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
    <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>
</adaptive-icon>
'''
w("app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml", LAUNCHER)
w("app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml", LAUNCHER)
# status-bar / notification glyph: white silhouette, 24dp
w("app/src/main/res/drawable/ic_stat_arcv.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFFFF" android:fillType="evenOdd" android:pathData="{MARK_D}"/>
</vector>
''')

# ---------------------------------------------------------------- brand SVGs
def icon_svg(size=512, rounded=True):
    r = 17 if rounded else 0
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="18 18 72 72" role="img" aria-label="ARCV app icon">
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#263040"/><stop offset="1" stop-color="#0F1319"/></linearGradient>
    <linearGradient id="fg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#7CA3FF"/><stop offset="1" stop-color="#4F82F7"/></linearGradient>
    <clipPath id="m"><rect x="18" y="18" width="72" height="72" rx="{r}"/></clipPath>
  </defs>
  <g clip-path="url(#m)"><rect x="18" y="18" width="72" height="72" fill="url(#bg)"/>
  <path fill="url(#fg)" fill-rule="evenodd" d="{MARK_D}"/></g>
</svg>
'''
w("assets/branding/arcv-icon.svg", icon_svg())

# monochrome mark (for dark/light READMEs)
w("assets/branding/arcv-mark.svg", f'''<svg xmlns="http://www.w3.org/2000/svg" width="256" height="256" viewBox="24 24 60 60" role="img" aria-label="ARCV mark">
  <path fill="#568BFF" fill-rule="evenodd" d="{MARK_D}"/>
</svg>
''')

# ---------------------------------------------------------------- icon sheet (README visual)
def sheet():
    cols, cell, pad = 10, 92, 24
    names = list(I.keys())
    rows = math.ceil(len(names) / cols)
    W, H = cols * cell + pad * 2, rows * cell + pad * 2 + 70
    g = []
    for i, n in enumerate(names):
        st, fl = I[n]
        x = pad + (i % cols) * cell + (cell - 40) / 2
        y = 70 + pad + (i // cols) * cell
        paths = "".join(f'<path d="{d}" fill="none" stroke="#C9D3E3" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/>' for d in st)
        paths += "".join(f'<path d="{d}" fill="#C9D3E3"/>' for d in fl)
        g.append(f'<g transform="translate({x:.1f},{y}) scale(1.667)">{paths}</g>')
        g.append(f'<text x="{x+20:.1f}" y="{y+58}" text-anchor="middle" font-family="Inter, Roboto, sans-serif" font-size="9.5" fill="#7F8CA0">{n}</text>')
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">
  <rect width="{W}" height="{H}" rx="22" fill="#101318"/>
  <text x="{pad}" y="46" font-family="Inter, Roboto, sans-serif" font-size="20" font-weight="600" fill="#E5EAF2">ARCV icon family</text>
  <text x="{pad+190}" y="46" font-family="Inter, Roboto, sans-serif" font-size="13" fill="#7F8CA0">{len(names)} original vector icons · 24 px grid · 1.8 stroke · round caps</text>
  {''.join(g)}
</svg>
'''
w("assets/readme/iconset.svg", sheet())
print("icons:", len(I), "| launcher mark ok | A counter tip y =", f(ytip))
