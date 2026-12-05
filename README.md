# FocusGuard – Android Focus & App Blocker

A native Android app blocker engineered to lock distracting apps (Instagram, YouTube, X/Twitter, Reddit, TikTok, browsers, etc.) during user-configured schedules — specifically optimized for overnight timeframes (e.g., **9:00 PM to 12:00 PM next day**) without interfering with payment apps like Google Pay.

---

## Key Features

1. **Overnight Cross-Midnight Scheduling & Monotonic Strict Lock**:
   - Supports windows where start time > end time (e.g., 9:00 PM to 12:00 PM).
   - Dynamic countdown timer showing remaining focus time.
   - Configurable active days (every day, weekdays, weekends, or custom days).
   - **Strict Mode** locks schedule changes, app removal, and time-tampering (`SystemClock.elapsedRealtime()` monotonic anchor) during active sessions.

2. **Payment-Safe Foreground Monitoring (`UsageStatsManager` + `:interceptor`)**:
   - Runs as a lean Foreground Service (`BlockerMonitorService`) in an isolated `:interceptor` process using `PACKAGE_USAGE_STATS` — **zero Accessibility permissions**, so Google Pay, PhonePe, Paytm, and banking apps work uninterrupted.
   - Displays a full-screen `WindowManager` lock overlay (`SystemOverlayManager`) with a breathing shield animation and mindful quotes.
   - Automatically idles when the screen is off or locked to minimize battery usage.

3. **OS-Level Uninstall & Anti-Tamper Protection**:
   - **Device Administrator** (`FocusGuardDeviceAdminReceiver`) prevents direct uninstallation from the launcher, App Info, or ADB.
   - Ejects back to Home on Device Admin deactivation, Uninstaller, Date & Time, and FocusGuard permission pages during active strict windows while keeping normal Settings (Wi-Fi, Bluetooth, Display, Battery) working normally.

4. **Adaptive Minimalist UI (Monochrome & Emerald)**:
   - Follows Android's system **Light (White)** and **Dark (True Black)** modes automatically.
   - Built-in theme selector in **Setup** to switch between **Monochrome** and **Emerald** across all screens and the blocked-app overlay.

5. **Reboot Resilience**:
   - `BootReceiver` and `ActiveConfigManager` restore schedules and restart monitoring automatically after device reboots.

---

## Project Structure

```
app-blocker/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── res/
│       │   │   ├── drawable/ (ic_launcher_background.xml, ic_launcher_foreground.xml)
│       │   │   ├── mipmap-anydpi-v26/ (ic_launcher.xml, ic_launcher_round.xml)
│       │   │   ├── values/ (strings.xml, themes.xml)
│       │   │   └── xml/ (device_admin_sample.xml)
│       │   └── java/com/example/appblocker/
│       │       ├── data/
│       │       │   ├── model/ (BlockedApp, BlockSchedule)
│       │       │   └── repository/ (PreferencesRepository, AppRepository)
│       │       ├── service/
│       │       │   ├── BlockerMonitorService.kt
│       │       │   ├── BootReceiver.kt
│       │       │   └── FocusGuardDeviceAdminReceiver.kt
│       │       ├── util/
│       │       │   ├── ActiveConfigManager.kt
│       │       │   ├── TamperProtectionEngine.kt
│       │       │   └── TimeScheduleValidator.kt
│       │       └── ui/
│       │           ├── MainActivity.kt
│       │           ├── BlockOverlayActivity.kt
│       │           ├── SystemOverlayManager.kt
│       │           ├── components/ (BrandComponents.kt)
│       │           ├── theme/ (Color, Theme, Type)
│       │           └── screens/ (HomeScreen, ScheduleScreen, AppSelectionScreen, QuotesScreen, PermissionSetupScreen)
│       └── test/java/com/example/appblocker/
│           ├── TimeScheduleValidatorTest.kt
│           └── TamperProtectionEngineTest.kt
├── .github/workflows/build.yml
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

---

## How to Build & Install on Your Phone

### Option A: Release Build via Command Line (Recommended)
1. Run unit tests and build the R8-optimized Release APK:
   ```bash
   ./gradlew testDebugUnitTest assembleRelease
   ```
2. Install onto your USB-connected Android phone:
   ```bash
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

### Option B: Using Android Studio
1. Open Android Studio and select **File > Open...** on this repository.
2. Connect your Android phone via USB (with **USB Debugging** enabled).
3. Click **Run (▶)**.

---

## Initial Setup on Your Phone

When you open **FocusGuard** for the first time, go to the **Setup** tab:
1. **Usage Access** → **Grant Permission** → toggle **FocusGuard** ON.
2. **Display Over Other Apps** → **Grant Permission** → toggle **FocusGuard** ON.
3. **Uninstall Lock (Device Administrator)** → **Grant Permission** → tap **Activate**.
4. **Background Pop-up Windows (OnePlus / ColorOS)** → **Open App Info** → **Permissions** → **Display pop-up windows while running in the background** → **Allow**.
5. *(Recommended)* Under **App Info > Battery**, set **Unrestricted** so the OS doesn't suspend monitoring during sleep.
6. In **Setup > App Theme**, choose **Monochrome** or **Emerald**.
