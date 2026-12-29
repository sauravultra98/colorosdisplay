## v2.2.3 (2026-12-29)
- **New Effect strength slider (0–100%)** for the wallpaper effects (Reeded, Lumina, Glass Grid, Frosted). It sets how strongly the effect shows over your picture: 0% is off, and the default is 35% instead of full strength.

## v2.2.2 (2026-12-29)
- **Auto-apply no longer gets stuck on the Lock screen page:** every step has a time limit. If Android refuses the screenshot used to read the switch colour, the app taps the switch once and moves on.
- **Home screen page:** it has no Effects button, so the app swipes up on the preview to open the Effects sheet, then turns *Wallpaper scrolling* on.

## v2.2.1 (2026-12-29)
- **Auto-apply turns on "Wallpaper scrolling":** ColorOS doesn't tell apps whether its switches are on, so the app now reads the switch colour from the screen (blue = on) and taps until it's right.
  - It visits both picker pages: *Enlarge wallpaper* off on the Lock screen page, *Wallpaper scrolling* on on the Home screen page. Then it taps Apply.
- **Much faster:** checks every 0.11 s (was 0.18 s) with shorter waits between steps.

## v2.2.0 (2026-12-29)
Auto-apply fixes, based on your screen recording:
- **"Choose where to apply this wallpaper"** is now answered right away with **Lock screen and Home screen**. Before, the automation waited and did nothing on this dialog.
- **Effects** is opened with a real finger tap, and tapped again (up to 3 times) if the sheet doesn't open.
- **No more sliding to the Home screen page.** That page has no Effects button, so the automation stays on the Lock screen page. If Scroll isn't visible, it drags the Effects sheet up to look for it.

## v2.1.9 (2026-12-29)
- **Auto-apply turns on Scroll:** the ColorOS picker opens on the Lock screen page, and that page's Effects sheet only has *Enlarge wallpaper*. If there is no Scroll switch there, the automation:
  1. closes the sheet,
  2. swipes to the Home screen page,
  3. opens Effects again and turns **Scroll on** (and Enlarge off).

  It then taps Apply.

## v2.1.8 (2026-12-29)
- **Fix: always opens the ColorOS wallpaper picker,** never Google Photos or an app list. The app now opens ColorOS's own wallpaper app directly. If a "choose an app" sheet still appears, the automation taps the ColorOS wallpaper entry. The handlers found are written to App logs (WALLPAPER_AUTO).

## v2.1.7 (2026-12-29)
- **Fix: ColorOS wallpaper picker opens again** instead of a "choose an app" sheet. ColorOS only accepts pictures from the gallery, so the app adds a short-lived copy, and deletes it about 10 seconds after the wallpaper is applied. Nothing is kept in your gallery.

## v2.1.6 (2026-12-29)
- **New wallpaper effects:** Original, Narrow Reeded, Wide Reeded, Lumina, Glass Grid and Frosted. Thumbnails are drawn from your own wallpaper. Effects work together with Blur and Dim and show in the live preview.
- **Auto-apply fixes:**
  - Recognises ColorOS's *Enlarge wallpaper* switch and turns it off.
  - Reads picker controls ColorOS hid from Accessibility.
  - Taps with a real touch when a button ignores the accessibility click.
  - Scrolls the Effects sheet to look for *Scroll*.
  - Taps Apply again if the first tap only closed the sheet.
  - Every picker screen, with each switch's on/off state, is written to App logs.

## v2.1.5 (2026-12-29)
- **Wallpaper blur no longer saves pictures:** the blurred picture is handed to the ColorOS picker as a private temporary copy and deleted after it's applied. Nothing goes to your gallery. Pictures earlier versions saved in *Pictures/ColorOS Tuner* are cleaned up automatically the next time you apply.

## v2.1.4 (2026-12-29)
- **One-tap wallpaper apply:** **Apply to home + lock (auto)** saves the blurred picture and opens the ColorOS picker. The Accessibility service then taps through the picker for you: it opens *Effects*, turns **Scroll on** and **Enlarge off**, taps *Apply* and picks **Home screen and lock screen**. Don't touch the screen for a couple of seconds. If the Accessibility service is off, the picker opens as before and you choose yourself. Each picker screen is recorded in App logs, so a ColorOS version that uses different words can be fixed.

## v2.1.3 (2026-12-29)
- **Wallpaper blur works with ColorOS "Scroll":** the full picture is now kept instead of being cropped to screen size, so wide wallpapers stay wide. The blurred copy can now scroll with your home pages when you turn on *Effects › Scroll* in the ColorOS picker. Tap *Use current* or *Pick photo* again once to reload the full picture.

## v2.1.2 (2026-12-29)
- **Wallpaper blur keeps your lock screen:** The app no longer sets the wallpaper itself, because that wiped ColorOS lock-screen clocks and widgets. **Save & set with ColorOS** saves the blurred picture to *Pictures/ColorOS Tuner* and opens ColorOS's own wallpaper picker to set it. You choose Home or Lock screen there.
- **Use current reads the applied wallpaper:** if Android blocks it, the app asks you to turn on *All files access* (a normal switch in Settings, no root or ADB). After that, Use current reads your applied wallpaper directly.

