// Cliente da API GeoChem3D: REST + WebSocket com fallback para polling.

/**
 * Base da API:
 *  - ?api=http://host:porta  na URL tem prioridade
 *  - se servido pelo próprio backend (mesma origem), usa caminhos relativos
 *  - caso contrário (file://, Live Server, Vite...), assume http://localhost:7070
 */
function resolveBase() {
  const override = new URLSearchParams(location.search).get('api');
  if (override) return override.replace(/\/$/, '');
  // Servidores de desenvolvimento comuns (Live Server, Vite, etc.) não têm a API: usa o backend padrão
  const devPorts = ['5500', '5173', '3000', '8000', '63342'];
  if (location.protocol.startsWith('http') && !devPorts.includes(location.port)) return ''; // servido pelo backend
  return 'http://localhost:7070';
}

export const API_BASE = resolveBase();

async function request(method, path, body) {
  const res = await fetch(API_BASE + path, {
    method,
    headers: body ? { 'Content-Type': 'application/json' } : undefined,
    body: body ? JSON.stringify(body) : undefined,
  });
  if (res.status === 204) return null;
  const data = await res.json().catch(() => null);
  if (!res.ok) throw new Error(data?.error ?? `HTTP ${res.status}`);
  return data;
}

export const api = {
  world:      ()             => request('GET', '/api/world'),
  state:      ()             => request('GET', '/api/state'),
  start:      ()             => request('POST', '/api/sim/start'),
  pause:      ()             => request('POST', '/api/sim/pause'),
  step:       (n = 1)        => request('POST', `/api/sim/step?n=${n}`),
  speed:      (ms)           => request('POST', `/api/sim/speed?ms=${ms}`),
  reset:      (seed)         => request('POST', '/api/sim/reset', { seed }),
  addBlockade:(b)            => request('POST', '/api/blockades', b),
  delBlockade:(id)           => request('DELETE', `/api/blockades/${encodeURIComponent(id)}`),
  setRelation:(a, b, body)   => request('PUT', `/api/relations/${a}/${b}`, body),
  processes:  ()             => request('GET', '/api/chemistry/processes'),
  refine:     (body)         => request('POST', '/api/chemistry/refine', body),
};

/**
 * Assina o estado da simulação. Tenta WebSocket; após falhas repetidas, cai para polling.
 * @param {{onTopology:Function,onState:Function,onStatus:Function}} handlers
 */
export function subscribe({ onTopology, onState, onStatus }) {
  let ws = null;
  let failures = 0;
  let pollTimer = null;
  let stopped = false;

  const wsUrl = (() => {
    const base = API_BASE || `${location.protocol}//${location.host}`;
    return base.replace(/^http/, 'ws') + '/ws/state';
  })();

  function startPolling() {
    if (pollTimer) return;
    onStatus('poll');
    const loop = async () => {
      try { onState(await api.state()); onStatus('poll'); }
      catch { onStatus('off'); }
      if (!stopped) pollTimer = setTimeout(loop, 1000);
    };
    loop();
  }

  function connect() {
    if (stopped) return;
    try { ws = new WebSocket(wsUrl); } catch { failures++; return retry(); }
    ws.onopen = () => {
      failures = 0;
      if (pollTimer) { clearTimeout(pollTimer); pollTimer = null; }
      onStatus('ws');
    };
    ws.onmessage = (ev) => {
      const msg = JSON.parse(ev.data);
      if (msg.type === 'topology') onTopology(msg.data);
      else if (msg.type === 'state') onState(msg.data);
    };
    ws.onclose = () => { failures++; retry(); };
    ws.onerror = () => ws.close();
  }

  function retry() {
    if (stopped) return;
    if (failures >= 3) startPolling();
    setTimeout(connect, Math.min(10000, 500 * 2 ** failures));
  }

  connect();
  return () => { stopped = true; ws?.close(); clearTimeout(pollTimer); };
}
