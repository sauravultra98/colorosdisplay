# ColorOS Display & Font Tuner (Non-Root)

A lightweight Material 3 Android utility built for **ColorOS 17 (non-root)** that gives finer control over display density and typography than the built-in system sliders.

## Download APK (Direct `.apk`, No `.zip`)
Download `ColorOSDisplayTuner-v1.0.2.apk` directly from the **[Releases](../../releases/latest)** page and tap to install.

## Features
- **Two Dedicated Tabs:**
  - **Without Shizuku:** Multilevel Font Size (`0.70x`–`1.50x` in `0.01x` steps via standard `WRITE_SETTINGS`) + Reset (`1.00x`), Custom `.ttf`/`.otf` Font Preview + Reset, and ColorOS Display Settings shortcut.
  - **With Shizuku:** Exact Specific DPI (`200`–`800` with 15s safety auto-revert) + Reset Stock, Multilevel Font Weight (`-200` to `+400`) + Reset (`0`), and ColorOS 17 Settings Diagnostics.
- **Master Reset All Changes:** One-tap reset button at the top to revert Font Size (`1.00x`), Font Weight (`0`), Display DPI (`Stock`), and Preview Font (`System Default`).
- **Saved Profiles:** Save and apply `(DPI, Font Scale, Font Weight)` combinations in one tap.

## Non-Root Limitations on ColorOS 17
- **Custom system-wide `.ttf` fonts:** Non-root Android apps (including Shizuku) cannot replace `/system/fonts/` or force third-party `.ttf` fonts globally across ColorOS 17. System-wide fonts require the OPPO Theme Store (or regional workarounds if still present on your ROM).
- **Font width vs. weight:** Android exposes system-wide `font_scale` (size) and `font_weight_adjustment` (thickness), not a separate horizontal glyph width (`wdth`) setting.

## Permissions Setup on Phone
1. **Font Size:** Tap **Allow Font Size** in the app and enable *Modify system settings*.
2. **DPI & Font Weight:** Start **Shizuku** (Wireless Debugging), tap **Shizuku Auth** in the app, and optionally tap **Auto-Grant Secure** (or run `adb shell pm grant com.sauravultra.displaytuner android.permission.WRITE_SECURE_SETTINGS` once from a PC).