## v2.1.1 (2026-12-29)
- **New: Dock › Wallpaper blur** (no root, ADB or Shizuku):
  - **Use current** loads the wallpaper you have now. If Android won't share it, the app opens your gallery so you can pick the same photo. **Pick photo** uses any picture.
  - **Blur** (0–100) and **Dim** (0–70%) sliders, with a live phone-shaped preview.
  - **Apply to** Home, Lock or Both screens, then tap **Apply wallpaper**.
  - **Restore original** puts the sharp, undimmed picture back.
  - The original photo is kept, so you can change or remove the blur at any time.

## v2.1.0 (2026-12-29)
- **New Glass app icon:** a frosted white glass tile with a glossy rose glass bubble and display symbol, on the same soft mint, blue and pink background as the app.
- **Compact layout:** two sliders now share one row (for example Opacity | Blur, Height | Bottom offset), so cards are about half as tall. A hidden slider gives its space to its neighbour.
- **Smoother UI:** cards glide up and fade in when you switch tabs, and tapping a card row shows a soft ripple.
- **Rim width goes down to 0.1 dp** (was 0.5) for both the status bar and the dock, in steps of 0.1. Rims thinner than a pixel are drawn fainter, so 0.1 really looks finer.
- **Removed** the "Custom font preview" card. Its *Open ColorOS Display & Font Settings* button moved into the Font size card.
- **Less launcher lag after a force close:**
  - Busy screen-change events are now batched, so the app no longer reads the launcher's screen many times a second while it animates.
  - The dock re-check runs less often.
  - The Shizuku force-stop waits longer for the home animation to finish.
  - The home-screen snapshot is taken well after any animation.

## v2.0.9 (2026-12-27)
- **Fixed the frozen, blurred home screen after a force close:** The app was being stopped while ColorOS was still animating it back into its icon. That left the launcher stuck on a blurred half-animation for a couple of seconds. Now the swipe goes home normally, waits for the launcher animation to finish (about half a second), and then stops the app in the background.

## v2.0.8 (2026-12-27)
- **Instant force close with Shizuku:** When *Show Shizuku features* is on and Shizuku is running, the long swipe now goes home and force-stops the app straight away through Shizuku. Settings never opens and no cover appears. If Shizuku isn't available, the Settings method is used as before.
- **New: swipe up / down to close.** Gestures › *Swipe up / down in the edge zone to close*: choose Off, Swipe up, Swipe down, or Up or down. A vertical swipe inside the edge zone closes the app as soon as you lift your finger, with no hold.
- **Fixed:** Display › Colour & saturation could not actually change the screen. Shizuku was blocking its command, and that is now allowed.

## v2.0.7 (2026-12-27)
- **Dock shows only while your dock icons are on screen:** The dock background now checks that the launcher's dock icons are actually where the dock is drawn. If they move away (Shelf pulled down, edit mode, widget screens), the dock hides, and it comes back with the icons.
- The dock also hides when another app's panel or feed covers the home screen, even if the launcher still has focus underneath.

## v2.0.6 (2026-12-27)
- **No more launcher freeze after a long-swipe close:**
  - The cover is always removed promptly, even when a close takes too long. Before, it could stay up for 2.5 s and block touches, which made the launcher look frozen.
  - Settings is now checked every frame, so "Force stop" and "OK" are tapped as soon as they appear.
  - The app keeps a recent picture of your home screen, so the close starts instantly instead of first waiting for the go-home animation.
  - App logs now show how long each close took.
- **Dock no longer shows over apps:**
  - While the dock is visible, the app re-checks every 0.4 s whether you're still on the home screen. Apps that open without telling Android can no longer leave the dock on top of them.
  - The behind-icons (wallpaper) dock also hides when an app is in front, so it no longer shows through apps with see-through backgrounds.

## v2.0.5 (2026-12-27)
- **New: Display › Colour & saturation.** Changes the colours of the whole screen, system-wide:
  - **Palettes:** round swatches for Natural, Vivid, AMOLED Punch, Cinema, Pastel, Warm, Cool, Night, Vintage and Mono. Tap one to apply it instantly.
  - **Fine-tune sliders:** Saturation (0–200%), Contrast, Brightness, Warmth, Tint (green ↔ pink) and Hue shift. Each change applies when you let go of the slider.
  - **Reset colours** goes back to the phone's normal colours.
  - Needs Shizuku, so the card only shows when *Show Shizuku features* is on. Android clears the colours on reboot; opening the app puts them back.

## v2.0.4 (2026-12-27)
- **Round glass icons:** Every settings row now has its icon in a round, coloured glass bubble, with a glossy top, a white rim and a soft glow. Each card gets its own colour: rose, blue, violet, teal, amber or pink.
- **Modern rows:** The chevron arrow now sits in a small round glass button. Rows are taller with more room, and section labels are small spaced capitals.
- **Glass sliders:** Slider tracks are thicker and frosted, with a raised white glass knob.
- **Floating glass tab bar:** With the Glass design, the bottom bar is now a floating rounded glass pill.

## v2.0.3 (2026-12-27)
- **Faster force close:** The home-screen snapshot is taken sooner. The cover is removed the moment the launcher is back, instead of after a fixed wait. The "Killed …" pop-up is gone (it is still written in App logs).
- **Edge swipe areas no longer block touches:** Taps, long-presses and up/down scrolls that start inside the edge swipe zone are now passed to the app underneath. Only a sideways swipe is used for Back or Force close.
- **Dock background stays on the home screen only:** The dock hides the moment you tap an app on the home screen, so it no longer flashes over the app as it opens. It also no longer lingers when another app comes to the front.

