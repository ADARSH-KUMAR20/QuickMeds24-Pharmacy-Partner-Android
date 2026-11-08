# QuickMeds24 Partner Pharmacy — Android App

Native Android application built for pharmacy store counters to receive, inspect, and fulfill incoming rapid-delivery orders with strict 5-minute SLAs, real-time inventory confirmations, and direct 90% UPI payouts.

---

## 📱 App Highlights & Architecture

- **Uber / Swiggy Style Incoming Order Engine (Foreground, Background & App Killed)**:
  - **Full-Screen Lockscreen Alert (`IncomingOrderAlertActivity`)**:
    - Uses `showWhenLocked="true"`, `turnScreenOn="true"`, and `USE_FULL_SCREEN_INTENT`.
    - Automatically wakes up the phone and turns on the screen even when the device is locked!
  - **Heads-Up High Priority Notification**:
    - High-importance notification channel with sound and continuous rhythmic vibration pattern.
  - **Background Foreground Service (`PharmacyForegroundService`)**:
    - Persistent partner service running with `START_STICKY`, exactly like Uber Driver / Swiggy Partner apps.
    - Listens in the background when the app is minimized or the screen is off.
  - **Killed App Wakeup (`OrderAlarmReceiver` via `AlarmManager`)**:
    - Even if the app process is terminated or swiped away from Recents, the scheduled alarm wakes the device from deep Doze mode, acquires a CPU `WakeLock`, and launches the full-screen order accept screen!
  - **Interactive Uber-Style Overlay (`UberIncomingOrderOverlay`)**:
    - Pulsing radar ripple wave animation.
    - Circular countdown progress ring ticking down live (`%02d:%02d`).
    - Prominent **"YOU RECEIVE (90% DIRECT UPI)"** net payout card.
    - Big **ACCEPT ORDER** and **Decline** buttons with instant sound/vibration cutoff.
- **Partner Economics (90% Direct UPI Settlement)**:
  - Flat 10% platform commission guarantee.
  - Transparent itemized revenue breakdown on every order.
  - Daily direct settlement to pharmacy UPI VPA (`quickmeds.care@okhdfcbank`).
- **Software Vendor ERP Connectors**:
  - Pre-configured integrations for **Marg ERP 9+**, **eVitalRx Cloud**, and **Direct Custom REST API**.
- **MVVM Architecture with Mock API Service**:
  - `PharmacyApiService`: Clean, modular interface.
  - `MockPharmacyApiServiceImpl`: Realistic mock implementation with thread safety (`Mutex`), seeded medicine catalog (Dolo 650, Augmentin 625, Pan-D, Azithral), and incoming order simulation.
  - Ready for 1-line swap to Retrofit/Ktor backend (`http://10.0.2.2:4000/api`).

---

## 🛠 Project Structure

```
apps/pharmacy-android/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml
│           ├── java/com/quickmeds24/pharmacy/
│           │   ├── MainActivity.kt
│           │   ├── IncomingOrderAlertActivity.kt      # Wakes locked phone with full-screen alert
│           │   ├── data/
│           │   │   ├── api/
│           │   │   │   ├── PharmacyApiService.kt
│           │   │   │   └── MockPharmacyApiServiceImpl.kt
│           │   │   ├── model/
│           │   │   │   ├── Order.kt
│           │   │   │   └── PharmacyProfile.kt
│           │   │   └── repository/
│           │   │       └── PharmacyRepository.kt
│           │   ├── receiver/
│           │   │   └── OrderAlarmReceiver.kt          # Wakes phone from Doze even if app was killed
│           │   ├── service/
│           │   │   └── PharmacyForegroundService.kt   # Persistent background listener
│           │   └── ui/
│           │       ├── components/
│           │       │   └── UberIncomingOrderOverlay.kt# Uber-style circular countdown & ripple
│           │       ├── screens/
│           │       │   ├── MainScreen.kt
│           │       │   ├── DashboardScreen.kt
│           │       │   ├── LiveOrdersScreen.kt
│           │       │   ├── ProfileScreen.kt
│           │       │   ├── OrderConfirmationDialog.kt
│           │       │   └── RejectOrderDialog.kt
│           │       ├── theme/
│           │       └── viewmodel/
│           │           ├── OrdersViewModel.kt
│           │           └── ProfileViewModel.kt
│           └── res/
│               ├── drawable/
│               │   └── ic_quickmeds_emblem.xml
│               ├── values/
│               │   ├── colors.xml
│               │   ├── strings.xml
│               │   └── themes.xml
│               └── xml/
│                   ├── backup_rules.xml
│                   └── data_extraction_rules.xml
├── gradle/libs.versions.toml
├── build.gradle.kts & settings.gradle.kts
└── README.md
```

---

## 🧪 How to Test Foreground, Background & Killed-App Scenarios

1. **Test 1: App in Foreground**:
   - Open app -> Tap **"Alert Now"** on the Dashboard.
   - Screen vibrates and rings -> Fullscreen Uber-style card with circular SLA countdown appears.
2. **Test 2: App in Background / Minimized**:
   - On Dashboard, turn ON **"Background Service"**.
   - Press Home to minimize the app or lock the screen.
   - In 35 seconds, the phone screen turns ON, wakes the lock screen, vibrates, and presents the incoming order alert!
3. **Test 3: App Completely Killed / Swiped Away**:
   - On Dashboard, tap **"Test in 15s"** (under "Test App Killed Scenario").
   - Immediately **swipe the app away from Recent Apps (Kill App)** and **press power button to lock your screen**.
   - Wait 15 seconds: Android's `AlarmManager` wakes up the device from deep sleep, vibrates, plays the alert chime, and launches the full-screen order accept screen directly over your lock screen!
