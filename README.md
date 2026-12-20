# ASXAR BRAWL STARS — Android project

ASXAR is a fan-made Android companion/launcher for Brawl Stars. It keeps the existing brawler and skin collection screens and adds a landscape launch flow plus a floating ASXAR overlay.

## Current features

- Landscape (16:9-style) app orientation.
- ASXAR splash/loading screen.
- On first launch, Android asks the user to grant **Display over other apps** permission.
- After permission is granted, ASXAR starts the original installed Brawl Stars app and shows a draggable ASXAR bubble on the left side.
- Tap the bubble to open the floating menu.
- Floating menu has a Skin Changer ON/OFF preference, saved-skin label, a button to open the ASXAR skin library, and a hide button.
- Existing brawler/skin collection, search, local preview and saved selection are retained.
- GitHub Actions builds a debug APK and uploads it as an artifact.

## Important limitation

The Skin Changer toggle controls ASXAR's local selection/preview experience only. It does **not** alter Brawl Stars game memory, assets, account inventory, server state, or the appearance of a skin inside a live match. The floating overlay is an Android overlay and does not inject code into the game.

## Build on GitHub

1. Create a GitHub repository.
2. Upload the contents of this ZIP to the repository root (the `.github` folder must remain at the root).
3. Open **Actions** and run **ASXAR Android APK** (or push to `main`).
4. Open the successful workflow run and download `ASXAR-BRAWL-STARS-debug-apk` from **Artifacts**.

The workflow uses JDK 17 and Gradle 8.9. Android SDK components are installed on the GitHub-hosted runner by the Android Gradle Plugin.

## Android permissions and usage

- Internet access is used for remote BrawlAPI/CDN catalog data and artwork.
- The overlay requires the user to enable **Display over other apps** in Android settings.
- Brawl Stars must already be installed. If it is missing, ASXAR opens its Play Store listing.
- Some Android manufacturers restrict background overlays; allow ASXAR's overlay permission and disable battery restrictions if the system blocks the floating bubble.

## Data and artwork

Brawler/skin metadata and artwork are loaded from third-party community endpoints referenced in `app/src/main/assets/ASSET_SOURCES.txt`. These services can change, rate-limit requests, or remove assets. ASXAR is not affiliated with Supercell.