## v2.0.2 (2026-12-27)
- **Long-swipe force close is now seamless:** The swipe takes you straight to your home screen. While the app is stopped in the background, the screen stays on an exact still image of your home screen, so no blank or black screen shows. It then hands back to the live home screen.
- Touches are held for that moment, so a stray tap can't land on the hidden settings page.
- **Note:** If you still see a cover with a "Closing…" label, turn the app's Accessibility service off and on again. This allows the new screenshot permission.

## v2.0.1 (2026-12-27)
- **Long-swipe force close: no more black screen.** While the app is being closed, your home-screen wallpaper now shows with a small "Closing app" pill, instead of a black screen. It then fades straight into the home screen.
- **Faster finish:** the cover fades out as soon as the app is stopped, and the wallpaper is loaded ahead of time, so there's no wait at the start.

## v2.0.0 (2026-12-27)
- **New Glass design, from Glass Keyboard:** The app now uses the same glass look as Glass Keyboard:
  - **Background:** a soft mint, blue and pink background with blurred colour glows.
  - **Cards:** clear frosted glass, with light caught along the inside edge, a bright white border that fades downward and a soft shadow underneath.
  - **Main buttons:** raised crimson "accent keys" with a glossy top. Other buttons and dropdowns are raised clear glass keys.
  - **Header and tab bar:** round glass buttons and a glass tab bar.
  - **Dark and Pitch Black:** Dark uses smoky dark glass on a deep background. Pitch Black uses grey glass on pure black.
- **Theme & Appearance › Glass / Material:** *Glass* is the new default. *Material* switches back to the plain clean look.
- Choosing a style no longer forces Pitch Black on.

## v1.9.9 (2026-12-25)
- **Status bar border rim:** Like the dock, the status bar background now has a *Border rim* switch with *Rim opacity* (0-100%) and *Rim width* (0.5-6 dp) sliders. The rim follows the bottom edge and the rounded bottom corners, with no lines along the screen edges. It appears in the live preview and the full-screen preview as you adjust it.
- The rim sliders (status bar and dock) now only appear when the rim is switched on.

## v1.9.8 (2026-12-25)
- **Removed "Quick actions"** from every tab. Accessibility, home settings and OTA are already in their own cards and in the header.
- **Cleaner, simpler wording:** Short card titles (Home screen dock, Status bar background, Font size, Network mode, Display info & reset, App logs, Updates). Plain slider labels like "Blur · 72 px" and "Bottom offset · +18 dp". Short switch names and short tips instead of long paragraphs.
- **Plain status lines:** e.g. "On · behind icons", "Off" or "Turn on the accessibility service to show it", instead of technical text.
- Removed the duplicate "Dock Layer Mode" picker. Use the *Dock behind icons* switch. Removed the extra description under the live preview titles.
- **Bottom bar spacing fixed:** The tab bar now sets its own spacing, so the space above the icons matches the space below the labels, plus room for the gesture bar. Material's automatic inset padding no longer stacks on top. The floating pill sits evenly above the gesture bar.

## v1.9.7 (2026-12-25)
- **Dock blur stays in the dock:** The overlay used Android's "blur behind" window mode as a fallback, which blurs the *entire* screen behind it, so the whole home screen looked blurred. It's gone. The dock (and status bar) now blur only their own shape, using Android's per-window background blur. That blur is now unlocked on newer Android versions too. If a phone doesn't support it, the dock shows its tint only and never blurs the whole screen.
- The dock still shows only on the home screen (*Show Only on Home Screen Launcher*).
- **Shizuku is fully opt-in:** With *Show Shizuku features* off (the default), every Shizuku tool, status line, button, install option and message is hidden, and the app never connects to Shizuku. Turn it on in About › Theme & Appearance › Advanced controls to bring back DPI, font weight, launcher extras, network mode and Shizuku install.
- The "Works Without Shizuku" card is renamed **Permissions**.

## v1.9.6 (2026-12-25)
- **New plump icon set:** Chunky two-tone icons (rounded outline + soft fill) across the whole app: tab bar, every settings row, the header (⋮ and OTA) and the action buttons (Apply, Reset, Preview, Pick, Open, Logs and more).
- **Dock behind icons now works end to end:** Turning on *Dock behind icons* now walks you through it. It grabs your wallpaper photo (or asks you to pick it), then opens *Set wallpaper*. The dock is drawn by the live wallpaper *underneath* your launcher icons, so the icons are never tinted. The dock card shows whether it is really active.
- The behind-icons dock no longer depends on home-screen detection, which could leave the background blank. *Preview Here* no longer flashes the tinting overlay while you're in behind-icons mode.
- **Live previews:** The status bar and dock previews stay pinned at the top of their tabs. The dock preview label shows whether it is *Behind icons* or *Overlay (tints icons)*. If Android won't share your wallpaper image, the preview uses your wallpaper's real colours. Removed the old empty grey "Live Dock Preview" box inside the dock card.
- **Theme:** Separate **Light**, **Dark** and **Pitch Black** buttons (plus System).
- Sliders no longer show a dot at the end of the track. Long status tables are no longer squeezed into row summaries.

