#!/usr/bin/env python3
"""
Vellum Bridge — Zero-Setup Offline Desktop Companion
Combines:
  1) Direct Live Archicad 3D Stream (Tapir Get3DGeometryOfElements -> triangulated .obj with holes)
  2) Automatic LAN Wi-Fi Auto-Discovery (UDP 8766 -> zero-IP pairing)
  3) Watch-Folder Auto-Sync (~/Documents/VellumSync + optional USB ADB push)
  4) Optional Full-Document InDesign Preview Startup Script

100% Python 3 Standard Library — zero pip dependencies required.
"""

from __future__ import annotations

import argparse
import hmac
import html
import json
import math
import mimetypes
import os
import re
import secrets
import shutil
import socket
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import webbrowser
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

SUPPORTED_EXTENSIONS = {
    ".dae", ".obj", ".glb", ".stl", ".pln", ".pla",
    ".ai", ".pdf", ".psd", ".indd", ".idml", ".svg", ".tif", ".tiff"
}

ARCHICAD_PORT_RANGE = range(19723, 19745)
DISCOVERY_UDP_PORT = 8766
TAPIR_RELEASES_EXE_URL = (
    "https://github.com/ENZYME-APD/tapir-archicad-automation/releases/latest/download/TapirInstaller_Win.exe"
)
TAPIR_RELEASES_PAGE = "https://github.com/ENZYME-APD/tapir-archicad-automation/releases"


def get_lan_ip() -> str:
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("10.255.255.255", 1))
            ip = s.getsockname()[0]
            if ip and not ip.startswith("127."):
                return ip
    except OSError:
        pass
    try:
        host_ips = socket.gethostbyname_ex(socket.gethostname())[2]
        for ip in host_ips:
            if not ip.startswith("127."):
                return ip
    except OSError:
        pass
    return "127.0.0.1"


def archicad_rpc(port: int, command_name: str, parameters: dict | None = None, timeout: float = 0.6) -> dict | None:
    payload = {"command": command_name}
    if parameters is not None:
        payload["parameters"] = parameters
    body = json.dumps(payload).encode("utf-8")
    req = urllib.request.Request(
        f"http://127.0.0.1:{port}",
        data=body,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            return json.loads(raw)
    except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, OSError):
        return None


def tapir_rpc(port: int, command_name: str, parameters: dict | None = None, timeout: float = 4.0) -> dict | None:
    res = archicad_rpc(
        port,
        "API.ExecuteAddOnCommand",
        {
            "addOnCommandId": {
                "commandNamespace": "TapirCommand",
                "commandName": command_name,
            },
            "addOnCommandParameters": parameters if parameters is not None else {},
        },
        timeout=timeout,
    )
    if res and res.get("succeeded"):
        return res.get("result", {}).get("addOnCommandResponse", {})
    return None


def detect_tapir_installations() -> list[dict]:
    if os.name != "nt":
        return []
    base = Path("C:/Program Files/GRAPHISOFT")
    if not base.is_dir():
        return []
    found: list[dict] = []
    for entry in sorted(base.iterdir()):
        if not entry.is_dir() or not entry.name.lower().startswith("archicad"):
            continue
        addons = entry / "Add-Ons"
        if not addons.is_dir():
            continue
        has_tapir = any(addons.rglob("*Tapir*.apx"))
        found.append({"name": entry.name, "hasTapir": has_tapir})
    return found


def install_tapir_addon() -> tuple[bool, str]:
    if os.name != "nt":
        return False, f"Download Tapir for your OS from {TAPIR_RELEASES_PAGE}"

    dl_dir = Path.home() / ".vellum_bridge" / "downloads"
    dl_dir.mkdir(parents=True, exist_ok=True)
    installer_path = dl_dir / "TapirInstaller_Win.exe"
    max_installer_bytes = 100 * 1024 * 1024
    try:
        req = urllib.request.Request(TAPIR_RELEASES_EXE_URL, headers={"User-Agent": "VellumBridge/1.0"})
        with urllib.request.urlopen(req, timeout=25) as resp, installer_path.open("wb") as out:
            total = 0
            while True:
                chunk = resp.read(65536)
                if not chunk:
                    break
                total += len(chunk)
                if total > max_installer_bytes:
                    raise ValueError("Installer exceeds 100 MB safety limit")
                out.write(chunk)
    except Exception as exc:
        if installer_path.exists():
            try:
                installer_path.unlink()
            except OSError:
                pass
        return False, f"Download failed ({exc}). Download manually from {TAPIR_RELEASES_PAGE}"

    try:
        os.startfile(str(installer_path))  # type: ignore[attr-defined]
        return True, f"Launched {installer_path.name}. Complete the wizard and restart Archicad."
    except OSError as exc:
        return False, f"Could not launch {installer_path.name}: {exc}"


def scan_archicad_instances() -> dict:
    for port in ARCHICAD_PORT_RANGE:
        alive = archicad_rpc(port, "API.IsAlive", timeout=0.25)
        if not alive or not alive.get("succeeded"):
            continue

        product_label = "Archicad"
        pinfo = archicad_rpc(port, "API.GetProductInfo", timeout=0.5)
        if pinfo and pinfo.get("succeeded"):
            res = pinfo.get("result", {})
            ver = res.get("version", "")
            build = res.get("buildNumber", "")
            lang = res.get("languageCode", "")
            parts = [str(x) for x in ("Archicad", ver, lang) if x]
            product_label = " ".join(parts)
            if build:
                product_label += f" (#{build})"

        project_name = ""
        tapir_ready = False
        tapir_info = tapir_rpc(port, "GetProjectInfo", timeout=0.5)
        if tapir_info is not None:
            tapir_ready = True
            project_name = str(tapir_info.get("projectName") or "").strip()
        else:
            ver_info = tapir_rpc(port, "GetAddOnVersion", timeout=0.45)
            tapir_ready = ver_info is not None

        label = f"{product_label} — {project_name}".strip(" —") if project_name else product_label
        return {
            "connected": True,
            "port": port,
            "productInfo": label,
            "projectName": project_name,
            "tapirReady": tapir_ready,
        }

    return {
        "connected": False,
        "port": 0,
        "productInfo": "",
        "projectName": "",
        "tapirReady": False,
    }


# ---------------------------------------------------------------------------
# Pure-Python 3D Polygon Triangulator (Newell projection + Hole Bridging + Earcut)
# ---------------------------------------------------------------------------

def _dedup_ring(ring: list[int]) -> list[int]:
    if not ring:
        return []
    out: list[int] = []
    for idx in ring:
        if not out or out[-1] != idx:
            out.append(idx)
    if len(out) > 1 and out[0] == out[-1]:
        out.pop()
    return out


