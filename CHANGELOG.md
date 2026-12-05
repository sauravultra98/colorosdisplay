# Changelog

## v1.1.1
- **More Reliable First-Time & OTA Installs:** Switched OTA installation to Android's `PackageInstaller.Session` API (`MODE_FULL_INSTALL`), added `android:installLocation="internalOnly"`, and switched CI to a persistent non-debug release certificate (`CN=ColorOS Display Tuner`).
- **Modern Blurred Liquid Glass App Icon:** Redesigned the adaptive launcher icon with layered radial blur orbs, frosted glass squircle tile, specular rim, and ColorOS 17 monochrome themed icon support.
- **Repository Screenshots & Docs:** Added UI preview screenshots and comprehensive setup/troubleshooting documentation in `README.md`.

## v1.1.0
- **In-App OTA Updater:** Check for updates directly inside the app, view release changelogs, and download & install new APKs automatically (via Package Installer or one-tap Shizuku install) without visiting GitHub manually.
- **Liquid Glass UI (ColorOS 17 Style):** Frosted translucent glass cards with specular borders, ambient blurred gradient backdrop, floating pill tab switcher, and blurred dialogs/sheets on Android 12+.
- **Theme Palette Selector:** Switch between Dynamic Wallpaper (Monet), Aqua Glass, Oxygen Emerald, Sunset Amber, Violet Nebula, and Monochrome Slate, plus System / Light / Dark appearance modes.

## v1.0.2
- Added **Without Shizuku** and **With Shizuku** tabs.
- Added individual reset buttons on every setting and a **Master Reset All Changes** button.

## v1.0.1
- Published signed release APK (`v1 + v2 + v3`) directly to GitHub Releases without `.zip` wrapping.
