// Verifica o WebSocket /ws/state: deve receber "topology" e "state" em até 10 s. Requer Node >= 22.
const base = (process.argv[2] ?? 'http://localhost:7070').replace(/^http/, 'ws');
const ws = new WebSocket(`${base}/ws/state`);
const seen = new Set();
const timer = setTimeout(() => { console.error('timeout; recebidos:', [...seen]); process.exit(1); }, 10000);
ws.onmessage = (ev) => {
  const msg = JSON.parse(ev.data);
  seen.add(msg.type);
  if (msg.type === 'state' && typeof msg.data?.tick !== 'number') { console.error('state sem tick'); process.exit(1); }
  if (seen.has('topology') && seen.has('state')) { clearTimeout(timer); ws.close(); process.exit(0); }
};
ws.onerror = (e) => { console.error('erro no WebSocket:', e.message ?? e); process.exit(1); };