def _signed_area_2d(pts: list[tuple[float, float]]) -> float:
    n = len(pts)
    area = 0.0
    for i in range(n):
        x1, y1 = pts[i]
        x2, y2 = pts[(i + 1) % n]
        area += x1 * y2 - x2 * y1
    return 0.5 * area


def _point_in_tri_2d(
    px: float, py: float,
    ax: float, ay: float,
    bx: float, by: float,
    cx: float, cy: float,
    eps: float = 1e-9,
) -> bool:
    c1 = (bx - ax) * (py - ay) - (by - ay) * (px - ax)
    c2 = (cx - bx) * (py - by) - (cy - by) * (px - bx)
    c3 = (ax - cx) * (py - cy) - (ay - cy) * (px - cx)
    return c1 >= -eps and c2 >= -eps and c3 >= -eps


def _in_cone_ccw(
    prev_uv: tuple[float, float],
    curr_uv: tuple[float, float],
    next_uv: tuple[float, float],
    target_uv: tuple[float, float],
) -> bool:
    """True when ray curr -> target lies inside the interior (left) of CCW corner prev -> curr -> next."""
    ux, uy = prev_uv[0] - curr_uv[0], prev_uv[1] - curr_uv[1]
    vx, vy = next_uv[0] - curr_uv[0], next_uv[1] - curr_uv[1]
    tx, ty = target_uv[0] - curr_uv[0], target_uv[1] - curr_uv[1]
    # Interior is strictly between vector v (curr->next) going CCW to vector u (curr->prev)
    corner_cross = vx * uy - vy * ux
    c_next = vx * ty - vy * tx
    c_prev = tx * uy - ty * ux
    if corner_cross >= 0.0:
        # Convex or straight corner (<= 180 deg interior)
        return c_next >= -1e-9 and c_prev >= -1e-9
    # Reflex corner (> 180 deg interior): inside iff NOT strictly inside exterior reflex wedge
    return not (c_next < -1e-9 and c_prev < -1e-9)


def _segments_intersect_2d(
    a: tuple[float, float], b: tuple[float, float],
    c: tuple[float, float], d: tuple[float, float],
) -> bool:
    def orient(p, q, r):
        return (q[0] - p[0]) * (r[1] - p[1]) - (q[1] - p[1]) * (r[0] - p[0])
    d1 = orient(c, d, a)
    d2 = orient(c, d, b)
    d3 = orient(a, b, c)
    d4 = orient(a, b, d)
    return ((d1 > 1e-9 and d2 < -1e-9) or (d1 < -1e-9 and d2 > 1e-9)) and (
        (d3 > 1e-9 and d4 < -1e-9) or (d3 < -1e-9 and d4 > 1e-9)
    )


def _is_visible_bridge(
    outer_ids: list[int],
    p_pos: int,
    m_uv: tuple[float, float],
    uv_map: dict[int, tuple[float, float]],
) -> bool:
    n_o = len(outer_ids)
    p_id = outer_ids[p_pos]
    p_uv = uv_map[p_id]
    prev_uv = uv_map[outer_ids[(p_pos - 1) % n_o]]
    next_uv = uv_map[outer_ids[(p_pos + 1) % n_o]]
    if not _in_cone_ccw(prev_uv, p_uv, next_uv, m_uv):
        return False
    for i in range(n_o):
        j = (i + 1) % n_o
        a_id, b_id = outer_ids[i], outer_ids[j]
        if a_id == p_id or b_id == p_id:
            continue
        if _segments_intersect_2d(p_uv, m_uv, uv_map[a_id], uv_map[b_id]):
            return False
    return True


def _bridge_hole(
    outer_ids: list[int],
    hole_ids: list[int],
    uv_map: dict[int, tuple[float, float]],
) -> list[int]:
    """Splice one CW hole into a CCW outer loop using Eberly's horizontal +u ray bridge + sector matching."""
    n_h = len(hole_ids)
    m_pos = max(range(n_h), key=lambda k: uv_map[hole_ids[k]][0])
    m_id = hole_ids[m_pos]
    m_uv = uv_map[m_id]
    mu, mv = m_uv

    n_o = len(outer_ids)
    best_t = float("inf")
    best_cand_id = -1

    # Cast +u ray against upward-going CCW boundary edges (av <= mv <= bv, bv > av)
    for i in range(n_o):
        j = (i + 1) % n_o
        au, av = uv_map[outer_ids[i]]
        bu, bv = uv_map[outer_ids[j]]
        if bv <= av + 1e-11:
            continue
        if mv < av - 1e-11 or mv > bv + 1e-11:
            continue
        t_param = (mv - av) / (bv - av)
        iu = au + t_param * (bu - au)
        if iu >= mu - 1e-9:
            dist = iu - mu
            if dist < best_t:
                best_t = dist
                if abs(au - bu) < 1e-9:
                    best_cand_id = outer_ids[i] if abs(av - mv) <= abs(bv - mv) else outer_ids[j]
                else:
                    best_cand_id = outer_ids[i] if au > bu else outer_ids[j]

    chosen_pos = -1
    if best_cand_id >= 0:
        iu = mu + best_t
        pu, pv = uv_map[best_cand_id]
        # Reflex check inside triangle (M, I, P)
        min_ang = float("inf")
        best_reflex_id = -1
        for k in range(n_o):
            kid = outer_ids[k]
            if kid == best_cand_id:
                continue
            ku, kv = uv_map[kid]
            if ku < mu - 1e-9:
                continue
            tri_a = (iu - mu) * (pv - mv)
            if abs(tri_a) > 1e-10:
                if tri_a > 0:
                    inside = _point_in_tri_2d(ku, kv, mu, mv, iu, mv, pu, pv)
                else:
                    inside = _point_in_tri_2d(ku, kv, mu, mv, pu, pv, iu, mv)
                if inside:
                    ang = abs(math.atan2(kv - mv, ku - mu))
                    if ang < min_ang:
                        min_ang = ang
                        best_reflex_id = kid
        if best_reflex_id >= 0:
            for k, kid in enumerate(outer_ids):
                if kid == best_reflex_id and _is_visible_bridge(outer_ids, k, m_uv, uv_map):
                    chosen_pos = k
                    break
        if chosen_pos < 0:
            for k, kid in enumerate(outer_ids):
                if kid == best_cand_id and _is_visible_bridge(outer_ids, k, m_uv, uv_map):
                    chosen_pos = k
                    break

    if chosen_pos < 0:
        # Scan all visible outer vertices sorted by distance to M (guarantees intersection-free bridge)
        candidates = sorted(
            range(n_o),
            key=lambda k: (uv_map[outer_ids[k]][0] - mu) ** 2 + (uv_map[outer_ids[k]][1] - mv) ** 2,
        )
        for k in candidates:
            if _is_visible_bridge(outer_ids, k, m_uv, uv_map):
                chosen_pos = k
                break

    if chosen_pos < 0:
        chosen_pos = min(
            range(n_o),
            key=lambda k: (uv_map[outer_ids[k]][0] - mu) ** 2 + (uv_map[outer_ids[k]][1] - mv) ** 2,
        )

    rotated_hole = [hole_ids[(m_pos + k) % n_h] for k in range(n_h)]
    return (
        outer_ids[: chosen_pos + 1]
        + rotated_hole
        + [m_id, outer_ids[chosen_pos]]
        + outer_ids[chosen_pos + 1 :]
    )


