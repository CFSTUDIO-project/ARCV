#!/usr/bin/env python3
"""Renders assets/readme/*.png from HTML built with the app's design tokens (concept renders, NOT device screenshots).
Needs: python3 + playwright (chromium). Optional: node + sharp for PNG optimisation."""
import importlib.util, os, sys, json
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
spec = importlib.util.spec_from_file_location("gi", os.path.join(ROOT, "tools/gen_icons.py")); gi = importlib.util.module_from_spec(spec); spec.loader.exec_module(gi)
I = gi.I; MARK = gi.MARK_D

C = dict(bg="#101318", surface="#202630", elev="#303B49", accent="#568BFF", text="#E5EAF2", dim="#9BA7B8", border="#2E3744", ok="#4CC38A", warn="#E5B454", err="#F0626E")
KIND = dict(archive="#568BFF", image="#4FB3A5", video="#9B86E8", audio="#D97DA5", pdf="#E0626D", text="#9AA7BA", code="#D9B05A", apk="#8CCB6E", doc="#6FA0E8")
TAGS = ["#E0626D", "#E59A4F", "#E5C250", "#55BE86", "#568BFF", "#A98BE8", "#8793A6"]

def ico(name, size=22, color=C["text"], sw=1.8):
    st, fl = I[name]
    p = "".join(f'<path d="{d}" fill="none" stroke="{color}" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round"/>' for d in st)
    p += "".join(f'<path d="{d}" fill="{color}"/>' for d in fl)
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" style="flex:none">{p}</svg>'

GLYPH = {
 "archive": lambda t: f'<line x1="12.9" y1="9.6" x2="12.9" y2="14.4" stroke="{t}" stroke-width="1.25" stroke-dasharray="1.1 1.1" stroke-linecap="round"/><rect x="11.7" y="14.8" width="2.4" height="3.2" rx=".7" fill="{t}"/>',
 "image": lambda t: f'<circle cx="15.6" cy="11.4" r="1.1" fill="{t}"/><path d="M8.4 18L11.4 13.8L13.4 16.2L14.8 14.8L17.2 18" fill="none" stroke="{t}" stroke-width="1.25" stroke-linecap="round" stroke-linejoin="round"/>',
 "video": lambda t: f'<path d="M10.8 11.2V17.2L15.8 14.2Z" fill="{t}"/>',
 "code": lambda t: f'<path d="M11 11.6L8.8 14.4L11 17.2M14.8 11.6L17 14.4L14.8 17.2" fill="none" stroke="{t}" stroke-width="1.25" stroke-linecap="round" stroke-linejoin="round"/>',
 "apk": lambda t: f'<path d="M12.9 10.4L16.6 12.5V16.5L12.9 18.6L9.2 16.5V12.5Z" fill="none" stroke="{t}" stroke-width="1.25" stroke-linejoin="round"/>',
 "text": lambda t: f'<path d="M9.2 11.6H16.6M9.2 14.4H16.6M9.2 17.2H13.6" stroke="{t}" stroke-width="1.25" stroke-linecap="round"/>',
}
def fileg(kind, ext, size=44):
    t = KIND[kind]; g = GLYPH.get(kind, GLYPH["text"])(t)
    page = "M6.2 2.6H14.2L19.6 8V20.6H6.2Z"
    return (f'<div style="position:relative;width:{size}px;height:{size}px;flex:none"><svg width="{size}" height="{size}" viewBox="0 0 24 24">'
            f'<path d="{page}" fill="{t}" fill-opacity=".14" stroke="{t}" stroke-width="1.3" stroke-linejoin="round"/>'
            f'<path d="M14.2 2.6V8H19.6" fill="none" stroke="{t}" stroke-width="1.3" stroke-linejoin="round" stroke-linecap="round"/>{g}</svg>'
            f'<span style="position:absolute;left:0;right:0;bottom:{size*.045}px;text-align:center;font-size:{size*.15}px;font-weight:700;color:{t};padding-left:{size*.1}px">{ext.upper()}</span></div>')
def folder(size=44, role=""):
    g = ""
    if role == "dl": g = '<path d="M12 12V16.2M10 14L12 16L14 14" fill="none" stroke="#fff" stroke-opacity=".88" stroke-width="1.3" stroke-linecap="round" stroke-linejoin="round"/>'
    if role == "img": g = '<circle cx="13.4" cy="13.2" r="1.2" fill="#fff" fill-opacity=".88"/><path d="M9 16.8L11.4 14L13.2 15.8L14 15L15.4 16.8" fill="none" stroke="#fff" stroke-opacity=".88" stroke-width="1.3" stroke-linecap="round" stroke-linejoin="round"/>'
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" style="flex:none"><rect x="2" y="3.6" width="9.6" height="5.6" rx="1.8" fill="#4A6DB0"/><rect x="2" y="5.6" width="20" height="14.4" rx="2.4" fill="#4A6DB0"/>'
            f'<rect x="2" y="8.4" width="20" height="11.6" rx="2.4" fill="#6C94E6"/><path d="M3.6 8.9H20.4" stroke="#fff" stroke-opacity=".22" stroke-width=".7" stroke-linecap="round"/>{g}</svg>')
