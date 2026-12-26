# Vellum Demo Pavilion

An original, fictional architectural project made for Vellum demo and README screenshots. Every plan, line, dimension, label and mesh in this folder was created parametrically for Vellum. It contains no third-party plans, exported student work, stock models, real geographic data or external textures.

> Fictional design study, not for construction.

## Included files

| File | Format | What it is |
|---|---|---|
| [`Vellum_Demo_Pavilion_Plan_RevA.pdf`](Vellum_Demo_Pavilion_Plan_RevA.pdf) | Vector PDF, A3 landscape, 1 page | Ground floor plan, Revision A (initial review): enclosed studio/archive, compact WC, deck across the west half. Sheet A-101. |
| [`Vellum_Demo_Pavilion_Plan_RevB.pdf`](Vellum_Demo_Pavilion_Plan_RevB.pdf) | Vector PDF, A3 landscape, 1 page | Ground floor plan, Revision B (coordinated design): open gallery, glazed reading bay, accessible WC, full-width deck. Sheet A-102. |
| [`Vellum_Demo_Pavilion_Section_AA.pdf`](Vellum_Demo_Pavilion_Section_AA.pdf) | Vector PDF, A3 landscape, 1 page | Longitudinal section A–A through the final Rev B scheme, with levels, material notes, dimensions and key plan. Sheet A-201. |
| [`Vellum_Demo_Pavilion_3D.obj`](Vellum_Demo_Pavilion_3D.obj) | Wavefront OBJ, metres, Y up | Final Rev B pavilion with roof canopy, glazing, walls, deck and steps, steel members, doors, furniture, site and trees. |

The PDFs are drawn at **1:50 on A3** (1 m = 20 mm; the printed 5 m scale bar is 100 mm long). Print at 100% / actual size to preserve that ratio.

## The design

A single-storey contemporary reading pavilion on a simple 3 × 5.60 m structural grid.

- **Footprint:** 16.80 × 7.20 m; timber deck 2.60 m deep plus two 200 mm steps.
- **Levels:** ground ±0.00, finished floor +0.15, soffit +3.30, roof top +3.60. External walls 0.30 m; roof overhang 0.45 m (0.90 m on the south side).
- **Material story:** board-formed concrete walls and plinth, warm timber deck and furniture, terracotta-toned roof canopy, glazed south front and vertical slot windows north and east.

### What changes from Revision A to Revision B

1. The solid partition between the reading hall and the studio is removed, creating one open **reading hall + gallery**.
2. A **glazed reading bay** (3.60 × 0.90 m) with a window seat replaces the enclosed studio layout.
3. The **accessible WC** enlarges the north-west service block from 3.90 × 2.40 m to 4.50 × 2.70 m.
4. The south **timber deck extends across the full frontage** (1.80–16.50 m) and a round garden-room table replaces the studio desk.

Revision B carries clouded change areas and **B** tags on the plan. Both plan sheets share the same sheet origin, page size and scale, so they align directly in Vellum's Compare tool.

## Suggested files for the five screenshots

| Screenshot | Open / use | Suggested setup |
|---|---|---|
| **01 · Home library** | Copy all four deliverables into `Download/Vellum_Demo_Pavilion` on the tablet, then open each once in Vellum and return Home. | Open `Plan_RevB` and the `3D` model last so they sit near the top of Recents. The cards show the PDF and OBJ 3D format badges. Pin a favourite if useful. |
| **02 · Markup and measurement** | `Vellum_Demo_Pavilion_Plan_RevB.pdf` | Zoom to the plan. With **Measure**, drag across the full 16.80 m width (or a 5.60 m bay), tap **Calibrate** and choose drawing scale **1:50** — exact for this A3 PDF. Then add one or two measurements and finish with Pen / Highlighter notes or arrows. |
| **03 · Revision comparison** | `Vellum_Demo_Pavilion_Plan_RevA.pdf` as the main file, then **Compare → Open Second File** → `Vellum_Demo_Pavilion_Plan_RevB.pdf` | Try **Split**, **Overlay**, **Blink** or **Changes**. The removed partition, new reading bay, deck extension and larger WC line up position-for-position. |
| **04 · Review pins** | `Vellum_Demo_Pavilion_Plan_RevB.pdf` | Zoom to the reading bay / accessible WC / garden room. Place pins with short generic comments (for example “Glazing junction”, “Door clear width”, “Window seat detail”). Open the pins sheet to show the comments. |
| **05 · Architectural 3D review** | `Vellum_Demo_Pavilion_3D.obj` | Orbit to a slightly elevated three-quarter view from the **south-east** so the deck, south glazing, reading bay and east slot window are visible. Open the layer panel to show the named groups. Optional: hide `Roof_Canopy` to reveal the interior, or toggle `Site_Canopy` / `Wood_Trunk` for a cleaner model view. |