## v1.9.5 (2026-12-25)
- **Clean, Iconify-style redesign:** Removed the two-tone header box. The header is now a plain title with simple round buttons. Cards are solid rounded containers with even padding. Each row has a small accent icon, a clear title, a one-line grey summary and a chevron.
- **New dropdowns:** Plain rounded fields with a proper chevron and no coloured badges. The menu shows a tick on the selected item and opens upwards when there is no room below, so it no longer covers the tab bar.
- **New sliders:** Thicker Material track and a solid round thumb, with no dotted tick marks.
- **Calmer buttons:** Neutral tonal buttons; only destructive actions are red.
- **Cleaner settings & themes:** Section headers in sentence case. The style is named "Clean" in Theme Studio. Light, Dark and Pitch Black are kept.
- **Dock rim controls:** New *Rim Opacity* (0-100%) and *Rim Width* (0.5-6 dp) sliders for the dock's glass border.
- **Untinted dock icons:** The switch is renamed to *Dock behind icons (icons keep their colours)*. With it on, the dock is drawn by the live wallpaper behind your launcher icons, so the icons are never tinted. The overlay mode always sits on top of the icons.
- Live status bar and dock previews are kept.

## v1.9.4 (2026-12-25)
- **ULTRA Player look:** The app now matches the ULTRA Player design: an accent title capsule and round frosted buttons in the header, frosted 24dp cards with 56dp glowing medallion icons, a grey live-status subtitle, tinted capsule badges and circular accent chevrons, plus a floating pill tab bar with a raised capsule behind the selected tab.
- Default accent is now **Crimson Rose** to match ULTRA Player (change it any time in Theme Studio). Your Light / Dark / Pitch Black choice is kept.
- The "Flat" style from v1.9.2 is replaced by **ULTRA** in Theme Studio.

## v1.9.3 (2026-12-25)
- **Flat cards, for real this time:** In the Flat style, feature rows no longer use the colourful frosted icon circles, coloured status pills or round chevron bubbles. Rows now have a neutral rounded icon tile in your accent colour, a bigger title, plain grey status text and a simple chevron that rotates when the row opens.

## v1.9.2 (2026-12-25)
- **New Flat design (default):** Removed all blur and glass effects from the app's own screens: no blurred backdrop or glow orbs, no blurred dropdowns or dialogs, no translucent nav bar. Plain white / dark surfaces with thin borders and no shadows.
- **Bottom-edge tab bar:** The navigation bar is now docked to the bottom edge and fully opaque.
- **Light, Dark & Pitch Black:** "Dark" is now a true dark grey and **Pitch Black** is pure black for AMOLED. Pick one in Theme Studio.
- Existing installs switch to the Flat style once; your Light/Dark choice and accent colour are kept. The old Fluid Glass, Colorful and Monochrome styles are still in Theme Studio (without blur).
- The dock, status bar and spatial wallpaper blur *features* are unchanged.

## v1.9.1 (2026-12-19)
- **Colorful Glass Icons & True Blurred Popups:**
  - Restored vibrant colorful circular icon badges (`#F43F5E`, `#3B82F6`, `#A855F7`, `#EC4899`, `#F59E0B`) with translucent frosted-glass gradient backgrounds, white specular borders, and matching tinted status pills & chevrons.
  - Upgraded dropdown popups to an anchored floating glass `Dialog` with real OS-level blur (`FLAG_BLUR_BEHIND` + `setBackgroundBlurRadius(56)` on Android 12+), rounded `24dp` corners, and glowing capsule active selection with circular check badge.
  - Floated the bottom navigation pill directly over the scrolling content container so scrolled cards show through the translucent frosted bar just like ULTRA Player.

## v1.9.0 (2026-12-19)
- **ULTRA Player Glass UI Overhaul:**
  - All expandable row cards now **start collapsed by default** (`›`) and use translucent glass circular icon badges, status pills, and chevrons that follow the active glass theme.
  - Increased ambient backdrop blur (`110f`), lowered glass card opacity for true frosted translucency, and matched floating bottom navigation bar blur & pill margins/padding (fixed squished nav bar insets).
  - Upgraded **Switches** (`trackDecorationTintList` + high-contrast thumb), **Sliders/Progress Bars** (sleek thicker capsule seekbars + glass track), and **Dropdown Popups** (ULTRA Player floating rounded glass popup with capsule active highlight).
  - Modernized all 5 bottom navigation icons (`Status Bar`, `Dock`, `Display`, `Gestures`, `About`).
- **Shizuku Visibility Fix:**
  - All Shizuku-dependent feature cards (including Network Mode & Shizuku Permissions) now stay completely hidden until **Show Shizuku features** is toggled ON in the **About** tab.

## v1.8.9 (2026-12-19)
- **ULTRA Player Glass UI Redesign:**
  - Redesigned feature row cards with vibrant circular icon badges, right-side status pills, and circular chevron expand/collapse buttons.
  - Restored **Open Theme Studio (UltraMx Edition)** directly inside the **About** tab for full access to floating bottom bar, progress bar, switch, dropdown, and preview theming.

