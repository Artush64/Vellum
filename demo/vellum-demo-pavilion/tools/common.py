"""Shared vector sheet helpers for the Vellum Demo Pavilion drawings.

All geometry and content in this generator are original to the Vellum demo project.
Coordinates are millimetres on an A3 landscape sheet (420 x 297 mm).
"""
from __future__ import annotations

from html import escape
from pathlib import Path
from xml.sax.saxutils import escape as xml_escape

SHEET_W = 420.0
SHEET_H = 297.0

PAPER = "#F8F5EE"
INK = "#20292B"
INK_SOFT = "#465657"
MUTED = "#6E7976"
LINE = "#48595A"
LINE_LIGHT = "#AEB8B3"
SAGE = "#DDE5D3"
SAGE_DARK = "#8FA277"
TERRACOTTA = "#B96548"
TERRACOTTA_SOFT = "#E7C3B1"
TIMBER = "#C99B6B"
TIMBER_LIGHT = "#EAD8BE"
GLASS = "#CFE0E8"
GLASS_LINE = "#4E788A"
STEEL = "#667683"
CONCRETE_LIGHT = "#DAD6CB"

REPO_ROOT = Path(__file__).resolve().parents[3]
FONT_DIR = REPO_ROOT / "app" / "src" / "main" / "res" / "font"


def esc(text: str) -> str:
    return xml_escape(str(text))


def line(x1, y1, x2, y2, stroke=LINE, sw=0.22, dash=None, opacity=1.0, cap="butt"):
    extra = f' stroke-dasharray="{dash}"' if dash else ""
    op = f' opacity="{opacity}"' if opacity != 1.0 else ""
    return (
        f'<line x1="{x1:.3f}" y1="{y1:.3f}" x2="{x2:.3f}" y2="{y2:.3f}" '
        f'stroke="{stroke}" stroke-width="{sw}" stroke-linecap="{cap}"{extra}{op}/>'
    )


def rect(x, y, w, h, fill="none", stroke="none", sw=0.22, rx=0.0, dash=None, opacity=1.0):
    extra = f' stroke-dasharray="{dash}"' if dash else ""
    rx_attr = f' rx="{rx}"' if rx else ""
    op = f' opacity="{opacity}"' if opacity != 1.0 else ""
    return (
        f'<rect x="{x:.3f}" y="{y:.3f}" width="{w:.3f}" height="{h:.3f}" '
        f'fill="{fill}" stroke="{stroke}" stroke-width="{sw}"{rx_attr}{extra}{op}/>'
    )


def path(d, fill="none", stroke=LINE, sw=0.22, dash=None, opacity=1.0, cap="round", join="round"):
    extra = f' stroke-dasharray="{dash}"' if dash else ""
    op = f' opacity="{opacity}"' if opacity != 1.0 else ""
    return (
        f'<path d="{d}" fill="{fill}" stroke="{stroke}" stroke-width="{sw}" '
        f'stroke-linecap="{cap}" stroke-linejoin="{join}"{extra}{op}/>'
    )


def circle(cx, cy, r, fill="none", stroke="none", sw=0.22, opacity=1.0, dash=None):
    extra = f' stroke-dasharray="{dash}"' if dash else ""
    op = f' opacity="{opacity}"' if opacity != 1.0 else ""
    return (
        f'<circle cx="{cx:.3f}" cy="{cy:.3f}" r="{r:.3f}" fill="{fill}" '
        f'stroke="{stroke}" stroke-width="{sw}"{extra}{op}/>'
    )


def text(x, y, value, size=2.4, weight=400, fill=INK, anchor="start", ls=0.0,
         transform=None, opacity=1.0, style=""):
    attrs = [
        f'x="{x:.3f}"', f'y="{y:.3f}"',
        f'font-family="Inter, Helvetica, Arial, sans-serif"',
        f'font-size="{size:.3f}"', f'font-weight="{weight}"', f'fill="{fill}"',
    ]
    if anchor != "start":
        attrs.append(f'text-anchor="{anchor}"')
    if ls:
        attrs.append(f'letter-spacing="{ls:.3f}"')
    if transform:
        attrs.append(f'transform="{transform}"')
    if opacity != 1.0:
        attrs.append(f'opacity="{opacity}"')
    if style:
        attrs.append(f'style="{style}"')
    return f'<text {" ".join(attrs)}>{esc(value)}</text>'


