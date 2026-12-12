import http from 'node:http';
import express from 'express';
import { WebSocketServer, WebSocket } from 'ws';
import { InventoryEngine } from './inventoryEngine.js';
import { getLocalIPv4Addresses } from './networkInfo.js';
import { getDashboardHtml } from './dashboardHtml.js';

export function createStocklyServer(options = {}) {
  const host = options.host ?? '0.0.0.0';
  const port = Number(options.port ?? process.env.PORT ?? 8080);
  const engine = options.engine ?? new InventoryEngine(options.engineConfig);
  const startedAt = Date.now();

  const app = express();
  app.use(express.json());
  app.use((req, res, next) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, POST, PUT, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
    if (req.method === 'OPTIONS') {
      res.sendStatus(204);
      return;
    }
    next();
  });

  const httpServer = http.createServer(app);
  const wss = new WebSocketServer({ server: httpServer });

  function broadcast(messageObj) {
    const raw = JSON.stringify(messageObj);
    for (const client of wss.clients) {
      if (client.readyState === WebSocket.OPEN) {
        client.send(raw);
      }
    }
  }

  engine.on('update', (state) => {
    broadcast({
      type: 'inventory_update',
      data: state,
      timestamp: new Date().toISOString(),
    });
  });

  engine.on('stock_event', (event, state) => {
    broadcast({
      type: 'stock_event',
      event,
      data: state,
      timestamp: event.timestamp,
    });
  });

  wss.on('connection', (ws) => {
    ws.isAlive = true;
    ws.on('pong', () => {
      ws.isAlive = true;
    });

    ws.send(
      JSON.stringify({
        type: 'inventory_snapshot',
        data: engine.getState(),
        events: engine.getEventHistory(10),
        timestamp: new Date().toISOString(),
      })
    );

    ws.on('message', (raw) => {
      try {
        const msg = JSON.parse(raw.toString());
        if (msg?.type === 'ping') {
          ws.send(JSON.stringify({ type: 'pong', timestamp: new Date().toISOString() }));
        } else if (msg?.type === 'get_snapshot') {
          ws.send(
            JSON.stringify({
              type: 'inventory_snapshot',
              data: engine.getState(),
              timestamp: new Date().toISOString(),
            })
          );
        }
      } catch {
        // Ignore malformed client frames
      }
    });
  });

  const heartbeatInterval = setInterval(() => {
    for (const client of wss.clients) {
      if (client.isAlive === false) {
        client.terminate();
        continue;
      }
      client.isAlive = false;
      client.ping();
    }
  }, 15000);

  // Local Web Console
  app.get('/', (_req, res) => {
    res.type('html').send(getDashboardHtml());
  });

  // Health & Status endpoint
  const healthHandler = (_req, res) => {
    const addressInfo = httpServer.address();
    const activePort = typeof addressInfo === 'object' && addressInfo ? addressInfo.port : port;
    res.json({
      status: 'ok',
      service: 'stockly-server',
      uptimeSeconds: Math.floor((Date.now() - startedAt) / 1000),
      wsClients: wss.clients.size,
      port: activePort,
      addresses: getLocalIPv4Addresses(),
      inventory: engine.getState(),
    });
  };
  app.get('/health', healthHandler);
  app.get('/api/health', healthHandler);

  // Inventory REST API
  app.get('/api/inventory', (_req, res) => {
    res.json({
      ok: true,
      data: engine.getState(),
    });
  });

  app.get('/api/events', (_req, res) => {
    res.json({
      ok: true,
      events: engine.getEventHistory(30),
    });
  });

  app.post('/api/inventory/decrease', (req, res) => {
    const amount = req.body?.amount ?? 1;
    const state = engine.decrease(amount);
    res.json({ ok: true, data: state });
  });

  app.post('/api/inventory/increase', (req, res) => {
    const amount = req.body?.amount ?? 1;
    const state = engine.increase(amount);
    res.json({ ok: true, data: state });
  });

  app.post('/api/inventory/restock', (req, res) => {
    const quantity = req.body?.quantity ?? engine.getState().maxCapacity;
    const state = engine.restock(quantity);
    res.json({ ok: true, data: state });
  });

  app.post('/api/inventory/reset', (_req, res) => {
    const state = engine.reset();
    res.json({ ok: true, data: state });
  });

  app.post('/api/inventory/threshold', (req, res) => {
    try {
      const state = engine.setThreshold(req.body?.threshold);
      res.json({ ok: true, data: state });
    } catch (err) {
      res.status(400).json({ ok: false, error: err.message });
    }
  });

  app.post('/api/inventory/unit-weight', (req, res) => {
    try {
      const state = engine.setUnitWeight(req.body?.unitWeightGrams);
      res.json({ ok: true, data: state });
    } catch (err) {
      res.status(400).json({ ok: false, error: err.message });
    }
  });

  app.post('/api/inventory/product', (req, res) => {
    try {
      const state = engine.setProductName(req.body?.productName);
      res.json({ ok: true, data: state });
    } catch (err) {
      res.status(400).json({ ok: false, error: err.message });
    }
  });

  app.post('/api/simulator/pause', (_req, res) => {
    res.json({ ok: true, data: engine.pause() });
  });

  app.post('/api/simulator/resume', (_req, res) => {
    res.json({ ok: true, data: engine.resume() });
  });

  app.post('/api/simulator/toggle', (_req, res) => {
    res.json({ ok: true, data: engine.togglePause() });
  });

  app.post('/api/mode', (req, res) => {
    try {
      const state = engine.setMode(req.body?.mode);
      res.json({ ok: true, data: state });
    } catch (err) {
      res.status(400).json({ ok: false, error: err.message });
    }
  });

  // Phase 5: ESP32 + HX711 Hardware Reading Ingestion
  app.post('/api/hardware/reading', (req, res) => {
    try {
      const state = engine.ingestHardwareReading(req.body);
      res.json({ ok: true, data: state });
    } catch (err) {
      res.status(400).json({ ok: false, error: err.message });
    }
  });

  async function start() {
    await new Promise((resolve) => {
      httpServer.listen(port, host, resolve);
    });
    if (options.autoStartSimulator !== false) {
      engine.start();
    }
    const addressInfo = httpServer.address();
    const activePort = typeof addressInfo === 'object' && addressInfo ? addressInfo.port : port;
    return { port: activePort, host };
  }

  async function stop() {
    engine.stop();
    clearInterval(heartbeatInterval);
    for (const client of wss.clients) {
      client.terminate();
    }
    await new Promise((resolve) => wss.close(resolve));
    await new Promise((resolve) => httpServer.close(resolve));
  }

  return { app, httpServer, wss, engine, start, stop };
}