## v1.8.8 (2026-12-14)
- **Removed Keyboard Feature:**
  - Removed `GlassKeyboardService`, `GlassKeyboardActivity`, and related keyboard files.

## v1.8.7 (2026-12-14)
- **ColorOS Glass Keyboard (`InputMethodService`):**
  - Added neomorphic/glassmorphic keyboard with Light Mode, Dark Mode, and Pitch Black AMOLED (`#000000`) themes + ruby-pink accent keys.
  - Added Gesture Typing (neon swipe trail), customizable spacebar (`G` or custom emoji), adjustable Key Corner Radius (`4dp–24dp` + presets), English & Hinglish suggestions, and a 2-column Rich Clipboard Manager (text & images with Pin/Delete/Clear).
  - Added **Glass Keyboard Studio** (`GlassKeyboardActivity`) in the **Gestures** tab with live interactive preview.

## v1.8.6 (2026-12-14)
- **Spatial Depth Wallpaper Controls:**
  - Added **Full Screen Preview** button in Spatial Depth Studio to test 3D parallax across the entire screen.
  - Added **Enable 3D Spatial Depth** toggle to pause/disable gyroscope parallax & depth rendering without removing the wallpaper.

## v1.8.5 (2026-12-14)
- **Spatial Depth Wallpaper Fixes:**
  - Fixed live wallpaper not refreshing when a new photo is picked (`lastModified` timestamp check reloads updated layers automatically).
  - Added **Wallpaper Scrolling (Launcher Page Swipe)** toggle in Spatial Depth Studio.

## v1.8.4 (2026-12-14)
- **3D Spatial Depth Parallax Live Wallpaper (Rootless):**
  - Added on-device Google ML Kit Subject Segmentation (`SpatialLayerProcessor`) to isolate foreground subject cutouts and clean blurred backgrounds in `filesDir/spatial_wallpaper/`.
  - Added 120Hz-capable `SpatialDepthWallpaperService` with `TYPE_GAME_ROTATION_VECTOR` gyroscope parallax, launcher page-swipe offset support, and an optional iOS-style Depth Effect clock layer between background and subject.
  - Added `SpatialWallpaperActivity` (accessible from the **Dock** tab) with `PickVisualMedia` photo picker, interactive live tilt preview, and sliders for Parallax Intensity, Depth Separation, Clock Overlay & Vertical Offset, and Background Blur.

## v1.8.3 (2026-12-14)
- **Iconify Row-Based Card Redesign:**
  - Transformed feature cards across all tabs into **Iconify-style row cards** with tinted left icon badges, clean titles, and tap-to-expand/collapse bodies (`TransitionManager`).

## v1.8.2 (2026-12-14)
- **Iconify-Style Whole-App Redesign:**
  - Added Iconify-style uppercase section headers (`STATUS BAR`, `HOME DOCK`, `DISPLAY & FONT`, `GESTURES`, `SYSTEM & ABOUT`) and unified `20dp` row-based card spacing across all tabs.
  - Enabled **Pitch Black Dark** (`#000000`) by default for both **Material** and **Glass** themes.

## v1.8.1 (2026-12-14)
- **Simplified 2-Theme System (Iconify-style):**
  - Replaced the complex Theme Studio with two clean theme types in the **About** tab: **Material** (Light / Pitch Black Dark) and **Glass** (Light / Pitch Black Dark), with `System`, `Light`, and `Pitch Black` mode toggles.

## v1.8.0 (2026-12-13)
- **Instant Hidden Force-Stop Mask & Zero-Latency Clicker:**
  - Added an instant `TYPE_ACCESSIBILITY_OVERLAY` dark translucent screen mask (`#EB000000` with centered `"Closing <App>..."` pill) before launching App Info, kept visible until `110ms` after returning Home so Settings/Force Stop screens are hidden.
  - Added a `1500ms` failsafe timeout (`removeViewImmediate()`) so the mask never gets stuck.
  - Set `android:notificationTimeout="0"` in `accessibility_service_config.xml` and added immediate `handler.post` + `10ms` retry loop (up to 5 attempts) for the confirmation dialog click.

## v1.7.9 (2026-12-13)
- **OTA Release:**
  - Published latest `EdgeKillController` updates as v1.7.9.

## v1.7.8 (2026-12-13)
- **Faster Force-Stop Gesture:**
  - Reduced the Force Stop confirmation click delay (`40ms`) and switched `GLOBAL_ACTION_HOME` to execute immediately after clicking OK, with `FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS` on the Settings intent.

## v1.7.7 (2026-12-13)
- **Unified Dock Background Options:**
  - Updated Dock background styles to match Status Bar options: **ColorOS 17 Glass**, **Dark Scrim**, **Gradient Fade**, **Accent Tint**, and **Frosted Light**.

## v1.7.6 (2026-12-13)
- **UPI Auto-Disable Reliability:**
  - Added `rootInActiveWindow` and `windows` list detection fallback in `StatusBarOverlayService` so `disableSelf()` triggers reliably even if `TYPE_WINDOW_STATE_CHANGED` reports a transient/launcher package.

## v1.7.5 (2026-12-13)
- **UPI / Banking Auto-Disable:**
  - Added **Auto-disable Accessibility on UPI apps** toggle & customizable app list in the **Gestures** tab. When a selected UPI/banking app opens, `StatusBarOverlayService` automatically calls `disableSelf()` so UPI apps are not blocked.
