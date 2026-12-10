# Plan: Add Toggle for Existing Gesture Feature

## Context
The "Extended Swipe Gestures" feature already exists in a gesture tab of the ColorOS Display & Font Tuner repository (sauravultra98/colorosdisplay). The user wants me to add a toggle switch to enable/disable this existing feature.

The repo is at `/data/data/com.termux/files/home/projects/colorosdisplay/` and is a Kotlin Android app for ColorOS 17 customization.

## Current State
- Feature already implemented in a "Gesture" tab/section
- Needs a toggle to enable/disable the feature
- Uses SharedPreferences pattern (like `StatusBarOverlayPrefs.kt`, `LauncherDockPrefs.kt`)
- Uses `DisplayTunerHelper.kt` pattern for system settings
- Uses Accessibility Services and SecureSettings for system modifications

## Required Change
Add a toggle switch to enable/disable the existing "Extended Swipe Gestures" feature.

## Implementation Plan

### Phase 1: Understand Existing Gesture Feature
- The gesture feature already exists in a dedicated "Gesture" tab
- Feature involves swipe gestures for system navigation (back, home, app switcher likely)
- Existing preference patterns use SharedPreferences with KEY_ENABLED boolean pattern
- State management follows `StatusBarOverlayPrefs.kt` / `LauncherDockPrefs.kt` pattern

### Phase 2: Design Toggle Implementation

**Key design decisions (based on existing repo patterns):**

1. **Where to add the toggle**:
   - Add to the existing Gesture tab/section (most logical place)
   - Follow the `KEY_ENABLED` boolean pattern from `StatusBarOverlayPrefs.kt`

2. **Toggle implementation pattern**:
   - Use `androidx.preference.SwitchPreferenceCompat` 
   - OR add a simple boolean pref in the existing preference XML
   - Follow the `KEY_ENABLED` pattern: `private const val KEY_ENABLED = "gestures_enabled"`

3. **State management**:
   - Store the enable/disable state in `SharedPreferences`
   - Use `StatusBarOverlayService.refreshIfRunning()` pattern when toggling (if gestures need to restart)
   - When toggled ON: enable gesture detection logic
   - When toggled OFF: disable gesture detection and clean up

4. **Integration with existing feature**:
   - The gesture feature likely uses Accessibility Services or system setting modifications
   - The toggle should simply enable/disable the existing gesture detection logic
   - No need to reimplement the gestures themselves

### Phase 3: Implementation

**Files to modify:**

1. **Add preference constant** in a suitable prefs file (or create gestures prefs):
   ```kotlin
   // In StatusBarOverlayPrefs.kt or new file:
   private const val KEY_GESTURES_ENABLED = "gestures_enabled"
   ```

2. **Load/save gesture state** (following `StatusBarOverlayPrefs.kt` pattern):
   ```kotlin
   fun loadGestures(context: Context): Boolean {
       val sp = context.getSharedPreferences("status_bar_overlay_prefs", Context.MODE_PRIVATE)
       return sp.getBoolean(KEY_GESTURES_ENABLED, false)
   }

   fun saveGestures(context: Context, enabled: Boolean) {
       context.getSharedPreferences("status_bar_overlay_prefs", Context.MODE_PRIVATE)
           .edit().putBoolean(KEY_GESTURES_ENABLED, enabled).apply()
   }
   ```

3. **Modify gesture detection logic** to check the enabled state before processing swipes

4. **Add UI toggle** in the Gesture preferences screen (following existing XML preference patterns)

**Implementation pattern (based on existing code):**
- Use `SharedPreferences` with `KEY_ENABLED` boolean (like `STATUS_BAR_OVERLAY_ENABLED`)
- Call `StatusBarOverlayService.refreshIfRunning()` or similar when state changes
- Follow the `LauncherDockPrefs.kt` `load()`/`save()` pattern

### Phase 4: Verification
- Build the project: `./gradlew assembleDebug`
- Run the app and navigate to the Gesture tab
- Verify the "Extended Swipe Gestures" toggle is present
- Toggle ON/OFF and verify the feature enables/disables accordingly
- Test all existing gestures still work when toggle is OFF
- Verify SharedPreferences state is correctly saved/loaded