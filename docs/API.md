# Referência da API

- **Base:** `http://localhost:7070` (ou a porta passada em `--port`)
- **Formato:** JSON (UTF-8). CORS liberado para qualquer origem.
- **Erros:** `400 {"error": "mensagem"}` para entrada inválida e `404` para recurso inexistente.
- **Coordenadas:** `pos: [x, y, z]` no **globo unitário** (raio 1, Y para cima), prontas para o Three.js; `lat`/`lon` em graus.
- **Unidades:** massas em **kt** no estado da simulação e em **t** no endpoint de refino; energia em MWh; preços em US$/t.

> ⚠️ A API não tem autenticação e foi feita para uso local. Não a exponha publicamente sem um proxy com autenticação.

---

## Sumário

| Método | Caminho | Descrição |
|---|---|---|
| GET | [`/api/health`](#get-apihealth) | Status do servidor |
| GET | [`/api/world`](#get-apiworld) | Topologia estática |
| GET | [`/api/state`](#get-apistate) | Estado do tick atual |
| GET | [`/api/config`](#get-apiconfig) | Parâmetros da simulação |
| GET | [`/api/events`](#get-apievents) | Eventos desde um tick |
| POST | [`/api/sim/start`, `/api/sim/pause`](#post-apisimstart--pause) | Liga ou desliga o loop |
| POST | [`/api/sim/step`](#post-apisimstep) | Avança N ticks |
| POST | [`/api/sim/speed`](#post-apisimspeed) | Intervalo entre ticks |
| POST | [`/api/sim/reset`](#post-apisimreset) | Reinicia, opcionalmente com nova seed |
| POST | [`/api/blockades`](#post-apiblockades) | Cria zona de bloqueio |
| DELETE | [`/api/blockades/{id}`](#delete-apiblockadesid) | Remove zona de bloqueio |
| PUT | [`/api/relations/{A}/{B}`](#put-apirelationsab) | Ajusta relação, tarifa ou embargo |
| GET | [`/api/trade/path`](#get-apitradepath) | Melhor rota comercial (Dijkstra) |
| GET | [`/api/chemistry/processes`](#get-apichemistryprocesses) | Catálogo de processos |
| POST | [`/api/chemistry/refine`](#post-apichemistryrefine) | Calcula um lote de refino |
| WS | [`/ws/state`](#websocket-wsstate) | Estado enviado a cada tick |

---

## Simulação

### `GET /api/health`

```bash
curl localhost:7070/api/health
```
```json
{ "status": "ok", "tick": 128, "running": true, "clients": 1 }
```

### `GET /api/world`

Topologia estática. Busque **uma vez** ao abrir o cliente.

```json
{
  "nations":     [{ "code": "BRA", "name": "Brasil", "lat": -14.2, "lon": -51.9, "pos": [0.598, -0.245, 0.762] }],
  "facilities":  [{ "id": "CARAJAS", "name": "Carajás (Fe)", "type": "MINE", "nation": "BRA",
                    "processId": "FE_BLAST", "lat": -6.07, "lon": -50.17, "pos": [...], "targetPurity": 0.0 }],
  "routes":      [{ "id": "CARAJAS->BAOSHAN", "mine": "CARAJAS", "refinery": "BAOSHAN",
                    "lengthKm": 17482.3, "arc": [[x,y,z], "... 65 pontos ..."] }],
  "chokepoints": [{ "name": "Estreito de Malaca", "lat": 2.5, "lon": 101.5, "pos": [...] }]
}
```

### `GET /api/state`

Estado dinâmico (`WorldState`), o mesmo objeto enviado pelo WebSocket.

```json
{
  "tick": 120, "running": true, "seed": 42,
  "ships":      [{ "id": "S58", "route": "CARAJAS->BAOSHAN", "progress": 0.42, "status": "SAILING",
                   "cargoKt": 180.0, "pos": [0.71, 0.12, -0.69] }],
  "routes":     [{ "id": "CARAJAS->BAOSHAN", "status": "OPEN", "reason": null, "tariff": 0.04 }],
  "blockades":  [{ "id": "B3", "name": "Estreito de Malaca", "lat": 2.5, "lon": 101.5, "radiusKm": 600,
                   "radiusUnit": 0.094, "pos": [...], "ttl": 20, "manual": false }],
  "nations":    [{ "code": "BRA", "stability": 0.71 }],
  "relations":  [{ "from": "BRA", "to": "CHN", "relation": 0.38, "tariff": 0.04, "embargo": false, "pinned": false }],
  "facilities": [{ "id": "BAOSHAN", "stockpileKt": 0, "outputKt": 1520.4, "energyMWh": 812345.2, "co2Kt": 1702.3 }],
  "markets":    [{ "metal": "Cu", "price": 9600.5, "basePrice": 9500, "supplyIndex": 0.97, "history": [9500, 9512.3, "..."] }],
  "stats":      { "shipsAtSea": 18, "shipsHeld": 2, "activeEmbargoes": 1, "activeBlockades": 1, "shipsDelivered": 160,
                  "metalProducedKt": { "Fe": 6270.1, "Cu": 150.2, "Al": 1460.0, "Zn": 180.4 },
                  "totalEnergyMWh": 28770000.0, "totalCo2Kt": 9160.0, "stepMicros": 180.2 },
  "recentEvents": [{ "tick": 118, "type": "BLOCKADE", "message": "Bloqueio em Estreito de Malaca (raio 600 km, 20 dias)" }]
}
```

| Campo | Valores |
|---|---|
| `ships[].status` | `SAILING`, `HELD` (retido por bloqueio) |
| `routes[].status` | `OPEN`, `EMBARGO`, `BLOCKADE` (`reason` diz o motivo) |
| `blockades[].ttl` | dias restantes; `-1` = permanente |
| `markets[].supplyIndex` | oferta suavizada ÷ oferta nominal (1,0 = normal) |
| `markets[].history` | últimos 240 preços |
| `recentEvents[].type` | `EMBARGO`, `EMBARGO_LIFTED`, `BLOCKADE`, `BLOCKADE_CLEARED`, `SHIP_HELD`, `PRICE_SHOCK`, `INFO` |

### `GET /api/config`

Parâmetros da simulação (`SimConfig`): `seed`, `tickMillis`, `shipSpeedKmPerTick`, `relationVolatility`, `relationReversion`, `stabilityVolatility`, `blockadeRate`, `priceVolatility`, `embargoOn`, `embargoOff`.

### `GET /api/events`

```bash
curl "localhost:7070/api/events?since=100"     # eventos com tick > 100 (buffer dos últimos 500)
```

### `POST /api/sim/start` · `/pause`

```bash
curl -X POST localhost:7070/api/sim/start      # → {"running": true}
curl -X POST localhost:7070/api/sim/pause      # → {"running": false}
```

### `POST /api/sim/step`

Avança `n` ticks (1–10000) e devolve o `WorldState` final.

```bash
curl -X POST "localhost:7070/api/sim/step?n=365"
```

### `POST /api/sim/speed`

```bash
curl -X POST "localhost:7070/api/sim/speed?ms=100"   # → {"tickMillis": 100}  (mínimo 10)
```

### `POST /api/sim/reset`

```bash
curl -X POST localhost:7070/api/sim/reset -H "Content-Type: application/json" -d '{"seed": 2026}'
# → {"seed": 2026, "tick": 0}       (corpo opcional; sem ele, mantém a seed atual)
```

---

## Geopolítica

### `POST /api/blockades`

| Campo | Tipo | Obrigatório | Regra |
|---|---|:-:|---|
| `lat` | número | ✔ | −90 a 90 |
| `lon` | número | ✔ | −180 a 180 |
| `radiusKm` | número | ✔ | 0 < r ≤ 5000 |
| `name` | texto | | padrão: "Bloqueio manual" |
| `ttl` | inteiro | | dias de duração; `-1` (padrão) = permanente |

```bash
curl -X POST localhost:7070/api/blockades -H "Content-Type: application/json" \
     -d '{"name":"Ormuz","lat":26.6,"lon":56.3,"radiusKm":900,"ttl":60}'
```
```json
{ "id": "B7", "name": "Ormuz", "lat": 26.6, "lon": 56.3, "radiusKm": 900.0, "radiusUnit": 0.141265,
  "pos": [0.494, 0.448, -0.745], "ttl": 60, "manual": true }
```
→ **201 Created**. As rotas que cruzam a zona passam a `BLOCKADE` imediatamente.

### `DELETE /api/blockades/{id}`

```bash
curl -X DELETE localhost:7070/api/blockades/B7      # 204 No Content  |  404 se não existir
```

### `PUT /api/relations/{A}/{B}`

Aplica **nos dois sentidos** (A→B e B→A). Todos os campos são opcionais.

| Campo | Tipo | Efeito |
|---|---|---|
| `relation` | −1 a 1 | hostilidade ↔ aliança |
| `tariff` | 0 a 1 | tarifa ad valorem |
| `embargo` | booleano | bloqueia todo o comércio |
| `pinned` | booleano (padrão `true`) | se `true`, a dinâmica estocástica não altera mais esta relação |

```bash
# Embargo China ↔ Austrália
curl -X PUT localhost:7070/api/relations/CHN/AUS -H "Content-Type: application/json" -d '{"embargo":true}'

# Devolver a relação à dinâmica aleatória
curl -X PUT localhost:7070/api/relations/CHN/AUS -H "Content-Type: application/json" \
     -d '{"embargo":false,"relation":0.1,"pinned":false}'
```

Códigos válidos: `BRA`, `CHL`, `AUS`, `CHN`, `USA`, `DEU`, `SAU`, `KOR`.

### `GET /api/trade/path`

```bash
curl "localhost:7070/api/trade/path?from=AUS&to=CHN"
# → {"path": ["AUS", "CHN"]}             caminho direto
# → {"path": ["AUS", "KOR", "CHN"]}      triangulação, se houver embargo direto
# → {"path": []}                         inalcançável
```

---

## Química

### `GET /api/chemistry/processes`

```json
[{ "id": "AL_HALL", "name": "Hall-Héroult (eletrólise de alumina)", "metal": "Al", "feedMineral": "Al2O3",
   "reaction": "2Al2O3 + 3C → 4Al + 3CO2", "operatingTempK": 1233.0, "deltaH_kJ": 2170.9, "deltaS_JK": 635.7,
   "gibbs_kJ": 1387.08, "crossoverTempK": 3415.1, "spontaneous": false, "electrolytic": true,
   "stoichiometricFactor": 0.5293, "basePurity": 0.997 }]
```

IDs: `FE_BLAST`, `CU_SMELT`, `AL_HALL`, `ZN_CARBO`.

### `POST /api/chemistry/refine`

| Campo | Regra |
|---|---|
| `processId` | um dos IDs acima |
| `oreTonnes` | ≥ 0 |
| `oreGrade` | fração do mineral no minério, 0 < g ≤ 1 |
| `targetPurity` | 0 < p < 1; no máximo 12 passes de refino |

```bash
curl -X POST localhost:7070/api/chemistry/refine -H "Content-Type: application/json" \
     -d '{"processId":"CU_SMELT","oreTonnes":1000,"oreGrade":0.4,"targetPurity":0.9999}'
```
```json
{ "processId": "CU_SMELT", "oreTonnes": 1000.0, "oreGrade": 0.4, "targetPurity": 0.9999,
  "passes": 3, "purity": 0.999985,
  "theoreticalMetalTonnes": 319.42, "containedMetalTonnes": 307.98, "productTonnes": 307.99,
  "gibbs_kJ": -200.05, "energyMWh": 532.7, "electricMWh": 0.0,
  "byproductsTonnes": { "SO2": 156.17 }, "feasible": true }
```

Erros de validação:

```bash
curl -X POST localhost:7070/api/chemistry/refine -H "Content-Type: application/json" \
     -d '{"processId":"CU_SMELT","oreTonnes":1000,"oreGrade":0.4,"targetPurity":1.0}'
# 400 {"error": "Pureza alvo deve estar em (0,1): 1.0"}
```

---

## WebSocket `/ws/state`

`ws://localhost:7070/ws/state`

**Servidor → cliente** (envelope `{"type": ..., "data": ...}`):

| Quando | Mensagem |
|---|---|
| Ao conectar | `{"type":"topology","data":Topology}` e depois `{"type":"state","data":WorldState}` |
| A cada tick em execução | `{"type":"state","data":WorldState}` |
| Após comandos REST que mudam o estado | `{"type":"state","data":WorldState}` |
| Comando inválido | `{"type":"error","data":{"error":"Comando desconhecido"}}` |

**Cliente → servidor** (opcional):

```json
{"cmd": "start"}
{"cmd": "pause"}
{"cmd": "step", "n": 10}
```

---

## Exemplos por linguagem

### PowerShell (Windows)

No PowerShell 5.1, `curl` é um apelido de `Invoke-WebRequest`. Prefira `Invoke-RestMethod`, que já converte o JSON:

```powershell
$api = "http://localhost:7070"

Invoke-RestMethod "$api/api/health"
Invoke-RestMethod -Method Post "$api/api/sim/step?n=30" | Select-Object tick, @{n='navios';e={$_.ships.Count}}

$bloqueio = @{ name = "Suez"; lat = 30.5; lon = 32.3; radiusKm = 700; ttl = 30 } | ConvertTo-Json
Invoke-RestMethod -Method Post "$api/api/blockades" -ContentType "application/json" -Body $bloqueio

$lote = @{ processId = "AL_HALL"; oreTonnes = 1000; oreGrade = 1; targetPurity = 0.999 } | ConvertTo-Json
Invoke-RestMethod -Method Post "$api/api/chemistry/refine" -ContentType "application/json" -Body $lote

(Invoke-RestMethod "$api/api/state").markets | Format-Table metal, price, supplyIndex
```

### JavaScript (navegador ou Node ≥ 22)

```js
const api = 'http://localhost:7070';

// REST
const state = await fetch(`${api}/api/sim/step?n=10`, { method: 'POST' }).then(r => r.json());
console.log(state.tick, state.markets.map(m => `${m.metal}=${m.price}`));

await fetch(`${api}/api/relations/USA/CHN`, {
  method: 'PUT',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ embargo: true }),
});

// WebSocket
const ws = new WebSocket('ws://localhost:7070/ws/state');
ws.onopen = () => ws.send(JSON.stringify({ cmd: 'start' }));
ws.onmessage = (ev) => {
  const { type, data } = JSON.parse(ev.data);
  if (type === 'state') console.log(`dia ${data.tick}: ${data.stats.shipsAtSea} navios, ${data.stats.activeBlockades} bloqueios`);
};
```

### Python

```python
import requests, json
from websocket import create_connection      # pip install requests websocket-client

api = "http://localhost:7070"
requests.post(f"{api}/api/sim/reset", json={"seed": 2026})
state = requests.post(f"{api}/api/sim/step", params={"n": 365}).json()
print(state["stats"]["metalProducedKt"])

ws = create_connection("ws://localhost:7070/ws/state")
for _ in range(3):
    msg = json.loads(ws.recv())
    print(msg["type"], msg["data"].get("tick"))
ws.close()
```

### Terminal (websocat)

```bash
websocat ws://localhost:7070/ws/state | jq -c 'select(.type=="state") | {tick: .data.tick, navios: .data.stats.shipsAtSea}'
```

---

## Smoke test

[`scripts/smoke-test.sh`](../scripts/smoke-test.sh) exercita todos os endpoints acima e o WebSocket. Ele roda no CI e também localmente:

```bash
bash scripts/smoke-test.sh http://localhost:7070
```