def _earclip_2d(ring_ids: list[int], uv_map: dict[int, tuple[float, float]]) -> list[tuple[int, int, int]]:
    n = len(ring_ids)
    if n < 3:
        return []
    if n == 3:
        return [(ring_ids[0], ring_ids[1], ring_ids[2])]

    pts = [uv_map[i] for i in ring_ids]
    orient = 1.0 if _signed_area_2d(pts) >= 0.0 else -1.0

    rem = list(ring_ids)
    tris: list[tuple[int, int, int]] = []
    guard = 0
    max_guards = max(32, len(rem) * len(rem) * 2)

    while len(rem) > 3 and guard < max_guards:
        guard += 1
        ear_found = False
        m = len(rem)
        for i in range(m):
            a_id = rem[(i - 1) % m]
            b_id = rem[i]
            c_id = rem[(i + 1) % m]
            if a_id == c_id:
                rem.pop(i)
                ear_found = True
                break
            auv = uv_map[a_id]
            buv = uv_map[b_id]
            cuv = uv_map[c_id]
            cross = ((buv[0] - auv[0]) * (cuv[1] - auv[1]) - (buv[1] - auv[1]) * (cuv[0] - auv[0])) * orient
            if cross <= 1e-11:
                continue

            contains_other = False
            p1, p2, p3 = (auv, buv, cuv) if orient > 0 else (auv, cuv, buv)
            for j in range(m):
                v_id = rem[j]
                if v_id == a_id or v_id == b_id or v_id == c_id:
                    continue
                vx, vy = uv_map[v_id]
                if _point_in_tri_2d(vx, vy, p1[0], p1[1], p2[0], p2[1], p3[0], p3[1], eps=1e-11):
                    contains_other = True
                    break
            if not contains_other:
                tris.append((a_id, b_id, c_id))
                rem.pop(i)
                ear_found = True
                break

        if not ear_found:
            break

    if len(rem) == 3:
        tris.append((rem[0], rem[1], rem[2]))
    elif len(rem) > 3:
        root = rem[0]
        for k in range(1, len(rem) - 1):
            tris.append((root, rem[k], rem[k + 1]))
    return tris


def triangulate_body_polygon(
    vertices: list[tuple[float, float, float]],
    outer_ids: list[int],
    holes: list[list[int]] | None = None,
) -> list[tuple[int, int, int]]:
    outer = _dedup_ring(outer_ids)
    if len(outer) < 3 or not vertices:
        return []
    v_count = len(vertices)
    if any(i < 0 or i >= v_count for i in outer):
        return []

    clean_holes: list[list[int]] = []
    if holes:
        for h in holes:
            ch = _dedup_ring(h)
            if len(ch) >= 3 and all(0 <= i < v_count for i in ch):
                clean_holes.append(ch)

    if len(outer) == 3 and not clean_holes:
        return [(outer[0], outer[1], outer[2])]

    # Compute face normal via Newell's method over outer contour
    nx = ny = nz = 0.0
    m = len(outer)
    for i in range(m):
        x1, y1, z1 = vertices[outer[i]]
        x2, y2, z2 = vertices[outer[(i + 1) % m]]
        nx += (y1 - y2) * (z1 + z2)
        ny += (z1 - z2) * (x1 + x2)
        nz += (x1 - x2) * (y1 + y2)

    n_len = math.sqrt(nx * nx + ny * ny + nz * nz)
    if n_len < 1e-11:
        return [(outer[0], outer[k], outer[k + 1]) for k in range(1, m - 1)]
    nx /= n_len
    ny /= n_len
    nz /= n_len

    # Build orthonormal right-handed basis (u, v, n) so u x v = n
    ref = (1.0, 0.0, 0.0) if abs(nx) < 0.85 else (0.0, 1.0, 0.0)
    # u = normalize(ref x n)
    ux = ref[1] * nz - ref[2] * ny
    uy = ref[2] * nx - ref[0] * nz
    uz = ref[0] * ny - ref[1] * nx
    u_len = math.sqrt(ux * ux + uy * uy + uz * uz)
    if u_len < 1e-11:
        return [(outer[0], outer[k], outer[k + 1]) for k in range(1, m - 1)]
    ux /= u_len
    uy /= u_len
    uz /= u_len
    # v = n x u
    vx = ny * uz - nz * uy
    vy = nz * ux - nx * uz
    vz = nx * uy - ny * ux

    used_ids = set(outer)
    for h in clean_holes:
        used_ids.update(h)
    uv_map: dict[int, tuple[float, float]] = {}
    for idx in used_ids:
        px, py, pz = vertices[idx]
        uv_map[idx] = (px * ux + py * uy + pz * uz, px * vx + py * vy + pz * vz)

    # Outer contour from Archicad is already CCW seen from outside -> track polarity
    outer_area = _signed_area_2d([uv_map[i] for i in outer])
    flipped_for_earcut = False
    work_outer = list(outer)
    if outer_area < 0.0:
        work_outer.reverse()
        flipped_for_earcut = True

    if clean_holes:
        # Sort holes rightmost-first so earlier bridges do not cross later holes
        oriented_holes: list[tuple[float, list[int]]] = []
        for h in clean_holes:
            h_work = list(h)
            if _signed_area_2d([uv_map[i] for i in h_work]) > 0.0:
                h_work.reverse()
            max_u = max(uv_map[i][0] for i in h_work)
            oriented_holes.append((max_u, h_work))
        oriented_holes.sort(key=lambda pair: pair[0], reverse=True)
        for _, h_work in oriented_holes:
            work_outer = _bridge_hole(work_outer, h_work, uv_map)

    tris = _earclip_2d(work_outer, uv_map)
    if flipped_for_earcut:
        tris = [(a, c, b) for (a, b, c) in tris]
    return tris


def _sanitize_filename(raw: str) -> str:
    clean = re.sub(r'[<>:"/\\|?*\x00-\x1F]+', "_", raw).strip(" .")
    return clean[:48] or "Archicad_Model"