- **UI Cleanup:**
  - Moved Theme Studio access out of the top header bar so theming lives under the **About** tab.

## v1.7.4 (2026-12-09)
- **Gestures Polish:**
  - Automatically hide edge touch zones while the soft keyboard (`TYPE_INPUT_METHOD`) is open so keyboard edge keys remain responsive.
  - Suppressed Activity transition animations (`ActivityOptions.makeCustomAnimation(..., 0, 0)`) and sped up the Home return after clicking Force Stop confirmation.

## v1.7.3 (2026-12-09)
- **New Gestures Tab — Rootless Long-Swipe to Force Stop (AccessibilityService Only):**
  - Added invisible `TYPE_ACCESSIBILITY_OVERLAY` edge touch zones (`Color.TRANSPARENT` when idle) supporting Left Only, Right Only, or Both Edges with tuned Android system gesture exclusion.
  - Added half-screen inward drag trigger (`25%–75%` width) + configurable hold timer (`0.2s–3.0s` in `0.1s` steps) with a floating circular progress ring near your finger, crisp `LONG_PRESS` haptic feedback, and a red (`#E53935`) `✕` release-to-kill badge; short or early swipes still trigger smooth Back navigation.
  - Added preset profiles (**Quick Kill**, **Balanced**, **Safe Hold**), **Reset to Defaults**, vertical active screen area `RangeSlider` (`0%–95%`), edge touch width (`10–32dp`), and a `1.5s` **Live Zone Flash** overlay highlight when tuning vertical area or edge width.
  - Added searchable **Excluded Apps (Whitelist)** screen with app icons, labels, package names, toggle switches, and automatic exclusion for System UI, Settings, ColorOS Display Tuner, and the active launcher (`Intent.CATEGORY_HOME`).
  - Added automatic Accessibility Force Stop -> OK confirmation clicker (`3000ms` safety timeout), return Home, and `"Killed <App>"` / `"<App> is whitelisted"` feedback toasts.

## v1.7.2 (2026-12-08)
- **Live Status Bar & Home Dock Previews Fixed & Pinned:**
  - Pinned the active **Live Preview** card above the scrolling controls (`Hide` / `Show` + `Expand` full-screen preview) so changes stay visible while adjusting every slider.
  - Added real wallpaper loading (`DockWallpaperService` picked photo -> system wallpaper -> ColorOS multi-orb artwork) and **per-region StackBlurred frosted glass clipping** inside the Dock pill and Status Bar scrim so blur, height, bottom offset, margins, corner radius, divider, border, and icon layering update accurately.
- **UltraMx-Inspired Theme Studio & Coherent Color System:**
  - Replaced inconsistent static card/background XML tints with dynamic `ThemeEngine` palette resolution across cards, inner boxes, buttons, switches, sliders, chips, Dual-Tone Glass Header, and Bottom Navigation Bar.
  - Added **UltraMx Theme Studio**: Design styles (*ColorOS 17 Fluid*, *Material 3*, *Colorful*, *Monochrome*), Brightness (*Follow System*, *Light*, *Dark*, *AMOLED Black* + Pitch Black Dark), 8 curated accent presets + **Multi-Color Custom HSV Picker**, Header Blur/Liquid sliders, Card Shape (*Squircle / Round / Square*), Card Surface (*Glass / Solid / Neumorph*), Card Borders, Bottom Bar Style/Surface/Blur sliders, Progress Bar thickness, and App Font Style (*System / Modern Sans / Editorial Serif / Tech Mono*).
- **Upgraded Themed Dropdown Buttons:**
  - Replaced unstyled stock `Spinner` controls across Quick Actions, Option Selectors, and Section Navigation with theme-aware UltraMx capsule dropdown buttons (`ListPopupWindow` + active badge + chevron + checkmark highlight) and automatic chip-to-dropdown sync.

## v1.7.0 (2026-12-08)
- Made the selected accent colour consistent across Material controls, switches, chips, sliders, and tonal surfaces in both Light and Dark modes.
- Reduced the live Dock preview to the same compact 94dp preview height as the Status Bar preview while scaling dock height and offset proportionally.
- Published as version code 31 so devices on v1.6.9 can detect this OTA update.

## v1.6.5 (2026-12-08)
- Restored the original persistent Status bar, Dock, Display and About bottom tabs as a selectable navigation mode.
- Kept Dropdown-based and Page-based (previous/next arrows) navigation as independent alternatives.
- Made bottom tabs the default for existing installs that were using the old page-mode default, while preserving an explicitly selected dropdown mode.

## v1.6.4 (2026-12-08)
- Added a saved navigation preference: Dropdown-based feature selection or Page-based navigation with previous/next arrows.
- Replaced the crowded bottom navigation row with a compact, theme-aware feature selector above the content.
- Kept Status bar, Dock, Display and About sections available in both navigation modes.

## v1.6.3 (2026-12-08)
- Added a selectable Thick progress-bar style alongside Standard in App appearance.
- The OTA download progress indicator now uses the selected style; Thick uses a 16dp track.