def thumb(c1, c2, size=44, play=False):
    pb = f'<div style="position:absolute;right:3px;bottom:3px;width:{size*.3}px;height:{size*.3}px;border-radius:50%;background:#0009;display:flex;align-items:center;justify-content:center">{ico("Video", size*.18, "#fff", 2.2)}</div>' if play else ""
    return f'<div style="position:relative;width:{size}px;height:{size}px;border-radius:{size*.16}px;background:linear-gradient(135deg,{c1},{c2});border:1px solid {C["border"]};flex:none">{pb}</div>'
def dots(*idx): return "".join(f'<i style="display:inline-block;width:9px;height:9px;border-radius:50%;background:{TAGS[i]};margin-left:3px"></i>' for i in idx)

def row(glyph, name, meta, tag=(), sel=False):
    bg = "background:rgba(86,139,255,.2);" if sel else ""
    return (f'<div style="display:flex;align-items:center;gap:12px;padding:8px 10px;margin:1px 8px;border-radius:12px;{bg}">{glyph}'
            f'<div style="min-width:0;flex:1"><div style="display:flex;align-items:center;font-weight:500;font-size:15px;color:{C["text"]};white-space:nowrap;overflow:hidden;text-overflow:ellipsis">{name}{dots(*tag)}</div>'
            f'<div style="font-size:12px;color:{C["dim"]};margin-top:1px">{meta}</div></div></div>')
def cell(glyph, name, sub, accent=False, sel=False):
    bg = "background:rgba(86,139,255,.2);" if sel else ""
    return (f'<div style="display:flex;flex-direction:column;align-items:center;padding:10px 4px;border-radius:14px;{bg}">{glyph}'
            f'<div style="font-size:12px;font-weight:500;margin-top:7px;text-align:center;color:{C["text"]};line-height:1.2">{name}</div>'
            f'<div style="font-size:11px;color:{C["accent"] if accent else C["dim"]};margin-top:2px">{sub}</div></div>')
def top(title, back=True):
    return (f'<div style="height:56px;display:flex;align-items:center;gap:2px;padding:0 8px">{ico("Menu")}{ico("Back") if back else ""}'
            f'<div style="flex:1;font-size:17px;font-weight:600;padding:0 8px">{title}</div>{ico("Search")}{ico("ViewDetailed")}{ico("Sort")}{ico("More")}</div>')
def crumbs(*parts):
    out = ""
    for i, p in enumerate(parts):
        last = i == len(parts) - 1
        out += (ico("Forward", 14, "#5B6678") if i else "") + f'<span style="padding:6px 8px;font-size:14px;color:{C["text"] if last else C["dim"]};font-weight:{600 if last else 400}">{p}</span>'
    return f'<div style="height:40px;display:flex;align-items:center;padding:0 12px">{out}</div>'
def status(t): return f'<div style="height:40px;display:flex;align-items:center;justify-content:center;font-size:12px;color:{C["dim"]};border-top:1px solid {C["border"]}80;background:{C["surface"]}">{t}</div>'
def phone(inner, w=300, h=620, overlay=""):
    return (f'<div style="position:relative;width:{w}px;height:{h}px;border-radius:36px;background:{C["bg"]};border:1.5px solid #3b4658;overflow:hidden;box-shadow:0 30px 60px #0008;color:{C["text"]};display:flex;flex-direction:column">'
            f'<div style="height:30px;display:flex;justify-content:space-between;align-items:center;padding:0 22px;font-size:12px;color:{C["dim"]}"><span>9:41</span><span style="width:10px;height:10px;border-radius:50%;background:#000;display:inline-block;box-shadow:0 0 0 2px #1b212b"></span><span>▲ ▮</span></div>'
            f'{inner}{overlay}<div style="position:absolute;bottom:6px;left:50%;margin-left:-45px;width:90px;height:4px;border-radius:2px;background:#e5eaf2aa"></div></div>')

