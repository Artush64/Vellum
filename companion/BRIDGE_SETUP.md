# Vellum Bridge — Simple Wi-Fi Setup for Archicad Live 3D & Offline Sync

Vellum runs **100% offline** on Android tablets and supports `.dae`, `.obj`, `.glb`, `.stl`, `.ai`, `.pdf`, `.psd`, `.indd`, `.idml`, `.svg`, and `.tiff`.

With **Vellum Bridge**, you can stream the active 3D model straight from Archicad with **1 tap**—with no Publisher Sets, Organizer setup, or manual IP typing. Every pulled model is automatically stored locally on your tablet so you can keep viewing it offline anywhere.

---

## Quick Setup (3 Steps)

### 1. Start Vellum Bridge on Your Computer
- Double-click **`Start_Vellum_Bridge.bat`** (or `VellumBridge.exe` built with `build_windows_exe.bat`).
- Automatic Wi-Fi discovery (`UDP 8766`) starts immediately.

### 2. Install the Tapir Add-On (Only Needed for 1-Tap Live 3D)
- On the Vellum Bridge web dashboard (`http://127.0.0.1:8765`), click **Install Tapir** if prompted (it automatically locates or downloads `TapirInstaller_Win.exe` from `https://github.com/ENZYME-APD/tapir-archicad-automation/releases`), complete the installer, and restart Archicad once.
- **No Publisher Set needed:** Once Tapir is installed, Vellum streams the live 3D geometry directly from whichever project you have open (`Get3DGeometryOfElements`).

### 3. Connect & Pull Live 3D on Your Tablet
1. Keep your computer and tablet on the same Wi-Fi network.
2. Open **Vellum Bridge** (**Connect to computer**) in Vellum — your computer appears automatically on the Wi-Fi list.
3. Tap your computer to connect, then tap **Import live 3D from Archicad**.
   - Your Archicad model opens immediately in interactive 3D (grouped by architectural element type) and stays saved on the tablet for **100% offline** access later.

---

## Optional Tools

### Offline Archicad Export (Without Vellum Bridge or Add-On)
If you are away from your desk or prefer a static file:
1. Open the **3D Window** in Archicad.
2. Go to **File → Save As…** and choose **COLLADA (`.dae`)** or **Wavefront (`.obj`)**.
3. Save into `Documents\VellumSync` (for auto-sync) or copy directly to your tablet and open offline anywhere.

### Full-Document InDesign Previews (`.indd`)
By default, Adobe InDesign only embeds thumbnails for a small subset of pages inside `.indd` files.
- Tap **Configure InDesign Previews** inside Vellum's **Vellum Bridge** dialog (or on the desktop dashboard) to install Vellum's official InDesign Startup Script (`ALL_PAGES`, `1024 px`). Then re-save (`Ctrl+S`) in InDesign—or export a PDF for full vector resolution.

---

## Nederlands — Snelstart (Eenvoudige Wi-Fi-instelling voor Archicad Live 3D)

1. **Start Vellum Bridge:** Dubbelklik op **`Start_Vellum_Bridge.bat`** (of `VellumBridge.exe`). Wi-Fi Auto-Discovery start direct.
2. **Tapir Add-On (alleen voor 1-tik Live 3D):** Klik op het dashboard op **Install Tapir** (download/installeert automatisch `TapirInstaller_Win.exe`) en herstart Archicad eenmalig. Geen Publicatiesets of Organizer nodig.
3. **Live 3D importeren uit Archicad op je tablet:** Open **Vellum Bridge** (**Verbind met computer**) in Vellum → tik op je gedetecteerde computer → tik op **Live 3D importeren uit Archicad**. Het model opent direct en blijft **volledig offline** bewaard op je tablet.
4. **Handmatige offline export (zonder plugin):** Kies in Archicad **Bestand → Opslaan als… → COLLADA (`.dae`)** of **Wavefront (`.obj`)** en open direct op je tablet.
5. **Volledige InDesign-voorvertoning:** Klik in *Vellum Bridge* op **InDesign-voorvertoning instellen** en druk in InDesign op `Ctrl+S` (of exporteer als PDF voor haarscherpe vectoren).
