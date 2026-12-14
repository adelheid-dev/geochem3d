// Painéis HTML: mercados, indicadores, eventos, bloqueios, matriz de relações, laboratório de refino.

const $ = (id) => document.getElementById(id);
const fmt = (v, d = 0) => Number(v).toLocaleString('pt-BR', { minimumFractionDigits: d, maximumFractionDigits: d });

const EVENT_LABEL = {
  EMBARGO: 'Embargo', EMBARGO_LIFTED: 'Fim de embargo', BLOCKADE: 'Bloqueio',
  BLOCKADE_CLEARED: 'Desbloqueio', SHIP_HELD: 'Navio retido', PRICE_SHOCK: 'Preço', INFO: 'Info',
};

export function renderMarkets(markets) {
  const root = $('markets');
  if (root.childElementCount !== markets.length) {
    root.innerHTML = markets.map((m) => `
      <div class="market" data-metal="${m.metal}">
        <span class="sym">${m.metal}</span><canvas width="300" height="56"></canvas>
        <span class="px"></span>
      </div>`).join('');
  }
  for (const m of markets) {
    const row = root.querySelector(`[data-metal="${m.metal}"]`);
    const chg = (m.price / m.basePrice - 1) * 100;
    row.querySelector('.px').innerHTML =
      `${fmt(m.price)}<small class="${chg >= 0 ? 'up' : 'down'}">${chg >= 0 ? '+' : ''}${fmt(chg, 1)}% vs base</small>` +
      `<small class="muted">oferta ${fmt(m.supplyIndex * 100)}%</small>`;
    sparkline(row.querySelector('canvas'), m.history, m.basePrice);
  }
}

function sparkline(canvas, data, base) {
  const g = canvas.getContext('2d');
  const w = canvas.width, h = canvas.height;
  g.clearRect(0, 0, w, h);
  if (data.length < 2) return;
  const min = Math.min(...data, base), max = Math.max(...data, base);
  const y = (v) => h - 4 - ((v - min) / (max - min || 1)) * (h - 8);
  g.strokeStyle = 'rgba(125,139,163,0.5)';
  g.setLineDash([4, 4]);
  g.beginPath(); g.moveTo(0, y(base)); g.lineTo(w, y(base)); g.stroke();
  g.setLineDash([]);
  g.strokeStyle = data.at(-1) >= base ? '#ff3b5c' : '#7cf29a';
  g.lineWidth = 2;
  g.beginPath();
  data.forEach((v, i) => {
    const x = (i / (data.length - 1)) * w;
    i ? g.lineTo(x, y(v)) : g.moveTo(x, y(v));
  });
  g.stroke();
}

export function renderStats(s) {
  const st = s.stats;
  const rows = [
    ['Navios no mar', st.shipsAtSea],
    ['Navios retidos', st.shipsHeld],
    ['Embargos ativos', st.activeEmbargoes],
    ['Bloqueios ativos', st.activeBlockades],
    ['Entregas', fmt(st.shipsDelivered)],
    ...Object.entries(st.metalProducedKt).map(([k, v]) => [`${k} produzido`, `${fmt(v / 1000, 2)} Mt`]),
    ['Energia de refino', `${fmt(st.totalEnergyMWh / 1e6, 2)} TWh`],
    ['CO₂ estequiométrico', `${fmt(st.totalCo2Kt / 1000, 2)} Mt`],
    ['Custo do tick', `${fmt(st.stepMicros, 0)} µs`],
  ];
  $('stats').innerHTML = rows.map(([k, v]) => `<dt>${k}</dt><dd>${v}</dd>`).join('');
}

export function renderEvents(events) {
  const sig = events.length ? `${events.at(-1).tick}:${events.length}:${events.at(-1).message}` : '';
  if (sig === renderEvents._sig) return;
  renderEvents._sig = sig;
  $('events').innerHTML = [...events].reverse().map((e) => `
    <li><span class="t">${e.tick}</span><span class="grow ${e.type}" title="${EVENT_LABEL[e.type] ?? e.type}">${escapeHtml(e.message)}</span></li>`).join('');
}

export function renderBlockades(blockades, onRemove) {
  const root = $('blockades');
  const sig = blockades.map((b) => `${b.id}:${b.ttl}`).join('|');
  if (sig === root.dataset.sig) return;
  root.dataset.sig = sig;
  root.innerHTML = blockades.length ? blockades.map((b) => `
    <li><span class="grow">${escapeHtml(b.name)} <small style="color:var(--muted)">${fmt(b.radiusKm)} km · ${b.ttl < 0 ? '∞' : b.ttl + ' d'}</small></span>
    <button data-id="${b.id}" title="Remover">✕</button></li>`).join('')
    : '<li style="color:var(--muted)">Nenhum bloqueio ativo</li>';
  root.querySelectorAll('button[data-id]').forEach((btn) => btn.onclick = () => onRemove(btn.dataset.id));
}