def list_screen():
    rows = (row(folder(44, "dl"), "Apps", "12 items · Yesterday") + row(folder(44, "img"), "Photos 2026", "48 items · Dec 8", (4,)) +
            row(fileg("archive", "zip"), "project-backup.zip", "148 MB · Today 09:41", (0,), sel=True) + row(fileg("pdf", "pdf"), "Report Q4.pdf", "2.4 MB · Dec 9", (1,)) +
            row(thumb("#5b3fd6", "#2a1d6e", 44, True), "holiday.mp4", "212 MB · Dec 7") + row(thumb("#2aa198", "#0b4d52"), "logo.png", "86 KB · Dec 5") +
            row(fileg("apk", "apk"), "setup.apk", "24 MB · Dec 2") + row(fileg("text", "md"), "notes.md", "3.1 KB · Nov 28", (2, 3)) + row(fileg("archive", "7z"), "data.7z", "63 MB · Nov 20"))
    return phone(top("Download") + crumbs("Internal storage", "Download") + f'<div style="flex:1;overflow:hidden">{rows}</div>' + status("17 items · 48.2 GB available"))
def grid_screen():
    g = (cell(folder(64, "dl"), "Apps", "12 items", True) + cell(folder(64, "img"), "Photos 2026", "48 items", True) + cell(folder(64), "Work", "7 items", True) +
         cell(thumb("#e76f51", "#7a2e1a", 64), "sunset.jpg", "3.2 MB") + cell(thumb("#264653", "#2a9d8f", 64), "coast.png", "5.8 MB", sel=True) + cell(thumb("#5b3fd6", "#2a1d6e", 64, True), "holiday.mp4", "212 MB") +
         cell(fileg("archive", "zip", 64), "backup.zip", "148 MB") + cell(fileg("pdf", "pdf", 64), "Report.pdf", "2.4 MB") + cell(fileg("code", "kt", 64), "Main.kt", "12 KB"))
    return phone(top("Pictures") + crumbs("Internal storage", "Pictures") + f'<div style="flex:1;display:grid;grid-template-columns:repeat(3,1fr);gap:2px;padding:6px 8px;align-content:start">{g}</div>' + status("9 items · 48.2 GB available"))
def sheet_row(ic, t, s="", col=C["accent"]):
    sub = f'<div style="font-size:12px;color:{C["dim"]}">{s}</div>' if s else ""
    return f'<div style="display:flex;align-items:center;gap:16px;padding:9px 20px;min-height:50px">{ico(ic, 22, col)}<div><div style="font-size:15px;font-weight:500">{t}</div>{sub}</div></div>'
def sheet_screen():
    sheet = (f'<div style="position:absolute;left:0;right:0;bottom:0;background:{C["surface"]};border:1px solid {C["border"]};border-radius:26px 26px 0 0;padding:10px 0 22px">'
             f'<div style="width:38px;height:4px;border-radius:2px;background:{C["border"]};margin:0 auto 8px"></div>'
             f'<div style="display:flex;gap:14px;align-items:center;padding:8px 20px">{fileg("archive", "zip", 48)}<div><div style="font-size:17px;font-weight:600">project-backup.zip</div><div style="font-size:12px;color:{C["dim"]}">ZIP · 148 MB</div></div></div>'
             + sheet_row("Archive", "Browse archive", "Look inside without extracting") + sheet_row("Extract", "Extract here", "Download/") + sheet_row("FolderPlus", "Extract to “project-backup/”", "New folder next to the archive")
             + sheet_row("Folder", "Extract…", "Choose destination, password") + sheet_row("CheckCircle", "Test archive", "Verify every file can be read") + sheet_row("Info", "Properties") + '</div>')
    ov = f'<div style="position:absolute;inset:0;background:#05070aaa"></div>{sheet}'
    return list_screen_inner(ov)
def list_screen_inner(ov):
    base = list_screen()
    return base.replace('<div style="position:absolute;bottom:6px', ov + '<div style="position:absolute;bottom:6px', 1)
def ops_screen():
    def card(title, sub, f, col, msg):
        bar = f'<div style="height:5px;border-radius:3px;background:{C["elev"]};margin:8px 0 6px"><div style="width:{int(f*100)}%;height:100%;border-radius:3px;background:{col}"></div></div>' if f is not None else ""
        return (f'<div style="background:{C["surface"]};border:1px solid {C["border"]}99;border-radius:16px;padding:14px;margin:0 16px 10px"><div style="font-size:15px;font-weight:500">{title}</div>'
                f'<div style="font-size:12px;color:{C["dim"]}">{sub}</div>{bar}<div style="font-size:12px;color:{col if f is None else C["dim"]}">{msg}</div></div>')
    sheet = (f'<div style="position:absolute;left:0;right:0;bottom:0;background:{C["elev"]};border:1px solid {C["border"]};border-radius:26px 26px 0 0;padding:10px 0 26px">'
             f'<div style="width:38px;height:4px;border-radius:2px;background:{C["border"]};margin:0 auto 10px"></div><div style="font-size:17px;font-weight:600;padding:4px 20px 12px">Operations</div>'
             + card("Extracting project-backup.zip", "to project-backup", .63, C["accent"], "63% · 93 MB of 148 MB · 18.4 MB/s · 3s left")
             + card("Copying 24 items", "to Documents", 1.0, C["ok"], "24 done") .replace("height:5px", "height:0;display:none")
             + card("Compressing to Photos 2026.7z", "48 items", .18, C["accent"], "18% · 41 MB of 226 MB · 9.1 MB/s · 20s left") + '</div>')
    ov = f'<div style="position:absolute;inset:0;background:#05070aaa"></div>{sheet}'
    return list_screen_inner(ov)