def pull_live_archicad_3d(port: int, watch_dir: Path, usb_auto_push: bool) -> tuple[bool, dict]:
    if port <= 0:
        return False, {"ok": False, "error": "No active Archicad window detected on this PC."}

    proj_info = tapir_rpc(port, "GetProjectInfo", timeout=1.2)
    if proj_info is None:
        # Verify Tapir at least responds to GetAddOnVersion
        ver = tapir_rpc(port, "GetAddOnVersion", timeout=1.0)
        if ver is None:
            return False, {
                "ok": False,
                "error": (
                    "Tapir Add-On is required for 1-tap Live 3D streaming. "
                    "Click 'Install Tapir Add-On' in Vellum Bridge, or use File -> Save As (.dae/.obj)."
                ),
            }
        project_name = ""
    else:
        project_name = str(proj_info.get("projectName") or "").strip()

    all_res = tapir_rpc(port, "GetAllElements", {"filters": ["IsVisibleIn3D"]}, timeout=8.0)
    if all_res is None:
        all_res = tapir_rpc(port, "GetAllElements", {}, timeout=8.0)
    if not all_res or not isinstance(all_res.get("elements"), list):
        return False, {"ok": False, "error": "Could not read elements from the open Archicad project."}

    elements: list[dict] = all_res["elements"]
    if not elements:
        return False, {"ok": False, "error": "The open Archicad 3D view has no visible elements."}

    # Query element types so Vellum's Parts panel groups Walls, Slabs, Roofs, Windows, Doors, etc.
    guid_to_type: dict[str, str] = {}
    for start in range(0, len(elements), 200):
        chunk = elements[start : start + 200]
        det = tapir_rpc(port, "GetDetailsOfElements", {"elements": chunk, "fields": ["type"]}, timeout=6.0)
        if det is None:
            det = tapir_rpc(port, "GetDetailsOfElements", {"elements": chunk}, timeout=6.0)
        details_list = (det or {}).get("detailsOfElements") or []
        for el, info in zip(chunk, details_list):
            guid = (el.get("elementId") or {}).get("guid")
            if not guid or not isinstance(info, dict) or "error" in info:
                continue
            elem_type = str(info.get("type") or "Element").strip() or "Element"
            guid_to_type[guid] = elem_type

    # Stream 3D solid bodies in batches and build a clean Y-up Wavefront OBJ grouped by element type
    grouped_lines: dict[str, list[str]] = {}
    v_lines: list[str] = []
    vertex_offset = 1
    elem_with_3d = 0
    tri_count = 0

    for start in range(0, len(elements), 75):
        chunk = elements[start : start + 75]
        geom_res = tapir_rpc(port, "Get3DGeometryOfElements", {"elements": chunk}, timeout=25.0)
        geoms = (geom_res or {}).get("geometries3D") or []
        for el, g in zip(chunk, geoms):
            if not isinstance(g, dict) or "error" in g:
                continue
            bodies = g.get("bodies") or []
            if not bodies:
                continue
            guid = (el.get("elementId") or {}).get("guid", "")
            group_name = guid_to_type.get(guid, "Element")
            face_bucket = grouped_lines.setdefault(group_name, [])
            elem_had_tris = False

            for body in bodies:
                raw_verts = body.get("vertices") or []
                raw_polys = body.get("polygons") or []
                if len(raw_verts) < 3 or not raw_polys:
                    continue

                pts_3d: list[tuple[float, float, float]] = []
                # Archicad (x, y, z_up) -> OpenGL Y-up (x, z, -y) preserves right-handed winding
                for v in raw_verts:
                    ax = float(v.get("x", 0.0))
                    ay = float(v.get("y", 0.0))
                    az = float(v.get("z", 0.0))
                    pts_3d.append((ax, az, -ay))
                    v_lines.append(f"v {ax:.4f} {az:.4f} {-ay:.4f}\n")

                for poly in raw_polys:
                    outer_ids = poly.get("vertexIds") or []
                    raw_holes = [
                        h.get("vertexIds") or []
                        for h in (poly.get("holes") or [])
                        if isinstance(h, dict) and h.get("vertexIds")
                    ]
                    tris = triangulate_body_polygon(pts_3d, outer_ids, raw_holes)
                    for a, b, c in tris:
                        face_bucket.append(
                            f"f {vertex_offset + a} {vertex_offset + b} {vertex_offset + c}\n"
                        )
                        tri_count += 1
                        elem_had_tris = True

                vertex_offset += len(pts_3d)

            if elem_had_tris:
                elem_with_3d += 1

    if tri_count == 0:
        return False, {
            "ok": False,
            "error": "No 3D solid geometry found in the active project.",
        }

    base_stem = _sanitize_filename(project_name) if project_name else "Archicad_Model"
    file_name = f"{base_stem}_Live3D.obj"
    watch_dir.mkdir(parents=True, exist_ok=True)
    out_path = watch_dir / file_name
    tmp_path = watch_dir / f".{file_name}.tmp"

    with tmp_path.open("w", encoding="utf-8", newline="\n") as out:
        out.write("# Vellum Live Archicad 3D Stream\n")
        out.write(f"# Project: {project_name or 'Archicad'}\n")
        out.write(f"# Elements: {elem_with_3d} | Triangles: {tri_count}\n")
        out.writelines(v_lines)
        for group_name, faces in grouped_lines.items():
            if not faces:
                continue
            out.write(f"g {group_name}\n")
            out.writelines(faces)

    os.replace(tmp_path, out_path)
    size_bytes = out_path.stat().st_size

    if usb_auto_push:
        push_file_adb(out_path)

    msg = f"Streamed {elem_with_3d} elements ({tri_count:,} triangles) into {file_name}"
    return True, {
        "ok": True,
        "fileName": file_name,
        "elementCount": elem_with_3d,
        "triangleCount": tri_count,
        "sizeBytes": int(size_bytes),
        "message": msg,
    }


# ---------------------------------------------------------------------------
# InDesign Full-Document Preview Startup Script
# ---------------------------------------------------------------------------

INDESIGN_ALL_PAGES_JSX = """#targetengine "com.vellum.startup.preview"
// Installed by Vellum Bridge — sets InDesign previews to All Pages (1024px)
try {
    app.generalPreferences.includePreview = true;
    try { app.generalPreferences.previewPages = PreviewPagesOptions.ALL_PAGES; } catch (e1) {
        try { app.generalPreferences.previewPages = 2; } catch (_) {}
    }
    try { app.generalPreferences.previewSize = PreviewSizeOptions.EXTRA_LARGE; } catch (e2) {}
} catch (err) {}
"""


