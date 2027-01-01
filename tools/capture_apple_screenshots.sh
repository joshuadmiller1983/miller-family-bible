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
  xcrun simctl list devices available | grep -E "$pattern" | grep -v unavailable | head -n 1 | sed -E 's/.*\(([A-F0-9-]{36})\).*/\1/'
}

wait_for_boot() {
  local udid="$1"
  xcrun simctl boot "$udid" >/dev/null 2>&1 || true
  xcrun simctl bootstatus "$udid" -b
}

flatten_png() {
  local src="$1"
  # App Store screenshots cannot include an alpha channel.
  sips -s format jpeg -s formatOptions 90 "$src" --out "${src%.png}.jpg" >/dev/null
  sips -s format png "${src%.png}.jpg" --out "$src" >/dev/null
  rm -f "${src%.png}.jpg"
}

looks_unfinished() {
  local src="$1"
  python3 - "$src" << 'PY'
import sys
from pathlib import Path
path = Path(sys.argv[1])
data = path.read_bytes()
# A nearly empty simulator frame compresses very small; a real screen does not.
# Also treat the iPad loading frame as unfinished by checking file size.
raise SystemExit(0 if path.stat().st_size < 140_000 else 1)
PY
}

launch_and_shot() {
  local udid="$1"
  local bundle="$2"
  local scene="$3"
  local dest="$4"
  local wait_s="$5"
  xcrun simctl terminate "$udid" "$bundle" >/dev/null 2>&1 || true
  xcrun simctl launch "$udid" "$bundle" -MFBScreenshot "$scene" >/dev/null
  sleep "$wait_s"
  xcrun simctl io "$udid" screenshot "$dest"
  if looks_unfinished "$dest"; then
    log "RETRY $dest after unfinished frame"
    sleep 25
    xcrun simctl io "$udid" screenshot "$dest"
  fi
  flatten_png "$dest"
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
  local first=1
  for scene in home read verse listen more; do
    local dest="$OUT/${label}-${scene}.png"
    local wait_s=30
    if [ "$first" -eq 1 ]; then
      wait_s=55
      first=0
    fi
    launch_and_shot "$udid" "$bundle" "$scene" "$dest" "$wait_s"
    local size
    size="$(sips -g pixelWidth -g pixelHeight "$dest" | awk '/pixel/ {print $2}' | paste -sd 'x' -)"
    log "SHOT $dest $size bytes=$(wc -c < "$dest" | tr -d ' ')"
  done
  xcrun simctl shutdown "$udid" >/dev/null 2>&1 || true
}

crop_mac_window() {
  local src="$1"
  local box
  box="$(MFB_CROP_PATH="$src" swift -e 'import AppKit
let path = ProcessInfo.processInfo.environment["MFB_CROP_PATH"] ?? ""
guard let image = NSImage(contentsOfFile: path),
      let tiff = image.tiffRepresentation,
      let rep = NSBitmapImageRep(data: tiff) else { exit(1) }
let width = rep.pixelsWide
let height = rep.pixelsHigh
let top = Int(Double(height) * 0.08)
let bottom = Int(Double(height) * 0.84)
var minX = width, minY = height, maxX = 0, maxY = 0
for screenY in top..<bottom {
  let bitmapY = height - 1 - screenY
  for x in 0..<width {
    guard let color = rep.colorAt(x: x, y: bitmapY) else { continue }
    if color.brightnessComponent > 0.45 {
      if x < minX { minX = x }
      if screenY < minY { minY = screenY }
      if x > maxX { maxX = x }
      if screenY > maxY { maxY = screenY }
    }
  }
}
if maxX > minX && maxY > minY {
  print("\(minX) \(minY) \(maxX - minX + 1) \(maxY - minY + 1)")
}' 2>/dev/null || true)"
  if [ -n "$box" ]; then
    # sips cropOffset is y x from the top-left? Use sips -c height width after offset.
    local x y w h
    read -r x y w h <<< "$box"
    sips -c "$h" "$w" --cropOffset "$y" "$x" "$src" >/dev/null || true
    log "CROPPED $src $box"
  fi
}

