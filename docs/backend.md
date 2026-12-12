# Backend

The server in `server/` is a local development service. It provides an in-memory inventory simulator, REST API, WebSocket updates, a browser console, and an endpoint for future hardware telemetry.

## Run and test

```powershell
cd server
npm ci
npm start
npm test
```

Node.js 18 or later is recommended. `PORT` selects the listening port (default `8080`); `HOST` selects the bind address (default `0.0.0.0`). The service logs its LAN addresses at startup. Simulator updates are enabled by default.

## HTTP endpoints

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/` | Browser dashboard |
| `GET` | `/health`, `/api/health` | Service, connection, and inventory status |
| `GET` | `/api/inventory` | Current inventory snapshot |
| `GET` | `/api/events` | Recent stock events |
| `POST` | `/api/inventory/decrease` | Decrease quantity; optional `{ "amount": 1 }` |
| `POST` | `/api/inventory/increase` | Increase quantity; optional `{ "amount": 1 }` |
| `POST` | `/api/inventory/restock` | Restock; optional `{ "quantity": 10 }` |
| `POST` | `/api/inventory/reset` | Reset simulator state |
| `POST` | `/api/inventory/threshold` | Set `{ "threshold": 3 }` |
| `POST` | `/api/inventory/unit-weight` | Set `{ "unitWeightGrams": 300 }` |
| `POST` | `/api/inventory/product` | Set `{ "productName": "Soft Drinks" }` |
| `POST` | `/api/simulator/pause`, `/resume`, `/toggle` | Control simulator |
| `POST` | `/api/mode` | Set `{ "mode": "simulator" }` or `"hardware"` |
| `POST` | `/api/hardware/reading` | Ingest a sensor reading (see integration guide) |

Successful mutations return `{ "ok": true, "data": <inventory> }`. Validation errors return HTTP 400 with `{ "ok": false, "error": "..." }`.

## WebSocket

Connect to `ws://<server-host>:<port>/ws`. A new client receives `inventory_snapshot`; subsequent changes arrive as `inventory_update` or `stock_event`. Clients may send `{"type":"ping"}` or `{"type":"get_snapshot"}`. The server also sends protocol pings to detect disconnected clients.

## Current limits

State and the last 50 events are held in process memory and reset when the server restarts. CORS is permissive, and there is no authentication or TLS. This is suitable only for a trusted development network. The simulator and HTTP routes share the same inventory engine, so using simulator controls while hardware mode is active changes the same in-memory state.
