# Apple release for Miller Family Bible

The Apple app is the User Edition. It uses the same bundled text, notes, references, and studies as Android User Edition 1.2. The project is SwiftUI and builds for iPhone, iPad, and Mac from `apple/`.

The bundle ID defaults to `com.millerfamily.bible`. Change `PRODUCT_BUNDLE_IDENTIFIER` in `apple/project.yml`, or set the GitHub secret `APPLE_BUNDLE_ID`.

This Linux workspace cannot run Xcode. The macOS workflow builds the apps after the branch is on GitHub.

## What Joshua creates

1. Join the Apple Developer Program at https://developer.apple.com/programs/ and wait until the membership is active.
2. In Certificates, Identifiers & Profiles, register the App ID `com.millerfamily.bible` (or the bundle ID you chose). Enable App Sandbox for the Mac app. Do not add push, iCloud, or network entitlements.
3. In App Store Connect, create the app:
   - Platform: iOS, and add macOS if App Store Connect offers it for this record. If Mac needs its own record, use the same bundle ID.
   - Name: Miller Family Bible
   - Primary language: English
   - Bundle ID: the App ID from step 2
   - SKU: `miller-family-bible-user`
4. App Privacy: choose **Data Not Collected**. The app has no accounts, analytics, or network calls.
5. Age rating questionnaire draft:
   - Cartoon or fantasy violence: None
   - Realistic violence: None
   - Sexual content or nudity: None
   - Profanity or crude humor: None
   - Horror or fear themes: None
   - Mature or suggestive themes: None
   - Alcohol, tobacco, or drug use: None
   - Simulated gambling: None
   - Medical or treatment information: None
   - Unrestricted web access: No
   - The Bible text includes historical violence and adult themes in Scripture. Answer the questionnaire from the actual text, and do not mark unrestricted web access.
6. Screenshots:
   - Required now: iPhone with Dynamic Island (medium display), 1206 × 2622 or 1179 × 2556
   - Required if the app runs on iPad: iPad 13 inch, 2064 × 2752 or 2048 × 2732
   - Also useful: iPhone 6.9 inch 1320 × 2868 or 1290 × 2796, and iPhone 6.5 inch 1284 × 2778 or 1242 × 2688
   - Mac: 1280 × 800, 1440 × 900, 2560 × 1600, or 2880 × 1800
   Capture Home, Read, the verse sheet, Listen, and More.
   The Apple workflow uploads a `apple-screenshots` artifact from the Intel Mac runner when capture succeeds.

## GitHub secrets

Add these only after the Apple account exists. The upload job stays off until all four required secrets are present. When they are present, the job runs on `macos-15-intel`, archives the iOS and Mac apps, and uploads both to App Store Connect.

| Secret | Value |
| --- | --- |
| `APP_STORE_CONNECT_KEY_ID` | App Store Connect API key ID |
| `APP_STORE_CONNECT_ISSUER_ID` | Issuer ID from Users and Access, Integrations |
| `APP_STORE_CONNECT_API_KEY` | Contents of the `.p8` key file |
| `APPLE_TEAM_ID` | 10-character Team ID |
| `APPLE_BUNDLE_ID` | Optional. Defaults to `com.millerfamily.bible` |

Create the API key in App Store Connect under Users and Access, Integrations, App Store Connect API. Give it App Manager access, and allow access to Certificates, Identifiers & Profiles if Apple shows that option. Download the `.p8` once.

The upload job uses automatic signing with that API key. It does not need a checked-in certificate or provisioning profile.

## Build and upload

1. Keep this repository on GitHub. The unsigned build currently runs from `main` and from `cursor/apple-release-prep`.
2. Open Actions and run **Apple**. The build job runs on a macOS runner, tests the core, checks that the app icon is present, and uploads unsigned simulator and Mac products.
3. After the secrets exist, and after the App ID and App Store Connect records exist, run **Apple** again. The upload job archives the iOS and Mac apps and sends both to App Store Connect.
4. In App Store Connect, open the build, add the description from `fastlane/metadata/ios/en-US/description.txt`, the screenshots, and submit for TestFlight first.

The iPhone, iPad, and Mac icons come from the Android cover artwork. The Mac app is sandboxed and can read a notes or plan file the user chooses. The app stays offline.

## Local Mac build

```bash
python3 tools/prepare_apple_resources.py
brew install xcodegen
cd apple
xcodegen generate
open MillerFamilyBible.xcodeproj
```

Choose an iPhone simulator or My Mac and run.
