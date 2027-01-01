#!/bin/bash
# Archive, export, and upload the iOS and Mac apps. Requires App Store Connect secrets.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

need() {
  if [ -z "${!1:-}" ]; then
    echo "::error::$1 is not set."
    exit 1
  fi
}

need APP_STORE_CONNECT_KEY_ID
need APP_STORE_CONNECT_ISSUER_ID
need APP_STORE_CONNECT_API_KEY
need APPLE_TEAM_ID

BUNDLE_ID="${APPLE_BUNDLE_ID:-com.millerfamily.bible}"
KEY_DIR="${RUNNER_TEMP:-/tmp}/miller-appstore-keys"
KEY_PATH="$KEY_DIR/AuthKey_${APP_STORE_CONNECT_KEY_ID}.p8"
mkdir -p "$KEY_DIR"
umask 077
printf '%s' "$APP_STORE_CONNECT_API_KEY" > "$KEY_PATH"
chmod 600 "$KEY_PATH"
cleanup() { rm -f "$KEY_PATH"; }
trap cleanup EXIT

python3 tools/prepare_apple_resources.py
if ! command -v xcodegen >/dev/null 2>&1; then
  brew install xcodegen
fi

cd apple
xcodegen generate

AUTH=(
  -allowProvisioningUpdates
  -authenticationKeyPath "$KEY_PATH"
  -authenticationKeyID "$APP_STORE_CONNECT_KEY_ID"
  -authenticationKeyIssuerID "$APP_STORE_CONNECT_ISSUER_ID"
)
SIGN=(
  CODE_SIGNING_ALLOWED=YES
  CODE_SIGNING_REQUIRED=YES
  CODE_SIGN_STYLE=Automatic
  DEVELOPMENT_TEAM="$APPLE_TEAM_ID"
  PRODUCT_BUNDLE_IDENTIFIER="$BUNDLE_ID"
)

write_export_options() {
  local src="$1"
  local dest="$2"
  cp "$src" "$dest"
  /usr/libexec/PlistBuddy -c "Delete :teamID" "$dest" >/dev/null 2>&1 || true
  /usr/libexec/PlistBuddy -c "Add :teamID string $APPLE_TEAM_ID" "$dest"
}

upload_package() {
  local file="$1"
  local platform="$2"
  if xcrun altool --upload-package "$file" --apiKey "$APP_STORE_CONNECT_KEY_ID" --apiIssuer "$APP_STORE_CONNECT_ISSUER_ID"; then
    return 0
  fi
  echo "altool --upload-package failed; trying --upload-app."
  xcrun altool --upload-app -f "$file" -t "$platform" --apiKey "$APP_STORE_CONNECT_KEY_ID" --apiIssuer "$APP_STORE_CONNECT_ISSUER_ID"
}

echo "Archiving the iOS app"
if ! xcodebuild -project MillerFamilyBible.xcodeproj -scheme MillerFamilyBible \
  -destination 'generic/platform=iOS' \
  -archivePath build/MillerFamilyBible-iOS.xcarchive \
  "${AUTH[@]}" archive "${SIGN[@]}"; then
  echo "::error::Signed iOS archive failed. Check the Team ID, bundle ID, App ID, and App Store Connect API key."
  exit 1
fi

write_export_options ExportOptions.plist build/ExportOptions-iOS.plist
if ! xcodebuild -exportArchive \
  -archivePath build/MillerFamilyBible-iOS.xcarchive \
  -exportPath build/export-ios \
  -exportOptionsPlist build/ExportOptions-iOS.plist \
  "${AUTH[@]}"; then
  echo "::error::Export of the iOS App Store archive failed."
  exit 1
fi

IPA="$(find build/export-ios -name '*.ipa' | head -n 1)"
if [ -z "$IPA" ]; then
  echo "::error::iOS export did not produce an .ipa file."
  exit 1
fi
if ! upload_package "$IPA" ios; then
  echo "::error::iOS App Store Connect upload failed. Check the API key, issuer ID, and that the app record exists."
  exit 1
fi

echo "Archiving the Mac app"
if ! xcodebuild -project MillerFamilyBible.xcodeproj -scheme MillerFamilyBible \
  -destination 'generic/platform=macOS' \
  -archivePath build/MillerFamilyBible-macOS.xcarchive \
  "${AUTH[@]}" archive "${SIGN[@]}"; then
  echo "::error::Signed Mac archive failed. Check the Team ID, bundle ID, Mac App ID, and sandbox entitlements."
  exit 1
fi

write_export_options ExportOptions-mac.plist build/ExportOptions-macOS.plist
if ! xcodebuild -exportArchive \
  -archivePath build/MillerFamilyBible-macOS.xcarchive \
  -exportPath build/export-mac \
  -exportOptionsPlist build/ExportOptions-macOS.plist \
  "${AUTH[@]}"; then
  echo "::error::Export of the Mac App Store archive failed."
  exit 1
fi

PKG="$(find build/export-mac -name '*.pkg' | head -n 1)"
if [ -z "$PKG" ]; then
  echo "::error::Mac export did not produce a .pkg file."
  exit 1
fi
if ! upload_package "$PKG" macos; then
  echo "::error::Mac App Store Connect upload failed. Check the API key, issuer ID, and that the Mac app record exists."
  exit 1
fi

echo "Uploaded the iOS and Mac builds to App Store Connect."
