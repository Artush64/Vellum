"""Longitudinal section A-A for the Vellum Demo Pavilion (final Rev B)."""
from __future__ import annotations

from common import (
    CONCRETE_LIGHT, GLASS, GLASS_LINE, INK, INK_SOFT, LINE, LINE_LIGHT, MUTED,
    PAPER, SAGE, SAGE_DARK, STEEL, TERRACOTTA, TIMBER, TIMBER_LIGHT,
    circle, hatch_defs, html_shell, line, multi_text, page_base, path, rect,
    sheet_svg, text, title_block,
)

X0 = 34.0          # page x at building west outer face X=0
YG = 206.0         # page y at ground level Y=0
S = 20.0           # 1 m = 20 mm (1:50)


def px(x: float) -> float:
    return X0 + S * x


def py(y_m: float) -> float:
    return YG - S * y_m


def draw_section() -> str:
    p: list[str] = []
    p.append(page_base())

    # --- Earth beneath ground line ---
    p.append(rect(16.0, YG, 366.0, 30.0, fill="#EDE7DB", stroke="none"))
    p.append(rect(16.0, YG, 366.0, 30.0, fill="url(#earthHatch)", stroke="none", opacity=0.55))
    p.append(rect(16.0, YG, 366.0, 30.0, fill="url(#soilDots)", stroke="none", opacity=0.65))

    # interior backdrop
    p.append(rect(px(0.30), py(3.30), (16.5 - 0.30) * S, (3.30 - 0.15) * S,
                  fill="url(#paperShade)", stroke="none"))

    # --- North wall elevation seen beyond the cut plane ---
    # Right of service core: concrete wall with two full-height slot windows
    p.append(rect(px(4.80), py(3.30), (16.5 - 4.80) * S, (3.30 - 0.15) * S,
                  fill="#E6E1D5", stroke=INK_SOFT, sw=0.24))
    # subtle concrete lift lines
    for yy in (1.05, 2.05):
        p.append(line(px(4.80), py(yy), px(16.5), py(yy), "#C8C3B7", 0.15))
    # windows with view
    wins = [(6.3, 7.2, "winA"), (12.3, 13.2, "winB")]
    for wx1, wx2, wid in wins:
        x1, x2 = px(wx1), px(wx2)
        y1, y2 = py(3.30), py(0.15)
        p.append(rect(x1, y1, x2 - x1, y2 - y1, fill="url(#windowView)", stroke="#385764", sw=0.36))
        p.append(f'<g clip-path="url(#{wid})">')
        # soft tree silhouette outside
        cx = (x1 + x2) / 2 + (2.2 if wid == "winA" else -2.4)
        p.append(circle(cx, y1 + 19.0, 7.0, fill="#C4D3BC", opacity=0.75))
        p.append(circle(cx + 4.0, y1 + 25.0, 5.0, fill="#B8CAB0", opacity=0.68))
        p.append(line(cx, y1 + 25.0, cx, y2, "#9DAA92", 0.45))
        p.append(path(f"M {x1:.2f} {y2 - 7.5:.2f} Q {(x1+x2)/2:.2f} {y2 - 10.5:.2f} {x2:.2f} {y2 - 7.0:.2f}",
                      stroke="#9BAE90", sw=0.35))
        p.append("</g>")
        # frame + central mullion + transom
        p.append(rect(x1, y1, x2 - x1, y2 - y1, fill="none", stroke="#385764", sw=0.36))
        p.append(line((x1 + x2) / 2, y1, (x1 + x2) / 2, y2, STEEL, 0.42))
        p.append(line(x1, py(2.55), x2, py(2.55), STEEL, 0.3))
        p.append(rect(x1, y2 - 1.6, x2 - x1, 1.6, fill="#D5D0C5", stroke="#385764", sw=0.2))

    # --- Service block wall elevation (left side, behind cut) ---
    p.append(rect(px(0.30), py(3.30), (4.80 - 0.30) * S, (3.30 - 0.15) * S,
                  fill="#E3DED1", stroke=INK_SOFT, sw=0.24))
    # top shadow under soffit
    p.append(line(px(0.30), py(3.18), px(4.80), py(3.18), LINE_LIGHT, 0.2))
    doors = [(0.90, 1.80, "STORE"), (3.30, 4.30, "WC")]
    for dx1, dx2, name in doors:
        x1, x2 = px(dx1), px(dx2)
        ytop = py(0.15 + 2.25)
        ybot = py(0.15)
        p.append(rect(x1 - 0.8, ytop - 0.8, x2 - x1 + 1.6, ybot - ytop + 1.0,
                      fill="#F1ECE1", stroke=INK_SOFT, sw=0.22))
        p.append(rect(x1, ytop, x2 - x1, ybot - ytop, fill="#CFA372", stroke="#6B5037", sw=0.3))
        # inset door panels
        p.append(rect(x1 + 2.2, ytop + 4.0, x2 - x1 - 4.4, (ybot - ytop) / 2 - 5.2,
                      fill="#D8AF80", stroke="#8C6844", sw=0.18))
        p.append(rect(x1 + 2.2, ytop + (ybot - ytop) / 2 + 1.0, x2 - x1 - 4.4,
                      (ybot - ytop) / 2 - 5.2, fill="#D8AF80", stroke="#8C6844", sw=0.18))
        p.append(circle(x2 - 2.7, YG - 20.0, 0.55, fill="#4B4E4B"))
        p.append(text((x1 + x2) / 2, ytop - 3.4, name, 2.05, 600, INK, anchor="middle", ls=0.45))
    # small wall-mounted room sign / store shelf line
    p.append(line(px(0.55), py(1.15), px(1.55), py(1.15), "#B9B3A7", 0.25))
    p.append(line(px(2.35), py(1.55), px(4.55), py(1.55), "#B9B3A7", 0.25))

    # --- Interior background furniture (clipped to room) ---
    p.append('<g clip-path="url(#roomClip)">')
    # low bookshelf against north wall
    sh_x1, sh_x2 = 9.55, 11.65
    sh_top = py(0.15 + 1.15)
    p.append(rect(px(sh_x1), sh_top, (sh_x2 - sh_x1) * S, py(0.15) - sh_top,
                  fill="#D9B58B", stroke="#6B5037", sw=0.26))
    p.append(line(px(sh_x1), sh_top + 2.0, px(sh_x2), sh_top + 2.0, "#6B5037", 0.2))
    bay = (sh_x2 - sh_x1) / 3.0
    book_cols = [TERRACOTTA, "#7E9486", "#5C7482", "#D3AA72", "#8A6F58"]
    for b in range(3):
        bx = px(sh_x1 + b * bay + 0.10)
        for k in range(4):
            bw = 0.9 + ((b * 5 + k * 3) % 4) * 0.35
            bh = 5.2 + ((b * 3 + k * 7) % 5) * 0.7
            p.append(rect(bx, py(0.15) - bh, bw, bh, fill=book_cols[(b + k) % len(book_cols)],
                          stroke="none", opacity=0.9))
            bx += bw + 0.45
    # reading table elevation (just behind cut)
    tab_x1, tab_x2 = 6.4, 9.4
    tab_top = py(0.15 + 0.75)
    p.append(rect(px(tab_x1), tab_top, (tab_x2 - tab_x1) * S, 1.5, fill="#D9B58B",
                  stroke="#6B5037", sw=0.26))
    for lx in (tab_x1 + 0.22, tab_x2 - 0.30):
        p.append(rect(px(lx), tab_top + 1.5, 0.8 * S / 10, py(0.15) - tab_top - 1.5,
                      fill="#B58B5D", stroke="#6B5037", sw=0.18))
    # objects on table: a book and a small vase
    p.append(rect(px(7.7), tab_top - 1.2, 7.5, 1.2, fill=TERRACOTTA, stroke="none"))
    p.append(path(f"M {px(8.62):.2f} {tab_top:.2f} Q {px(8.62):.2f} {tab_top-4.0:.2f} {px(8.76):.2f} {tab_top-4.4:.2f} "
                  f"L {px(8.90):.2f} {tab_top-4.4:.2f} Q {px(9.04):.2f} {tab_top-4.0:.2f} {px(9.04):.2f} {tab_top:.2f} Z",
                  fill="#8EA093", stroke="none"))
    # pendant lamps over the table
    for lx in (7.2, 8.4):
        cx = px(lx)
        p.append(line(cx, py(3.30), cx, py(2.42), INK_SOFT, 0.18))
        p.append(path(f"M {cx - 4.0:.2f} {py(2.28):.2f} Q {cx:.2f} {py(2.06):.2f} {cx + 4.0:.2f} {py(2.28):.2f} Z",
                      fill="#D1A066", stroke="#6B5037", sw=0.25))
        p.append(circle(cx, py(2.28) + 0.9, 0.8, fill="#F8E7B9", stroke="none"))
    # one scale figure standing in the hall (generic, abstract)
    fx, fb = px(11.45), py(0.15)
    col = "#7D8984"
    p.append(circle(fx, fb - 31.4, 1.65, fill=col, stroke="none", opacity=0.82))
    p.append(path(f"M {fx-2.3:.2f} {fb-28.6:.2f} Q {fx-2.9:.2f} {fb-24.0:.2f} {fx-2.1:.2f} {fb-17.2:.2f} "
                  f"L {fx-0.2:.2f} {fb-17.2:.2f} L {fx:.2f} {fb-24.0:.2f} L {fx+0.2:.2f} {fb-17.2:.2f} "
                  f"L {fx+2.1:.2f} {fb-17.2:.2f} Q {fx+2.9:.2f} {fb-24.0:.2f} {fx+2.3:.2f} {fb-28.6:.2f} Z",
                  fill=col, stroke="none", opacity=0.82))
    p.append(line(fx - 0.9, fb - 17.2, fx - 1.1, fb - 0.4, col, 1.05, opacity=0.82, cap="round"))
    p.append(line(fx + 0.9, fb - 17.2, fx + 1.2, fb - 0.4, col, 1.05, opacity=0.82, cap="round"))
    p.append("</g>")

    # --- Ground line ---
    p.append(line(16.0, YG, 381.0, YG, INK, 0.5))
    # small grass tufts outside building
    for gx in (27.0, 29.2, 31.0, 373.0, 376.4):
        p.append(path(f"M {gx:.2f} {YG:.2f} q -0.8 -2.2 -2.0 -2.8 M {gx:.2f} {YG:.2f} q 0.2 -2.6 0.5 -3.2 "
                      f"M {gx:.2f} {YG:.2f} q 1.2 -1.7 2.2 -2.0",
                      stroke=SAGE_DARK, sw=0.3, opacity=0.85))

    # --- Hardcore + footing + slab / walls cut ---
    p.append(rect(px(0.30), py(-0.15), (16.5 - 0.30) * S, 3.2, fill="#D7D2C7", stroke="none"))
    p.append(rect(px(0.30), py(-0.15), (16.5 - 0.30) * S, 3.2, fill="url(#concreteHatch)", stroke="none", opacity=0.8))
    p.append(line(px(16.5), py(-0.15) + 3.2, px(0.30), py(-0.15) + 3.2, LINE_LIGHT, 0.2))
    # footings
    p.append(rect(px(-0.25), py(-0.75), 0.80 * S, 0.60 * S, fill=INK, stroke="none"))
    p.append(rect(px(16.30), py(-0.75), 0.75 * S, 0.60 * S, fill=INK, stroke="none"))
    # slab
    p.append(rect(px(0.0), py(0.15), 16.8 * S, 0.30 * S, fill=INK, stroke="none"))
    # walls cut
    p.append(rect(px(0.0), py(3.30), 0.30 * S, (3.30 - 0.15) * S, fill=INK, stroke="none"))
    p.append(rect(px(16.5), py(3.30), 0.30 * S, (3.30 - 0.15) * S, fill=INK, stroke="none"))
    # thin white cut separation line at slab/wall junction is intentionally absent (monolithic)

    # --- Roof canopy: layered cut ---
    rx1, rx2 = px(-0.45), px(17.25)
    ry1, ry2 = py(3.60), py(3.30)
    p.append(rect(rx1, ry1, rx2 - rx1, ry2 - ry1, fill="#D8C5A6", stroke="none"))
    p.append(rect(rx1, ry1, rx2 - rx1, ry2 - ry1, fill="url(#roofIns)", stroke="none", opacity=0.85))
    # top metal skin, bottom timber slat soffit
    p.append(rect(rx1, ry1, rx2 - rx1, 1.15, fill=INK, stroke="none"))
    p.append(rect(rx1, ry2 - 0.95, rx2 - rx1, 0.95, fill="#C99B6B", stroke="none"))
    p.append(rect(rx1, ry1, rx2 - rx1, ry2 - ry1, fill="none", stroke=INK, sw=0.32))
    # standing seam ticks
    sx = rx1 + 5.0
    while sx < rx2 - 2:
        p.append(line(sx, ry1 - 0.9, sx, ry1, INK_SOFT, 0.14, opacity=0.75))
        sx += 10.0
    # fascia ends
    p.append(rect(rx1, ry1, 1.4, ry2 - ry1, fill=INK, stroke="none"))
    p.append(rect(rx2 - 1.4, ry1, 1.4, ry2 - ry1, fill=INK, stroke="none"))
    # roof drainage outlet hint at east eave
    p.append(rect(rx2 - 9.0, ry2 + 0.2, 1.1, 1.3, fill=STEEL, stroke="none"))

    # --- Callouts above roof ---
    def callout(nx, ny, title, sub, lx, ly, ex, ey):
        g = [
            text(nx, ny, title, 2.08, 600, INK, ls=0.28),
            text(nx, ny + 3.3, sub, 1.82, 400, MUTED),
            path(f"M {lx:.2f} {ly:.2f} L {ex:.2f} {ly:.2f} L {ex:.2f} {ey:.2f}",
                 stroke=INK_SOFT, sw=0.22),
            circle(ex, ey, 0.65, fill=INK),
        ]
        return "".join(g)

    p.append(callout(48, 103, "STANDING-SEAM ROOF CANOPY",
                     "Insulated build-up over timber slat soffit", 93, 103, 205, ry1 + 0.6))
    p.append(callout(244, 103, "BOARD-FORMED CONCRETE",
                     "Walls, slab and downstand footings", 282, 103, px(16.67), 154))

    # --- Section header ---
    p.append(text(14, 21.5, "LONGITUDINAL SECTION A–A", 5.4, 600, INK, ls=0.45))
    p.append(text(14, 26.8, "Looking north · Reading Hall, Gallery and service wall beyond the cut", 2.25, 400, INK_SOFT))
    p.append(text(14, 31.0, "Final coordinated design (Revision B) · Scale 1:50 at A3", 2.05, 500, TERRACOTTA))

    # --- Key plan panel ---
    kx, ky, kw, kh = 326.0, 14.0, 82.0, 46.0
    p.append(rect(kx, ky, kw, kh, fill="#F3EFE5", stroke=LINE_LIGHT, sw=0.25, rx=1.0))
    p.append(text(kx + 4, ky + 5.6, "KEY PLAN", 1.8, 600, INK, ls=0.4))
    p.append(text(kx + kw - 4, ky + 5.6, "N ↑", 1.7, 500, MUTED, anchor="end"))
    K = 2.55
    bx, by = 342.0, 25.5
    kpx = lambda x: bx + K * x
    kpy = lambda z: by + K * z
    # deck + nook in key plan
    deck_pts = [(1.8, 7.2), (12.0, 7.2), (12.0, 8.1), (15.6, 8.1), (15.6, 7.2),
                (16.5, 7.2), (16.5, 9.8), (1.8, 9.8)]
    p.append(f'<polygon points="{" ".join(f"{kpx(x):.2f},{kpy(z):.2f}" for x, z in deck_pts)}" '
             f'fill="{TIMBER_LIGHT}" stroke="#8A6A47" stroke-width="0.18"/>')
    p.append(rect(kpx(0), kpy(0), 16.8 * K, 7.2 * K, fill="#F8F5EE", stroke=INK, sw=0.32))
    p.append(rect(kpx(12), kpy(7.2), 3.6 * K, 0.9 * K, fill="#F8F5EE", stroke=INK, sw=0.25))
    # service block + open plan hint
    p.append(rect(kpx(0.3), kpy(0.3), 4.5 * K, 2.7 * K, fill="#DAD5C9", stroke=INK_SOFT, sw=0.18))
    p.append(line(kpx(2.1), kpy(0.3), kpx(2.1), kpy(3.0), INK_SOFT, 0.15))
    # south glazing line
    p.append(line(kpx(0.3), kpy(7.05), kpx(16.5), kpy(7.05), GLASS_LINE, 0.35))
    # section cut line
    sy = kpy(4.2)
    p.append(line(kpx(-0.9), sy, kpx(17.5), sy, "#435658", 0.28, dash="2.6 0.8 0.5 0.8"))
    for cx in (kpx(-1.5), kpx(18.1)):
        p.append(path(f"M {cx:.2f} {sy - 1.0:.2f} L {cx - 1.3:.2f} {sy - 3.8:.2f} L {cx + 1.3:.2f} {sy - 3.8:.2f} Z",
                      fill=INK, stroke="none"))
        p.append(circle(cx, sy, 2.0, fill=PAPER, stroke=INK, sw=0.3))
        p.append(text(cx, sy + 0.72, "A", 1.9, 600, INK, anchor="middle"))
    p.append(text(kx + kw - 4, ky + kh - 2.6, "NOT TO SCALE", 1.45, 500, MUTED, anchor="end", ls=0.25))

    # --- Level markers on right ---
    levels = [
        (py(3.60), py(3.60), "+3.60", "ROOF"),
        (py(3.30), py(3.30) + 1.0, "+3.30", "SOFFIT"),
        (py(0.15), py(0.15) - 4.7, "+0.15", "FFL"),
        (py(0.00), py(0.00) + 1.7, "±0.00", "GROUND"),
        (py(-0.75), py(-0.75) + 3.8, "-0.75", "FOOTING"),
    ]
    for actual_y, label_y, val, name in levels:
        p.append(path(f"M 382.5 {actual_y:.2f} L 386.5 {actual_y:.2f} L 389.5 {label_y:.2f}",
                      stroke=INK_SOFT, sw=0.2))
        p.append(path(f"M 381.0 {actual_y-1.25:.2f} L 384.0 {actual_y-1.25:.2f} L 382.5 {actual_y:.2f} Z",
                      fill=INK, stroke="none"))
        p.append(text(390.2, label_y + 0.65, val, 1.78, 600, INK))
        p.append(text(408.5, label_y + 0.65, name, 1.62, 500, MUTED, anchor="end", ls=0.28))

    # --- Dimensions ---
    # overall height above ground
    p.append(line(24.5, py(3.60), 16.2, py(3.60), LINE_LIGHT, 0.18))
    p.append(line(16.0, YG, 16.2, YG, LINE_LIGHT, 0.18))
    p.append(line(18.2, py(3.60), 18.2, YG, LINE, 0.18))
    for yy in (py(3.60), YG):
        p.append(line(17.45, yy + 0.75, 18.95, yy - 0.75, INK, 0.3))
    cy = (py(3.60) + YG) / 2
    p.append(text(16.8, cy, "3600", 1.95, 500, INK_SOFT, anchor="middle", ls=0.2,
                  transform=f"rotate(-90 16.8 {cy:.2f})"))
    # roof overhang dimensions
    for x1, x2, lab in ((px(-0.45), px(0), "450"), (px(16.8), px(17.25), "450")):
        yy = 124.5
        p.append(line(x1, yy, x2, yy, LINE, 0.18))
        p.append(line(x1, yy - 0.75, x1 + 0.75, yy + 0.75, INK, 0.28))
        p.append(line(x2, yy - 0.75, x2 + 0.75, yy + 0.75, INK, 0.28))
        p.append(line(x1, yy - 1.0, x1, ry1 - 0.5, LINE_LIGHT, 0.15))
        p.append(line(x2, yy - 1.0, x2, ry1 - 0.5, LINE_LIGHT, 0.15))
        p.append(text((x1 + x2) / 2, yy - 1.2, lab, 1.75, 500, INK_SOFT, anchor="middle"))
    # overall width below ground fill
    wy = 245.0
    for xx in (px(0), px(16.8)):
        p.append(line(xx, 237.0, xx, wy + 1.8, LINE_LIGHT, 0.18))
    p.append(line(px(0), wy, px(16.8), wy, LINE, 0.18))
    for xx in (px(0), px(16.8)):
        p.append(line(xx - 0.75, wy + 0.75, xx + 0.75, wy - 0.75, INK, 0.3))
    p.append(rect(px(8.4) - 7.0, wy - 3.0, 14.0, 3.4, fill=PAPER, stroke="none"))
    p.append(text(px(8.4), wy - 0.7, "16800", 2.0, 500, INK_SOFT, anchor="middle", ls=0.25))
    p.append(text(14, 249.7, "Section cut at Z = 4.20 m through the Reading Hall · Final coordinated scheme (Rev B)",
                  1.7, 400, MUTED))

    # --- Title block ---
    p.append(title_block("A-201", "B", "Longitudinal Section A–A",
                         "Final coordinated design · timber roof, concrete walls, glazed south front",
                         "COORDINATED DESIGN", "A-201"))

    # local defs: clips + roof insulation hatch
    defs = hatch_defs() + f"""
    <pattern id="roofIns" width="4" height="3" patternUnits="userSpaceOnUse">
      <path d="M 0 1.5 L 1 0.4 L 2 2.6 L 3 1.5 L 4 0.4" fill="none" stroke="{INK_SOFT}" stroke-width="0.15" opacity="0.65"/>
    </pattern>
    <clipPath id="winA"><rect x="{px(6.3):.2f}" y="{py(3.30):.2f}" width="{0.9*S:.2f}" height="{(3.30-0.15)*S:.2f}"/></clipPath>
    <clipPath id="winB"><rect x="{px(12.3):.2f}" y="{py(3.30):.2f}" width="{0.9*S:.2f}" height="{(3.30-0.15)*S:.2f}"/></clipPath>
    <clipPath id="roomClip"><rect x="{px(0.30):.2f}" y="{py(3.30):.2f}" width="{(16.5-0.30)*S:.2f}" height="{(3.30-0.15)*S:.2f}"/></clipPath>
    """
    return sheet_svg("".join(p), defs)


def section_html() -> str:
    return html_shell("Vellum Demo Pavilion - Longitudinal Section A-A", draw_section())
