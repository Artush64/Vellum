"""Original ground-floor plans for the Vellum Demo Pavilion (Rev A and Rev B)."""
from __future__ import annotations

from common import (
    CONCRETE_LIGHT, GLASS, GLASS_LINE, INK, INK_SOFT, LINE, LINE_LIGHT, MUTED,
    PAPER, SAGE, SAGE_DARK, STEEL, TERRACOTTA, TIMBER, TIMBER_LIGHT,
    circle, esc, hatch_defs, html_shell, line, multi_text, north_arrow, page_base,
    path, rect, sheet_svg, text, title_block,
)

# Sheet mapping: 1 m = 20 mm (1:50 on A3)
X0, Y0, S = 48.0, 35.0, 20.0


def px(x: float) -> float:
    return X0 + S * x


def py(z: float) -> float:
    return Y0 + S * z


def dim_tick(x: float, y: float, vertical: bool = False) -> str:
    return line(x - 0.75, y + 0.75, x + 0.75, y - 0.75, INK, 0.3)


def h_dim(x1: float, x2: float, y: float, label: str) -> str:
    p = [
        line(x1, y, x2, y, LINE, 0.18),
        dim_tick(x1, y),
        dim_tick(x2, y),
    ]
    # gaps for tick readability are not needed at this weight
    p.append(text((x1 + x2) / 2, y - 1.25, label, 2.05, 500, INK_SOFT, anchor="middle", ls=0.25))
    return "".join(p)


def v_dim(y1: float, y2: float, x: float, label: str) -> str:
    cy = (y1 + y2) / 2
    p = [
        line(x, y1, x, y2, LINE, 0.18),
        dim_tick(x, y1, True),
        dim_tick(x, y2, True),
        text(x - 1.25, cy, label, 2.05, 500, INK_SOFT, anchor="middle", ls=0.2,
             transform=f"rotate(-90 {x - 1.25:.2f} {cy:.2f})"),
    ]
    return "".join(p)


def glass_h(x1: float, x2: float, z: float, thick: float = 0.10) -> str:
    y1, y2 = py(z - thick / 2), py(z + thick / 2)
    return "".join([
        rect(px(x1), y1, px(x2) - px(x1), y2 - y1, fill=GLASS, stroke=GLASS_LINE, sw=0.25),
        line(px(x1), (y1 + y2) / 2, px(x2), (y1 + y2) / 2, GLASS_LINE, 0.12),
    ])


def glass_v(x: float, z1: float, z2: float, thick: float = 0.10) -> str:
    x1, x2 = px(x - thick / 2), px(x + thick / 2)
    return "".join([
        rect(x1, py(z1), x2 - x1, py(z2) - py(z1), fill=GLASS, stroke=GLASS_LINE, sw=0.25),
        line((x1 + x2) / 2, py(z1), (x1 + x2) / 2, py(z2), GLASS_LINE, 0.12),
    ])


def wall(x1: float, z1: float, x2: float, z2: float) -> str:
    return rect(px(x1), py(z1), px(x2) - px(x1), py(z2) - py(z1), fill=INK, stroke="none")


def label(xm: float, zm: float, title: str, sub: str | None = None, size: float = 2.65):
    cx, cy = px(xm), py(zm)
    p = [text(cx, cy, title, size, 600, INK, anchor="middle", ls=0.32)]
    if sub:
        p.append(text(cx, cy + 3.5, sub, 1.95, 400, MUTED, anchor="middle", ls=0.08))
    return "".join(p)


def cloud_path(x: float, y: float, w: float, h: float, step: float = 6.0, bump: float = 1.15) -> str:
    d = [f"M {x:.2f} {y:.2f}"]
    n = max(2, round(w / step))
    for i in range(n):
        xm, xn = x + w * (i + 0.5) / n, x + w * (i + 1) / n
        d.append(f"Q {xm:.2f} {y - bump:.2f} {xn:.2f} {y:.2f}")
    n = max(2, round(h / step))
    for i in range(n):
        ym, yn = y + h * (i + 0.5) / n, y + h * (i + 1) / n
        d.append(f"Q {x + w + bump:.2f} {ym:.2f} {x + w:.2f} {yn:.2f}")
    n = max(2, round(w / step))
    for i in range(n):
        xm, xn = x + w - w * (i + 0.5) / n, x + w - w * (i + 1) / n
        d.append(f"Q {xm:.2f} {y + h + bump:.2f} {xn:.2f} {y + h:.2f}")
    n = max(2, round(h / step))
    for i in range(n):
        ym, yn = y + h - h * (i + 0.5) / n, y + h - h * (i + 1) / n
        d.append(f"Q {x - bump:.2f} {ym:.2f} {x:.2f} {yn:.2f}")
    d.append("Z")
    return " ".join(d)


