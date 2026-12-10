# ColorOS Display & Font Tuner (Non-Root)

A modern **ColorOS 17 Liquid Glass** Android utility (non-root) for fine-grained **DPI**, **multilevel font size**, **font weight**, **theme palettes**, and **in-app OTA updates** with changelogs.

---

## Download & Install
<<<<<<< HEAD
- **Direct APK (No `.zip`):** Download `ColorOSDisplayTuner-v1.6.1.apk` from **[Releases → Latest](../../releases/latest)** and tap to install (or update via the in-app **OTA** button if you are already on `v1.1.1+`).
- **Upgrading from `v1.1.0` or earlier:** Because `v1.1.1+` uses a persistent release signing key instead of an ephemeral debug certificate, **uninstall `v1.1.0` or older once** before installing `v1.6.1`.
=======
- **Direct APK (No `.zip`):** Download `ColorOSDisplayTuner-v1.5.8.apk` from **[Releases → Latest](../../releases/latest)** and tap to install (or update via the in-app **OTA** button if you are already on `v1.1.1+`).
- **Upgrading from `v1.1.0` or earlier:** Because `v1.1.1+` uses a persistent release signing key instead of an ephemeral debug certificate, **uninstall `v1.1.0` or older once** before installing `v1.5.1`.
>>>>>>> main
- **First-Time Sideload Tip on ColorOS 17:** If ColorOS's Package Installer pauses or fails on the first tap, ensure **Install unknown apps** is allowed for your browser/file manager (*Settings → Apps → Special app access → Install unknown apps*) and tap **Install anyway** if ColorOS Guard shows a scan prompt.

---

## UI Previews

| Without Shizuku Tab | With Shizuku Tab | Theme Palettes | OTA Updater & Changelog |
| :---: | :---: | :---: | :---: |
| ![Without Shizuku UI Preview](docs/screenshots/tab-without-shizuku.svg) | ![With Shizuku UI Preview](docs/screenshots/tab-with-shizuku.svg) | ![Theme Palettes UI Preview](docs/screenshots/theme-palettes.svg) | ![OTA Updater UI Preview](docs/screenshots/ota-updater.svg) |

---

## Features

### Without Shizuku Tab (Standard Android)
- **ColorOS 17 Launcher • Blur Dock Background (No Root / No Shizuku):** Supports **Live Wallpaper Mode** (`DockWallpaperService`, default) to render real frosted ColorOS 17 Glass blur directly on the wallpaper layer **behind your real ColorOS icons & widgets** without ever appearing inside apps, plus an **Accessibility Overlay Mode** (`TYPE_ACCESSIBILITY_OVERLAY`) with strict focused-Home-window filtering (automatically hiding inside apps, App Drawer, Recents, Lock Screen, Keyboard, Notification Shade, and Landscape). Includes styles (*ColorOS 17 Glass*, *Liquid Glass*, *Frosted Dark*, *Frosted Light*, *Accent Glass*), opacity (`0%–90%`), Android 12+ blur (`0–150 px`), height (`20–250 dp`), bottom offset (`-250` to `+250 dp`), side margin (`-40` to `+250 dp`), corner radius (`0–100 dp`), luminous glass border rim, **Pick Photo** / **Set Wallpaper**, **Hide in App Drawer / All Apps**, **Preview Here (6s)**, **Reset Dock**, **Home Settings** / **Default Home** shortcuts, and a **Blur Dock** Quick Settings tile.
- **Status Bar Background Overlay (All Apps & Launcher):** Uses an Accessibility Service (`TYPE_ACCESSIBILITY_OVERLAY`) with pass-through touches (so notification pull-down still works) to render a translucent/blurred bar across the status bar strip in all apps and the ColorOS launcher—no root or Shizuku required. Includes tint styles (*ColorOS 17 Glass*, *Dark Scrim*, *Gradient Fade*, *Accent Tint*, *Frosted Light*), opacity (`0%–90%`), Android 12+ glass blur (`0–150 px`), height offset (`-24dp` to `+250dp`), **Bottom Corner Radius** (`0–48 dp`), bottom hairline divider, auto-hide in fullscreen/landscape, **Reset Status Bar Background**, and a **Status Bar BG** Quick Settings tile. *(Note: On sideloaded APKs, open **Allow Restricted** → App Info → ⋮ → Allow restricted settings once before enabling Accessibility.)*
- **Multilevel Font Size (`font_scale`):** Fine-grained scaling from `0.70x` to `1.50x` in `0.01x` increments using standard **Modify system settings** (`WRITE_SETTINGS`), plus quick chips and **Reset (1.00x)**.
- **Custom Font Preview (`.ttf` / `.otf`):** Load local font files via Android's document picker to preview them at your exact scale and weight (`'wght'` axis for variable fonts), plus **Reset** and a shortcut to ColorOS Display Settings.
- **Force Network 3G / 4G / 5G Shortcut:** Quick **Phone Info (4636)** and **SIM Settings** shortcuts.