## v1.6.2 (2026-12-08)
- Fixed appearance mode to follow Android's system light/dark setting by default, with optional forced Light or Dark modes.
- Added a Dark-mode AMOLED pitch-black toggle that applies consistently to app surfaces and the Fluid Glass backdrop.
- Corrected light/dark surface, text, outline, status-bar and navigation-bar colour tokens.
- Added separate light and dark accent palettes to preserve readable contrast.

## v1.6.1 (2026-12-08)
- Added independent Light and Dark appearance modes for all three app themes.
- Replaced accent-name chips with selectable circular colour swatches.
- Added global Material, Thick and Slim slider styles.
- Redesigned the bottom navigation as a rounded floating bar with selected-state indicator and refreshed plump icons.

## v1.6.0 (2026-12-08)
- Fixed dock preview icon layering so the foreground toggle visibly changes which layer is on top.
- Added app-only UI density and font-size controls in About; system DPI and font scale are untouched.
- Replaced the old theme list with exactly three themes: Fluid Glass (ColorOS 17), Material (pitch black), and Monochrome.
- Added independent accent colour selection.
- Moved app appearance and app tools into About; update controls remain in About.
- Standardized buttons to a compact, consistent height and shape.
- Reworked OTA download progress with a compact, themed Material progress indicator.

# Changelog

<<<<<<< HEAD
## v1.5.9
- **Iconify-inspired bottom navigation:** Replaced the top tab strip with persistent bottom navigation for Status bar, Dock, Display and About.
- **Independent feature pages:** Moved the existing settings cards into their matching pages so unrelated settings no longer remain visible across tabs.
- **Live previews:** Rebuilt status-bar, dock and display previews; dock style, opacity, blur, size, position, radius and border now refresh from saved settings, while status-bar and typography controls update their own previews.
- **Preview interaction fixes:** The Dock preview action now returns to the inline preview instead of launching a temporary accessibility overlay.
- **OTA:** Version 1.5.9 (version code 20) supersedes 1.5.8 and supports in-place updates from 1.5.7.
=======
## v1.5.8
- **Dock Glass Theme Presets:** Added Liquid Glass, Material, and Monochrome styles with updated style rendering.
- **Live Dock Preview:** Added an in-page preview above the dock appearance controls so style changes can be checked without returning to the launcher.
- **Liquid Glass Blur Strength:** Clarified and exposed the blur-strength control in the dock preview/settings flow.
- **Release and OTA version alignment:** Bumped Android version code/name so devices on v1.5.7 can receive this update through the in-app OTA updater.
>>>>>>> main

## v1.5.1
- **Blur Dock Behind Your Real ColorOS Icons (No Duplicate Icons):**
  - Removed the duplicate custom dock app icons & mini widget overlay so only **your real ColorOS Launcher icons and widgets** sit cleanly on top of the blurred dock.
  - Added **`DockWallpaperService` (Live Wallpaper Mode — Default)** + **Pick Photo** & **Set Wallpaper** buttons: renders real frosted ColorOS 17 Glass blur directly on the wallpaper layer **behind your real launcher dock icons** with zero root, zero storage permission, and physical impossibility of appearing inside apps, Recents, or transitions.
- **Strict Home-Screen-Only Guard for Accessibility Overlay Mode:**
  - Removed stale background window / last-package fallbacks so Overlay mode renders **only** when a full-screen Launcher window is actively focused, and stays hidden across App Drawer, Recents (*Close all* / *Clear all*), folders, and other apps.

## v1.5.0
- **Fix Dock Staying Visible Inside Apps & App Drawer:**
  - Switched foreground detection to live focused `AccessibilityWindowInfo` (`windows` + `rootInActiveWindow`) so delayed `com.android.launcher` `ListView` events can no longer cause the Dock to appear inside apps.
  - Added fast native `findAccessibilityNodeInfosByText` (*All* + *Categories*) scan + sticky drawer state so the Dock stays reliably hidden across the entire App Drawer even during rapid scrolling.
- **Crisp Untinted Dock Icons & Mini-Widget ON TOP of Blur Dock:**
  - Added **Crisp Untinted Dock App Icons ON TOP of Blur** + **Pick Dock Apps (Up to 6)** + **Top Dock Icon Size** (`30–64 dp`) + **Crisp Clock & Battery Pill ON TOP of Blur**.
  - Renders your selected app icons & mini clock/battery widget cleanly *above* the blurred frosted glass layer so heavy blur only blurs the wallpaper underneath and never tints or blurs your icons.
- **Status Bar Overlay — ColorOS 17 Glass & Bottom Rounded Corners:**
  - Added **ColorOS 17 Glass** tint style and **Bottom Corner Radius** slider (`0–48 dp`) for curved frosted glass edges at the bottom of the status bar strip.