def rev_tag(cx: float, cy: float, letter: str = "B") -> str:
    return "".join([
        circle(cx, cy, 2.55, fill=TERRACOTTA, stroke=PAPER, sw=0.35),
        text(cx, cy + 0.95, letter, 2.7, 600, "#FFFFFF", anchor="middle"),
    ])


def callout_label(xm: float, zm: float, value: str, anchor="middle") -> str:
    cx, cy = px(xm), py(zm)
    w = len(value) * 1.15 + 3.0
    left = cx - w / 2 if anchor == "middle" else cx - 1.5
    return "".join([
        rect(left, cy - 2.5, w, 3.4, fill=TIMBER_LIGHT, stroke="none", rx=0.6, opacity=0.92),
        text(cx, cy, value, 1.85, 600, "#5B4631", anchor=anchor, ls=0.28),
    ])


def draw_plan(revision: str) -> str:
    rev_b = revision == "B"
    svc_depth = 3.0 if rev_b else 2.4
    p: list[str] = []
    p.append(page_base())

    # --- Site / landscape field ---
    site_l, site_t, site_r, site_b = 37.0, 23.0, 396.0, 247.0
    p.append(rect(site_l, site_t, site_r - site_l, site_b - site_t,
                  fill="#E9EDE1", stroke="#C3CEB9", sw=0.25, rx=1.2))
    # planting beds and soft landscape marks
    p.append(rect(site_l + 2, site_t + 2, site_r - site_l - 4, 6.2,
                  fill="#DFE8D5", stroke="none", rx=0.8, opacity=0.85))
    p.append(rect(site_l + 2, site_b - 7.0, site_r - site_l - 4, 5.0,
                  fill="#DFE8D5", stroke="none", rx=0.8, opacity=0.9))
    for i in range(34):
        gx = 46 + i * 10.15
        p.append(line(gx, site_t + 5.6, gx + 0.8, site_t + 4.2, SAGE_DARK, 0.16, opacity=0.55))
        p.append(line(gx + 1.4, site_t + 5.8, gx + 2.1, site_t + 4.5, SAGE_DARK, 0.16, opacity=0.45))
    for i in range(0, 12):
        gx = 39.5 + i * 2.2
        p.append(line(gx, 240.0, gx + 0.8, 238.6, SAGE_DARK, 0.15, opacity=0.5))
    # subtle paved approach lines from south-west toward entry
    p.append(path(f"M {site_l + 1.5:.2f} {py(10.15):.2f} L {px(1.8):.2f} {py(10.15):.2f}",
                  stroke="#D6D2C6", sw=2.0, cap="butt"))
    p.append(path(f"M {site_l + 1.5:.2f} {py(10.15):.2f} L {px(1.8):.2f} {py(10.15):.2f}",
                  stroke="#B8B7AC", sw=0.15, cap="butt", dash="1.2 1.2"))

    # --- Deck, steps and floor plates ---
    deck_poly = None
    if rev_b:
        pts = [(1.8, 7.2), (12.0, 7.2), (12.0, 8.1), (15.6, 8.1), (15.6, 7.2),
               (16.5, 7.2), (16.5, 9.8), (1.8, 9.8)]
    else:
        pts = [(1.8, 7.2), (10.8, 7.2), (10.8, 9.8), (1.8, 9.8)]
    deck_poly = " ".join(f"{px(x):.2f},{py(z):.2f}" for x, z in pts)
    p.append(f'<polygon points="{deck_poly}" fill="{TIMBER_LIGHT}" stroke="#8A6A47" stroke-width="0.35"/>')
    # deck plank lines
    x = 2.0
    while x < (16.5 if rev_b else 10.8) - 0.05:
        if rev_b and 12.0 < x < 15.6:
            z0, z1 = 8.1, 9.8
        else:
            z0, z1 = 7.2, 9.8
        p.append(line(px(x), py(z0), px(x), py(z1), "#C8A97F", 0.12, opacity=0.75))
        x += 0.25
    # steps (two 200 mm treads, matching the 3D model)
    step_x0, step_x1 = 1.8, (16.5 if rev_b else 10.8)
    p.append(rect(px(step_x0), py(9.8), px(step_x1) - px(step_x0), py(10.2) - py(9.8),
                  fill=CONCRETE_LIGHT, stroke="#8B887D", sw=0.28))
    p.append(line(px(step_x0), py(10.0), px(step_x1), py(10.0), "#8B887D", 0.18))
    p.append(text(px(step_x1) - 1.0, py(10.14), "2 STEPS", 1.55, 500, MUTED, anchor="end", ls=0.25))

    # main floor plate and nook floor plate
    p.append(rect(px(0), py(0), px(16.8) - px(0), py(7.2) - py(0),
                  fill="#F3EFE4", stroke="none"))
    if rev_b:
        p.append(rect(px(12.0), py(7.2), px(15.6) - px(12.0), py(8.1) - py(7.2),
                      fill="#F3EFE4", stroke="none"))
        # reading-bay sill line
        p.append(rect(px(12.0), py(8.02), px(15.6) - px(12.0), py(8.10) - py(8.02),
                      fill=GLASS, stroke=GLASS_LINE, sw=0.25))

    # --- Roof canopy overhang (dashed) ---
    p.append(rect(px(-0.45), py(-0.45), px(17.25) - px(-0.45), py(8.10) - py(-0.45),
                  fill="none", stroke=INK_SOFT, sw=0.25, dash="2.2 1.4"))

    # --- Service block floors / fixtures ---
    # STORE
    p.append(rect(px(0.45), py(0.34), 1.5 * S, 0.32 * S, fill="#EAD8BE", stroke="#8A6A47", sw=0.18))
    for k in range(1, 5):
        p.append(line(px(0.45 + k * 0.3), py(0.34), px(0.45 + k * 0.3), py(0.66), "#B4956D", 0.13))
    # WC fixtures
    if rev_b:
        # toilet
        p.append(rect(px(3.28), py(0.44), 0.52 * S, 0.70 * S, fill="#F8F5EE", stroke=MUTED,
                      sw=0.22, rx=2.4))
        p.append(rect(px(3.28), py(0.40), 0.52 * S, 0.18 * S, fill="#EEEAE0", stroke=MUTED,
                      sw=0.2, rx=0.7))
        # basin
        p.append(rect(px(4.08), py(1.28), 0.52 * S, 0.42 * S, fill="#F8F5EE", stroke=MUTED,
                      sw=0.22, rx=1.0))
        # grab rails
        p.append(line(px(2.95), py(0.42), px(2.95), py(1.42), STEEL, 0.4, cap="round"))
        p.append(line(px(4.04), py(1.05), px(4.04), py(1.95), STEEL, 0.4, cap="round"))
    else:
        p.append(rect(px(2.82), py(0.44), 0.48 * S, 0.66 * S, fill="#F8F5EE", stroke=MUTED,
                      sw=0.22, rx=2.2))
        p.append(rect(px(2.82), py(0.40), 0.48 * S, 0.18 * S, fill="#EEEAE0", stroke=MUTED,
                      sw=0.2, rx=0.7))
        p.append(rect(px(3.55), py(1.18), 0.38 * S, 0.38 * S, fill="#F8F5EE", stroke=MUTED,
                      sw=0.22, rx=1.0))

    # --- Furniture ---
    # Reading table and six chairs (both revisions; present in both schemes)
    p.append(rect(px(6.4), py(3.1), 3.0 * S, 1.1 * S, fill="#D9B58B", stroke="#6B5037",
                  sw=0.32, rx=0.8))
    for i in range(1, 4):
        p.append(line(px(6.4 + i * 0.75), py(3.17), px(6.4 + i * 0.75), py(4.03),
                      "#B99265", 0.16, opacity=0.75))
    for cx_m in (6.9, 7.9, 8.9):
        for cz_m in (2.78, 4.52):
            p.append(rect(px(cx_m - 0.21), py(cz_m - 0.21), 0.42 * S, 0.42 * S,
                          fill="#F2E3CA", stroke="#6B5037", sw=0.22, rx=1.1))
    if rev_b:
        # round garden-room table + four stools
        p.append(circle(px(14.0), py(3.3), 0.55 * S, fill="#D9B58B", stroke="#6B5037", sw=0.32))
        p.append(circle(px(14.0), py(3.3), 0.43 * S, fill="none", stroke="#B99265", sw=0.14))
        for dx, dz in ((0, -0.95), (0, 0.95), (-0.95, 0), (0.95, 0)):
            p.append(rect(px(14.0 + dx - 0.21), py(3.3 + dz - 0.21), 0.42 * S, 0.42 * S,
                          fill="#F2E3CA", stroke="#6B5037", sw=0.22, rx=1.1))
        # low bookshelves against north wall
        for x1, x2 in ((4.9, 6.1), (7.5, 10.4)):
            p.append(rect(px(x1), py(0.36), (x2 - x1) * S, 0.34 * S,
                          fill="#D9B58B", stroke="#6B5037", sw=0.22))
            xx = x1 + 0.3
            while xx < x2 - 0.05:
                p.append(line(px(xx), py(0.36), px(xx), py(0.70), "#B08A5F", 0.12))
                xx += 0.3
        # reading-bay window seat
        p.append(rect(px(12.2), py(7.58), 3.2 * S, 0.42 * S, fill="#D9B58B",
                      stroke="#6B5037", sw=0.24, rx=0.8))
        p.append(line(px(12.2), py(7.72), px(15.4), py(7.72), "#B08A5F", 0.16))
    else:
        # Enclosed studio desk + archive shelving
        p.append(rect(px(12.0), py(2.3), 3.4 * S, 1.0 * S, fill="#D9B58B",
                      stroke="#6B5037", sw=0.32, rx=0.8))
        for cx_m in (12.9, 13.65, 14.4):
            p.append(rect(px(cx_m - 0.21), py(1.86), 0.42 * S, 0.42 * S,
                          fill="#F2E3CA", stroke="#6B5037", sw=0.22, rx=1.1))
        p.append(rect(px(11.45), py(0.36), 4.65 * S, 0.34 * S, fill="#D9B58B",
                      stroke="#6B5037", sw=0.22))
        xx = 11.75
        while xx < 16.05:
            p.append(line(px(xx), py(0.36), px(xx), py(0.70), "#B08A5F", 0.12))
            xx += 0.35

    # --- Walls (cut poché) ---
    # North wall with two vertical slot windows
    for x1, x2 in ((0.0, 6.3), (7.2, 12.3), (13.2, 16.8)):
        p.append(wall(x1, 0.0, x2, 0.30))
    p.append(wall(0.0, 0.0, 0.30, 7.2))            # west
    for z1, z2 in ((0.0, 1.6), (2.7, 7.2)):        # east with slot window
        p.append(wall(16.5, z1, 16.8, z2))
    # slot glazing
    p.append(glass_h(6.3, 7.2, 0.15, 0.10))
    p.append(glass_h(12.3, 13.2, 0.15, 0.10))
    p.append(glass_v(16.65, 1.6, 2.7, 0.10))

    # Service block walls
    if rev_b:
        for x1, x2 in ((0.30, 0.90), (1.80, 3.30), (4.30, 4.80)):
            p.append(wall(x1, 2.85, x2, 3.00))
        p.append(wall(4.65, 0.30, 4.80, 2.85))
        p.append(wall(2.10, 0.30, 2.25, 2.85))
    else:
        for x1, x2 in ((0.30, 0.90), (1.70, 3.10), (3.90, 4.20)):
            p.append(wall(x1, 2.55, x2, 2.70))
        p.append(wall(4.05, 0.30, 4.20, 2.55))
        p.append(wall(2.10, 0.30, 2.25, 2.55))
        # solid partition between Reading Hall and Studio
        p.append(wall(10.80, 0.30, 11.10, 6.00))

    # service doors (timber leaves shown in wall opening as fine lines)
    door_ranges = ((0.90, 1.80), (3.30, 4.30)) if rev_b else ((0.90, 1.70), (3.10, 3.90))
    sz = 2.92 if rev_b else 2.62
    for x1, x2 in door_ranges:
        p.append(line(px(x1), py(sz), px(x2), py(sz), "#B88455", 0.55))
        p.append(line(px(x1), py(sz), px(x1), py(sz - 0.12), INK, 0.28))
        p.append(line(px(x2), py(sz), px(x2), py(sz - 0.12), INK, 0.28))

    # --- South curtain wall / doors / nook glazing ---
    zf = 6.98
    if rev_b:
        for x1, x2 in ((0.30, 4.20), (5.40, 12.00), (15.60, 16.50)):
            p.append(glass_h(x1, x2, zf, 0.10))
        p.append(glass_h(4.20, 5.40, 7.02, 0.10))  # transom over door
        p.append(glass_h(12.00, 15.60, 8.06, 0.08))
        p.append(glass_v(12.04, 7.2, 8.06, 0.08))
        p.append(glass_v(15.56, 7.2, 8.06, 0.08))
        # nook mullions
        for xx in (12.04, 13.24, 14.44, 15.56):
            p.append(rect(px(xx) - 0.55, py(8.05) - 0.55, 1.1, 1.1, fill="#40545D", stroke="none"))
    else:
        for x1, x2 in ((0.30, 4.20), (5.40, 16.50)):
            p.append(glass_h(x1, x2, zf, 0.10))
        p.append(glass_h(4.20, 5.40, 7.02, 0.10))

    # structural steel columns on south facade
    for xx in (5.60, 11.20):
        p.append(rect(px(xx) - 2.2, py(zf) - 2.2, 4.4, 4.4, fill="#394B54", stroke="none"))

    # Entry door (pivot leaf + swing arc) in both revisions
    p.append(line(px(4.20), py(6.94), px(4.20), py(5.74), "#8A5A35", 0.5, cap="round"))
    p.append(path(f"M {px(5.40):.2f} {py(6.94):.2f} A {1.2 * S:.2f} {1.2 * S:.2f} 0 0 0 "
                  f"{px(4.20):.2f} {py(5.74):.2f}", stroke=INK_SOFT, sw=0.22))
    p.append(circle(px(4.20), py(6.94), 0.65, fill=INK, stroke="none"))

    # Rev A studio door leaf + swing
    if not rev_b:
        p.append(line(px(11.10), py(6.00), px(12.00), py(6.00), "#8A5A35", 0.45, cap="round"))
        p.append(path(f"M {px(12.00):.2f} {py(6.00):.2f} A {0.9 * S:.2f} {0.9 * S:.2f} 0 0 1 "
                      f"{px(11.10):.2f} {py(6.90):.2f}", stroke=INK_SOFT, sw=0.22))

    # --- Room labels ---
    if rev_b:
        p.append(label(8.0, 5.65, "READING HALL + GALLERY", "72.8 m²"))
        p.append(label(1.2, 1.60, "STORE", "4.6 m²", size=2.15))
        p.append(label(3.42, 2.20, "ACCESSIBLE WC", "6.1 m²", size=1.95))
        p.append(label(14.0, 1.55, "GARDEN ROOM", "26.3 m²", size=2.35))
    else:
        p.append(label(5.9, 5.65, "READING HALL", "60.5 m²"))
        p.append(label(1.2, 1.55, "STORE", "4.1 m²", size=2.15))
        p.append(label(3.22, 2.18, "WC", "4.1 m²", size=2.0))
        p.append(label(13.75, 1.55, "STUDIO / ARCHIVE", "35.9 m²", size=2.25))

    # Entry callout on deck
    p.append(rect(px(4.80) - 5.6, py(8.30) - 2.2, 11.2, 3.3, fill=TIMBER_LIGHT, rx=0.6, opacity=0.9))
    p.append(text(px(4.80), py(8.30), "ENTRY", 1.8, 600, "#5B4631", anchor="middle", ls=0.4))
    p.append(line(px(4.80), py(8.02), px(4.80), py(7.20), "#6B5037", 0.22))

    # Reading bay label + leader (Rev B)
    if rev_b:
        p.append(rect(px(14.1) - 10.5, py(9.05) - 2.4, 21.0, 3.5, fill=TIMBER_LIGHT, rx=0.6, opacity=0.92))
        p.append(text(px(14.1), py(9.05), "READING BAY", 1.75, 600, "#5B4631", anchor="middle", ls=0.32))
        p.append(line(px(14.4), py(8.50), px(14.4), py(8.13), "#6B5037", 0.22))
        p.append(circle(px(14.4), py(8.13), 0.55, fill="#6B5037"))
        # plan note in NE corner of site
        p.append(text(px(16.72), py(-0.42) + 2.45, "SCHEME: COORDINATED DESIGN", 1.5, 500, MUTED,
                      anchor="end", ls=0.3))
    else:
        p.append(text(px(16.72), py(-0.42) + 2.45, "SCHEME: INITIAL REVIEW", 1.5, 500, MUTED,
                      anchor="end", ls=0.3))

    # --- Revision clouds (Rev B) ---
    if rev_b:
        p.append(path(cloud_path(px(10.45), py(0.38), 1.0 * S, 6.28 * S, step=7.0, bump=1.05),
                      stroke=TERRACOTTA, sw=0.42))
        p.append(rev_tag(px(10.45) - 2.8, py(0.38) + 1.2))
        p.append(path(cloud_path(px(11.75), py(6.90), 4.1 * S, 1.48 * S, step=7.0, bump=1.0),
                      stroke=TERRACOTTA, sw=0.42))
        p.append(rev_tag(px(11.75) + 0.2, py(6.90) - 1.4))
        p.append(path(cloud_path(px(1.95), py(2.30), 3.0 * S, 1.0 * S, step=6.0, bump=0.95),
                      stroke=TERRACOTTA, sw=0.42))
        p.append(rev_tag(px(1.95) - 0.2, py(2.30) + 1.2))

    # --- Section cut line A-A (z = 4.2 m, looking north) ---
    sy = py(4.2)
    p.append(line(40.0, sy, 392.5, sy, "#435658", 0.3, dash="4.2 1.3 0.7 1.3"))
    for cx in (36.3, 395.7):
        p.append(path(f"M {cx:.2f} {sy - 3.1:.2f} L {cx - 1.7:.2f} {sy - 6.5:.2f} "
                      f"L {cx + 1.7:.2f} {sy - 6.5:.2f} Z", fill=INK, stroke="none"))
        p.append(circle(cx, sy, 2.8, fill=PAPER, stroke=INK, sw=0.32))
        p.append(text(cx, sy + 0.95, "A", 2.65, 600, INK, anchor="middle"))

    # --- Dimensions ---
    # extension lines above
    for xpos in (px(0), px(5.6), px(11.2), px(16.8)):
        p.append(line(xpos, 32.2, xpos, 11.0, LINE_LIGHT, 0.16))
    p.append(h_dim(px(0), px(5.6), 20.0, "5600"))
    p.append(h_dim(px(5.6), px(11.2), 20.0, "5600"))
    p.append(h_dim(px(11.2), px(16.8), 20.0, "5600"))
    p.append(h_dim(px(0), px(16.8), 13.3, "16800"))

    # left vertical extension lines and dimension chains
    for ypos, x_from in ((py(0), px(0)), (py(svc_depth), px(0)), (py(7.2), px(0)), (py(9.8), px(1.8))):
        p.append(line(x_from, ypos, 30.2, ypos, LINE_LIGHT, 0.16))
    p.append(v_dim(py(0), py(7.2), 20.8, "7200"))
    p.append(v_dim(py(0), py(svc_depth), 28.5, f"{int(svc_depth * 1000)}"))
    p.append(v_dim(py(svc_depth), py(7.2), 28.5, f"{int((7.2 - svc_depth) * 1000)}"))
    p.append(v_dim(py(7.2), py(9.8), 28.5, "2600"))

    # north arrow and sheet code tag
    p.append(north_arrow(402.5, 28.0, 4.1))
    p.append(text(px(-0.45), py(-0.45) - 1.8, "ROOF CANOPY OVER", 1.55, 500, MUTED, ls=0.28))

    # --- Title block ---
    sheet_title = "Ground Floor Plan — Revision B" if rev_b else "Ground Floor Plan — Revision A"
    subtitle = ("Coordinated design · reading bay, open gallery, accessible WC"
                if rev_b else "Initial review · enclosed studio, compact service core")
    status = "COORDINATED DESIGN" if rev_b else "ISSUED FOR REVIEW"
    p.append(title_block("A-102" if rev_b else "A-101", "B" if rev_b else "A",
                         sheet_title, subtitle, status, "A-102" if rev_b else "A-101"))

    return sheet_svg("".join(p), hatch_defs())


def plan_html(revision: str) -> str:
    pdf_title = f"Vellum Demo Pavilion - Ground Floor Plan Rev {revision}"
    return html_shell(pdf_title, draw_plan(revision))