def multi_text(x, y, lines, size=2.2, weight=400, fill=INK, anchor="start", ls=0.0, leading=None):
    leading = leading or size * 1.35
    return "".join(
        text(x, y + i * leading, value, size, weight, fill, anchor, ls)
        for i, value in enumerate(lines)
    )


def font_css() -> str:
    faces = [
        ("Inter", 400, "inter_regular.ttf"),
        ("Inter", 500, "inter_medium.ttf"),
        ("Inter", 600, "inter_semibold.ttf"),
    ]
    rules = []
    for family, weight, filename in faces:
        p = (FONT_DIR / filename).resolve()
        rules.append(
            "@font-face{font-family:'Inter';font-style:normal;font-weight:%d;"
            "src:url('%s') format('truetype');}" % (weight, p.as_uri())
        )
    return "\n".join(rules)


def html_shell(pdf_title: str, body: str, extra_css: str = "") -> str:
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>{escape(pdf_title)}</title>
<style>
{font_css()}
@page {{ size: 420mm 297mm; margin: 0; }}
html, body {{ margin: 0; padding: 0; width: 420mm; height: 297mm; background: {PAPER}; }}
body {{ -webkit-print-color-adjust: exact; print-color-adjust: exact; }}
svg {{ display: block; width: 420mm; height: 297mm; }}
{extra_css}
</style>
</head>
<body>
{body}
</body>
</html>"""


def sheet_svg(content: str, defs: str = "") -> str:
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="420mm" height="297mm" '
        f'viewBox="0 0 420 297" role="img">\n<defs>{defs}</defs>\n{content}\n</svg>'
    )


def page_base() -> str:
    parts = [rect(0, 0, SHEET_W, SHEET_H, fill=PAPER)]
    parts.append(rect(8, 8, 404, 281, fill="none", stroke=INK, sw=0.35))
    return "".join(parts)


def title_block(sheet: str, revision: str, drawing_title: str, subtitle: str,
                status: str, sheet_code: str) -> str:
    """A3 title block occupying y=253..289, x=8..412."""
    p = []
    top = 253.0
    bottom = 289.0
    p.append(rect(8, top, 404, bottom - top, fill="#F3EFE5", stroke="none"))
    p.append(line(8, top, 412, top, INK, 0.5))
    p.append(line(120, top, 120, bottom, INK, 0.25))
    p.append(line(304, top, 304, bottom, INK, 0.25))

    # Brand column
    p.append(rect(13, 258.4, 2.4, 2.4, fill=TERRACOTTA))
    p.append(text(17.2, 261.3, "VELLUM", 5.6, 600, INK, ls=0.9))
    p.append(text(13, 266.2, "ORIGINAL DEMO PROJECT", 1.75, 500, MUTED, ls=0.45))
    p.append(text(13, 273.0, "GRAPHIC SCALE  1:50", 1.8, 500, INK_SOFT, ls=0.35))
    # 5 m scale bar = 100 mm at 1:50
    bx, by, bw, bh = 13.0, 276.2, 100.0, 2.4
    for i in range(5):
        p.append(rect(bx + i * 20, by, 20, bh,
                      fill=INK if i % 2 == 0 else "#F3EFE5", stroke=INK, sw=0.18))
    for i in range(6):
        p.append(line(bx + i * 20, by, bx + i * 20, by + bh + 1.0, INK, 0.18))
        p.append(text(bx + i * 20, by + bh + 4.0, str(i), 1.8, 500, INK_SOFT, anchor="middle"))
    p.append(text(114.0, 282.6, "METRES", 1.65, 500, MUTED, anchor="end", ls=0.3))
    p.append(text(13, 286.0, "All dimensions in metres unless noted.", 1.65, 400, MUTED))

    # Project column
    p.append(text(126, 259.6, "PROJECT", 1.75, 500, MUTED, ls=0.45))
    p.append(text(126, 266.6, "Vellum Demo Pavilion", 6.0, 600, INK))
    p.append(line(126, 269.8, 298, 269.8, LINE_LIGHT, 0.2))
    p.append(text(126, 275.0, "DRAWING", 1.75, 500, MUTED, ls=0.45))
    p.append(text(126, 281.0, drawing_title, 4.1, 600, INK))
    p.append(text(126, 285.8, subtitle, 1.92, 400, INK_SOFT))

    # Sheet / revision column
    p.append(text(310, 258.5, "REVISION", 1.7, 500, MUTED, ls=0.4))
    p.append(text(406, 258.5, "SHEET", 1.7, 500, MUTED, anchor="end", ls=0.4))
    p.append(text(309, 267.4, revision, 8.6, 600, TERRACOTTA if revision != "A" else INK))
    p.append(text(406, 267.4, sheet_code, 5.7, 600, INK, anchor="end"))
    p.append(line(308, 270.4, 407, 270.4, LINE_LIGHT, 0.2))
    p.append(text(310, 275.4, "SCALE", 1.65, 500, MUTED, ls=0.35))
    p.append(text(310, 279.2, "1:50 @ A3", 2.5, 500, INK))
    p.append(text(406, 275.4, "DATE", 1.65, 500, MUTED, anchor="end", ls=0.35))
    p.append(text(406, 279.2, "DEC 2026", 2.5, 500, INK, anchor="end"))
    p.append(line(308, 281.4, 407, 281.4, LINE_LIGHT, 0.2))
    p.append(text(310, 286.2, "STATUS", 1.62, 500, MUTED, ls=0.35))
    p.append(text(406, 286.2, status, 2.05, 500, INK, anchor="end"))
    return "".join(p)


def north_arrow(cx: float, cy: float, r: float = 4.8) -> str:
    p = [circle(cx, cy, r, fill="#F3EFE5", stroke=INK, sw=0.25)]
    p.append(path(f"M {cx:.2f} {cy - r + 1.1:.2f} L {cx + 1.55:.2f} {cy + 2.0:.2f} "
                  f"L {cx:.2f} {cy + 1.0:.2f} L {cx - 1.55:.2f} {cy + 2.0:.2f} Z",
                  fill=INK, stroke="none"))
    p.append(text(cx, cy - r - 1.2, "N", 2.2, 600, INK, anchor="middle", ls=0.2))
    return "".join(p)


def hatch_defs() -> str:
    return f"""
    <pattern id="earthHatch" width="2.6" height="2.6" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">
      <line x1="0" y1="0" x2="0" y2="2.6" stroke="{LINE_LIGHT}" stroke-width="0.18" opacity="0.7"/>
    </pattern>
    <pattern id="concreteHatch" width="1.8" height="1.8" patternUnits="userSpaceOnUse">
      <circle cx="0.5" cy="0.5" r="0.18" fill="{MUTED}" opacity="0.45"/>
      <circle cx="1.35" cy="1.2" r="0.13" fill="{MUTED}" opacity="0.35"/>
    </pattern>
    <pattern id="soilDots" width="2.4" height="2.4" patternUnits="userSpaceOnUse">
      <circle cx="0.6" cy="0.7" r="0.2" fill="{MUTED}" opacity="0.4"/>
      <circle cx="1.8" cy="1.7" r="0.14" fill="{MUTED}" opacity="0.35"/>
    </pattern>
    <linearGradient id="windowView" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="#E8F0F2"/>
      <stop offset="0.62" stop-color="#D6E5E7"/>
      <stop offset="1" stop-color="#C3D8C4"/>
    </linearGradient>
    <linearGradient id="paperShade" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="#FBF9F3"/>
      <stop offset="1" stop-color="#F3EFE4"/>
    </linearGradient>
    """
