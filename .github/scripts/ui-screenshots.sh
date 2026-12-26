#!/usr/bin/env bash
# Installs the debug APK, walks every tab in light and dark mode, and saves PNGs to screens/.
set -u
PKG=com.sauravultra.displaytuner
OUT=screens
mkdir -p "$OUT"
APK=$(ls app/build/outputs/apk/debug/*.apk | head -1)
adb install -r -g "$APK"

shot() { timeout 30 adb exec-out screencap -p > "$OUT/$1.png"; echo "saved $1 ($(stat -c %s "$OUT/$1.png") bytes)"; }

# Tap the centre of the first UI node whose text or content-desc equals $1.
tap_text() {
  timeout 30 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  python3 - "$1" <<'PY'
import re, sys, subprocess, html
want = sys.argv[1]
xml = open('/tmp/ui.xml', encoding='utf-8', errors='ignore').read()
for m in re.finditer(r'<node [^>]*>', xml):
    n = m.group(0)
    t = re.search(r' text="([^"]*)"', n); d = re.search(r'content-desc="([^"]*)"', n)
    if (t and html.unescape(t.group(1)) == want) or (d and html.unescape(d.group(1)) == want):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if not b: continue
        x1, y1, x2, y2 = map(int, b.groups())
        subprocess.run(['adb', 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2)])
        print('tapped', want); sys.exit(0)
print('not found', want)
PY
}

dismiss_dialogs() {
  for label in "Later" "Not now" "Close" "OK" "Got it" "Skip" "Cancel"; do
    timeout 30 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    if adb shell cat /sdcard/ui.xml | grep -q "text=\"$label\""; then tap_text "$label"; sleep 1; fi
  done
}

mem() {
  echo "MEM[$1] host: $(free -m | awk '/Mem:/{print "used="$3"MB free="$4"MB"}')"
  timeout 20 adb shell dumpsys meminfo $PKG 2>/dev/null | grep -E 'TOTAL PSS|Graphics:|GL mtrack|EGL mtrack|Native Heap:' | sed "s/^/MEM[$1] /" || true
}

expand_and_scroll() {
  local tab=$1 title=$2 n=$3
  tap_text "$tab"; sleep 2
  tap_text "$title"; sleep 1.5
  mem "$mode-$tab"
  for i in $(seq 1 "$n"); do
    shot "${mode}_${tab}_open_$i"
    adb shell input swipe 540 1800 540 900 500; sleep 1.2
  done
}

run_pass() {
  mode=$1
  adb shell cmd uimode night "$mode"
  adb shell am force-stop $PKG
  adb shell am start -W -n $PKG/.MainActivity
  sleep 6
  dismiss_dialogs
  shot "${mode}_00_launch"
  for tab in Status Dock Display Gestures About; do
    tap_text "$tab"; sleep 2
    shot "${mode}_${tab}_0"
  done
  expand_and_scroll Status "Status bar background" 6
  expand_and_scroll Dock "Home screen dock" 8
  expand_and_scroll Display "Font size" 2
  expand_and_scroll About "Theme & Appearance" 4
  tap_text "Dock"; sleep 2
  timeout 30 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > "$OUT/${mode}_dock_hierarchy.xml"
}

run_pass no
run_pass yes
timeout 30 adb logcat -d -t 400 '*:E' > "$OUT/logcat_errors.txt" || true
ls -la "$OUT"