## v1.4.2
- **ColorOS 17 Folder-Style Blur & Tint Preset:** Added **ColorOS 17 Glass** preset (smoky neutral frosted glass like ColorOS folders) and integrated Android/ColorOS rounded **`BackgroundBlurDrawable`** hardware blur (`0–150 px`, default `72 px`) with automatic `FLAG_BLUR_BEHIND` fallback.
- **Hide in App Drawer / All Apps Only Home Visibility:** Enabled Launcher hierarchy inspection (`canRetrieveWindowContent="true"`) strictly for the active Launcher so the Dock automatically hides when opening the **App Drawer** (*All / Categories* tabs, A–Z index, scrollable app grid) or Recents/Search and stays visible only on the **Home Screen**. *(Re-toggle Accessibility Service once after updating so App Drawer detection activates.)*
- **Expanded Slider Units (up to 250 + Negative Values):**
  - Dock Bottom Offset: `-250` to `+250 dp`
  - Dock Side Margin: `-40` to `+250 dp`
  - Dock Pill Height: `20` to `250 dp`
  - Dock Blur: `0` to `150 px`, Corner Radius: `0` to `100 dp`
  - Status Bar Height Offset: `-24` to `+250 dp`, Blur: `0` to `150 px`

## v1.4.1
- **Fix Home Screen Blur Dock Blinking / Auto-Hiding:**
  - Ignored self-overlay `TYPE_ACCESSIBILITY_OVERLAY` window-state events so the Dock no longer overwrites foreground launcher detection and disappears after blinking.
  - Ignored transient `android` / Toast / PopupWindow events and background non-focused `TYPE_SYSTEM` layers (like ColorOS gesture/sidebar layers) so the Dock stays visible on the ColorOS Home Screen.
  - Expanded **Bottom Offset** slider range to `0–160 dp` so you can position the Blur Dock cleanly above a bottom Google Search widget or behind the dock icons.
- **Built-In App Logs & Diagnostics Saver:** Added `AppLogger` + **View Logs**, **Save `.txt`**, **Share Logs**, **Copy**, and **Clear** controls capturing Accessibility overlay transitions, `WindowManager` cross-window blur status, active launcher package, and window bounds for easy troubleshooting.

## v1.4.0
- **ColorOS 17 Launcher • Home Screen Blur Dock (No Root / No Shizuku):**
  - Renders a customizable Liquid Glass / Frosted capsule dock background behind your Home Screen dock area using the existing Accessibility Service (`TYPE_ACCESSIBILITY_OVERLAY`) with pass-through touches.
  - **Smart Home Detection:** Automatically shows only on your active Home Launcher (`com.android.launcher` / ColorOS / OxygenOS / custom default launcher) and hides inside other apps, Lock Screen, Keyboard, Notification Shade/Control Center, Launcher Settings, and Landscape.
  - **Full Glass Customization:** Choose styles (*Liquid Glass*, *Frosted Dark*, *Frosted Light*, *Accent Glass*), tune **Opacity** (`0%–84%`), **Glass Blur Behind** (`0–36 px`, Android 12+), **Dock Height** (`56–112 dp`), **Bottom Offset** (`0–48 dp`), **Side Margin** (`0–40 dp`), **Corner Radius** (`8–40 dp`), and **Luminous Glass Border Rim**, plus a **Preview Here (6s)** button, **Reset Dock**, and a new **Blur Dock** Quick Settings tile.
  - **Quick Launcher Shortcuts:** Direct 1-tap buttons to open **Home Settings** and **Default Home App**.
- **ColorOS 17 Launcher Extras (With Shizuku):**
  - **Launcher Animation Speed Tuner:** Fine-tune `window_animation_scale`, `transition_animation_scale`, and `animator_duration_scale` (including `0.65x`, `0.75x`, `0.85x`, `1.25x`, or `Off`) with **Reset (1.00x)**.
  - **1-Tap Restart Launcher:** Force-stop and refresh your active ColorOS Launcher after DPI/Font changes without rebooting, plus **Inspect Launcher Keys** diagnostics.
- **Master Reset:** Updated **Master Reset All Changes** to also revert **Home Blur Dock** and **Launcher Animation Speed**.

## v1.3.0
- **Force Network Mode (3G / 4G / 5G for Jio & Dual-SIM):**
  - **With Shizuku Tab:** 1-tap switching between **5G Only (NR)**, **5G + 4G**, **4G Only (LTE)**, **3G Only**, and **Auto (Default)** per SIM slot (`SIM 1` / `SIM 2` with live carrier readout) using `cmd phone set-allowed-network-types-for-users`, plus automatic original-bitmask backup for **Reset Auto** (and **Master Reset All Changes**), and a 1-tap **Open Hidden RadioInfo (4636)** launcher.
  - **Without Shizuku Tab:** Quick **Phone Info (4636)** and **SIM Settings** shortcuts, plus a clear Jio warning that Jio has no 3G towers (only 4G LTE + 5G NR).

## v1.2.0
- **Status Bar Background Overlay (No Root / No Shizuku):** Added an Accessibility Service (`TYPE_ACCESSIBILITY_OVERLAY`) option under the **Without Shizuku** tab that adds a customizable translucent/blurred background strip across the status bar in all apps and the launcher while passing touches through for notification pull-down.
- **Status Bar Customization Controls:** Choose tint styles (*Dark Scrim*, *Gradient Fade*, *Accent Tint*, *Frosted Light*), adjust opacity (`0%–90%`), Android 12+ glass blur (`0–40 px`), height offset (`-12dp` to `+16dp`), subtle bottom hairline divider, auto-hide in fullscreen/landscape, and **Reset Status Bar Background** (also included in **Master Reset All Changes**).
- **Quick Settings Tile:** Added a **Status Bar BG** Quick Settings tile to toggle the status bar overlay directly from ColorOS Control Center.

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
