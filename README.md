# Stockly

Stockly is an Android inventory monitor for a shelf or container. The Android app provides a live dashboard, inventory and product management, configurable alerts, and developer diagnostics. A companion Node.js service supplies the local REST and WebSocket API, a browser dashboard, and a simulator. The API also accepts weight readings from a planned ESP32 + HX711 device.

> **Project status:** The Android app and simulator/backend are implemented. Hardware reading ingestion is implemented on the backend, but ESP32 firmware and direct ESP32 inventory streaming are unfinished. See [hardware and integration notes](docs/esp32-and-integration.md).

## Features

- Live inventory, stock status, and event updates over WebSocket.
- Product catalog, shelf linkage, unit weight, reorder thresholds, and measurement preferences.
- Low, critical, out-of-stock, restock, and connection notifications.
- Appearance, motion, and notification controls.
- Simulator controls and diagnostics, including server health and ESP32 reachability.
- Local Node.js REST/WebSocket server with a browser dashboard and simulated stock changes.
- Backend endpoint for ESP32 weight readings, with quantity derived from weight when a quantity is not supplied.

## Architecture

```text
Android app (Kotlin + Jetpack Compose)
  ├─ UI screens and ViewModels
  ├─ StocklyRepository: REST requests, WebSocket, reconnects, notifications
  └─ SharedPreferences stores: settings, products, activity, server address
                │ HTTP + WebSocket on the local network
                ▼
Node.js server (Express + ws)
  ├─ InventoryEngine: simulator, stock rules, event history
  ├─ REST API and browser dashboard
  └─ Hardware reading ingestion endpoint
                ▲
                └─ Planned ESP32 + HX711 firmware (not included)
```

The Android application uses a single-activity Compose UI. UI state is exposed through ViewModels and Kotlin `StateFlow`; `StocklyRepository` owns server communication and combines live state with the developer simulation overlay. App preferences and catalog data are stored locally using Android `SharedPreferences`. The backend currently keeps inventory and event history in memory; restarting it resets them.

## Technologies

- **Android:** Kotlin, Jetpack Compose, Material 3, Navigation 3, AndroidX Lifecycle, Kotlin coroutines/Flow, OkHttp, JUnit.
- **Backend:** Node.js (ES modules), Express, `ws`, Node's built-in test runner.
- **Build:** Gradle wrapper, Android Gradle Plugin, Kotlin/Compose compiler; npm lockfile for the server.
- **Minimum Android API:** 24. **Compile/target API:** 36. **JDK:** 17.

## Repository layout

```text
android/                 Android Studio project and app source
  app/src/main/          Kotlin application, manifest, and resources
  app/src/test/           Local JVM unit tests
  app/src/androidTest/    Instrumented UI tests
  gradle/                 Gradle wrapper and version catalog
  third_party/            License notice for referenced third-party code
server/                  Node.js API, simulator, dashboard, and tests
docs/                    Backend and hardware integration notes
```

## Getting started

### Android app

1. Install Android Studio with Android SDK Platform 36 and JDK 17.
2. Open the `android/` directory in Android Studio and let Gradle sync.
3. Start the server using the steps below.
4. Run the app on an Android emulator. The default host `10.0.2.2:8080` reaches the development computer from the standard Android emulator. On a physical device, set the laptop's reachable Wi-Fi/LAN IP and port in **Settings**.

Or use the wrapper from `android/`:

```powershell
./gradlew.bat assembleDebug
./gradlew.bat testDebugUnitTest
```

The debug APK is written under `android/app/build/outputs/apk/debug/`.

### Backend

Requires Node.js 18 or later (uses the built-in `fetch` API in tests).

```powershell
cd server
npm ci
npm start
```

By default it listens on port 8080 and prints local network addresses. Open `http://localhost:8080/` for the web console or `http://localhost:8080/health` for health information. Configure a different port with `PORT=8081`; `HOST` defaults to `0.0.0.0` so devices on the same LAN can connect. Allow the port through the development computer's firewall if needed.

## Development

Run backend tests from the repository root:

```powershell
cd server
npm test
```

Run Android local tests and build from `android/`:

```powershell
./gradlew.bat testDebugUnitTest assembleDebug
```

Instrumented UI tests require a configured emulator or connected device:

```powershell
./gradlew.bat connectedDebugAndroidTest
```

The `.gitignore` excludes Android/Gradle build output, IDE state, local SDK configuration, and Node dependencies. Install server dependencies from `server/package-lock.json`; do not commit `node_modules`, `local.properties`, credentials, or signing keys.

## Documentation

- [Backend API and development](docs/backend.md)
- [ESP32, Android, and backend integration](docs/esp32-and-integration.md)

## Network and security notes

The current app/backend integration uses plain HTTP and WebSocket (`ws://`) for a trusted local development LAN. The server binds to all interfaces by default and does not implement authentication, TLS, or request authorization. Do not expose it to the public internet or use it for sensitive inventory until those protections are added. Android cleartext traffic is enabled for this local setup. No API keys or service credentials are required by the current code.
