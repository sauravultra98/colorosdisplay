# ColorOS Display & Font Tuner (Non-Root)

A modern **ColorOS 17 Liquid Glass** Android utility (non-root) for fine-grained DPI, font size, font weight, theme palettes, and in-app OTA updates.

## Download APK (Direct `.apk`, No `.zip`)
Download `ColorOSDisplayTuner-v1.1.0.apk` directly from the **[Releases](../../releases/latest)** page and tap to install. Future updates can be installed directly inside the app via **OTA**.

## Features
- **In-App OTA Updater & Changelogs:** Checks GitHub Releases (`update.json`), shows full release changelogs, downloads updates with a live progress bar, and installs via the Android Package Installer or one-tap Shizuku `pm install`.
- **Liquid Glass UI & Theme Palettes:** Frosted translucent cards, ambient `RenderEffect` blurred backdrop & dialog blur on Android 12+, floating pill tabs, **Light / Dark / System** mode, and **6 Theme Palettes** (Dynamic Monet, ColorOS Aqua, Oxygen Emerald, Sunset Amber, Violet Nebula, Monochrome Slate).
- **Two Dedicated Tabs:**
  - **Without Shizuku:** Multilevel Font Size (`0.70x`–`1.50x` in `0.01x` steps via `WRITE_SETTINGS`) + Reset (`1.00x`), Custom `.ttf`/`.otf` Font Preview + Reset, and ColorOS Display Settings shortcut.
  - **With Shizuku:** Exact Specific DPI (`200`–`800` with 15s safety auto-revert) + Reset Stock, Multilevel Font Weight (`-200` to `+400`) + Reset (`0`), and ColorOS 17 Settings Diagnostics.
- **Master Reset All Changes:** One-tap reset button at the top to revert Font Size (`1.00x`), Font Weight (`0`), Display DPI (`Stock`), and Preview Font (`System Default`).
- **Saved Profiles:** Save and apply `(DPI, Font Scale, Font Weight)` combinations in one tap.

## Pushing an OTA Update
1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` and add release notes at the top of `CHANGELOG.md`.
2. Push to `main` (or trigger **Run workflow** in the **Actions** tab with an optional changelog).
3. GitHub Actions automatically builds the signed APK, generates `update.json`, and updates the `latest` release. Users will see the update inside the app immediately.
