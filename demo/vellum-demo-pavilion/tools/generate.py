"""Generate the Vellum Demo Pavilion demo assets.

Usage (from the repository root):
    python demo/vellum-demo-pavilion/tools/generate.py

Outputs are written beside this tools/ folder (inside demo/vellum-demo-pavilion).
Requires the locally available Chrome/Chromium and Python Playwright already used
for the repository's browser tooling. No network access is needed.
"""
from __future__ import annotations

import sys

sys.dont_write_bytecode = True

import tempfile
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
OUT_DIR = TOOLS_DIR.parent
sys.path.insert(0, str(TOOLS_DIR))

from model import write_model  # noqa: E402
from plans import plan_html  # noqa: E402
from section import section_html  # noqa: E402

CHROME_CANDIDATES = [
    Path(r"C:\Program Files\Google\Chrome\Application\chrome.exe"),
    Path(r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe"),
    Path(r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"),
    Path(r"C:\Program Files\Microsoft\Edge\Application\msedge.exe"),
]


def find_browser() -> str:
    for p in CHROME_CANDIDATES:
        if p.exists():
            return str(p)
    raise RuntimeError("No local Chrome/Edge executable found for PDF rendering.")


def render_pdf(page, html: str, out_pdf: Path, tmp: Path, stem: str) -> None:
    html_path = tmp / f"{stem}.html"
    html_path.write_text(html, encoding="utf-8")
    page.goto(html_path.as_uri(), wait_until="load")
    page.evaluate("() => document.fonts.ready")
    page.pdf(
        path=str(out_pdf),
        format="A3",
        landscape=True,
        print_background=True,
        prefer_css_page_size=True,
        margin={"top": "0", "right": "0", "bottom": "0", "left": "0"},
    )
    print(f"PDF  {out_pdf.name}  ({out_pdf.stat().st_size:,} bytes)")


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    from playwright.sync_api import sync_playwright

    print(f"Output folder: {OUT_DIR}")
    browser_exe = find_browser()
    with tempfile.TemporaryDirectory(prefix="vellum-demo-") as td:
        tmp = Path(td)
        with sync_playwright() as pw:
            browser = pw.chromium.launch(executable_path=browser_exe, headless=True)
            page = browser.new_page(viewport={"width": 1588, "height": 1123})
            render_pdf(page, plan_html("A"), OUT_DIR / "Vellum_Demo_Pavilion_Plan_RevA.pdf", tmp, "plan_rev_a")
            render_pdf(page, plan_html("B"), OUT_DIR / "Vellum_Demo_Pavilion_Plan_RevB.pdf", tmp, "plan_rev_b")
            render_pdf(page, section_html(), OUT_DIR / "Vellum_Demo_Pavilion_Section_AA.pdf", tmp, "section_aa")
            browser.close()

    obj_path = OUT_DIR / "Vellum_Demo_Pavilion_3D.obj"
    obj_text = write_model(obj_path)
    v_count = sum(1 for ln in obj_text.splitlines() if ln.startswith("v "))
    f_count = sum(1 for ln in obj_text.splitlines() if ln.startswith("f "))
    g_count = sum(1 for ln in obj_text.splitlines() if ln.startswith("g "))
    print(f"OBJ  {obj_path.name}  ({obj_path.stat().st_size:,} bytes | {v_count} verts | {f_count} faces | {g_count} groups)")


if __name__ == "__main__":
    main()
