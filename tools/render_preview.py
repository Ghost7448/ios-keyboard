#!/usr/bin/env python3
"""
Renders the keyboard from app/src/main/assets/keyboard.json to PNG so the layout,
colours and key order can be looked at without a device.

It uses exactly the same numbers the app draws with: the metrics and theme colours
from keyboard.json, and the same key-width maths as KeyboardView.rebuild().

    python3 tools/render_preview.py out_dir
"""
import json
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
DATA = os.path.join(ROOT, "app/src/main/assets/keyboard.json")

PHONE_W = 390
PHONE_H = 844
CHROME = os.environ.get("CHROME", "google-chrome")


def parse_color(value):
    s = value.lstrip("#")
    if len(s) == 8:
        return (int(s[2:4], 16), int(s[4:6], 16), int(s[6:8], 16), int(s[0:2], 16) / 255.0)
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), 1.0)


def css(value):
    r, g, b, a = parse_color(value)
    return "rgba(%d,%d,%d,%.3f)" % (r, g, b, a)


def is_dark(value):
    r, g, b, a = parse_color(value)
    return (0.299 * r + 0.587 * g + 0.114 * b) < 140


def esc(s):
    return (s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"))


SHIFT_SVG = """<svg width="{w}" height="{h}" viewBox="0 0 24 24" fill="none"
 stroke="{c}" stroke-width="1.8" stroke-linejoin="round">
 <path d="M12 4 L19 12 H15.6 V19 H8.4 V12 H5 Z"/></svg>"""

SHIFT_SVG_FILL = """<svg width="{w}" height="{h}" viewBox="0 0 24 24" fill="{c}"
 stroke="{c}" stroke-width="1.2" stroke-linejoin="round">
 <path d="M12 4 L19 12 H15.6 V19 H8.4 V12 H5 Z"/></svg>"""

BACKSPACE_SVG = """<svg width="{w}" height="{h}" viewBox="0 0 24 24" fill="none"
 stroke="{c}" stroke-width="1.7" stroke-linejoin="round" stroke-linecap="round">
 <path d="M8 6 H20 V18 H8 L3 12 Z"/><path d="M11.5 9.5 L16.5 14.5 M16.5 9.5 L11.5 14.5"/></svg>"""

GLOBE_SVG = """<svg width="{w}" height="{h}" viewBox="0 0 24 24" fill="none"
 stroke="{c}" stroke-width="1.6">
 <circle cx="12" cy="12" r="8"/><path d="M4 12 H20"/>
 <ellipse cx="12" cy="12" rx="3.6" ry="8"/></svg>"""


def glyph_svg(kind, color, size):
    tpl = {"shift": SHIFT_SVG, "shift_on": SHIFT_SVG_FILL,
           "backspace": BACKSPACE_SVG, "lang": GLOBE_SVG}[kind]
    return tpl.format(w=size, h=size, c=color)


def key_html(key, x, y, w, h, metrics, theme, shift_on, popup_index=None):
    style = theme["style"]
    special = key.get("type", "char") != "char"
    radius = metrics["keyRadiusGlass"] if style == "glass" else metrics["keyRadius"]
    bg = theme["specialKeyBackground"] if special else theme["keyBackground"]
    shadow = theme["specialKeyShadow"] if special else theme["keyShadow"]
    parts = [
        "position:absolute",
        "left:%.2fpx" % x,
        "top:%.2fpx" % y,
        "width:%.2fpx" % w,
        "height:%.2fpx" % h,
        "border-radius:%.2fpx" % radius,
        "background:%s" % css(bg),
    ]
    shadow_alpha = parse_color(shadow)[3]
    if shadow_alpha > 0:
        parts.append("box-shadow:0 %.2fpx 0 %s" % (metrics["shadowOffset"], css(shadow)))
    if style == "glass":
        parts.append("background-image:linear-gradient(%s,%s)" % (css(theme["glassTop"]), css(theme["glassBottom"])))
        if parse_color(theme["keyBorder"])[3] > 0:
            parts.append("border:1px solid %s" % css(theme["keyBorder"]))
    inner = ""
    kind = key.get("type", "char")
    label = key.get("t", "")
    if kind == "char" and shift_on and key.get("u"):
        label = key["u"]
    colour = css(theme["specialKeyText"] if special else theme["keyText"])
    if kind in ("shift", "backspace", "lang"):
        name = "shift_on" if (kind == "shift" and shift_on) else kind
        inner = ('<div style="position:absolute;left:0;right:0;top:50%%;transform:translateY(-50%%);'
                 'display:flex;align-items:center;justify-content:center">%s</div>'
                 % glyph_svg(name, colour, h * 0.52))
    else:
        fs = metrics["specialTextSize"] if special else metrics["keyTextSize"]
        weight = 400 if special else 300
        # same baseline rule as KeyboardView.drawCentered
        arabic = any("\u0600" <= ch <= "\u06ff" for ch in label)
        factor = 0.12 if arabic else 0.34
        shift = (factor - 0.3) * fs
        inner = ('<div style="position:absolute;left:0;right:0;top:50%%;'
                 'transform:translateY(calc(-50%% + %.2fpx));text-align:center;'
                 'font-size:%.1fpx;line-height:1;font-weight:%d;color:%s">%s</div>'
                 % (shift, fs, weight, colour, esc(label)))
    return '<div class="key" style="%s">%s</div>' % (";".join(parts), inner)


def layout_rows(rows, metrics, width):
    side = metrics["sideMargin"]
    gap = metrics["keyGapX"]
    ref_pitch = (width - 2 * side + gap) / 10.0
    key_h = (ref_pitch - gap) * metrics["keyAspect"]
    out = []
    y = metrics["topPad"]
    for row in rows:
        units = sum(k.get("w", 1.0) for k in row)
        pitch = (width - 2 * side + gap) / units
        x = side
        placed = []
        for k in row:
            kw = k.get("w", 1.0) * pitch - gap
            placed.append((k, x, y, kw, key_h))
            x += kw + gap
        out.append(placed)
        y += key_h + metrics["rowGapY"]
    total_h = y - metrics["rowGapY"] + metrics["bottomPad"]
    return out, key_h, total_h


def build_html(data, lang, layer, theme_name, suggestions=None, popup_key=None):
    metrics = data["metrics"]
    theme = data["themes"][theme_name]
    rows = data["layouts"][lang][layer]
    placed, key_h, kb_h = layout_rows(rows, metrics, PHONE_W)
    dark = is_dark(theme["kbBackground"])
    app_bg = ("linear-gradient(160deg,#2b3a67,#4a2f5e 45%,#12333f)" if dark
              else "linear-gradient(160deg,#dfe9ff,#f6e7f7 45%,#e2f6ef)")
    body_text = "#F2F2F7" if dark else "#1C1C1E"
    app = []
    app.append('<div style="position:absolute;left:0;top:0;right:0;bottom:0;background:%s"></div>' % app_bg)
    app.append('<div style="position:absolute;left:16px;top:56px;right:16px;color:%s;font-size:15px;font-family:Roboto,Arial,sans-serif;opacity:.85">Messages</div>' % body_text)
    for i, line in enumerate(["Hello, how are you?", "Fine, and you?", "On my way home", "See you tomorrow"]):
        side_align = "left:16px;" if i % 2 == 0 else "right:16px;"
        app.append(
            '<div style="position:absolute;top:%dpx;%smax-width:250px;padding:10px 14px;border-radius:18px;'
            'background:%s;color:%s;font-size:14px;font-family:Roboto,Arial,sans-serif">%s</div>'
            % (100 + i * 62, side_align, "rgba(255,255,255,.18)" if dark else "rgba(255,255,255,.75)",
               body_text, line))

    strip_h = metrics["stripHeight"]
    strip_items = suggestions or []
    strip_html = ""
    if strip_items:
        for i, word in enumerate(strip_items):
            cx = 100.0 * (i + 0.5) / len(strip_items)
            strip_html += (
                '<div style="position:absolute;left:%.2f%%;top:0;bottom:0;transform:translateX(-50%%);'
                'display:flex;align-items:center;font-size:%.1fpx;font-family:Roboto,\'Noto Sans Arabic\',sans-serif;'
                'color:%s">%s</div>' % (cx, metrics["stripTextSize"], css(theme["stripText"]), esc(word))
            )
            if i < len(strip_items) - 1:
                strip_html += ('<div style="position:absolute;left:%.2f%%;top:28%%;height:44%%;width:1px;'
                               'background:%s"></div>' % (100.0 * (i + 1) / len(strip_items),
                                                           "rgba(255,255,255,.2)" if dark else "rgba(0,0,0,.2)"))

    keys_html = []
    for row in placed:
        for (k, x, y, w, h) in row:
            if k.get("type") == "spacer":
                continue
            keys_html.append(key_html(k, x, y, w, h, metrics, theme, False))

    popup_html = ""
    if popup_key:
        for row in placed:
            for (k, x, y, w, h) in row:
                if k.get("t") == popup_key:
                    alts = k.get("alts", [])
                    base = k.get("t")
                    pw, ph = w * 1.35, h * 1.10
                    left = min(max(x + w / 2 - pw / 2, 0), PHONE_W - pw)
                    opens_up = (y - ph - 3) >= 0
                    top = (y - ph - 3) if opens_up else (y + h + 3)
                    popup_html += ('<div style="position:absolute;left:%.2fpx;top:%.2fpx;width:%.2fpx;height:%.2fpx;'
                                   'border-radius:8px;background:%s;box-shadow:0 3px 8px rgba(0,0,0,.35);'
                                   'display:flex;align-items:center;justify-content:center;font-size:%.1fpx;'
                                   'font-family:Roboto,sans-serif;font-weight:300;color:%s">%s</div>'
                                   % (left, top, pw, ph, css(theme["popupBackground"]),
                                      metrics["keyTextSize"] * 1.5, css(theme["popupText"]), esc(base)))
                    if alts:
                        n = len(alts) + 1
                        aw, ah = w * 0.95, h * 0.80
                        total = aw * n
                        ax = min(max(x + w / 2 - total / 2, 2), PHONE_W - total - 2)
                        ay = (top - ah - 3) if opens_up else (top + ph + 3)
                        for i, a in enumerate([base] + alts):
                            sel = i == 0
                            popup_html += ('<div style="position:absolute;left:%.2fpx;top:%.2fpx;width:%.2fpx;height:%.2fpx;'
                                           'border-radius:6px;background:%s;display:flex;align-items:center;'
                                           'justify-content:center;font-size:%.1fpx;font-family:Roboto,sans-serif;'
                                           'font-weight:300;color:%s">%s</div>'
                                           % (ax, ay, aw, ah, css(theme["popupBackground"]),
                                              metrics["keyTextSize"] * 0.95, css(theme["popupText"]), esc(a)))
                            ax += aw

    html = """<!doctype html><html><head><meta charset="utf-8">
<style>
  html,body{margin:0;padding:0;width:%dpx;height:%dpx;overflow:hidden;
    font-family:Roboto,'Noto Sans Arabic',Arial,sans-serif;background:#000}
  .key{box-sizing:border-box}
</style></head><body>
%s
<div style="position:absolute;left:0;right:0;bottom:%dpx;height:%dpx;background:%s">%s</div>
<div style="position:absolute;left:0;right:0;bottom:0;height:%dpx;background:%s">
%s
%s
</div>
</body></html>""" % (
        PHONE_W, PHONE_H, "\n".join(app),
        kb_h, strip_h, css(theme["stripBackground"]), strip_html,
        kb_h, css(theme["kbBackground"]), "\n".join(keys_html), popup_html)

    return html, kb_h


def render(data, out_dir, name, lang, layer, theme_name, suggestions=None, popup_key=None):
    html, _ = build_html(data, lang, layer, theme_name, suggestions, popup_key)
    out_dir = os.path.abspath(out_dir)
    html_path = os.path.join(out_dir, name + ".html")
    png_path = os.path.join(out_dir, name + ".png")
    with open(html_path, "w", encoding="utf-8") as fh:
        fh.write(html)
    subprocess.run([
        CHROME, "--headless=new", "--disable-gpu", "--no-sandbox", "--hide-scrollbars",
        "--force-device-scale-factor=3", "--window-size=%d,%d" % (PHONE_W, PHONE_H),
        "--user-data-dir=/tmp/chrome-preview-" + name,
        "--screenshot=" + png_path, "file://" + html_path,
    ], check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return png_path


def main():
    out_dir = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "out")
    os.makedirs(out_dir, exist_ok=True)
    with open(DATA, encoding="utf-8") as fh:
        data = json.load(fh)
    shots = [
        ("flat_light_en", "en", "letters", "flat_light", None, None),
        ("flat_dark_en", "en", "letters", "flat_dark", None, None),
        ("glass_light_ar", "ar", "letters", "glass_light", None, None),
        ("glass_dark_ar", "ar", "letters", "glass_dark", None, None),
        ("flat_light_en_popup", "en", "letters", "flat_light", ["hel", "hello", "help"], "e"),
        ("glass_dark_en_numbers", "en", "numbers", "glass_dark", None, None),
        ("flat_light_ar_numbers", "ar", "numbers", "flat_light", None, None),
        ("glass_light_en", "en", "letters", "glass_light", ["the", "there", "them"], None),
    ]
    for name, lang, layer, theme_name, sugg, popup in shots:
        path = render(data, out_dir, name, lang, layer, theme_name, sugg, popup)
        print(path)


if __name__ == "__main__":
    main()