`Vellum_Demo_Pavilion_Section_AA.pdf` is a ready extra for a section screenshot or an alternative markup/measurement sheet. Its cut is at Z = 4.20 m, looking north.

Dutch UI equivalents for the steps above: **Meten → Kalibreer → 1:50**, **Vergelijken → Tweede bestand openen**, modes **Splits / Overlay / Knipper / Verschillen**.

## Transfer to the tablet

Run from the repository root in PowerShell (set `$serial` to the tablet's `adb` serial):

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$serial = "<tablet-serial>"
& $adb devices
& $adb -s $serial shell mkdir -p /sdcard/Download/Vellum_Demo_Pavilion
& $adb -s $serial push demo\vellum-demo-pavilion\Vellum_Demo_Pavilion_Plan_RevA.pdf /sdcard/Download/Vellum_Demo_Pavilion/
& $adb -s $serial push demo\vellum-demo-pavilion\Vellum_Demo_Pavilion_Plan_RevB.pdf /sdcard/Download/Vellum_Demo_Pavilion/
& $adb -s $serial push demo\vellum-demo-pavilion\Vellum_Demo_Pavilion_Section_AA.pdf /sdcard/Download/Vellum_Demo_Pavilion/
& $adb -s $serial push demo\vellum-demo-pavilion\Vellum_Demo_Pavilion_3D.obj /sdcard/Download/Vellum_Demo_Pavilion/
```

No USB cable? Copy the same four files with MTP into `Internal storage/Download/Vellum_Demo_Pavilion`.

On the tablet, open **Vellum → Open** and pick the files from `Download/Vellum_Demo_Pavilion`. Opening each once adds it to Recents on Home.

## Validation against Vellum

- All three PDFs parse in Vellum's `AiParser`: **1 page each**, title present, artboard **1191.12 × 841.92 pt** (A3 landscape, 420 × 297 mm), **0 optional-content layers**. They are vector drawings with embedded fonts, not scanned images.
- The OBJ parses in Vellum's `Model3DParser` as **OBJ 3D**, with **12 non-empty groups**, **1,908 triangles** and **1,284 geometry vertices**. The twelve groups map to Vellum's built-in palette: concrete, terracotta roof, glazing, concrete walls, timber deck, steel, planting, timber doors/furniture. All bounds are finite: X −2.40…19.36, Y −0.25…4.35, Z −2.00…12.40 m.
- Rendered previews of all four files were inspected. A software geometry preview of the OBJ was used only to check composition; it is not a deliverable.

### Coordinates, groups and units

- **OBJ axes:** X east, Y up, Z south; units are metres. No MTL or textures are required.
- **Named groups:** `Concrete_Plinth`, `Roof_Canopy`, `Window_Glazing`, `Wall_Concrete`, `Deck_Timber`, `Steel_Columns`, `Site_Terrain`, `Door_Timber`, `Wood_Bench`, `Wood_Furniture`, `Wood_Trunk`, `Site_Canopy`.
- Outside Vellum, generic OBJ viewers may show default grey because the palette is applied by Vellum from these group names.

## Format notes and limits

- No layered PSD is included in this demo set. Vellum supports PSD, but large layer-heavy PSDs can be memory-heavy on a tablet, and none of the five screenshots requires one. The 3D layer panel is exercised by the OBJ groups. If a dedicated 2D layer-panel demo is wanted later, a compact, lower-resolution PSD is the supported alternative.
- No DWG/IFC/RVT or other unsupported CAD formats are included; every deliverable is already in a format Vellum can open offline.

## Regenerate the assets

The source generators live in [`tools/`](tools/):

- `common.py` — paper tokens, title block, scale bar, hatch and sheet helpers
- `plans.py` — both ground-floor plan sheets
- `section.py` — longitudinal section A–A
- `model.py` — original OBJ geometry and named groups
- `generate.py` — renders the three PDFs through local Chrome/Edge via Playwright and writes the OBJ

From the repository root on Windows:

```powershell
& "$env:LOCALAPPDATA\Programs\Python\Python311\python.exe" demo\vellum-demo-pavilion\tools\generate.py
```

Requirements: Python 3.11, Playwright with a locally installed Chrome or Edge, and the Inter font files already in `app/src/main/res/font/`. No network access is used. The script overwrites only the four generated asset files in this folder and leaves the generator sources untouched.
