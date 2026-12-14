# Arquitetura

Este documento descreve como o GeoChem3D é organizado, por que as camadas são separadas e quais modelos matemáticos cada uma implementa.

- [1. Visão geral](#1-visão-geral)
- [2. Separação em camadas](#2-separação-em-camadas)
- [3. Diagrama de componentes](#3-diagrama-de-componentes)
- [4. Diagramas de classes](#4-diagramas-de-classes)
- [5. Fluxos (diagramas de sequência)](#5-fluxos-diagramas-de-sequência)
- [6. Modelos por camada](#6-modelos-por-camada)
- [7. Concorrência e determinismo](#7-concorrência-e-determinismo)
- [8. Decisões de projeto](#8-decisões-de-projeto)

---

## 1. Visão geral

```
 ┌──────────────── backend (JVM) ─────────────────┐          ┌─────────── navegador ───────────┐
 │                                                │          │                                 │
 │  ScheduledExecutor ──► SimulationEngine.step() │          │  GET /api/world  (1×, topologia)│
 │                         │                      │          │                                 │
 │                         ▼                      │  WS push │                                 │
 │                    snapshot() ──► listeners ───┼─────────►│  onState → Globe.update()       │
 │                                                │          │         → painéis (ui.js)       │
 │  GET /api/state ◄──────────────────────────────┼──────────┤  polling REST (fallback)        │
 │  POST/PUT/DELETE ◄─────────────────────────────┼──────────┤  comandos do usuário            │
 └────────────────────────────────────────────────┘          └─────────────────────────────────┘
```

Um tick corresponde a **1 dia simulado**. Em modo contínuo, o agendador executa um tick a cada `tickMillis` (padrão: 250 ms) e publica o novo estado para todos os clientes WebSocket.

---

## 2. Separação em camadas

O backend tem cinco pacotes, e as dependências apontam **sempre para baixo**:

```
          api           ← framework (Javalin, Jackson)
           │
         engine          ← orquestração, estado, DTOs
       ┌───┼───┐
     math chem geo       ← domínio puro, sem dependências entre si
```

| Pacote | Responsabilidade | Conhece | Não conhece |
|---|---|---|---|
| **`math`** | Vetores, quaternions, conversão geográfica, colisão | apenas `java.lang` | química, política, simulação, HTTP |
| **`chemistry`** | Fórmulas, reações balanceadas, termodinâmica, refino | apenas `java.util` | geografia, política, simulação |
| **`geopolitics`** | Nações, relações bilaterais, grafo comercial (Dijkstra) | apenas `java.util` | coordenadas 3D, química, aleatoriedade |
| **`engine`** | Cenário, instalações, rotas, navios, mercados, loop estocástico, snapshots | os três pacotes acima | HTTP, JSON, Javalin |
| **`api`** | Rotas REST, WebSocket, CORS, arquivos estáticos | `engine` (e catálogo de química) | detalhes internos do domínio |

### Por que separar assim

- **Testabilidade.** `math`, `chemistry` e `geopolitics` são funções e objetos puros, testados sem servidor, sem rede e sem aleatoriedade. O `engine` é testado sem HTTP: os 31 testes unitários e os 3 de stress não sobem o Javalin.
- **Substituição da API.** Trocar Javalin por Spring Boot, gRPC ou uma CLI só exige reescrever `api/`. O contrato é `SimulationEngine` + `Snapshots`.
- **Fronteira de dados explícita.** O `engine` expõe apenas **records imutáveis** (`Snapshots.*`). A API nunca toca objetos mutáveis como `Ship` ou `Facility`, o que elimina condições de corrida na serialização.
- **Domínios independentes.** A química não sabe que existem navios, e a geopolítica não sabe que existem coordenadas. O `engine` é o único lugar que combina os três: uma rota é *geometria* (arco), *política* (embargo/tarifa) e *química* (o que se refina na chegada).
- **Aleatoriedade centralizada.** Só o `engine` usa o gerador pseudoaleatório. Todo o resto é determinístico, e isso garante que a mesma seed reproduz exatamente a mesma trajetória.

### Frontend

| Módulo | Responsabilidade |
|---|---|
| `api.js` | Cliente REST e WebSocket, com reconexão exponencial e fallback para polling |
| `globe.js` | Cena Three.js: Terra (shader), rótulos, rotas, navios (InstancedMesh), bloqueios, embargos, bússola, *picking* |
| `ui.js` | Painéis HTML: mercados (sparklines), indicadores, eventos, matriz de relações, laboratório de refino |
| `main.js` | Liga API ↔ globo ↔ painéis e trata os eventos de interface |

O frontend usa a **mesma convenção de coordenadas** do backend (globo unitário, Y para cima). As posições chegam prontas em `pos: [x, y, z]`, e o cliente só converte o clique do usuário de volta para lat/lon.

---

## 3. Diagrama de componentes

```mermaid
flowchart TB
    subgraph Browser["Navegador"]
        main["main.js"]
        apijs["api.js<br/>REST + WS client"]
        globe["globe.js<br/>Three.js / WebGL"]
        ui["ui.js<br/>painéis HTML"]
        main --> apijs
        main --> globe
        main --> ui
    end

    subgraph JVM["Backend — JVM"]
        App["App<br/>(CLI: servidor | console)"]
        subgraph api["api"]
            ApiServer["ApiServer<br/>Javalin + Jackson"]
        end
        subgraph engine["engine"]
            Engine["SimulationEngine"]
            Scenario["Scenario"]
            Snap["Snapshots<br/>(records imutáveis)"]
        end
        subgraph domain["domínio"]
            math["math"]
            chem["chemistry"]
            geo["geopolitics"]
        end
        App --> ApiServer
        App --> Engine
        ApiServer --> Engine
        ApiServer --> Snap
        Engine --> Scenario
        Engine --> Snap
        Engine --> math
        Engine --> chem
        Scenario --> geo
        Scenario --> chem
        Scenario --> math
    end

    apijs -- "HTTP/JSON<br/>/api/*" --> ApiServer
    apijs -- "WebSocket<br/>/ws/state" --> ApiServer
    ApiServer -- "arquivos estáticos" --> Browser
```

---

## 4. Diagramas de classes

### 4.1 `math`

```mermaid
classDiagram
    direction LR
    class Vec3 {
        <<record>>
        +double x
        +double y
        +double z
        +add(Vec3) Vec3
        +sub(Vec3) Vec3
        +scale(double) Vec3
        +dot(Vec3) double
        +cross(Vec3) Vec3
        +normalize() Vec3
        +angleTo(Vec3) double
        +lerp(Vec3, double) Vec3
    }
    class Quaternion {
        <<record>>
        +double w
        +double x
        +double y
        +double z
        +fromAxisAngle(Vec3, double)$ Quaternion
        +fromTo(Vec3, Vec3)$ Quaternion
        +multiply(Quaternion) Quaternion
        +conjugate() Quaternion
        +rotate(Vec3) Vec3
        +slerp(Quaternion, double) Quaternion
    }
    class GeoMath {
        <<utility>>
        +EARTH_RADIUS_KM$ double
        +toUnitSphere(lat, lon)$ Vec3
        +toGeographic(Vec3)$ double[]
        +greatCircleKm(...)$ double
        +greatCircleArc(Vec3, Vec3, int, double)$ List~Vec3~
        +slerpPoint(Vec3, Vec3, double)$ Vec3
    }
    class Collision {
        <<utility>>
        +segmentIntersectsSphere(a, b, c, r)$ boolean
        +polylineIntersectsSphere(pts, c, r)$ boolean
        +pointSegmentDistance(p, a, b)$ double
    }
    Quaternion ..> Vec3
    GeoMath ..> Quaternion
    GeoMath ..> Vec3
    Collision ..> Vec3
```

### 4.2 `chemistry`

```mermaid
classDiagram
    direction LR
    class Element {
        <<enumeration>>
        H, C, O, Al, S, Fe, Cu, Zn ...
        +double atomicMass
    }
    class Compound {
        -String formula
        -Map~Element,Integer~ atoms
        -double molarMass
        +of(String)$ Compound
        +massFraction(Element) double
    }
    class Reaction {
        <<record>>
        +List~Term~ reactants
        +List~Term~ products
        +double deltaH_kJ
        +double deltaS_JK
        +gibbs_kJ(T) double
        +crossoverTemperatureK() double
        +equilibriumConstant(T) double
        +massRatio(from, to) double
    }
    class Term {
        <<record>>
        +int coefficient
        +Compound compound
    }
    class RefiningProcess {
        <<record>>
        +String id
        +String metal
        +String feedMineral
        +double operatingTempK
        +boolean electrolytic
        +double basePurity
        +double passEfficiency
        +stoichiometricFactor() double
        +passesFor(purity) int
        +refine(ore, grade, purity) RefiningResult
    }
    class RefiningResult {
        <<record>>
        +int passes
        +double purity
        +double productTonnes
        +double energyMWh
        +Map byproductsTonnes
        +boolean feasible
    }
    class ProcessCatalog {
        <<utility>>
        +get(String)$ RefiningProcess
        +all()$ Collection
    }
    Compound --> Element
    Reaction *-- Term
    Term --> Compound
    RefiningProcess --> Reaction
    RefiningProcess ..> RefiningResult : cria
    ProcessCatalog o-- RefiningProcess
```

### 4.3 `geopolitics`

```mermaid
classDiagram
    direction LR
    class Nation {
        -String code
        -String name
        -double lat
        -double lon
        -double baseStability
        -double stability
        +setStability(double)
        +reset()
    }
    class TradeRelation {
        -String from
        -String to
        -double relation
        -double tariff
        -boolean embargo
        -boolean pinned
        +cost() double
        +reset()
    }
    class TradeGraph {
        -Map nations
        -Map adjacency
        +addNation(Nation)
        +connect(a, b, relation, tariff)
        +edge(a, b) Optional~TradeRelation~
        +canTrade(exporter, importer) boolean
        +tariff(exporter, importer) double
        +cheapestTradePath(from, to) List~String~
        +reset()
    }
    TradeGraph "1" o-- "*" Nation : vértices
    TradeGraph "1" o-- "*" TradeRelation : arestas dirigidas
```

### 4.4 `engine`

```mermaid
classDiagram
    direction TB
    class SimulationEngine {
        -SimConfig config
        -Scenario scenario
        -RandomGenerator rng
        -long tick
        -List~Ship~ ships
        -Map~String,BlockadeZone~ blockades
        -Deque~SimEvent~ events
        +step()
        +stepN(int) WorldState
        +start()
        +pause()
        +reset(SimConfig)
        +snapshot() WorldState
        +topology() Topology
        +addBlockade(...) BlockadeDto
        +removeBlockade(id) boolean
        +setRelation(a, b, ...)
        +addListener(Consumer)
    }
    class SimConfig {
        <<record>>
        +long seed
        +long tickMillis
        +double shipSpeedKmPerTick
        +double relationVolatility
        +double blockadeRate
        +double embargoOn
        +double embargoOff
    }
    class Scenario {
        +TradeGraph graph
        +Map facilities
        +List~Route~ routes
        +Map markets
        +List~Chokepoint~ chokepoints
        +standard()$ Scenario
    }
    class Facility {
        +Type type  MINE | REFINERY
        +String nationCode
        +String processId
        +Vec3 position
        +double stockpileKt
        +double outputKt
    }
    class Route {
        +Facility mine
        +Facility refinery
        +double lengthKm
        +List~Vec3~ surfaceArc
        +List~Vec3~ renderArc
        +Status status  OPEN | EMBARGO | BLOCKADE
        +pointAt(t) Vec3
    }
    class Ship {
        +Route route
        +double cargoKt
        +double progress
        +Status status  SAILING | HELD
    }
    class BlockadeZone {
        +Vec3 center
        +double radiusUnit
        +int ttl
        +boolean manual
    }
    class Market {
        +String metal
        +double price
        +double basePrice
        +history() List~Double~
    }
    class SimEvent {
        <<record>>
        +long tick
        +Type type
        +String message
    }
    class Snapshots {
        <<DTOs imutáveis>>
        Topology
        WorldState
        ShipDto, RouteStateDto, BlockadeDto ...
    }
    SimulationEngine --> SimConfig
    SimulationEngine --> Scenario
    SimulationEngine "1" *-- "*" Ship
    SimulationEngine "1" *-- "*" BlockadeZone
    SimulationEngine "1" *-- "*" SimEvent
    SimulationEngine ..> Snapshots : produz
    Scenario "1" *-- "*" Facility
    Scenario "1" *-- "*" Route
    Scenario "1" *-- "*" Market
    Scenario --> TradeGraph
    Route --> Facility
    Ship --> Route
```

### 4.5 `api`

```mermaid
classDiagram
    class App {
        +main(String[])$
        -runConsole(engine, ticks)$
    }
    class ApiServer {
        -SimulationEngine engine
        -ObjectMapper mapper
        -Set~WsContext~ sessions
        +start(port, staticDir) Javalin
        +stop()
        -registerRoutes(Javalin)
        -broadcast(WorldState)
    }
    App --> ApiServer
    App --> SimulationEngine
    ApiServer --> SimulationEngine : comandos + snapshots
    ApiServer ..> ProcessCatalog : /api/chemistry
```

---

## 5. Fluxos (diagramas de sequência)

### 5.1 Um tick da simulação

```mermaid
sequenceDiagram
    autonumber
    participant S as Agendador
    participant E as SimulationEngine
    participant G as TradeGraph
    participant C as Collision
    participant R as RefiningProcess
    participant M as Market
    participant L as Listeners (ApiServer)

    S->>E: step()
    E->>G: evolui estabilidade, relações, tarifas, embargos (OU + histerese)
    E->>E: expira / sorteia bloqueios
    loop cada rota
        E->>G: canTrade(exportador, importador)?
        E->>C: polylineIntersectsSphere(arco, bloqueio)?
    end
    loop cada navio
        E->>C: segmentIntersectsSphere(posição → próxima, bloqueio)?
        alt colide
            E->>E: navio HELD
        else livre
            E->>E: avança e, se chegou, refina a carga
            E->>R: refine(carga, teor, pureza-alvo)
            R-->>E: RefiningResult (metal, energia, CO₂)
        end
    end
    E->>E: minas produzem e despacham pela rota OPEN de menor custo
    E->>M: tick(oferta do dia) → novo preço
    E->>E: snapshot() (records imutáveis)
    E-->>L: WorldState
    L-->>L: serializa 1× e envia a todos os WebSockets
```

### 5.2 Cliente web: conexão e atualização

```mermaid
sequenceDiagram
    autonumber
    participant B as Navegador (main.js)
    participant A as api.js
    participant S as ApiServer
    participant E as SimulationEngine

    B->>A: boot
    A->>S: GET /api/world, GET /api/state
    S->>E: topology(), snapshot()
    S-->>A: JSON
    A-->>B: setTopology() + update()
    A->>S: WS /ws/state
    S-->>A: {"type":"topology"} + {"type":"state"}
    loop a cada tick
        E-->>S: WorldState
        S-->>A: {"type":"state","data":...}
        A-->>B: Globe.update() (interpola navios) + painéis
    end
    Note over A,S: após 3 falhas de WebSocket → polling GET /api/state a cada 1 s
```

### 5.3 Usuário cria um bloqueio clicando no globo

```mermaid
sequenceDiagram
    participant U as Usuário
    participant G as globe.js
    participant A as api.js
    participant S as ApiServer
    participant E as SimulationEngine

    U->>G: clique (modo bloqueio)
    G->>G: raycast na esfera → ponto 3D → (lat, lon)
    G->>A: pickGlobe {lat, lon}
    A->>S: POST /api/blockades {lat, lon, radiusKm, ttl}
    S->>E: addBlockade(...)
    E->>E: updateRouteStatus() (colisão arco × esfera)
    S-->>A: 201 BlockadeDto
    S-->>A: WS state (broadcast imediato)
    A-->>G: rotas afetadas ficam vermelhas, navios ficam HELD no próximo tick
```

---

## 6. Modelos por camada

### 6.1 Álgebra 3D (`math`)

**Geográfico → ℝ³** (globo unitário, Y para cima, igual ao Three.js):

```
x =  cos(φ) cos(λ)      y = sin(φ)      z = −cos(φ) sin(λ)
```

**Quaternions**: `q = (cos θ/2, n̂ sin θ/2)`. A rotação `v' = q v q*` usa a forma otimizada `v + 2w(u×v) + 2u×(u×v)`. A composição é o produto de Hamilton, e o SLERP toma o caminho mais curto, com fallback para lerp normalizado quando os quaternions são quase colineares.

**Arcos de grande círculo**: o ponto `a` gira em torno de `a × b` por frações do ângulo total. Existem dois arcos por rota: `surfaceArc` (altitude 0, usado na colisão) e `renderArc` (elevado senoidalmente, usado no desenho).

**Colisão segmento-esfera** (`Collision.segmentIntersectsSphere`): com `d = B − A` e `m = A − C`, resolve

```
|d|² t² + 2(m·d) t + (|m|² − r²) = 0
```

e verifica se há raiz em `[0, 1]`, com saídas antecipadas quando *A* está dentro da esfera ou o segmento se afasta dela. A colisão é usada em dois níveis:

1. **Rota inteira** × bloqueio → rota `BLOCKADE`, excluída do despacho.
2. **Passo do navio** (posição atual → próxima) × bloqueio → navio `HELD` até o bloqueio expirar.

### 6.2 Química (`chemistry`)

- **Fator estequiométrico**: `(ν_metal · M_metal) / (ν_mineral · M_mineral)`.
- **Termodinâmica**: `ΔG(T) = ΔH − TΔS`, com temperatura de inversão `T* = ΔH/ΔS` e `K = exp(−ΔG/RT)`. Um processo com `ΔG > 0` só é viável se for eletrolítico, e nesse caso a energia elétrica mínima é `ΔG / η`.
- **Pureza graduável**: `p_n = 1 − (1 − p₀)(1 − η)ⁿ`, e o número de passes é `n = ⌈ln((1 − p*)/(1 − p₀)) / ln(1 − η)⌉`. Cada passe retém a fração `r` do metal e consome `E_passe` MJ/t.
- **Energia do lote**: aquecimento sensível + `max(0, ΔH)` + eletrólise + passes.

| Processo | Reação | ΔH (kJ) | ΔS (J/K) | T (K) | ΔG(T) |
|---|---|---:|---:|---:|---|
| `FE_BLAST` | Fe₂O₃ + 3CO → 2Fe + 3CO₂ | −24,8 | +15,2 | 1800 | < 0 |
| `CU_SMELT` | Cu₂S + O₂ → 2Cu + SO₂ | −217,3 | −11,5 | 1500 | < 0 |
| `AL_HALL` | 2Al₂O₃ + 3C → 4Al + 3CO₂ | +2170,9 | +635,7 | 1233 | > 0 (eletrólise) |
| `ZN_CARBO` | ZnO + C → Zn + CO | +240,0 | +189,9 | 1373 | < 0 acima de ~1264 K |

### 6.3 Geopolítica (`geopolitics`)

Grafo dirigido em que a aresta `A → B` descreve como **A trata importações vindas de B**:

- `relation ∈ [−1, 1]`, `tariff ∈ [0, 1]`, `embargo`, `pinned` (fixada manualmente).
- `canTrade(exp, imp)` é falso se qualquer um dos lados embargou o outro.
- `cheapestTradePath` aplica **Dijkstra** com custo `1 + tarifa + 0,5·max(0, −relação)` e exclui arestas embargadas, revelando a triangulação comercial via terceiros países.

### 6.4 Simulação estocástica (`engine`)

O gerador é `SplittableRandom(seed)`. A cada tick:

| Etapa | Modelo |
|---|---|
| Estabilidade | `s' = s + 0,03(s₀ − s) + σ_s ε` |
| Relações | choque do par `0,8ε₁ + 0,6ε₂`, reversão θ, volatilidade × (0,6 + instabilidade do par) |
| Tarifa | `base + 0,4·max(0, −relação)` |
| Embargo | **histerese**: liga abaixo de −0,55, desliga acima de −0,25 |
| Bloqueios | `p = taxa·(0,5 + 2·instabilidade média)`, num chokepoint, com raio de 300–1200 km e duração de 10–60 dias |
| Produção | `taxa · max(0, 1 + 0,15ε) · (0,5 + 0,5·estabilidade)` |
| Despacho | rota `OPEN` de menor `L·(1 + tarifa)·(1 + 0,1u)` |
| Preços | `ln P' = ln P + κ(ln P₀ − ln P) + β·escassez + σε` |

---

## 7. Concorrência e determinismo

- **Um único escritor**: todos os métodos públicos do `SimulationEngine` são `synchronized`. O agendador executa `step()` + `snapshot()` dentro do mesmo bloqueio.
- **Leitores sem compartilhamento**: `snapshot()` copia o estado para **records imutáveis**. A serialização JSON e o envio por WebSocket acontecem **fora** do bloqueio, então clientes lentos não atrasam a simulação.
- **Broadcast eficiente**: o estado é serializado **uma vez** por tick e a mesma string é enviada a todas as sessões.
- **Determinismo**: o único gerador aleatório é `SplittableRandom(seed)`, as coleções iteradas são ordenadas (`LinkedHashMap`, listas) e nenhuma decisão depende do relógio. O `StressTest` produz os mesmos números (por exemplo, 5146 entregas com a seed 2026) em qualquer máquina e no CI.
- **Robustez**: exceções dentro do tick são registradas e não derrubam o agendador.

---

## 8. Decisões de projeto

| Decisão | Alternativas | Motivo |
|---|---|---|
| Javalin | Spring Boot, SparkJava | API pequena, inicialização rápida, WebSocket nativo; o domínio não depende dele |
| Records como DTOs | Classes com getters | Imutabilidade, serialização direta pelo Jackson, menos código |
| Globo unitário no protocolo | Coordenadas em km | O frontend usa as posições diretamente, sem conversão |
| WebSocket + fallback REST | Só polling, ou só WebSocket | Tempo real quando possível; funciona atrás de proxies que bloqueiam WS |
| Frontend sem build | Vite/React | Zero configuração no Eclipse; ES modules + import map bastam neste tamanho |
| Grande círculo direto | Malha oceânica + A* | Simplicidade na v0.1; está no roadmap |
| `SplittableRandom` | `java.util.Random`, `ThreadLocalRandom` | Determinístico por seed, rápido, implementa `RandomGenerator` |
