# FocusGuard – Android Social Media App Blocker

A native Android app blocker engineered to lock addictive apps (Instagram, YouTube, X/Twitter, Reddit, TikTok, etc.) during user-configured schedules — specifically optimized for overnight timeframes (e.g., **9:00 PM to 12:00 PM next day**).

---

## Key Features

1. **Overnight Cross-Midnight Scheduling**:
   - Supports windows where start time > end time (e.g., 9:00 PM to 12:00 PM).
   - Dynamic countdown timer showing remaining blocked time.
   - Configurable active days (every day, weekdays, weekends).

2. **Real-Time Zero-Lag Interception**:
   - Uses an Android **Accessibility Service** (`TYPE_WINDOW_STATE_CHANGED`) to detect package launches with zero polling overhead.
   - Automatically redirects user to the Android Home screen (`GLOBAL_ACTION_HOME`).
   - Presents a full-screen block overlay explaining the active restriction and providing a countdown until unlock.

3. **Custom App Selection**:
   - Lists all installed user applications with icons and search.
   - Quick one-tap preset for popular social media apps.

4. **Strict Mode**:
   - Optional setting to disallow toggling off or altering schedules while a session is actively running.

5. **Reboot Resilience**:
   - `BootReceiver` restores state automatically after phone restarts.

---

## Project Structure

```
app-blocker/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── res/
│       │   │   ├── xml/accessibility_service_config.xml
│       │   │   ├── values/strings.xml, themes.xml
│       │   │   └── mipmap-anydpi-v26/ic_launcher.xml
│       │   └── java/com/example/appblocker/
│       │       ├── data/
│       │       │   ├── model/ (BlockedApp, BlockSchedule)
│       │       │   └── repository/ (PreferencesRepository, AppRepository)
│       │       ├── service/
│       │       │   ├── BlockerAccessibilityService.kt
│       │       │   └── BootReceiver.kt
│       │       ├── util/
│       │       │   └── TimeScheduleValidator.kt
│       │       └── ui/
│       │           ├── MainActivity.kt
│       │           ├── BlockOverlayActivity.kt
│       │           ├── theme/ (Color, Theme, Type)
│       │           └── screens/ (HomeScreen, ScheduleScreen, AppSelectionScreen, PermissionSetupScreen)
│       └── test/java/com/example/appblocker/
│           └── TimeScheduleValidatorTest.kt
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

---

## How to Build & Install on Your Phone

### Option A: Using Android Studio (Recommended)
1. Open Android Studio.
2. Select **File > Open...** and choose `/home/Anoop/.gemini/antigravity/scratch/app-blocker`.
3. Connect your Android phone via USB (with **USB Debugging** enabled in Developer Options).
4. Click the green **Run (▶)** button.

### Option B: Using Command Line & ADB
1. In the project folder, build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
2. Install directly onto your connected device:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

---

## Initial Setup on Your Phone

When you open **FocusGuard** for the first time:
1. Tap the **Setup** tab at the bottom.
2. Enable **Accessibility Service**:
   - Tap **Grant Permission** > find **FocusGuard App Interceptor** in the list > Toggle **On**.
3. Enable **Display Over Other Apps**:
   - Tap **Grant Permission** > Toggle allow permission for **FocusGuard**.
4. (Recommended) Under phone **Settings > Apps > FocusGuard > Battery**, choose **Unrestricted** so the system doesn't suspend it during sleep.
5. In the **Schedule** tab, verify the schedule is set to **9:00 PM – 12:00 PM**.
6. In the **Apps** tab, confirm **Instagram** (and any other desired apps) are toggled **ON**.
