# Referência da API

Base: `http://localhost:7070`. Todas as respostas são JSON. CORS liberado para qualquer origem.
Erros de validação retornam `400 {"error": "..."}`.

Coordenadas `pos` estão no globo unitário (raio 1, Y para cima).

## Simulação

| Método | Caminho | Descrição |
|--------|---------|-----------|
| GET | `/api/health` | `{status, tick, running, clients}` |
| GET | `/api/world` | Topologia estática: `nations`, `facilities`, `routes` (com `arc` de 65 pontos), `chokepoints` |
| GET | `/api/state` | Estado do tick atual (ver abaixo) |
| GET | `/api/config` | Parâmetros da simulação (`SimConfig`) |
| GET | `/api/events?since=TICK` | Eventos com `tick > TICK` (buffer de 500) |
| POST | `/api/sim/start` | Inicia o loop contínuo |
| POST | `/api/sim/pause` | Pausa o loop |
| POST | `/api/sim/step?n=1` | Avança N ticks (1–10000) e retorna o estado |
| POST | `/api/sim/speed?ms=250` | Intervalo entre ticks (mínimo 10 ms) |
| POST | `/api/sim/reset` | Corpo opcional `{"seed": 42}` |

### `WorldState`

```json
{
  "tick": 120, "running": true, "seed": 42,
  "ships":      [{"id":"S58","route":"CARAJAS->BAOSHAN","progress":0.42,"status":"SAILING","cargoKt":180,"pos":[x,y,z]}],
  "routes":     [{"id":"CARAJAS->BAOSHAN","status":"OPEN|EMBARGO|BLOCKADE","reason":null,"tariff":0.04}],
  "blockades":  [{"id":"B3","name":"Estreito de Malaca","lat":2.5,"lon":101.5,"radiusKm":600,"radiusUnit":0.094,"pos":[...],"ttl":20,"manual":false}],
  "nations":    [{"code":"BRA","stability":0.71}],
  "relations":  [{"from":"BRA","to":"CHN","relation":0.38,"tariff":0.04,"embargo":false,"pinned":false}],
  "facilities": [{"id":"BAOSHAN","stockpileKt":0,"outputKt":1520.4,"energyMWh":...,"co2Kt":...}],
  "markets":    [{"metal":"Cu","price":9600.5,"basePrice":9500,"supplyIndex":0.97,"history":[...]}],
  "stats":      {"shipsAtSea":18,"shipsHeld":2,"activeEmbargoes":1,"activeBlockades":1,"shipsDelivered":160,
                 "metalProducedKt":{"Fe":...},"totalEnergyMWh":...,"totalCo2Kt":...,"stepMicros":180.2},
  "recentEvents": [{"tick":118,"type":"BLOCKADE","message":"Bloqueio em ..."}]
}
```

## Geopolítica

| Método | Caminho | Corpo |
|--------|---------|-------|
| POST | `/api/blockades` | `{"name":"...", "lat":2.5, "lon":101.5, "radiusKm":800, "ttl":-1}` (`ttl` −1 = permanente) → `201` |
| DELETE | `/api/blockades/{id}` | → `204` / `404` |
| PUT | `/api/relations/{A}/{B}` | `{"relation":-0.8, "tariff":0.5, "embargo":true, "pinned":true}` (todos opcionais; aplica nos dois sentidos) |
| GET | `/api/trade/path?from=BRA&to=USA` | `{"path":["BRA","USA"]}` |

## Química

| Método | Caminho | Corpo |
|--------|---------|-------|
| GET | `/api/chemistry/processes` | — |
| POST | `/api/chemistry/refine` | `{"processId":"CU_SMELT","oreTonnes":1000,"oreGrade":0.4,"targetPurity":0.9999}` |

Exemplo de resposta de `refine`:

```json
{"processId":"CU_SMELT","passes":3,"purity":0.999985,"theoreticalMetalTonnes":319.42,
 "containedMetalTonnes":307.98,"productTonnes":307.99,"gibbs_kJ":-200.05,
 "energyMWh":532.7,"electricMWh":0.0,"byproductsTonnes":{"SO2":156.17},"feasible":true}
```

## WebSocket

`ws://localhost:7070/ws/state`

Servidor → cliente:
- ao conectar: `{"type":"topology","data":Topology}` e `{"type":"state","data":WorldState}`
- a cada tick (e após comandos que mudam o estado): `{"type":"state","data":WorldState}`

Cliente → servidor (opcional): `{"cmd":"start"}`, `{"cmd":"pause"}`, `{"cmd":"step","n":10}`.

## Exemplos com curl

```bash
curl -X POST localhost:7070/api/sim/step?n=30
curl -X POST localhost:7070/api/blockades -H 'Content-Type: application/json' \
     -d '{"name":"Ormuz","lat":26.6,"lon":56.3,"radiusKm":900,"ttl":60}'
curl -X PUT localhost:7070/api/relations/CHN/AUS -H 'Content-Type: application/json' -d '{"embargo":true}'
curl -X POST localhost:7070/api/chemistry/refine -H 'Content-Type: application/json' \
     -d '{"processId":"AL_HALL","oreTonnes":1000,"oreGrade":1,"targetPurity":0.999}'
```