def optimize_indesign_preferences() -> tuple[bool, str]:
    appdata = Path(os.environ.get("APPDATA", ""))
    installed_paths: list[str] = []
    if appdata.is_dir():
        indesign_root = appdata / "Adobe" / "InDesign"
        if indesign_root.is_dir():
            for ver_dir in indesign_root.glob("Version *"):
                if not ver_dir.is_dir():
                    continue
                for lang_dir in ver_dir.iterdir():
                    if not lang_dir.is_dir():
                        continue
                    startup_dir = lang_dir / "Scripts" / "Startup Scripts"
                    try:
                        startup_dir.mkdir(parents=True, exist_ok=True)
                        jsx_file = startup_dir / "vellum_all_pages_preview.jsx"
                        jsx_file.write_text(INDESIGN_ALL_PAGES_JSX, encoding="utf-8")
                        installed_paths.append(str(jsx_file))
                    except OSError:
                        pass

    live_applied = False
    if installed_paths and os.name == "nt":
        import tempfile
        jsx_path = None
        vbs_path = None
        try:
            with tempfile.NamedTemporaryFile("w", suffix=".jsx", delete=False, encoding="utf-8") as jf:
                jf.write(INDESIGN_ALL_PAGES_JSX)
                jsx_path = jf.name
            vbs_code = (
                'On Error Resume Next\n'
                'If WScript.Arguments.Count > 0 Then\n'
                '  Set app = GetObject(, "InDesign.Application")\n'
                '  If Err.Number = 0 Then\n'
                '    app.DoScript WScript.Arguments(0), 1246973031\n'
                '    WScript.Echo "LIVE_OK"\n'
                '  End If\n'
                'End If\n'
            )
            with tempfile.NamedTemporaryFile("w", suffix=".vbs", delete=False, encoding="utf-8") as vf:
                vf.write(vbs_code)
                vbs_path = vf.name
            res = subprocess.run(
                ["cscript.exe", "//Nologo", vbs_path, jsx_path],
                capture_output=True,
                text=True,
                timeout=4,
            )
            live_applied = "LIVE_OK" in (res.stdout or "")
        except (subprocess.SubprocessError, OSError):
            pass
        finally:
            for tmp in (jsx_path, vbs_path):
                if tmp:
                    try:
                        os.remove(tmp)
                    except OSError:
                        pass

    if not installed_paths and not live_applied:
        return False, (
            "No Adobe InDesign profile folder found. Launch InDesign once, or set "
            "Edit -> Preferences -> File Handling -> Always Save Preview Images -> All Pages (Extra Large 1024px)."
        )
    if live_applied:
        return True, (
            f"Full-document previews (1024px) active in running InDesign and saved to {len(installed_paths)} profile(s). "
            "Save (Ctrl+S) in InDesign to embed all pages."
        )
    return True, (
        f"Configured InDesign Startup Script across {len(installed_paths)} profile(s) for full-document 1024px previews."
    )


# ---------------------------------------------------------------------------
# USB ADB Helper + Watch Folder State + UDP Wi-Fi Discovery
# ---------------------------------------------------------------------------

def find_adb() -> str | None:
    adb = shutil.which("adb")
    if adb:
        return adb
    local_app = os.environ.get("LOCALAPPDATA")
    if local_app:
        candidate = Path(local_app) / "Android" / "Sdk" / "platform-tools" / "adb.exe"
        if candidate.is_file():
            return str(candidate)
    return None


def list_adb_devices() -> list[str]:
    adb = find_adb()
    if not adb:
        return []
    try:
        out = subprocess.check_output([adb, "devices"], stderr=subprocess.DEVNULL, timeout=3, text=True)
        devs = []
        for line in out.splitlines()[1:]:
            parts = line.strip().split()
            if len(parts) >= 2 and parts[1] == "device":
                devs.append(parts[0])
        return devs
    except (subprocess.SubprocessError, OSError):
        return []


def push_file_adb(local_path: Path) -> bool:
    adb = find_adb()
    devs = list_adb_devices()
    if not adb or not devs:
        return False
    serial = devs[0]
    remote_dir = "/sdcard/Download/VellumSync"
    remote_file = f"{remote_dir}/{local_path.name}"
    try:
        subprocess.run([adb, "-s", serial, "shell", "mkdir", "-p", remote_dir], capture_output=True, timeout=5)
        res = subprocess.run([adb, "-s", serial, "push", str(local_path), remote_file], capture_output=True, timeout=30)
        return res.returncode == 0
    except (subprocess.SubprocessError, OSError):
        return False


class BridgeState:
    def __init__(self, watch_dir: Path, port: int, pin: str, usb_auto_push: bool):
        self.lock = threading.Lock()
        self.watch_dir = watch_dir.resolve()
        self.watch_dir.mkdir(parents=True, exist_ok=True)
        self.port = port
        self.pin = pin
        self.csrf_token = secrets.token_hex(16)
        self.failed_pin_attempts: dict[str, list[float]] = {}
        self.usb_auto_push = usb_auto_push
        self.archicad = scan_archicad_instances()
        self.tapir_installs = detect_tapir_installations()
        self.usb_devices = list_adb_devices()
        self._seen_mtimes: dict[str, int] = {}
        self._stop_event = threading.Event()
        self.snapshot_existing_files()

    def snapshot_existing_files(self) -> None:
        mtimes: dict[str, int] = {}
        for item in self.scan_files():
            mtimes[item["name"]] = item["modifiedMs"]
        with self.lock:
            self._seen_mtimes = mtimes

    def scan_files(self) -> list[dict]:
        items = []
        if not self.watch_dir.is_dir():
            return items
        for entry in self.watch_dir.iterdir():
            if not entry.is_file() or entry.name.startswith("."):
                continue
            ext = entry.suffix.lower()
            if ext not in SUPPORTED_EXTENSIONS:
                continue
            try:
                st = entry.stat()
            except OSError:
                continue
            fmt = ext.lstrip(".").upper()
            if fmt in {"OBJ", "STL", "GLB", "DAE", "PLN", "PLA"}:
                fmt = "3D"
            elif fmt == "TIFF":
                fmt = "TIF"
            items.append({
                "name": entry.name,
                "sizeBytes": int(st.st_size),
                "modifiedMs": int(st.st_mtime * 1000),
                "format": fmt,
            })
        items.sort(key=lambda x: x["modifiedMs"], reverse=True)
        return items

    def start_watcher(self) -> None:
        def _loop():
            tick = 0
            while not self._stop_event.wait(2.5):
                tick += 1
                files = self.scan_files()
                with self.lock:
                    auto_push = self.usb_auto_push
                    prev = dict(self._seen_mtimes)
                changed: list[Path] = []
                next_map: dict[str, int] = {}
                for f in files:
                    name = f["name"]
                    mod = f["modifiedMs"]
                    next_map[name] = mod
                    if name not in prev or prev[name] != mod:
                        changed.append(self.watch_dir / name)
                with self.lock:
                    self._seen_mtimes = next_map
                if auto_push and changed:
                    for path in changed:
                        if path.is_file():
                            push_file_adb(path)
                if tick % 4 == 0:
                    ac = scan_archicad_instances()
                    devs = list_adb_devices()
                    with self.lock:
                        self.archicad = ac
                        self.usb_devices = devs

        t = threading.Thread(target=_loop, daemon=True, name="vellum-bridge-watcher")
        t.start()

    def stop(self) -> None:
        self._stop_event.set()


