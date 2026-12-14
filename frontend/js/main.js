// Ponto de entrada do frontend: conecta API ↔ globo 3D ↔ painéis.

import { api, subscribe } from './api.js';
import { Globe } from './globe.js';
import * as ui from './ui.js';

const $ = (id) => document.getElementById(id);
const globe = new Globe($('globe'));
let tickMs = 250;
let topologyLoaded = false;

function setConn(mode) {
  const el = $('conn');
  el.className = `conn ${mode}`;
  el.textContent = { ws: 'WebSocket', poll: 'polling REST', off: 'desconectado' }[mode];
}

let chemistryReady = false;
function onTopology(topo) {
  globe.setTopology(topo);
  topologyLoaded = true;
  if (!chemistryReady) {
    chemistryReady = true;
    api.processes().then((p) => ui.initChemistry(p, api.refine)).catch(() => { chemistryReady = false; });
  }
}

function onState(state) {
  if (!topologyLoaded) return;
  $('tick').textContent = state.tick;
  globe.update(state, tickMs);
  ui.renderMarkets(state.markets);
  ui.renderStats(state);
  ui.renderEvents(state.recentEvents);
  ui.renderBlockades(state.blockades, removeBlockade);
  ui.renderRelations(state, toggleEmbargo);
  $('btn-start').disabled = state.running;
  $('btn-pause').disabled = !state.running;
}

const guard = (fn) => async (...args) => {
  try { return await fn(...args); }
  catch (e) { console.error(e); alert(`Erro na API: ${e.message}`); }
};

const removeBlockade = guard(async (id) => { await api.delBlockade(id); });

const toggleEmbargo = guard(async (a, b, embargo) => {
  await api.setRelation(a, b, embargo ? { embargo: true, relation: -0.8 } : { embargo: false, relation: 0.1 });
});

// ---- controles
$('btn-start').onclick = guard(() => api.start());
$('btn-pause').onclick = guard(() => api.pause());
$('btn-step').onclick = guard(async () => onState(await api.step(1)));
$('btn-step30').onclick = guard(async () => onState(await api.step(30)));
$('btn-reset').onclick = guard(async () => {
  await api.reset(Number($('seed').value));
  onState(await api.state());
});
$('speed').oninput = (e) => { $('speed-label').textContent = `${e.target.value} ms/dia`; };
$('speed').onchange = guard(async (e) => {
  const r = await api.speed(Number(e.target.value));
  tickMs = r.tickMillis;
});

$('btn-blockmode').onclick = () => {
  const on = !globe.blockMode;
  globe.setBlockMode(on);
  $('btn-blockmode').classList.toggle('active', on);
};
globe.on('pickGlobe', guard(async ({ lat, lon }) => {
  await api.addBlockade({
    name: `Manual ${lat.toFixed(1)}°, ${lon.toFixed(1)}°`,
    lat, lon, radiusKm: Number($('block-radius').value), ttl: -1,
  });
}));
globe.on('hover', ({ hit, x, y }) => ui.showTooltip(hit, x, y));

// ---- gavetas no celular
document.querySelectorAll('.drawer-toggle').forEach((btn) => {
  btn.onclick = () => {
    const panel = $(btn.dataset.panel);
    const open = !panel.classList.contains('open');
    document.querySelectorAll('.panel').forEach((p) => p.classList.remove('open'));
    panel.classList.toggle('open', open);
  };
});

// ---- boot
(async function boot() {
  try {
    const [topo, state] = await Promise.all([api.world(), api.state()]);
    onTopology(topo);
    onState(state);
  } catch (e) {
    console.warn('API indisponível no boot; aguardando WebSocket/polling…', e);
  }
  subscribe({ onTopology, onState, onStatus: setConn });
})();

// exposto para depuração no console do navegador
window.geochem = { api, globe, onState };
