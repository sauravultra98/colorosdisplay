# ColorOS Display & Font Tuner (Non-Root)

A lightweight Material 3 Android utility built for **ColorOS 17 (non-root)** that gives finer control over display density and typography than the built-in system sliders.

## Features
- **Exact DPI Selector:** Set any specific DPI (`200`–`800`), view live calculated smallest-width (`swXXXdp`), adjust with `+/-1` and `+/-10` steppers, and protect against unusable DPIs with a **15-second safety auto-revert** dialog.
- **Multilevel Font Size (`font_scale`):** Fine-grained scaling from `0.70x` to `1.50x` in `0.01x` increments using Android's standard **Modify system settings** (`WRITE_SETTINGS`) permission (no root or ADB required).
- **Multilevel Font Weight / Thickness (`font_weight_adjustment`):** Adjust system font weight from `-200` to `+400` in steps of `25` via **Shizuku** or `WRITE_SECURE_SETTINGS`.
- **Custom `.ttf` / `.otf` Previewer:** Pick any font file to preview how it looks at your selected size and weight (`'wght'` axis for variable fonts).
- **Saved Profiles:** Save and apply `(DPI, Font Scale, Font Weight)` combinations in one tap.
- **ColorOS 17 Settings Diagnostics:** Inspect active `font` / `density` / `oplus` keys via Shizuku.

## Non-Root Limitations on ColorOS 17
- **Custom system-wide `.ttf` fonts:** Non-root Android apps (including Shizuku) cannot replace `/system/fonts/` or force third-party `.ttf` fonts globally across ColorOS 17. System-wide fonts require the OPPO Theme Store (or regional workarounds if still present on your ROM).
- **Font width vs. weight:** Android exposes system-wide `font_scale` (size) and `font_weight_adjustment` (thickness), not a separate horizontal glyph width (`wdth`) setting.

## Building the APK via GitHub Actions
1. Open the **Actions** tab in this repository.
2. Select **Build Android APK** (triggers automatically on push to `main`/`master`, or run manually via **Run workflow**).
3. Download the `ColorOSDisplayTuner-debug-apk` artifact from the finished workflow run and install `app-debug.apk`.

## Permissions Setup on Phone
1. **Font Size:** Tap **Allow Font Size** in the app and enable *Modify system settings*.
2. **DPI & Font Weight:** Start **Shizuku** (Wireless Debugging), tap **Shizuku Auth** in the app, and optionally tap **Auto-Grant Secure** (or run `adb shell pm grant com.sauravultra.displaytuner android.permission.WRITE_SECURE_SETTINGS` once from a PC).