def start_discovery_server(state: BridgeState, udp_port: int = DISCOVERY_UDP_PORT) -> socket.socket | None:
    try:
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
        sock.settimeout(0.8)
        sock.bind(("0.0.0.0", udp_port))
    except OSError:
        return None

    def _serve():
        hostname = socket.gethostname()
        while not state._stop_event.is_set():
            try:
                data, addr = sock.recvfrom(512)
            except TimeoutError:
                continue
            except OSError:
                break
            if not data.startswith(b"VELLUM_DISCOVER"):
                continue
            with state.lock:
                ac = dict(state.archicad)
                pin_required = bool(state.pin)
                port = state.port
            payload = json.dumps({
                "app": "Vellum Bridge",
                "host": get_lan_ip(),
                "port": port,
                "pinRequired": pin_required,
                "machine": hostname,
                "archicadConnected": bool(ac.get("connected")),
                "archicadInfo": ac.get("productInfo", ""),
                "projectName": ac.get("projectName", ""),
            }, ensure_ascii=False).encode("utf-8")
            try:
                sock.sendto(payload, addr)
            except OSError:
                pass

    t = threading.Thread(target=_serve, daemon=True, name="vellum-discovery-udp")
    t.start()
    return sock


def make_handler(state: BridgeState):
    class Handler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def log_message(self, format: str, *args) -> None:
            pass

        def _send_json(self, code: int, obj: dict) -> None:
            data = json.dumps(obj, ensure_ascii=False).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(data)

        def _is_rate_limited(self) -> bool:
            client_ip = self.client_address[0]
            now = time.monotonic()
            with state.lock:
                recent = [t for t in state.failed_pin_attempts.get(client_ip, []) if now - t < 60.0]
                if recent:
                    state.failed_pin_attempts[client_ip] = recent
                else:
                    state.failed_pin_attempts.pop(client_ip, None)
                return len(recent) >= 10

        def _record_failed_pin(self) -> None:
            client_ip = self.client_address[0]
            now = time.monotonic()
            with state.lock:
                recent = [t for t in state.failed_pin_attempts.get(client_ip, []) if now - t < 60.0]
                recent.append(now)
                state.failed_pin_attempts[client_ip] = recent

        def _authorized(self) -> bool:
            if self._is_rate_limited():
                return False
            pin_header = (self.headers.get("X-Vellum-Pin") or "").strip()
            with state.lock:
                expected = state.pin
            if not expected:
                return True
            if hmac.compare_digest(pin_header, expected):
                return True
            self._record_failed_pin()
            return False

        def _is_local_csrf_authorized(self) -> bool:
            client_ip = self.client_address[0]
            if client_ip not in {"127.0.0.1", "::1"}:
                return False
            csrf = (self.headers.get("X-Vellum-Csrf") or "").strip()
            return bool(csrf) and hmac.compare_digest(csrf, state.csrf_token)

        def _is_allowed_origin(self) -> bool:
            origin = (self.headers.get("Origin") or "").strip()
            if not origin:
                return True
            parsed_origin = urllib.parse.urlparse(origin)
            host = (parsed_origin.hostname or "").lower()
            return host in {"127.0.0.1", "localhost", "::1", get_lan_ip()}

        def _read_json_body(self) -> dict:
            raw_len = (self.headers.get("Content-Length") or "0").strip()
            try:
                length = int(raw_len)
            except ValueError:
                return {}
            if length <= 0 or length > 1_000_000:
                return {}
            raw = self.rfile.read(length).decode("utf-8", errors="replace")
            try:
                data = json.loads(raw)
                return data if isinstance(data, dict) else {}
            except json.JSONDecodeError:
                return {}

        def do_GET(self) -> None:
            parsed = urllib.parse.urlparse(self.path)
            path = parsed.path

            if path == "/" or path == "/index.html":
                if self.client_address[0] not in {"127.0.0.1", "::1"}:
                    self._send_json(
                        HTTPStatus.FORBIDDEN,
                        {"ok": False, "error": "Dashboard is only accessible from localhost"},
                    )
                    return
                html_bytes = render_dashboard_html(state).encode("utf-8")
                self.send_response(HTTPStatus.OK)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(html_bytes)))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                self.wfile.write(html_bytes)
                return

            if path == "/api/health":
                self._send_json(HTTPStatus.OK, {"ok": True, "app": "Vellum Bridge", "port": state.port})
                return

            if not self._authorized():
                code = HTTPStatus.TOO_MANY_REQUESTS if self._is_rate_limited() else HTTPStatus.UNAUTHORIZED
                error_code = "too_many_pin_attempts" if code == HTTPStatus.TOO_MANY_REQUESTS else "invalid_pin"
                msg = "Too many failed PIN attempts" if code == HTTPStatus.TOO_MANY_REQUESTS else "Invalid pairing PIN"
                self._send_json(code, {"ok": False, "error": msg, "errorCode": error_code})
                return

            if path == "/api/status":
                with state.lock:
                    resp = {
                        "ok": True,
                        "app": "Vellum Bridge",
                        "host": get_lan_ip(),
                        "port": state.port,
                        "watchDir": str(state.watch_dir),
                        "usbAutoPush": state.usb_auto_push,
                        "usbConnected": len(state.usb_devices) > 0,
                        "archicad": state.archicad,
                    }
                self._send_json(HTTPStatus.OK, resp)
                return

            if path == "/api/files":
                files = state.scan_files()
                self._send_json(HTTPStatus.OK, {"ok": True, "files": files})
                return

            if path.startswith("/api/download/"):
                rel = urllib.parse.unquote(path[len("/api/download/"):]).strip("/")
                if not rel or "/" in rel or "\\" in rel or ".." in rel:
                    self._send_json(
                        HTTPStatus.BAD_REQUEST,
                        {"ok": False, "error": "Invalid filename", "errorCode": "invalid_filename"},
                    )
                    return
                target = (state.watch_dir / rel).resolve()
                if target.parent != state.watch_dir or not target.is_file():
                    self._send_json(
                        HTTPStatus.NOT_FOUND,
                        {"ok": False, "error": "File not found", "errorCode": "file_not_found"},
                    )
                    return
                mime, _ = mimetypes.guess_type(str(target))
                size = target.stat().st_size
                self.send_response(HTTPStatus.OK)
                self.send_header("Content-Type", mime or "application/octet-stream")
                self.send_header("Content-Length", str(size))
                safe_name = re.sub(r'["\r\n;\\/\x00-\x1f]', "_", target.name)
                self.send_header("Content-Disposition", f'attachment; filename="{safe_name}"')
                self.end_headers()
                with target.open("rb") as f:
                    while True:
                        chunk = f.read(65536)
                        if not chunk:
                            break
                        self.wfile.write(chunk)
                return

            self._send_json(
                HTTPStatus.NOT_FOUND,
                {"ok": False, "error": "Unknown endpoint", "errorCode": "unknown_endpoint"},
            )

        def do_POST(self) -> None:
            parsed = urllib.parse.urlparse(self.path)
            path = parsed.path

            if not self._is_allowed_origin():
                self._send_json(
                    HTTPStatus.FORBIDDEN,
                    {"ok": False, "error": "Cross-origin POST blocked", "errorCode": "cross_origin_blocked"},
                )
                return

            if not (self._is_local_csrf_authorized() or self._authorized()):
                code = HTTPStatus.TOO_MANY_REQUESTS if self._is_rate_limited() else HTTPStatus.UNAUTHORIZED
                error_code = "too_many_pin_attempts" if code == HTTPStatus.TOO_MANY_REQUESTS else "invalid_pin"
                msg = "Too many failed PIN attempts" if code == HTTPStatus.TOO_MANY_REQUESTS else "Invalid pairing PIN"
                self._send_json(code, {"ok": False, "error": msg, "errorCode": error_code})
                return

            body = self._read_json_body()

            if path == "/api/archicad/scan":
                ac = scan_archicad_instances()
                installs = detect_tapir_installations()
                with state.lock:
                    state.archicad = ac
                    state.tapir_installs = installs
                self._send_json(HTTPStatus.OK, {"ok": True, "archicad": ac})
                return

            if path == "/api/archicad/pull3d":
                ac = scan_archicad_instances()
                with state.lock:
                    state.archicad = ac
                    watch_dir = state.watch_dir
                    usb_auto = state.usb_auto_push
                ok, payload = pull_live_archicad_3d(ac.get("port", 0), watch_dir, usb_auto)
                if ok:
                    state.snapshot_existing_files()
                self._send_json(HTTPStatus.OK if ok else HTTPStatus.BAD_REQUEST, payload)
                return

            if path == "/api/archicad/install-tapir":
                ok, msg = install_tapir_addon()
                self._send_json(HTTPStatus.OK if ok else HTTPStatus.BAD_REQUEST, {"ok": ok, "message": msg})
                return

            if path == "/api/indesign/optimize":
                ok, msg = optimize_indesign_preferences()
                self._send_json(HTTPStatus.OK if ok else HTTPStatus.BAD_REQUEST, {"ok": ok, "message": msg})
                return

            if path == "/api/config":
                new_dir = body.get("watchDir")
                usb_push = body.get("usbAutoPush")
                home_root = Path.home().resolve()
                with state.lock:
                    if isinstance(new_dir, str) and new_dir.strip():
                        cand = Path(new_dir.strip()).expanduser().resolve()
                        if cand != home_root and home_root not in cand.parents:
                            self._send_json(
                                HTTPStatus.BAD_REQUEST,
                                {"ok": False, "error": "Sync folder must stay inside user home directory"},
                            )
                            return
                        cand.mkdir(parents=True, exist_ok=True)
                        state.watch_dir = cand
                    if isinstance(usb_push, bool):
                        state.usb_auto_push = usb_push
                state.snapshot_existing_files()
                self._send_json(HTTPStatus.OK, {"ok": True})
                return

            self._send_json(
                HTTPStatus.NOT_FOUND,
                {"ok": False, "error": "Unknown endpoint", "errorCode": "unknown_endpoint"},
            )

    return Handler


