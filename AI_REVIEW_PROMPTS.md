# DesignViewer — 3-Model Combo AI Review Prompts (Claude + Gemini + ChatGPT -> Antigravity)

> **How to use this workflow:**
> 1. Upload **`DESIGNVIEWER_COMPLETE_BRIEF.md`** and all screenshots in **`docs/screenshots/`** (`01_home_dark.png` through `08_zoom_menu.png`) to each of the three models below.
> 2. Paste each model's tailored prompt. Because each prompt defines strict **non-overlapping responsibilities** and states that all 3 outputs will be combined and handed back to **Antigravity** (your coding agent), you get deep specialist feedback instead of three generic replies.
> 3. Copy the best parts from all 3 responses back into **Antigravity** to implement directly in Kotlin + Jetpack Compose and test on your Galaxy Tab S10+.

---

## Prompt 1 — For **Claude** (Recommended: `Claude Opus 4` or `Claude Sonnet 4`)
### Role: Principal Tablet UI/UX Designer & Visual Polish Lead
```text
I am attaching `DESIGNVIEWER_COMPLETE_BRIEF.md` along with 8 live screenshots (`01` through `08`) from my 100% offline Android tablet app **DesignViewer**, running on a 12.4" Samsung Galaxy Tab S10+ (2800×1752, Kotlin + Jetpack Compose + Material 3, with S Pen).

IMPORTANT CONTEXT ON WORKFLOW:
This prompt is part of a **3-model review combo** (Claude + Gemini + ChatGPT). I will combine all three responses and hand the final synthesized plan back to **Antigravity** (my coding agent) to implement directly in Jetpack Compose. Because ChatGPT is covering feature ideation/roadmapping and Gemini is covering Android technical/interaction ergonomics & 3D viewport mechanics, **please focus strictly on Visual UI/UX Design, Layout Hierarchy, Typography, Contrast, Micro-interactions, and Screen Composition**:

1. **Critique each screen visible in the screenshots (`01`–`08`):**
   - Point out concrete visual flaws, awkward spacing, truncation, competing focal points, hover/selection contrast issues, or touch/S Pen hierarchy problems across:
     - Dark & Light Studio Home Screen (`01_home_dark.png`, `02_home_light.png`)
     - Settings Modal (`03_settings_dialog.png`)
     - Open Canvas + Floating Chrome (`04_canvas_clean.png`, `08_zoom_menu.png`)
     - Floating Layers Panel (`05_layers_panel.png`)
     - S Pen Sketch & Pro Measure Bottom Bars (`06_sketch_tool.png`, `07_measure_tool.png`)
     - Also inspect what could feel cramped or inconsistent once the new 3D Archicad viewport & 3D Elements panel is opened.
2. **Design Overhaul Recommendations (staying calm & pro-grade like Concepts, Shapr3D, Morpholio Trace, Figma):**
   - Propose concrete, tasteful upgrades to card metadata, empty-state art direction, floating glass chrome proportions, and the Layers panel row anatomy (e.g., cleaner sublayer hierarchy, inline badge balance, Sketch/Measure bar visual grouping).
3. **Antigravity-Ready UI Spec:**
   - End with a clean, structured **Design Change Spec** (exact spacing/dp/typography/color/shape adjustments and Jetpack Compose layout notes) so Antigravity can apply your visual overhaul with zero ambiguity.
```

---

