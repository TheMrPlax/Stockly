# ESP32 and application integration

## Implemented today

- The Node.js backend accepts hardware readings at `POST /api/hardware/reading` and switches its inventory engine to hardware mode.
- The Android app supports server mode and can configure a product linked to the monitored shelf.
- Android's Automatic mode can periodically probe an ESP32 host for reachability. Direct mode currently probes the device and closes the laptop server link.
- Android does **not** yet stream inventory directly from the ESP32. No ESP32 firmware or board configuration is included in this repository.

## Planned device-to-backend contract

The ESP32 + HX711 firmware should send an HTTP JSON request to the server's LAN address:

```http
POST /api/hardware/reading
Content-Type: application/json
```

Example body:

```json
{
  "weightGrams": 1650,
  "estimatedQuantity": 5,
  "sensorStatus": "OK",
  "timestamp": "2026-12-12T12:00:00.000Z",
  "rawReading": 123456
}
```

`weightGrams` is required and must be non-negative. `estimatedQuantity` is optional; if absent, the server rounds `weightGrams / unitWeightGrams`. `sensorStatus`, `timestamp`, and `rawReading` are optional. The server validates the reading, derives stock status, emits an inventory update and any status-transition event, and returns the updated inventory in `{ "ok": true, "data": ... }`.

Use the server computer's reachable LAN IP and port 8080 from the device; `localhost` on an ESP32 refers to the ESP32 itself. Keep the laptop and device on a trusted network, and do not forward the unauthenticated HTTP endpoint to the internet.

## Android connection paths

- **Emulator to server:** the default `10.0.2.2:8080` address reaches the host machine in the standard Android emulator.
- **Physical Android device to server:** enter the development computer's Wi-Fi/LAN address in app Settings, and ensure the firewall allows the selected port.
- **Automatic:** uses the server stream and may also probe a configured ESP32 address for diagnostics.
- **Server:** uses only the server connection.
- **Direct:** probes the configured ESP32 address, but inventory streaming is unfinished; telemetry should currently flow through the Node.js backend.

The backend WebSocket endpoint is `ws://<server-host>:<port>/ws`. The Android repository handles its snapshot/update/event messages and reconnect behavior.

## Work remaining

1. Add ESP32 firmware for HX711 initialization, calibration/tare, stable weight sampling, and reconnection.
2. Document board wiring, calibration procedure, sampling interval, and firmware build/upload steps once a board is selected.
3. Send readings to `/api/hardware/reading`; define retry/backoff and behavior for malformed or stale readings.
4. Add end-to-end tests using representative sensor messages and verify quantity conversion against real package weights.
5. If direct mode is needed, define and implement an authenticated ESP32 telemetry protocol and Android streaming client.
6. Before use outside a trusted lab LAN, add authentication, encrypted transport, and input/request limits to the backend and Android configuration.