capture_mac() {
  local app="$1"
  xattr -cr "$app" >/dev/null 2>&1 || true
  chmod +x "$app/Contents/MacOS/MillerFamilyBible" || true
  # Artifact download drops the executable bit, and an unsigned CI build will not launch until it is ad-hoc signed.
  codesign --force --deep --sign - "$app" >/dev/null || log "Ad-hoc signing of the Mac app failed."
  local scene
  for scene in home read verse listen more; do
    pkill -f "MillerFamilyBible.app/Contents/MacOS/MillerFamilyBible" >/dev/null 2>&1 || true
    sleep 1
    local logf="$OUT/mac-${scene}.log"
    open -n "$app" --args -MFBScreenshot "$scene" >"$logf" 2>&1 || true
    sleep 8
    if ! pgrep -f "MillerFamilyBible.app/Contents/MacOS/MillerFamilyBible" >/dev/null; then
      log "Mac open did not stay running for $scene; launching the binary."
      "$app/Contents/MacOS/MillerFamilyBible" -MFBScreenshot "$scene" >>"$logf" 2>&1 &
    fi
    sleep 40
    dest="$OUT/mac-${scene}.png"
    local wid
    wid="$(swift -e 'import CoreGraphics
let info = CGWindowListCopyWindowInfo([.optionOnScreenOnly, .excludeDesktopElements], kCGNullWindowID) as? [[String: Any]] ?? []
for window in info {
  let owner = window[kCGWindowOwnerName as String] as? String ?? ""
  let layer = window[kCGWindowLayer as String] as? Int ?? -1
  if owner == "MillerFamilyBible" && layer == 0, let number = window[kCGWindowNumber as String] {
    print(number)
    break
  }
}' 2>/dev/null || true)"
    if [ -n "$wid" ]; then
      screencapture -l "$wid" -x "$dest" || screencapture -x "$dest"
    else
      log "Mac window id missing for $scene; capturing the screen and cropping to the app window."
      screencapture -x "$dest"
      crop_mac_window "$dest"
    fi
    sips -Z 1280 "$dest" >/dev/null
    sips -p 800 1280 --padColor 3A2720 "$dest" >/dev/null
    flatten_png "$dest"
    size="$(sips -g pixelWidth -g pixelHeight "$dest" | awk '/pixel/ {print $2}' | paste -sd 'x' -)"
    log "SHOT $dest $size bytes=$(wc -c < "$dest" | tr -d ' ')"
    pkill -f "MillerFamilyBible.app/Contents/MacOS/MillerFamilyBible" >/dev/null 2>&1 || true
  done
}

if [ -z "$IOS_APP" ] || [ ! -d "$IOS_APP" ]; then
  echo "::error::iOS Simulator app was not found."
  exit 1
fi

log "Available simulators:"
xcrun simctl list devices available | tee -a "$REPORT"

# Required now: iPhone Dynamic Island medium, iPad 13-inch, and Mac.
# Also capture the 6.9-inch size named in docs/APPLE-RELEASE.md.
capture_device "iphone-medium" "iPhone 16 Pro \\(" "$IOS_APP"
capture_device "iphone-69" "iPhone 16 Pro Max" "$IOS_APP"
capture_device "ipad-13" "iPad Pro 13-inch" "$IOS_APP"

if [ -n "$MAC_APP" ] && [ -d "$MAC_APP" ]; then
  log "MAC $MAC_APP"
  capture_mac "$MAC_APP"
else
  log "SKIP mac: Mac app was not found"
fi

shots="$(find "$OUT" -name '*.png' | wc -l | tr -d ' ')"
log "Captured $shots screenshot files."
if [ "$shots" -lt 10 ]; then
  echo "::error::Screenshot capture produced too few images. See $REPORT."
  exit 1
fi
if [ ! -f "$OUT/iphone-medium-home.png" ]; then
  echo "::error::Required iPhone medium screenshots were not captured."
  exit 1
fi
