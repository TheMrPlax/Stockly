import { EventEmitter } from 'node:events';
import { randomUUID } from 'node:crypto';

export const StockStatus = {
  NORMAL: 'Normal',
  LOW_STOCK: 'Low Stock',
  CRITICAL: 'Critical',
  OUT_OF_STOCK: 'Out of Stock',
};

export const EventType = {
  LOW_STOCK: 'low_stock',
  CRITICAL: 'critical',
  OUT_OF_STOCK: 'out_of_stock',
  RESTOCKED: 'restocked',
  NORMAL: 'normal',
};

export const DEFAULT_CONFIG = {
  productName: 'Soft Drinks',
  initialQuantity: 10,
  maxCapacity: 10,
  unitWeightGrams: 300,
  initialThreshold: 3,
  saleIntervalMs: 6000,
  autoRestock: true,
  restockDelayTicks: 2,
};

export function computeStockStatus(quantity, reorderThreshold) {
  if (quantity <= 0) {
    return StockStatus.OUT_OF_STOCK;
  }
  const criticalThreshold = Math.max(1, Math.floor(reorderThreshold / 3));
  if (quantity <= criticalThreshold) {
    return StockStatus.CRITICAL;
  }
  if (quantity <= reorderThreshold) {
    return StockStatus.LOW_STOCK;
  }
  return StockStatus.NORMAL;
}

export class InventoryEngine extends EventEmitter {
  constructor(config = {}) {
    super();
    this.config = { ...DEFAULT_CONFIG, ...config };
    this.state = this._createInitialState();
    this._timer = null;
    this._zeroTicks = 0;
    this._eventHistory = [];
  }

  _createInitialState() {
    const quantity = this.config.initialQuantity;
    const reorderThreshold = this.config.initialThreshold;
    return {
      productName: this.config.productName,
      quantity,
      maxCapacity: this.config.maxCapacity,
      unitWeightGrams: this.config.unitWeightGrams,
      totalWeightGrams: quantity * this.config.unitWeightGrams,
      reorderThreshold,
      status: computeStockStatus(quantity, reorderThreshold),
      simulationPaused: false,
      autoRestock: this.config.autoRestock,
      mode: 'simulator', // 'simulator' | 'hardware'
      sensorStatus: 'SIMULATED_OK',
      rawReading: null,
      lastUpdated: new Date().toISOString(),
    };
  }

  getState() {
    return { ...this.state };
  }

  getEventHistory(limit = 20) {
    return this._eventHistory.slice(0, limit);
  }

  start() {
    if (this._timer) return;
    this._timer = setInterval(() => {
      this.tick();
    }, this.config.saleIntervalMs);
  }

  stop() {
    if (this._timer) {
      clearInterval(this._timer);
      this._timer = null;
    }
  }

  tick() {
    if (this.state.mode !== 'simulator' || this.state.simulationPaused) {
      return null;
    }

    if (this.state.quantity > 0) {
      this._zeroTicks = 0;
      return this.decrease(1, 'Simulated sale');
    }

    if (this.state.autoRestock) {
      this._zeroTicks += 1;
      if (this._zeroTicks >= this.config.restockDelayTicks) {
        this._zeroTicks = 0;
        return this.restock(this.state.maxCapacity, 'Simulated restock');
      }
    }
    return null;
  }

  decrease(amount = 1, reason = 'Manual decrease') {
    const delta = Math.max(1, Math.floor(Number(amount) || 1));
    const nextQty = Math.max(0, this.state.quantity - delta);
    return this._applyQuantityChange(nextQty, reason);
  }

  increase(amount = 1, reason = 'Manual increase') {
    const delta = Math.max(1, Math.floor(Number(amount) || 1));
    const nextQty = Math.min(this.state.maxCapacity, this.state.quantity + delta);
    return this._applyQuantityChange(nextQty, reason);
  }