def render_dashboard_html(state: BridgeState) -> str:
    ip = get_lan_ip()
    with state.lock:
        watch_dir = html.escape(str(state.watch_dir))
        pin = state.pin
        port = state.port
        usb_push = state.usb_auto_push
        usb_connected = len(state.usb_devices) > 0
        ac = dict(state.archicad)
        installs = list(state.tapir_installs)

    ac_text = (
        f"Connected · {html.escape(ac['productInfo'])} (Port {ac['port']})"
        if ac.get("connected")
        else "No active Archicad window detected on this PC"
    )
    missing_tapir = [item["name"] for item in installs if not item.get("hasTapir")]
    tapir_btn = (
        f'<button class="ghost" onclick="installTapir()">Install Tapir ({html.escape(", ".join(missing_tapir))})</button>'
        if missing_tapir
        else ""
    )
    pin_display = html.escape(pin) if pin else "Not required on local Wi-Fi"

    files = state.scan_files()
    rows = "".join(
        f"<tr><td>{html.escape(f['name'])}</td><td>{html.escape(f['format'])}</td>"
        f"<td>{max(1, f['sizeBytes'] // 1024)} KB</td></tr>"
        for f in files
    ) or '<tr><td colspan="3" style="color:#949CAA">Pull Live 3D from Archicad, or save .dae, .obj, .glb, .ai, .pdf, .psd files into your sync folder.</td></tr>'

    return f"""<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>Vellum Bridge Companion</title>
  <style>
    body {{ margin:0; font-family:system-ui,-apple-system,Segoe UI,sans-serif; background:#121316; color:#EAECEF; }}
    .wrap {{ max-width:860px; margin:32px auto; padding:0 20px; display:grid; gap:18px; }}
    .card {{ background:#1B1D22; border:1px solid rgba(255,255,255,0.09); border-radius:16px; padding:20px; }}
    .pill {{ display:inline-block; background:rgba(110,158,255,0.16); color:#6E9EFF; padding:6px 12px; border-radius:999px; font-weight:600; font-size:13px; }}
    .grid2 {{ display:grid; grid-template-columns:1fr 1fr; gap:16px; }}
    h1 {{ margin:0 0 6px 0; font-size:22px; }}
    h2 {{ margin:0 0 10px 0; font-size:16px; color:#EAECEF; }}
    .mono {{ font-family:ui-monospace,Consolas,monospace; font-size:15px; background:#22252C; padding:10px 14px; border-radius:10px; }}
    button {{ background:#6E9EFF; color:#0E1420; border:0; border-radius:10px; padding:10px 16px; font-weight:600; cursor:pointer; }}
    button.ghost {{ background:#22252C; color:#EAECEF; border:1px solid rgba(255,255,255,0.1); }}
    input {{ background:#22252C; color:#EAECEF; border:1px solid rgba(255,255,255,0.12); border-radius:10px; padding:9px 12px; font-size:14px; }}
    table {{ width:100%; border-collapse:collapse; margin-top:8px; }}
    th, td {{ text-align:left; padding:10px 8px; border-bottom:1px solid rgba(255,255,255,0.06); font-size:14px; }}
    th {{ color:#949CAA; font-weight:600; }}
    .muted {{ color:#949CAA; font-size:13px; }}
  </style>
</head>
<body>
  <div class="wrap">
    <div class="card">
      <div class="pill">Vellum Bridge · Wi-Fi Auto-Discovery Active</div>
      <h1 style="margin-top:10px;">Live Archicad 3D Stream &amp; Offline Sync</h1>
      <p class="muted">Open <b>Desktop Bridge</b> in Vellum on your tablet — it automatically detects this computer on your Wi-Fi with zero IP setup.</p>
      <div class="grid2" style="margin-top:10px;">
        <div><div class="muted">Direct Address</div><div class="mono">http://{ip}:{port}</div></div>
        <div><div class="muted">PIN Protection</div><div class="mono">{pin_display}</div></div>
      </div>
    </div>

    <div class="grid2">
      <div class="card">
        <h2>1. Live Archicad 3D Stream</h2>
        <p class="muted">{ac_text}</p>
        <div style="display:flex; gap:8px; margin-top:12px; flex-wrap:wrap;">
          <button onclick="pullAc()">Pull Live 3D Now</button>
          <button class="ghost" onclick="rescanAc()">Rescan</button>
          {tapir_btn}
        </div>
        <div id="acMsg" class="muted" style="margin-top:10px;"></div>
      </div>

      <div class="card">
        <h2>2. Offline Sync Folder &amp; InDesign</h2>
        <p class="muted">USB Tablet: {"Connected via ADB" if usb_connected else "Not connected (Wi-Fi active)"} · Auto-push: {"ON" if usb_push else "OFF"}</p>
        <div style="display:flex; gap:8px; margin-top:10px;">
          <input id="watchDir" value="{watch_dir}" style="flex:1;" />
          <button onclick="saveDir()">Apply</button>
        </div>
        <div style="margin-top:10px; display:flex; gap:8px; align-items:center; flex-wrap:wrap;">
          <button class="ghost" onclick="optIndd()">Configure InDesign Previews (Full Document)</button>
          <span id="idMsg" class="muted"></span>
        </div>
      </div>
    </div>

    <div class="card">
      <h2>Synced Offline Files ({len(files)})</h2>
      <table>
        <thead><tr><th>Filename</th><th>Format</th><th>Size</th></tr></thead>
        <tbody>{rows}</tbody>
      </table>
    </div>
  </div>
  <script>
    const CSRF_TOKEN = {json.dumps(state.csrf_token)};
    const BASE_HEADERS = {{'Content-Type':'application/json', 'X-Vellum-Csrf': CSRF_TOKEN}};
    async function rescanAc() {{
      await fetch('/api/archicad/scan', {{method:'POST', headers:{{'X-Vellum-Csrf': CSRF_TOKEN}}}});
      location.reload();
    }}
    async function pullAc() {{
      document.getElementById('acMsg').textContent = 'Streaming 3D geometry from Archicad...';
      const r = await fetch('/api/archicad/pull3d', {{method:'POST', headers:BASE_HEADERS, body:'{{}}'}});
      const j = await r.json();
      document.getElementById('acMsg').textContent = j.message || j.error || (j.ok ? 'Done' : 'Failed');
      if (j.ok) setTimeout(() => location.reload(), 600);
    }}
    async function installTapir() {{
      document.getElementById('acMsg').textContent = 'Launching Tapir installer...';
      const r = await fetch('/api/archicad/install-tapir', {{method:'POST', headers:BASE_HEADERS, body:'{{}}'}});
      const j = await r.json();
      document.getElementById('acMsg').textContent = j.message || (j.ok ? 'Launched' : 'Failed');
    }}
    async function saveDir() {{
      const d = document.getElementById('watchDir').value;
      const r = await fetch('/api/config', {{method:'POST', headers:BASE_HEADERS, body:JSON.stringify({{watchDir:d}})}});
      if (r.ok) location.reload();
    }}
    async function optIndd() {{
      const r = await fetch('/api/indesign/optimize', {{method:'POST', headers:{{'X-Vellum-Csrf': CSRF_TOKEN}}}});
      const j = await r.json();
      document.getElementById('idMsg').textContent = j.message || (j.ok ? 'Configured' : 'Failed');
    }}
  </script>
</body>
</html>"""


