import { describe, it, beforeEach, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import { WebSocket } from 'ws';
import { InventoryEngine, StockStatus, EventType } from '../src/inventoryEngine.js';
import { createStocklyServer } from '../src/server.js';

describe('Phase 1: InventoryEngine Simulator', () => {
  it('starts with 10 Soft Drinks cans at 300g each and threshold 3', () => {
    const engine = new InventoryEngine();
    const state = engine.getState();
    assert.equal(state.productName, 'Soft Drinks');
    assert.equal(state.quantity, 10);
    assert.equal(state.unitWeightGrams, 300);
    assert.equal(state.totalWeightGrams, 3000);
    assert.equal(state.reorderThreshold, 3);
    assert.equal(state.status, StockStatus.NORMAL);
  });

  it('transitions through Low Stock, Critical, Out of Stock, and Restocked events', () => {
    const engine = new InventoryEngine();
    const events = [];
    engine.on('stock_event', (ev) => events.push(ev));

    // 10 -> 4 (still Normal)
    engine.decrease(6);
    assert.equal(engine.getState().status, StockStatus.NORMAL);
    assert.equal(events.length, 0);

    // 4 -> 3 (Low Stock)
    engine.decrease(1);
    assert.equal(engine.getState().status, StockStatus.LOW_STOCK);
    assert.equal(events.at(-1).eventType, EventType.LOW_STOCK);
    assert.equal(events.at(-1).message, 'Soft Drinks are running low. 3 cans remaining.');

    // 3 -> 2 (still Low Stock, should NOT re-emit Low Stock)
    engine.decrease(1);
    assert.equal(events.length, 1);

    // 2 -> 1 (Critical)
    engine.decrease(1);
    assert.equal(engine.getState().status, StockStatus.CRITICAL);
    assert.equal(events.at(-1).eventType, EventType.CRITICAL);
    assert.equal(events.at(-1).message, 'Critical inventory! Only 1 can remaining.');

    // 1 -> 0 (Out of Stock)
    engine.decrease(1);
    assert.equal(engine.getState().status, StockStatus.OUT_OF_STOCK);
    assert.equal(events.at(-1).eventType, EventType.OUT_OF_STOCK);
    assert.equal(events.at(-1).message, 'Soft Drinks are out of stock.');

    // Restock to 10 -> Restocked
    engine.restock(10);
    assert.equal(engine.getState().status, StockStatus.NORMAL);
    assert.equal(engine.getState().totalWeightGrams, 3000);
    assert.equal(events.at(-1).eventType, EventType.RESTOCKED);
  });

  it('supports pause, resume, reset, and threshold configuration', () => {
    const engine = new InventoryEngine({ restockDelayTicks: 1 });
    engine.pause();
    assert.equal(engine.tick(), null);
    assert.equal(engine.getState().quantity, 10);

    engine.resume();
    engine.tick();
    assert.equal(engine.getState().quantity, 9);

    engine.setThreshold(5);
    assert.equal(engine.getState().reorderThreshold, 5);

    engine.reset();
    assert.equal(engine.getState().quantity, 10);
    assert.equal(engine.getState().reorderThreshold, 3);
  });
});

describe('Phase 2 & 5: REST API + WebSocket + Hardware Ingest', () => {
  let server;
  let baseUrl;
  let wsUrl;

  beforeEach(async () => {
    server = createStocklyServer({ port: 0, autoStartSimulator: false });
    const { port } = await server.start();
    baseUrl = `http://127.0.0.1:${port}`;
    wsUrl = `ws://127.0.0.1:${port}/ws`;
  });

  afterEach(async () => {
    await server.stop();
  });

  it('exposes /health and /api/inventory endpoints', async () => {
    const healthRes = await fetch(`${baseUrl}/health`);
    assert.equal(healthRes.status, 200);
    const health = await healthRes.json();
    assert.equal(health.status, 'ok');
    assert.equal(health.service, 'stockly-server');

    const invRes = await fetch(`${baseUrl}/api/inventory`);
    assert.equal(invRes.status, 200);
    const inv = await invRes.json();
    assert.equal(inv.data.quantity, 10);
  });

  it('broadcasts real-time updates and stock events over WebSocket', async () => {
    const received = [];
    const ws = new WebSocket(wsUrl);
    ws.on('message', (raw) => {
      received.push(JSON.parse(raw.toString()));
    });

    await new Promise((resolve, reject) => {
      ws.on('open', resolve);
      ws.on('error', reject);
    });

    // Wait for initial snapshot
    await new Promise((r) => setTimeout(r, 80));
    assert.equal(received[0].type, 'inventory_snapshot');
    assert.equal(received[0].data.quantity, 10);

    // Decrease by 7 via REST -> quantity 3 (Low Stock)
    const decRes = await fetch(`${baseUrl}/api/inventory/decrease`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ amount: 7 }),
    });
    assert.equal(decRes.status, 200);

    await new Promise((r) => setTimeout(r, 80));
    const updateMsg = received.find((m) => m.type === 'inventory_update' && m.data.quantity === 3);
    const eventMsg = received.find((m) => m.type === 'stock_event' && m.event.eventType === 'low_stock');
    assert.ok(updateMsg, 'Expected inventory_update over WebSocket');
    assert.ok(eventMsg, 'Expected stock_event over WebSocket');

    ws.close();
  });

  it('accepts Phase 5 ESP32 hardware readings via /api/hardware/reading', async () => {
    const res = await fetch(`${baseUrl}/api/hardware/reading`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        weightGrams: 905,
        estimatedQuantity: 3,
        sensorStatus: 'HX711_OK',
        timestamp: '2026-12-08T06:00:00Z',
      }),
    });
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.data.mode, 'hardware');
    assert.equal(body.data.quantity, 3);
    assert.equal(body.data.totalWeightGrams, 905);
    assert.equal(body.data.status, StockStatus.LOW_STOCK);
    assert.equal(body.data.sensorStatus, 'HX711_OK');
  });
});

describe('Unit weight and raw HX711 diagnostics', () => {
  it('recomputes weight in simulator mode and quantity in hardware mode', () => {
    const engine = new InventoryEngine();
    engine.setUnitWeight(250);
    assert.equal(engine.getState().totalWeightGrams, 2500);
    engine.ingestHardwareReading({ weightGrams: 1500, rawReading: 712345 });
    assert.equal(engine.getState().rawReading, 712345);
    assert.equal(engine.getState().quantity, 6);
    engine.setUnitWeight(500);
    assert.equal(engine.getState().quantity, 3);
    assert.throws(() => engine.setUnitWeight(0));
  });

  it('renames the monitored product and keeps the name across a reset', () => {
    const engine = new InventoryEngine({ saleIntervalMs: 999999 });
    engine.setProductName('  Coca-Cola ');
    assert.equal(engine.getState().productName, 'Coca-Cola');
    engine.decrease(10);
    assert.equal(engine.getEventHistory()[0].message, 'Coca-Cola are out of stock.');
    engine.reset();
    assert.equal(engine.getState().productName, 'Coca-Cola');
    assert.throws(() => engine.setProductName('   '));
  });
});