### With Shizuku Tab (or ADB `WRITE_SECURE_SETTINGS`)
- **Specific DPI (Display Density):** Set any exact DPI (`200`–`800`), adjust with `-10` / `-1` / `+1` / `+10` steppers, view live calculated smallest-width (`swXXXdp`), protect against unusable DPIs with a **15-second auto-revert safety dialog**, and **Reset Stock** anytime.
- **Multilevel Font Weight / Thickness (`font_weight_adjustment`):** Fine steps from `-200` to `+400` (Thin → Heavy) with **Reset (0)**.
- **ColorOS 17 Launcher Extras:** Fine-tune `window` / `transition` / `animator` animation speeds (`0x`, `0.50x`, `0.65x`, `0.75x`, `0.85x`, `1.00x`, `1.25x`), **Restart Launcher** in 1 tap after DPI/font changes, and **Inspect Keys** for active ColorOS launcher settings.
- **Force Network Mode (3G / 4G / 5G • Jio & Dual SIM):** 1-tap switching per SIM slot (`SIM 1` / `SIM 2`) between **5G Only (NR)**, **5G + 4G**, **4G Only (LTE)**, **3G Only**, and **Auto (Default)** via `cmd phone`, plus **Open Hidden RadioInfo (4636)** and **Reset Auto**. *(Jio uses 4G LTE + 5G NR only with no 3G towers—selecting 3G Only on Jio gives No Service until reset.)*
- **ColorOS 17 Settings Diagnostics:** Inspect active `font`, `density`, and `oplus` keys on your ROM.

### Shared Controls & Design
- **Master Reset All Changes:** One-tap button at the top to revert **Font Size → `1.00x`**, **Font Weight → `0`**, **Display DPI → Stock**, **Home Blur Dock → Off & Default**, **Status Bar Background → Off & Default**, **Launcher Animation Speed → `1.00x`**, **Network Mode → Auto**, and **Preview Font → System Default**.
- **Saved Profiles:** Save and apply `(DPI, Font Scale, Font Weight)` combinations with one tap.
- **App Logs & Troubleshooting:** Built-in diagnostic log viewer, `.txt` file saver, Share sheet, and clipboard copy capturing Accessibility events, launcher/window states, blur support, and errors.
- **Liquid Glass Blur UI & Theme Palettes:** Frosted translucent cards, `RenderEffect` blurred backdrop & dialog blur (Android 12+), floating pill tabs, **System / Light / Dark** appearance modes, **6 palettes** (*Dynamic Monet*, *ColorOS Aqua*, *Oxygen Emerald*, *Sunset Amber*, *Violet Nebula*, *Monochrome Slate*), and a blurred Liquid Glass adaptive + monochrome icon.
- **In-App OTA Updater:** Automatically checks `update.json` on GitHub Releases, displays changelogs, downloads with a live progress bar, and installs via Android's `PackageInstaller.Session` API or **Shizuku 1-Tap Install**.

---

## Non-Root Limitations on ColorOS 17
- **System-wide custom `.ttf` fonts:** Non-root Android apps (and Shizuku) cannot replace `/system/fonts/` globally across ColorOS 17; system-wide fonts require the OPPO Theme Store.
- **Horizontal glyph width (`wdth`):** Android exposes system-wide `font_scale` (size) and `font_weight_adjustment` (thickness), not a separate character width axis.

## Pushing OTA Updates (For Maintainers)
1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` and add release notes at the top of `CHANGELOG.md`.
2. Push to `main` (or run **Build & Push OTA Release** manually from the **Actions** tab).
3. GitHub Actions compiles the signed release APK, generates `update.json`, and updates the `latest` release automatically.