def main() -> int:
    parser = argparse.ArgumentParser(description="Vellum Bridge Unified Desktop Companion")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--watch-dir", default=str(Path.home() / "Documents" / "VellumSync"))
    parser.add_argument("--pin", default=None, help="6-digit PIN (auto-generated by default)")
    parser.add_argument("--no-pin", action="store_true", help="Disable PIN pairing on trusted private Wi-Fi")
    parser.add_argument("--no-usb-push", action="store_true")
    parser.add_argument("--no-browser", action="store_true")
    args = parser.parse_args()

    if args.no_pin:
        pin = ""
    elif args.pin is not None:
        pin = args.pin.strip()
    else:
        pin = f"{secrets.randbelow(900000) + 100000}"
    watch_path = Path(args.watch_dir).expanduser()
    state = BridgeState(
        watch_dir=watch_path,
        port=args.port,
        pin=pin,
        usb_auto_push=not args.no_usb_push,
    )
    state.start_watcher()
    udp_sock = start_discovery_server(state, DISCOVERY_UDP_PORT)

    server = ThreadingHTTPServer(("0.0.0.0", args.port), make_handler(state))
    ip = get_lan_ip()
    print(f"Vellum Bridge listening on http://{ip}:{args.port} (PIN: {pin or 'none - auto LAN discovery active'})")
    print(f"Watch folder: {state.watch_dir}")
    sys.stdout.flush()

    if not args.no_browser:
        threading.Timer(0.6, lambda: webbrowser.open(f"http://127.0.0.1:{args.port}")).start()

    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        state.stop()
        if udp_sock is not None:
            try:
                udp_sock.close()
            except OSError:
                pass
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
