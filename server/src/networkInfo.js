import os from 'node:os';

export function getLocalIPv4Addresses() {
  const interfaces = os.networkInterfaces();
  const addresses = [];

  for (const [name, ifaceList] of Object.entries(interfaces)) {
    if (!ifaceList) continue;
    for (const iface of ifaceList) {
      if (iface.family === 'IPv4' && !iface.internal) {
        addresses.push({
          interfaceName: name,
          address: iface.address,
        });
      }
    }
  }

  // Prefer Wi-Fi / Ethernet over virtual adapters (vEthernet, WSL, VirtualBox, etc.)
  addresses.sort((a, b) => {
    const score = (name) => {
      const lower = name.toLowerCase();
      if (lower.includes('wi-fi') || lower.includes('wifi') || lower.includes('wlan')) return 0;
      if (lower.includes('ethernet') && !lower.includes('vethernet')) return 1;
      if (lower.includes('vethernet') || lower.includes('virtual') || lower.includes('wsl') || lower.includes('hyper-v')) return 3;
      return 2;
    };
    return score(a.interfaceName) - score(b.interfaceName);
  });

  return addresses;
}
