"""Original Wavefront OBJ model for the Vellum Demo Pavilion (final Rev B).

Axes: X east, Y up, Z south. Units: metres.
Group names are intentionally descriptive so Vellum's existing OBJ parser and
architectural palette map them to sensible colours and element categories.
"""
from __future__ import annotations

import math
from pathlib import Path


class ObjWriter:
    def __init__(self) -> None:
        self.verts: list[tuple[float, float, float]] = []
        self.lines: list[str] = []
        self.group_order: list[str] = []
        self.current_group: str | None = None
        self.group_faces: dict[str, list[tuple[int, int, int]]] = {}

    def group(self, name: str) -> None:
        if name not in self.group_faces:
            self.group_order.append(name)
            self.group_faces[name] = []
            self.lines.append(f"g {name}")
        self.current_group = name

    def _v(self, x: float, y: float, z: float) -> int:
        self.verts.append((float(x), float(y), float(z)))
        return len(self.verts)

    def _tri(self, a: int, b: int, c: int) -> None:
        assert self.current_group is not None
        self.group_faces[self.current_group].append((a, b, c))

    def _quad(self, a: int, b: int, c: int, d: int) -> None:
        self._tri(a, b, c)
        self._tri(a, c, d)

    def box(self, x0, x1, y0, y1, z0, z1) -> None:
        assert x1 > x0 and y1 > y0 and z1 > z0, (x0, x1, y0, y1, z0, z1)
        v000 = self._v(x0, y0, z0); v100 = self._v(x1, y0, z0)
        v110 = self._v(x1, y1, z0); v010 = self._v(x0, y1, z0)
        v001 = self._v(x0, y0, z1); v101 = self._v(x1, y0, z1)
        v111 = self._v(x1, y1, z1); v011 = self._v(x0, y1, z1)
        self._quad(v000, v010, v110, v100)  # -Z
        self._quad(v001, v101, v111, v011)  # +Z
        self._quad(v000, v001, v011, v010)  # -X
        self._quad(v100, v110, v111, v101)  # +X
        self._quad(v000, v100, v101, v001)  # -Y
        self._quad(v010, v011, v111, v110)  # +Y

    def cylinder(self, cx: float, cz: float, y0: float, y1: float, r: float,
                 segments: int = 10, rx: float | None = None, rz: float | None = None) -> None:
        rx = r if rx is None else rx
        rz = r if rz is None else rz
        bottom, top = [], []
        for i in range(segments):
            a = 2 * math.pi * i / segments
            x = cx + math.cos(a) * rx
            z = cz + math.sin(a) * rz
            bottom.append(self._v(x, y0, z))
            top.append(self._v(x, y1, z))
        cb = self._v(cx, y0, cz)
        ct = self._v(cx, y1, cz)
        for i in range(segments):
            j = (i + 1) % segments
            self._quad(bottom[i], bottom[j], top[j], top[i])
            self._tri(cb, bottom[j], bottom[i])
            self._tri(ct, top[i], top[j])

    def ellipsoid(self, cx: float, cy: float, cz: float,
                  rx: float, ry: float, rz: float,
                  lon: int = 10, lat: int = 6) -> None:
        rows: list[list[int]] = []
        for j in range(lat + 1):
            phi = -math.pi / 2 + math.pi * j / lat
            row = []
            cyy = math.sin(phi)
            cr = math.cos(phi)
            for i in range(lon):
                theta = 2 * math.pi * i / lon
                x = cx + rx * cr * math.cos(theta)
                z = cz + rz * cr * math.sin(theta)
                y = cy + ry * cyy
                row.append(self._v(x, y, z))
            rows.append(row)
        for j in range(lat):
            for i in range(lon):
                k = (i + 1) % lon
                a, b, c, d = rows[j][i], rows[j][k], rows[j + 1][k], rows[j + 1][i]
                if j == 0:
                    self._tri(a, c, d)
                elif j == lat - 1:
                    self._tri(a, b, d)
                else:
                    self._quad(a, b, c, d)

    def write(self, path: Path, title: str) -> None:
        out = [
            "# Vellum Demo Pavilion - original architectural demo model",
            f"# {title}",
            "# Units: metres | Axes: X east, Y up, Z south",
            "# Generated from original parametric geometry; no third-party assets.",
            "",
        ]
        for x, y, z in self.verts:
            out.append(f"v {x:.4f} {y:.4f} {z:.4f}")
        out.append("")
        for g in self.group_order:
            out.append(f"g {g}")
            for a, b, c in self.group_faces[g]:
                out.append(f"f {a} {b} {c}")
            out.append("")
        path.write_text("\n".join(out) + "\n", encoding="ascii")