  restock(quantity = this.state.maxCapacity, reason = 'Restocked') {
    const target = Math.max(0, Math.min(this.state.maxCapacity, Math.floor(Number(quantity) ?? this.state.maxCapacity)));
    this._zeroTicks = 0;
    return this._applyQuantityChange(target, reason);
  }

  reset() {
    this._zeroTicks = 0;
    const prevState = { ...this.state };
    this.state = this._createInitialState();
    this.emit('update', this.getState());

    if (prevState.status !== StockStatus.NORMAL && prevState.quantity < this.state.quantity) {
      this._emitStockEvent(EventType.RESTOCKED, prevState.status, `${this.state.productName} inventory has been replenished.`);
    }
    return this.getState();
  }

  setThreshold(threshold) {
    const parsed = Math.floor(Number(threshold));
    if (!Number.isFinite(parsed) || parsed < 1 || parsed >= this.state.maxCapacity) {
      throw new Error(`Threshold must be between 1 and ${this.state.maxCapacity - 1}`);
    }
    const prevStatus = this.state.status;
    this.state.reorderThreshold = parsed;
    this.state.status = computeStockStatus(this.state.quantity, parsed);
    this.state.lastUpdated = new Date().toISOString();

    this.emit('update', this.getState());
    this._checkStatusTransition(prevStatus, this.state.status, this.state.quantity, this.state.quantity);
    return this.getState();
  }

  pause() {
    this.state.simulationPaused = true;
    this.state.lastUpdated = new Date().toISOString();
    this.emit('update', this.getState());
    return this.getState();
  }

  resume() {
    this.state.simulationPaused = false;
    this.state.lastUpdated = new Date().toISOString();
    this.emit('update', this.getState());
    return this.getState();
  }

  togglePause() {
    return this.state.simulationPaused ? this.resume() : this.pause();
  }

  /**
   * Update the configured weight of a single unit (grams). In hardware mode the
   * quantity is re-derived from the last measured weight; in simulator mode the
   * total weight is recomputed from the current quantity.
   */
  setUnitWeight(grams) {
    const parsed = Math.round(Number(grams));
    if (!Number.isFinite(parsed) || parsed < 1 || parsed > 100000) {
      throw new Error('unitWeightGrams must be between 1 and 100000');
    }
    const prevQty = this.state.quantity;
    const prevStatus = this.state.status;
    this.state.unitWeightGrams = parsed;
    if (this.state.mode === 'hardware') {
      this.state.quantity = Math.max(0, Math.round(this.state.totalWeightGrams / parsed));
    } else {
      this.state.totalWeightGrams = this.state.quantity * parsed;
    }
    this.state.status = computeStockStatus(this.state.quantity, this.state.reorderThreshold);
    this.state.lastUpdated = new Date().toISOString();
    this.emit('update', this.getState());
    this._checkStatusTransition(prevStatus, this.state.status, prevQty, this.state.quantity);
    return this.getState();
  }

  /**
   * Rename the monitored product (the app sends the name of the product linked to the shelf).
   * Stored in the config too, so a reset keeps the name.
   */
  setProductName(name) {
    const clean = String(name ?? '').trim();
    if (!clean || clean.length > 80) {
      throw new Error('productName must be 1-80 characters');
    }
    this.config.productName = clean;
    this.state.productName = clean;
    this.state.lastUpdated = new Date().toISOString();
    this.emit('update', this.getState());
    return this.getState();
  }

  setAutoRestock(enabled) {
    this.state.autoRestock = Boolean(enabled);
    this.state.lastUpdated = new Date().toISOString();
    this.emit('update', this.getState());
    return this.getState();
  }

  setMode(mode) {
    if (mode !== 'simulator' && mode !== 'hardware') {
      throw new Error("Mode must be 'simulator' or 'hardware'");
    }
    this.state.mode = mode;
    this.state.sensorStatus = mode === 'simulator' ? 'SIMULATED_OK' : 'HARDWARE_WAITING';
    this.state.lastUpdated = new Date().toISOString();
    this.emit('update', this.getState());
    return this.getState();
  }

