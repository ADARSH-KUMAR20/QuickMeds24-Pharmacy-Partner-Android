# QuickMeds24 Partner Pharmacy — Android App

Native Android application built for pharmacy store counters to receive, inspect, and fulfill incoming rapid-delivery orders with strict 5-minute SLAs, real-time inventory confirmations, and direct 90% UPI payouts.

---

## 📱 App Highlights & Architecture

- **Clean Jetpack Compose & Material 3 UI**:
  - Emerald Green (`#059669`) and White color palette aligned with QuickMeds24 branding.
  - Live 5-minute SLA countdown badge with automatic urgency states:
    - **Green (> 3m)**: Normal intake buffer
    - **Yellow (1m - 3m)**: Attention required
    - **Flashing Red (< 1m)**: Critical SLA breach warning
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
- **Simulate Order Button**:
  - Pharmacists and developers can trigger instant live customer orders to test countdowns, vibrations, and alerts with one tap.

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
│           │   ├── data/
│           │   │   ├── api/
│           │   │   │   ├── PharmacyApiService.kt
│           │   │   │   └── MockPharmacyApiServiceImpl.kt
│           │   │   ├── model/
│           │   │   │   ├── Order.kt
│           │   │   │   └── PharmacyProfile.kt
│           │   │   └── repository/
│           │   │       └── PharmacyRepository.kt
│           │   └── ui/
│           │       ├── screens/
│           │       │   ├── MainScreen.kt
│           │       │   ├── DashboardScreen.kt
│           │       │   ├── LiveOrdersScreen.kt
│           │       │   ├── ProfileScreen.kt
│           │       │   ├── OrderConfirmationDialog.kt
│           │       │   └── RejectOrderDialog.kt
│           │       ├── theme/
│           │       │   ├── Color.kt
│           │       │   ├── Theme.kt
│           │       │   └── Type.kt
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
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
│       └── gradle-wrapper.properties
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── gradlew
```

---

## 🚀 How to Open and Run in Android Studio

1. **Launch Android Studio**.
2. Select **File > Open...** (or click **Open** on the Welcome screen).
3. Navigate to:
   ```
   apps/pharmacy-android
   ```
   *(Or the root `pharma-platform` repository if importing the whole repo)*.
4. Android Studio will automatically recognize the Gradle project and trigger Gradle Sync using its bundled Java 17 runtime.
5. Select a device (Android Emulator e.g. Pixel 8 / Pixel 7, or connected physical phone with USB Debugging enabled).
6. Click the green **Run** ▶ button (or press `Shift + F10`).
7. The app will launch with:
   - **Dashboard**: Today's KPIs, 90% Net Payout Card, and active SLA orders.
   - **Simulate Button**: Tap "Simulate" to test new incoming order alerts immediately!
   - **Live Orders**: Filter by Pending, Preparing, In Transit, and Completed.
   - **Profile & UPI**: Configure UPI settlement VPA and connect Marg ERP / eVitalRx.