def build_model() -> ObjWriter:
    o = ObjWriter()

    # 01 Concrete_Plinth -- index 0 in Vellum's palette => light concrete
    o.group("Concrete_Plinth")
    o.box(0.0, 16.8, 0.0, 0.15, 0.0, 7.2)            # main floor plate
    o.box(12.0, 15.6, 0.0, 0.15, 7.2, 8.1)           # reading-bay floor plate
    o.box(1.8, 16.5, 0.0, 0.10, 9.8, 10.0)           # upper deck tread
    o.box(1.8, 16.5, 0.0, 0.05, 10.0, 10.2)          # lower deck tread

    # 02 Roof_Canopy -- keyword "roof" => Vellum terracotta/roof tone
    o.group("Roof_Canopy")
    o.box(-0.45, 17.25, 3.30, 3.60, -0.45, 8.10)

    # 03 Window_Glazing -- keyword "window"/"glass" => architectural glazing blue
    o.group("Window_Glazing")
    # north wall vertical slot windows
    o.box(6.3, 7.2, 0.15, 3.30, 0.10, 0.20)
    o.box(12.3, 13.2, 0.15, 3.30, 0.10, 0.20)
    # east wall slot window
    o.box(16.60, 16.70, 0.15, 3.30, 1.6, 2.7)
    # south curtain wall
    o.box(0.30, 4.20, 0.15, 3.30, 6.95, 7.03)
    o.box(5.40, 12.00, 0.15, 3.30, 6.95, 7.03)
    o.box(15.60, 16.50, 0.15, 3.30, 6.95, 7.03)
    o.box(4.20, 5.40, 2.70, 3.30, 6.95, 7.03)        # transom over entry door
    # glazed reading bay
    o.box(12.00, 15.60, 0.15, 3.30, 8.00, 8.08)
    o.box(12.00, 12.08, 0.15, 3.30, 7.20, 8.10)
    o.box(15.52, 15.60, 0.15, 3.30, 7.20, 8.10)

    # 04 Wall_Concrete -- keyword "wall" => warm off-white concrete
    o.group("Wall_Concrete")
    # north wall segments around two slot windows
    o.box(0.0, 6.3, 0.15, 3.30, 0.0, 0.30)
    o.box(7.2, 12.3, 0.15, 3.30, 0.0, 0.30)
    o.box(13.2, 16.8, 0.15, 3.30, 0.0, 0.30)
    # west wall
    o.box(0.0, 0.30, 0.15, 3.30, 0.0, 7.2)
    # east wall segments around slot window
    o.box(16.5, 16.8, 0.15, 3.30, 0.0, 1.6)
    o.box(16.5, 16.8, 0.15, 3.30, 2.7, 7.2)
    # service block partitions (Rev B: enlarged accessible WC)
    for x1, x2 in ((0.30, 0.90), (1.80, 3.30), (4.30, 4.80)):
        o.box(x1, x2, 0.15, 3.30, 2.85, 3.00)
    o.box(4.65, 4.80, 0.15, 3.30, 0.30, 2.85)
    o.box(2.10, 2.25, 0.15, 3.30, 0.30, 2.85)

    # 05 Deck_Timber -- keyword "timber" => warm timber
    o.group("Deck_Timber")
    o.box(1.8, 12.0, 0.0, 0.15, 7.2, 9.8)
    o.box(12.0, 15.6, 0.0, 0.15, 8.1, 9.8)
    o.box(15.6, 16.5, 0.0, 0.15, 7.2, 9.8)

    # 06 Steel_Columns -- sixth generated group (index 5) => Vellum steel/slate
    o.group("Steel_Columns")
    for cx in (5.6, 11.2):
        o.box(cx - 0.11, cx + 0.11, 0.15, 3.30, 6.87, 7.09)
    # curtain-wall mullions
    for cx in (1.6, 2.9, 7.2, 8.4, 9.6, 10.8):
        o.box(cx - 0.03, cx + 0.03, 0.15, 3.30, 6.945, 7.035)
    # curtain-wall transoms
    for x1, x2 in ((0.30, 4.20), (5.40, 12.00), (15.60, 16.50)):
        o.box(x1, x2, 2.55, 2.61, 6.94, 7.04)
    # reading-bay posts and mullions
    for cx in (12.0, 15.6):
        o.box(cx - 0.06, cx + 0.06, 0.15, 3.30, 7.96, 8.10)
    for cx in (13.2, 14.4):
        o.box(cx - 0.03, cx + 0.03, 0.15, 3.30, 7.99, 8.09)
    o.box(12.0, 15.6, 2.55, 2.61, 7.97, 8.07)

    # 07 Site_Terrain -- keyword "site"/"terrain" => landscape green
    o.group("Site_Terrain")
    o.box(-2.4, 19.2, -0.25, 0.0, -2.0, 12.4)

    # 08 Door_Timber -- keyword "door"/"timber" => timber
    o.group("Door_Timber")
    o.box(4.20, 5.40, 0.15, 2.70, 6.96, 7.04)        # main entry leaf
    o.box(0.90, 1.80, 0.15, 2.25, 2.87, 2.97)        # store door
    o.box(3.30, 4.30, 0.15, 2.25, 2.87, 2.97)        # accessible WC door

    # 09 Wood_Bench -- keyword "wood" => timber
    o.group("Wood_Bench")
    o.box(12.15, 15.45, 0.15, 0.60, 7.58, 8.00)      # reading-bay window seat

    # 10 Wood_Furniture -- keyword "wood" => timber
    o.group("Wood_Furniture")
    # reading table
    o.box(6.4, 9.4, 0.84, 0.90, 3.1, 4.2)
    for lx in (6.55, 9.25):
        for lz in (3.25, 4.05):
            o.box(lx, lx + 0.08, 0.15, 0.84, lz - 0.04, lz + 0.04)
    # six chairs
    for cx in (6.9, 7.9, 8.9):
        for cz, back_z, north in ((2.78, 2.055, True), (4.52, 4.745, False)):
            o.box(cx - 0.21, cx + 0.21, 0.45, 0.50, cz - 0.21, cz + 0.21)
            o.box(cx - 0.16, cx + 0.16, 0.15, 0.45, cz - 0.16, cz + 0.16)
            if north:
                o.box(cx - 0.21, cx + 0.21, 0.50, 0.92, cz - 0.23, cz - 0.18)
            else:
                o.box(cx - 0.21, cx + 0.21, 0.50, 0.92, cz + 0.18, cz + 0.23)
    # round garden-room table + four stools
    o.cylinder(14.0, 3.3, 0.84, 0.90, 0.55, segments=16)
    o.cylinder(14.0, 3.3, 0.15, 0.84, 0.07, segments=8)
    for dx, dz in ((0.0, -0.95), (0.0, 0.95), (-0.95, 0.0), (0.95, 0.0)):
        o.box(14.0 + dx - 0.20, 14.0 + dx + 0.20, 0.45, 0.50, 3.3 + dz - 0.20, 3.3 + dz + 0.20)
        o.box(14.0 + dx - 0.06, 14.0 + dx + 0.06, 0.15, 0.45, 3.3 + dz - 0.06, 3.3 + dz + 0.06)
    # low bookshelves against north wall
    o.box(4.9, 6.1, 0.15, 2.35, 0.35, 0.72)
    o.box(7.5, 10.4, 0.15, 2.35, 0.35, 0.72)

    # 11 Wood_Trunk -- keyword "wood" => timber trunks
    o.group("Wood_Trunk")
    tree_positions = [(-1.2, -0.9), (18.0, -0.9), (-1.2, 11.2), (18.0, 11.2)]
    for tx, tz in tree_positions:
        o.cylinder(tx, tz, 0.0, 2.25, 0.15, segments=8)

    # 12 Site_Canopy -- keyword "site" => landscape green
    o.group("Site_Canopy")
    for tx, tz in tree_positions:
        o.ellipsoid(tx, 3.0, tz, 1.15, 1.35, 1.15, lon=10, lat=6)
        o.ellipsoid(tx + 0.55, 2.75, tz + 0.35, 0.85, 0.95, 0.85, lon=9, lat=5)

    return o


def write_model(path: Path) -> str:
    o = build_model()
    o.write(path, "Single-storey pavilion with roof canopy, reading bay, deck and trees")
    return path.read_text(encoding="ascii")