def page(body, w, h, extra=""):
    return f'<!doctype html><meta charset=utf-8><body style="margin:0;width:{w}px;height:{h}px;font-family:Inter,Roboto,sans-serif;{extra}">{body}</body>'

def banner():
    icon = f'<svg width="132" height="132" viewBox="18 18 72 72"><defs><linearGradient id="a" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#263040"/><stop offset="1" stop-color="#0F1319"/></linearGradient><linearGradient id="b" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#7CA3FF"/><stop offset="1" stop-color="#4F82F7"/></linearGradient><clipPath id="m"><rect x="18" y="18" width="72" height="72" rx="17"/></clipPath></defs><g clip-path="url(#m)"><rect x="18" y="18" width="72" height="72" fill="url(#a)"/><path fill="url(#b)" fill-rule="evenodd" d="{MARK}"/></g></svg>'
    chips = "".join(f'<span style="padding:9px 16px;border-radius:20px;background:{C["surface"]};border:1px solid {C["border"]};font-size:17px;color:{C["text"]}">{t}</span>' for t in ["ZIP · 7z · TAR · GZ · BZ2 · XZ · LZ4", "AES-256", "Trash & Undo", "Code editor", "No ads · No network"])
    left = (f'<div style="position:absolute;left:90px;top:120px;width:760px"><div style="display:flex;align-items:center;gap:30px">{icon}<div style="font-size:110px;font-weight:800;letter-spacing:6px;line-height:1">ARCV</div></div>'
            f'<div style="font-size:38px;font-weight:600;margin-top:34px;line-height:1.25">Archive &amp; file manager<br><span style="color:{C["accent"]}">for Android, rebuilt properly.</span></div>'
            f'<div style="font-size:20px;color:{C["dim"]};margin-top:18px;max-width:640px;line-height:1.5">Finder-inspired browsing, safe extraction, real progress, and animations that stay out of your way.</div>'
            f'<div style="display:flex;flex-wrap:wrap;gap:10px;margin-top:30px">{chips}</div></div>')
    right = (f'<div style="position:absolute;left:1010px;top:70px;transform:rotate(5deg) scale(.95);transform-origin:top left">{sheet_screen()}</div>'
             f'<div style="position:absolute;left:880px;top:140px;transform:rotate(-4deg) scale(.95);transform-origin:top left;z-index:0">{list_screen()}</div>')
    right = right.replace("left:1010px;top:70px", "left:1180px;top:90px")
    bg = f'<div style="position:absolute;inset:0;background:radial-gradient(900px 500px at 85% 10%,#1d2b4d 0,transparent 60%),linear-gradient(160deg,#171d27,#0d1015)"></div>'
    return page(bg + left + right, 1800, 760, f"background:{C['bg']};color:{C['text']};overflow:hidden;position:relative")

def preview():
    cap = lambda t: f'<div style="text-align:center;margin-top:18px;font-size:17px;color:{C["dim"]}">{t}</div>'
    cols = "".join(f'<div>{p}{cap(c)}</div>' for p, c in [(list_screen(), "Browse · tags · selection"), (grid_screen(), "Grid · item counts · thumbnails"), (sheet_screen(), "Archive actions"), (ops_screen(), "Real progress · queue")])
    body = (f'<div style="padding:46px 56px 30px"><div style="font-size:30px;font-weight:700;margin-bottom:6px">Design preview</div>'
            f'<div style="font-size:16px;color:{C["warn"]};margin-bottom:34px">Concept render built from ARCV\'s design tokens — not screenshots of the running app (it has not been run on a device yet).</div>'
            f'<div style="display:flex;gap:34px">{cols}</div></div>')
    return page(body, 1480, 820, f"background:linear-gradient(160deg,#171d27,#0d1015);color:{C['text']}")

out = os.path.join(ROOT, "assets/readme"); os.makedirs(out, exist_ok=True)
jobs = [("banner", banner(), 1800, 760), ("preview", preview(), 1480, 820)]
from playwright.sync_api import sync_playwright
with sync_playwright() as pw:
    b = pw.chromium.launch()
    for name, html, w, h in jobs:
        pg = b.new_page(viewport={"width": w, "height": h}, device_scale_factor=1)
        pg.set_content(html); pg.wait_for_timeout(300)
        pg.screenshot(path=f"/tmp/{name}_raw.png"); pg.close()
    b.close()
print("rendered")