## Prompt 2 — For **Gemini** (Recommended model: **`Gemini 2.5 Pro`** — or `Gemini Thinking` / `Gemini Pro`)
### Role: Multimodal Screenshot Inspector, Android 15 Tablet Specialist & S Pen / 3D OpenGL UX Engineer
```text
Attached are `DESIGNVIEWER_COMPLETE_BRIEF.md` and 8 live screenshots (`01` through `08`) of **DesignViewer** running natively on a 12.4" Samsung Galaxy Tab S10+ (Kotlin + Jetpack Compose + Material 3 + custom OpenGL ES 2.0 3D engine + Android PdfRenderer).

IMPORTANT CONTEXT ON WORKFLOW:
This prompt is part of a **3-model review combo** (Claude + Gemini + ChatGPT). The combined insights from all three models will be passed to **Antigravity** for implementation. Claude is handling visual/aesthetic UI design and ChatGPT is handling product-strategy/feature brainstorming. **Focus specifically on Android Tablet Multimodal UX, Discoverability, S Pen & Touch Ergonomics, and Performance/Viewport Architecture:**

1. **Multimodal Screenshot Audit (pixel-level tablet ergonomics):**
   - Look closely at screenshots `01`–`08`: identify any Samsung One UI tablet navigation/taskbar collisions, awkward reach zones for right/left-handed S Pen users, hidden affordances users might miss (such as Long-Press menus, Handle Dragging in Layers or Measure, Path/Area single-finger pan vs tap, or Archicad 3D orbit/pan), and portrait-mode breakpoints.
2. **S Pen + 2D Canvas + 3D Archicad Viewport Interaction Upgrades:**
   - How can we elevate the **S Pen + Finger** interaction model across 2D (`ZoomableCanvas`) and the new 3D OpenGL ES 2.0 Archicad viewer (`Model3DGlSurface` for `.obj`, `.stl`, `.glb`, plus `.pln`/`.pla` previews)?
   - Think about: hover previews / S Pen Air Command cursor cues, magnifying loupe under fingertips when dragging Measure handles, 3D section planes / cutting planes or 3D dimensioning, and smooth 120Hz `GLSurfaceView` + Compose integration.
3. **Antigravity-Ready Android Engineering Spec:**
   - Finish with an actionable **Compose + Android API Implementation Checklist** (touch targets, pointer-event routing, gesture conflict prevention, and GPU/RAM guardrails on Android API 26–35) ready for Antigravity to execute cleanly.
```

---

## Prompt 3 — For **ChatGPT** (Recommended: **`GPT-5`** or **`o3`** Thinking/Reasoning)
### Role: Principal Product Manager for Architecture, Urban Planning & Design Review Tools
```text
Attached is `DESIGNVIEWER_COMPLETE_BRIEF.md` along with 8 live screenshots (`01` through `08`) of **DesignViewer**, an 100% offline Android tablet viewer for Samsung Galaxy Tab S10+ (supporting `.ai`, `.pdf`, `.psd`, `.indd`, `.idml`, `.svg`, `.tiff`, and now offline 3D Archicad exports `.obj`, `.stl`, `.glb` + `.pln`/`.pla` project previews).

IMPORTANT CONTEXT ON WORKFLOW:
This prompt is part of a **3-model review combo** (Claude + Gemini + ChatGPT) whose synthesized decisions will be delivered to **Antigravity** (my coding agent) to build. Claude is focusing on visual UI polish and Gemini is focusing on Android tablet/S Pen/OpenGL ergonomics. **Focus strictly on Product Strategy, Real-World Architect/Urban-Planner/Designer Workflows, Missing Capabilities, and Feature Prioritization:**

1. **Workflow Gap Analysis (Desk + Client Meeting + Field Review):**
   - Based on everything already built (multi-layer AI/PSD inspection & Z-reorder, offline scale-bar/1:N detection, Path/Area `m²`/`ha` measurement, persistent Bezier S Pen markups, A/B compare, and interactive 3D Archicad model viewing), what high-value workflows are STILL missing or half-finished?
2. **Top Feature Proposals (100% Offline, Ranked by Impact vs. Effort):**
   - Propose **8 concrete feature upgrades** grouped into:
     - **Quick Wins** (small scope, immediate daily value — e.g. persistent saved measurements, named review pins/sticky notes)
     - **Pro Architectural & GIS Tools** (e.g. saved multi-measurement schedules/totals, `.ifc` BIM support or 3D section cut planes, scale-calibrated multi-page print/PDF review packets)
     - **Signature Differentiators** (what makes DesignViewer genuinely special vs. generic PDF/CAD viewers)
   - Explicitly warn against bloat or features that violate the calm "≥85% free canvas" philosophy.
3. **Antigravity-Ready Feature Backlog:**
   - End with a crisp **Prioritized Phase Roadmap (MVP -> V1.1 -> V1.2)** with acceptance criteria for each item so Antigravity can build them phase-by-phase cleanly.
```
