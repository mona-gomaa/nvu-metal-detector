# NVU — Metal Detector access launcher

University-branded welcome UI using the supplied official logo. The original Metal Detector app is published by Smart Tools co. (`kr.sira.metal`). This project is not the original detector and does not reproduce its proprietary interface, app code, or binaries.

## Choose the target

- **web/**: static HTML/CSS page, deployable on any static host, including Cloudflare. Its Start button opens Google's official Play listing. If the app is installed, select Open in Google Play. A direct browser deep link for this app has not been verified.
- **android/**: an independent Android launcher with the same welcome page bundled in a locked-down WebView. A native Android Intent requests the launchable activity of the installed third-party app. If no launchable activity is found, the launcher offers the official Google Play listing. No Android runtime internet permission, external JS, application cloning or sensor access is required by this welcome interface.

## Build Android

Open the `android` folder in Android Studio and configure Android SDK Platform 35, Android SDK Build Tools, and JDK 17. The project uses AGP 8.7.3 with Gradle 8.9 wrapper. After sync:

```cmd
gradlew.bat assembleDebug
```

Output after successful build: `app/build/outputs/apk/debug/app-debug.apk`. Install it only on authorized devices, then launch NVU Metal Detector. The original Metal Detector app must already be installed for direct opening.

The welcome UI is built with HTML and CSS, but the installed Android wrapper uses native Java rather than Flutter to keep the launcher small and avoid external runtime plugins. See `START_HERE_AR.txt` for Arabic instructions.

## Attribution

Metal Detector is developed by Smart Tools co. All rights to the application belong to their respective owners. This university-branded interface is an independent launcher and does not claim ownership of the original application. The official store listing is linked below the welcome card.

The application uses the phone's magnetometer; it is not a substitute for certified security screening equipment.

## Documentation links

- Original app: https://play.google.com/store/apps/details?id=kr.sira.metal
- Browser Android Intent limitation: https://developer.chrome.com/docs/android/intents
- Android package launcher: https://developer.android.com/reference/android/content/pm/PackageManager#getLaunchIntentForPackage(java.lang.String)
- Android package visibility: https://developer.android.com/training/package-visibility/declaring
- Build compatibility: https://developer.android.com/build/releases/agp-8-7-0-release-notes