/** Matriz de relações: cor = relação (−1 vermelho … +1 verde), número = tarifa %. */
export function renderRelations(state, onToggle) {
  const codes = state.nations.map((n) => n.code);
  const idx = new Map(state.relations.map((r) => [`${r.from}>${r.to}`, r]));
  const sig = state.relations.map((r) => `${r.relation.toFixed(2)}${r.embargo ? 'E' : ''}${r.pinned ? 'P' : ''}`).join('');
  const root = $('relations');
  if (sig === root.dataset.sig) return;
  root.dataset.sig = sig;

  let html = '<table><tr><th></th>' + codes.map((c) => `<th>${c}</th>`).join('') + '</tr>';
  for (const a of codes) {
    html += `<tr><th>${a}</th>`;
    for (const b of codes) {
      if (a === b) { html += '<td class="self"></td>'; continue; }
      const r = idx.get(`${a}>${b}`);
      const bg = relationColor(r.relation);
      const cls = [r.embargo ? 'emb' : '', r.pinned ? 'pin' : ''].join(' ');
      html += `<td class="${cls}" style="background:${bg}" data-a="${a}" data-b="${b}" data-emb="${r.embargo}"
        title="${a}→${b}  relação ${r.relation.toFixed(2)}  tarifa ${(r.tariff * 100).toFixed(1)}%${r.embargo ? '  EMBARGO' : ''}${r.pinned ? '  (fixada)' : ''}">${Math.round(r.tariff * 100)}</td>`;
    }
    html += '</tr>';
  }
  root.innerHTML = html + '</table>';
  root.querySelectorAll('td[data-a]').forEach((td) =>
    td.onclick = () => onToggle(td.dataset.a, td.dataset.b, td.dataset.emb !== 'true'));
}

function relationColor(r) {
  // interpola vermelho (−1) → cinza (0) → verde (+1)
  const t = (r + 1) / 2;
  const red = [255, 59, 92], mid = [60, 70, 90], green = [60, 200, 120];
  const [a, b, k] = t < 0.5 ? [red, mid, t / 0.5] : [mid, green, (t - 0.5) / 0.5];
  const c = a.map((v, i) => Math.round(v + (b[i] - v) * k));
  return `rgba(${c[0]},${c[1]},${c[2]},0.75)`;
}

export function initChemistry(processes, onRefine) {
  const sel = $('chem-process');
  sel.innerHTML = processes.map((p) => `<option value="${p.id}">${p.metal} — ${p.name}</option>`).join('');
  const describe = () => {
    const p = processes.find((x) => x.id === sel.value);
    $('chem-out').textContent =
      `${p.reaction}\n` +
      `T = ${p.operatingTempK} K   ΔH = ${p.deltaH_kJ} kJ   ΔS = ${p.deltaS_JK} J/K\n` +
      `ΔG(T) = ${p.gibbs_kJ.toFixed(1)} kJ → ${p.spontaneous ? 'espontânea' : p.electrolytic ? 'eletrólise necessária' : 'não espontânea'}\n` +
      (Number.isFinite(p.crossoverTempK) && p.crossoverTempK > 0 ? `T(ΔG=0) = ${p.crossoverTempK.toFixed(0)} K\n` : '') +
      `Fator estequiométrico = ${p.stoichiometricFactor.toFixed(4)} t ${p.metal}/t ${p.feedMineral}`;
  };
  sel.onchange = describe;
  describe();
  $('btn-refine').onclick = async () => {
    try {
      const r = await onRefine({
        processId: sel.value,
        oreTonnes: +$('chem-ore').value,
        oreGrade: +$('chem-grade').value,
        targetPurity: +$('chem-purity').value,
      });
      const by = Object.entries(r.byproductsTonnes).map(([k, v]) => `${k} ${fmt(v, 1)} t`).join(', ');
      $('chem-out').textContent =
        `Passes de refino: ${r.passes}   Pureza: ${(r.purity * 100).toFixed(4)}%\n` +
        `Metal teórico: ${fmt(r.theoreticalMetalTonnes, 1)} t\n` +
        `Metal contido: ${fmt(r.containedMetalTonnes, 1)} t\n` +
        `Produto: ${fmt(r.productTonnes, 1)} t ${r.feasible ? '' : '(INVIÁVEL: ΔG ≥ 0)'}\n` +
        `ΔG: ${r.gibbs_kJ.toFixed(1)} kJ/mol   Energia: ${fmt(r.energyMWh, 1)} MWh` +
        (r.electricMWh > 0 ? ` (elétrica ${fmt(r.electricMWh, 1)})` : '') +
        `\nSubprodutos: ${by}`;
    } catch (e) {
      $('chem-out').textContent = 'Erro: ' + e.message;
    }
  };
}

export function showTooltip(hit, x, y) {
  const tip = $('tooltip');
  if (!hit) { tip.hidden = true; return; }
  let html = '';
  const d = hit.data;
  if (hit.kind === 'facility') {
    const s = hit.state;
    html = `<b>${escapeHtml(d.name)}</b><br>${d.type === 'MINE' ? 'Mina' : 'Refinaria'} · ${d.nation} · ${d.processId}`;
    if (d.type === 'REFINERY') html += `<br>Pureza-alvo ${(d.targetPurity * 100).toFixed(2)}%`;
    if (s) html += d.type === 'MINE'
      ? `<br>Pátio: ${fmt(s.stockpileKt, 0)} kt`
      : `<br>Produção: ${fmt(s.outputKt, 0)} kt · CO₂ ${fmt(s.co2Kt, 0)} kt`;
  } else if (hit.kind === 'route') {
    const s = hit.state;
    html = `<b>${d.id}</b><br>${fmt(d.lengthKm)} km` +
      (s ? `<br>Status: ${s.status}${s.reason ? ' (' + escapeHtml(s.reason) + ')' : ''} · tarifa ${(s.tariff * 100).toFixed(1)}%` : '');
  } else if (hit.kind === 'blockade') {
    html = `<b>${escapeHtml(d.name)}</b><br>Raio ${fmt(d.radiusKm)} km · ${d.ttl < 0 ? 'permanente' : d.ttl + ' dias restantes'}`;
  } else return showTooltip(null);
  tip.innerHTML = html;
  tip.hidden = false;
  tip.style.left = `${x + 14}px`;
  tip.style.top = `${y + 14}px`;
}

function escapeHtml(s) {
  return String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
