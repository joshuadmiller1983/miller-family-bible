#!/bin/bash
# Boot simulators and the Mac app, then capture App Store screenshots.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${1:-$ROOT/apple-screenshots}"
IOS_APP="${2:-}"
MAC_APP="${3:-}"
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"

log() { echo "$1" | tee -a "$REPORT"; }

pick_device() {
  local pattern="$1"
  xcrun simctl list devices available | awk -v pat="$pattern" '
    $0 ~ pat {
      if (match($0, /\(([A-F0-9-]{36})\)/)) {
        print substr($0, RSTART + 1, RLENGTH - 2)
        exit
      }
    }
  '
}

wait_for_boot() {
  local udid="$1"
  xcrun simctl boot "$udid" >/dev/null 2>&1 || true
  xcrun simctl bootstatus "$udid" -b
}

launch_and_shot() {
  local udid="$1"
  local bundle="$2"
  local scene="$3"
  local dest="$4"
  xcrun simctl terminate "$udid" "$bundle" >/dev/null 2>&1 || true
  xcrun simctl launch "$udid" "$bundle" -MFBScreenshot "$scene" >/dev/null
  # First launch unpacks the bundled study data.
  sleep 20
  xcrun simctl io "$udid" screenshot "$dest"
}

capture_device() {
  local label="$1"
  local pattern="$2"
  local app="$3"
  local udid
  udid="$(pick_device "$pattern" || true)"
  if [ -z "$udid" ]; then
    log "SKIP $label: no simulator matched /$pattern/"
    return 0
  fi
  log "DEVICE $label $udid"
  wait_for_boot "$udid"
  xcrun simctl install "$udid" "$app"
  local bundle
  bundle="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app/Info.plist")"
  local scene
  for scene in home read verse listen more; do
    local dest="$OUT/${label}-${scene}.png"
    launch_and_shot "$udid" "$bundle" "$scene" "$dest"
    local size
    size="$(sips -g pixelWidth -g pixelHeight "$dest" | awk '/pixel/ {print $2}' | paste -sd 'x' -)"
    log "SHOT $dest $size"
  done
  xcrun simctl shutdown "$udid" >/dev/null 2>&1 || true
}

if [ -z "$IOS_APP" ] || [ ! -d "$IOS_APP" ]; then
  echo "::error::iOS Simulator app was not found."
  exit 1
fi

log "Available simulators:"
xcrun simctl list devices available | tee -a "$REPORT"

# Required today: iPhone Dynamic Island medium, iPad 13-inch.
# Also capture the sizes named in docs/APPLE-RELEASE.md.
capture_device "iphone-medium" "iPhone 16 Pro \\(|iPhone 16 \\(|iPhone 15 Pro \\(|iPhone 15 \\(" "$IOS_APP"
capture_device "iphone-69" "iPhone 16 Pro Max|iPhone 15 Pro Max|iPhone 16 Plus" "$IOS_APP"
capture_device "iphone-65" "iPhone 14 Plus|iPhone 13 Pro Max|iPhone 11 Pro Max|iPhone XS Max" "$IOS_APP"
capture_device "ipad-13" "iPad Pro 13-inch|iPad Pro \\(12.9-inch\\)|iPad Air 13-inch" "$IOS_APP"

if [ -n "$MAC_APP" ] && [ -d "$MAC_APP" ]; then
  log "MAC $MAC_APP"
  for scene in home read verse listen more; do
    pkill -f "MillerFamilyBible.app/Contents/MacOS/MillerFamilyBible" >/dev/null 2>&1 || true
    "$MAC_APP/Contents/MacOS/MillerFamilyBible" -MFBScreenshot "$scene" >/tmp/mfb-mac-$scene.log 2>&1 &
    sleep 20
    dest="$OUT/mac-${scene}.png"
    if screencapture -x "$dest"; then
      sips -Z 1280 "$dest" >/dev/null
      sips -p 800 1280 --padColor 3A2720 "$dest" >/dev/null
      size="$(sips -g pixelWidth -g pixelHeight "$dest" | awk '/pixel/ {print $2}' | paste -sd 'x' -)"
      log "SHOT $dest $size"
    else
      log "SKIP mac-$scene: screencapture failed"
    fi
    pkill -f "MillerFamilyBible.app/Contents/MacOS/MillerFamilyBible" >/dev/null 2>&1 || true
  done
else
  log "SKIP mac: Mac app was not found"
fi

shots="$(find "$OUT" -name '*.png' | wc -l | tr -d ' ')"
log "Captured $shots screenshot files."
if [ "$shots" -lt 5 ]; then
  echo "::error::Screenshot capture produced too few images. See $REPORT."
  exit 1
fi