  /**
   * Phase 5: Ingest real hardware data from ESP32 + HX711 load cell.
   * Accepts weightGrams, optional estimatedQuantity, sensorStatus, timestamp and the
   * optional raw HX711 count (rawReading) for diagnostics.
   */
  ingestHardwareReading({ weightGrams, estimatedQuantity, sensorStatus = 'OK', timestamp, rawReading } = {}) {
    const weight = Number(weightGrams);
    if (!Number.isFinite(weight) || weight < 0) {
      throw new Error('weightGrams must be a non-negative number');
    }

    const prevQty = this.state.quantity;
    const prevStatus = this.state.status;

    const computedQty = Number.isFinite(Number(estimatedQuantity))
      ? Math.max(0, Math.round(Number(estimatedQuantity)))
      : Math.max(0, Math.round(weight / this.state.unitWeightGrams));

    this.state.mode = 'hardware';
    this.state.quantity = computedQty;
    this.state.totalWeightGrams = Math.round(weight);
    this.state.sensorStatus = String(sensorStatus || 'OK');
    this.state.rawReading = Number.isFinite(Number(rawReading)) && rawReading !== null ? Math.round(Number(rawReading)) : null;
    this.state.status = computeStockStatus(computedQty, this.state.reorderThreshold);
    this.state.lastUpdated = timestamp ? new Date(timestamp).toISOString() : new Date().toISOString();

    this.emit('update', this.getState());
    this._checkStatusTransition(prevStatus, this.state.status, prevQty, computedQty);
    return this.getState();
  }

  _applyQuantityChange(nextQty, _reason) {
    const prevQty = this.state.quantity;
    const prevStatus = this.state.status;

    this.state.quantity = nextQty;
    this.state.totalWeightGrams = nextQty * this.state.unitWeightGrams;
    this.state.status = computeStockStatus(nextQty, this.state.reorderThreshold);
    this.state.lastUpdated = new Date().toISOString();

    this.emit('update', this.getState());
    this._checkStatusTransition(prevStatus, this.state.status, prevQty, nextQty);
    return this.getState();
  }

  _checkStatusTransition(prevStatus, nextStatus, prevQty, nextQty) {
    if (nextQty > prevQty && prevStatus !== StockStatus.NORMAL && nextStatus === StockStatus.NORMAL) {
      this._emitStockEvent(
        EventType.RESTOCKED,
        prevStatus,
        `${this.state.productName} inventory has been replenished.`
      );
      return;
    }

    if (prevStatus === nextStatus) {
      return;
    }

    if (nextStatus === StockStatus.OUT_OF_STOCK) {
      this._emitStockEvent(
        EventType.OUT_OF_STOCK,
        prevStatus,
        `${this.state.productName} are out of stock.`
      );
    } else if (nextStatus === StockStatus.CRITICAL) {
      const unitLabel = nextQty === 1 ? 'can' : 'cans';
      this._emitStockEvent(
        EventType.CRITICAL,
        prevStatus,
        `Critical inventory! Only ${nextQty} ${unitLabel} remaining.`
      );
    } else if (nextStatus === StockStatus.LOW_STOCK && prevStatus === StockStatus.NORMAL) {
      const unitLabel = nextQty === 1 ? 'can' : 'cans';
      this._emitStockEvent(
        EventType.LOW_STOCK,
        prevStatus,
        `${this.state.productName} are running low. ${nextQty} ${unitLabel} remaining.`
      );
    }
  }

  _emitStockEvent(eventType, previousStatus, message) {
    const event = {
      id: randomUUID(),
      eventType,
      status: this.state.status,
      previousStatus,
      quantity: this.state.quantity,
      reorderThreshold: this.state.reorderThreshold,
      message,
      timestamp: new Date().toISOString(),
    };
    this._eventHistory.unshift(event);
    if (this._eventHistory.length > 50) {
      this._eventHistory.length = 50;
    }
    this.emit('stock_event', event, this.getState());
  }
}
