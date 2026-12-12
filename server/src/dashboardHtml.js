export function getDashboardHtml() {
  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Stockly Local Server Console</title>
  <style>
    :root {
      --bg: #0b1020;
      --card: #121a30;
      --border: #223055;
      --text: #e6ecf8;
      --muted: #8b9bb8;
      --blue: #2f80ff;
      --violet: #7c5cff;
      --green: #22c55e;
      --amber: #f59e0b;
      --red: #ef4444;
    }
    * { box-sizing: border-box; font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif; }
    body { margin: 0; background: var(--bg); color: var(--text); padding: 24px; }
    .container { max-width: 920px; margin: 0 auto; display: grid; gap: 16px; }
    .header { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; }
    .title { font-size: 24px; font-weight: 700; letter-spacing: -0.02em; }
    .badge { padding: 6px 12px; border-radius: 999px; font-size: 13px; font-weight: 600; background: #1a2544; border: 1px solid var(--border); }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 16px; }
    .card { background: var(--card); border: 1px solid var(--border); border-radius: 14px; padding: 18px; }
    .label { color: var(--muted); font-size: 12px; text-transform: uppercase; letter-spacing: 0.08em; }
    .value { font-size: 28px; font-weight: 700; margin-top: 6px; }
    .controls { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 12px; }
    button {
      background: #1c284a; color: var(--text); border: 1px solid var(--border);
      padding: 10px 14px; border-radius: 10px; cursor: pointer; font-weight: 600;
    }
    button:hover { border-color: var(--blue); }
    button.primary { background: var(--blue); border-color: var(--blue); color: #fff; }
    button.violet { background: var(--violet); border-color: var(--violet); color: #fff; }
    .shelf { display: grid; grid-template-columns: repeat(5, 1fr); gap: 10px; margin-top: 14px; }
    .can {
      height: 54px; border-radius: 10px; display: flex; align-items: center; justify-content: center;
      font-weight: 700; font-size: 13px; border: 1px solid var(--border);
    }
    .can.filled { background: linear-gradient(180deg, #2f80ff33, #7c5cff33); border-color: var(--blue); color: #fff; }
    .can.empty { background: #0d1427; color: #3a4a70; border-style: dashed; }
    .log { max-height: 220px; overflow-y: auto; font-family: ui-monospace, Consolas, monospace; font-size: 12px; display: grid; gap: 6px; margin-top: 10px; }
    .log-item { padding: 8px 10px; border-radius: 8px; background: #0d1427; border: 1px solid #1b2645; }
    input[type="number"] {
      background: #0d1427; color: var(--text); border: 1px solid var(--border);
      border-radius: 8px; padding: 8px 10px; width: 80px;
    }
  </style>
</head>
<body>
  <div class="container">
    <div class="header">
      <div>
        <div class="title">Stockly Local Server</div>
        <div id="endpoints" style="color: var(--muted); font-size: 13px; margin-top: 4px;">Loading network info...</div>
      </div>
      <div id="wsStatus" class="badge">Connecting...</div>
    </div>

    <div class="grid">
      <div class="card">
        <div class="label">Product &amp; Stock</div>
        <div class="value" id="qtyValue">-- / 10 cans</div>
        <div id="statusText" style="margin-top: 6px; font-weight: 600;">--</div>
      </div>
      <div class="card">
        <div class="label">Measured Weight</div>
        <div class="value" id="weightValue">-- g</div>
        <div id="modeText" style="color: var(--muted); margin-top: 6px; font-size: 13px;">Mode: --</div>
      </div>
      <div class="card">
        <div class="label">Reorder Threshold</div>
        <div class="value" id="thresholdValue">-- cans</div>
        <div class="controls">
          <input id="thresholdInput" type="number" min="1" max="9" value="3" />
          <button onclick="setThreshold()">Update</button>
        </div>
      </div>
    </div>

    <div class="card">
      <div class="label">Shelf Visualization (Soft Drinks)</div>
      <div class="shelf" id="shelf"></div>
      <div class="controls" style="margin-top: 18px;">
        <button onclick="post('/api/inventory/decrease')">-1 Can (Sell)</button>
        <button onclick="post('/api/inventory/increase')">+1 Can</button>
        <button class="primary" onclick="post('/api/inventory/restock')">Restock (10)</button>
        <button class="violet" id="pauseBtn" onclick="post('/api/simulator/toggle')">Pause Simulation</button>
        <button onclick="post('/api/inventory/reset')">Reset</button>
      </div>
    </div>

    <div class="card">
      <div class="label">Stock Events</div>
      <div class="log" id="eventLog"></div>
    </div>
  </div>

  <script>
    const statusColors = {
      'Normal': '#22c55e',
      'Low Stock': '#f59e0b',
      'Critical': '#ef4444',
      'Out of Stock': '#ef4444'
    };

    function renderState(s) {
      document.getElementById('qtyValue').textContent = s.quantity + ' / ' + s.maxCapacity + ' cans';
      const st = document.getElementById('statusText');
      st.textContent = s.status;
      st.style.color = statusColors[s.status] || '#e6ecf8';
      document.getElementById('weightValue').textContent = s.totalWeightGrams + ' g';
      document.getElementById('modeText').textContent = 'Mode: ' + s.mode + ' (' + s.sensorStatus + ')';
      document.getElementById('thresholdValue').textContent = s.reorderThreshold + ' cans';
      document.getElementById('thresholdInput').value = s.reorderThreshold;
      document.getElementById('pauseBtn').textContent = s.simulationPaused ? 'Resume Simulation' : 'Pause Simulation';

      const shelf = document.getElementById('shelf');
      shelf.innerHTML = '';
      for (let i = 1; i <= s.maxCapacity; i++) {
        const div = document.createElement('div');
        div.className = 'can ' + (i <= s.quantity ? 'filled' : 'empty');
        div.textContent = i <= s.quantity ? '300g' : 'Empty';
        shelf.appendChild(div);
      }
    }

    function addEventLog(ev) {
      const log = document.getElementById('eventLog');
      const item = document.createElement('div');
      item.className = 'log-item';
      item.textContent = '[' + new Date(ev.timestamp).toLocaleTimeString() + '] ' + ev.status.toUpperCase() + ': ' + ev.message;
      log.prepend(item);
    }

    async function post(url, body) {
      await fetch(url, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: body ? JSON.stringify(body) : '{}'
      });
    }

    function setThreshold() {
      const val = Number(document.getElementById('thresholdInput').value);
      post('/api/inventory/threshold', { threshold: val });
    }

    fetch('/health').then(r => r.json()).then(h => {
      const ips = (h.addresses || []).map(a => a.address + ':' + h.port).join(' | ');
      document.getElementById('endpoints').textContent = 'LAN: ' + (ips || 'localhost:' + h.port) + ' • Clients: ' + h.wsClients;
    });

    fetch('/api/events').then(r => r.json()).then(d => {
      (d.events || []).slice().reverse().forEach(addEventLog);
    });

    function connectWs() {
      const proto = location.protocol === 'https:' ? 'wss:' : 'ws:';
      const ws = new WebSocket(proto + '//' + location.host + '/ws');
      const badge = document.getElementById('wsStatus');
      ws.onopen = () => { badge.textContent = 'Live WebSocket'; badge.style.color = '#22c55e'; };
      ws.onmessage = (msg) => {
        const payload = JSON.parse(msg.data);
        if (payload.data) renderState(payload.data);
        if (payload.type === 'stock_event' && payload.event) addEventLog(payload.event);
      };
      ws.onclose = () => {
        badge.textContent = 'Reconnecting...';
        badge.style.color = '#f59e0b';
        setTimeout(connectWs, 2000);
      };
    }
    connectWs();
  </script>
</body>
</html>`;
}
