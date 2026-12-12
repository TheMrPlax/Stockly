import { createStocklyServer } from './server.js';
import { getLocalIPv4Addresses } from './networkInfo.js';

const PORT = Number(process.env.PORT ?? 8080);
const HOST = process.env.HOST ?? '0.0.0.0';

const server = createStocklyServer({ port: PORT, host: HOST });

server.engine.on('stock_event', (event) => {
  console.log(`[EVENT] ${event.status.toUpperCase()} | ${event.message} (qty=${event.quantity})`);
});

const { port } = await server.start();
const addresses = getLocalIPv4Addresses();

console.log('====================================================');
console.log('  STOCKLY LOCAL INVENTORY SERVER');
console.log('====================================================');
console.log(`  Listening on : ${HOST}:${port}`);
if (addresses.length > 0) {
  console.log('  Local Wi-Fi / LAN Addresses (use in Android app):');
  for (const addr of addresses) {
    console.log(`    - [${addr.interfaceName}] http://${addr.address}:${port}`);
    console.log(`      WebSocket: ws://${addr.address}:${port}/ws`);
  }
} else {
  console.log(`  Local URL    : http://localhost:${port}`);
}
console.log(`  Health Check : http://localhost:${port}/health`);
console.log(`  Web Console  : http://localhost:${port}/`);
console.log('====================================================');

const shutdown = async () => {
  console.log('\nShutting down Stockly Server...');
  await server.stop();
  process.exit(0);
};

process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);
