<div align="center">

# 🌍 GeoChem3D

**Simulação full-stack de cadeias globais de minerais — álgebra 3D, química de refino e geopolítica estocástica, visualizadas num globo interativo.**

[![CI](https://github.com/adelheid-dev/geochem3d/actions/workflows/ci.yml/badge.svg)](https://github.com/adelheid-dev/geochem3d/actions/workflows/ci.yml)
[![CodeQL](https://github.com/adelheid-dev/geochem3d/actions/workflows/codeql.yml/badge.svg)](https://github.com/adelheid-dev/geochem3d/actions/workflows/codeql.yml)
[![Release](https://img.shields.io/github/v/release/adelheid-dev/geochem3d?include_prereleases&label=release)](https://github.com/adelheid-dev/geochem3d/releases)
[![Java](https://img.shields.io/badge/Java-21%2B-ED8B00?logo=openjdk&logoColor=white)](https://adoptium.net)
[![Three.js](https://img.shields.io/badge/Three.js-r160-000000?logo=threedotjs&logoColor=white)](https://threejs.org)
[![Licença: MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-blue.svg)](LICENSE)

<img src="docs/images/simulacao.gif" alt="Simulação em execução: navios cruzando o Atlântico, bloqueios e preços dos metais variando" width="800">

</div>

---

## Sumário

- [Sobre o projeto](#sobre-o-projeto)
- [Demonstração](#demonstração)
- [Funcionalidades](#funcionalidades)
- [Arquitetura](#arquitetura)
- [Tecnologias](#tecnologias)
- [Instalação e execução](#instalação-e-execução)
- [Testes e validação](#testes-e-validação)
- [API](#api)
- [Estrutura do repositório](#estrutura-do-repositório)
- [Limitações do modelo](#limitações-do-modelo)
- [Roadmap](#roadmap)
- [Versionamento](#versionamento)
- [Contribuição](#contribuição)
- [Licença](#licença)

---

## Sobre o projeto

O **GeoChem3D** simula, dia a dia, o caminho de minérios desde as minas até as refinarias ao redor do mundo e mostra como **química**, **geografia** e **política** interagem nesse sistema:

- Navios graneleiros percorrem rotas de **grande círculo** calculadas com **quaternions**.
- **Zonas de bloqueio** (estreitos, canais) são esferas no espaço 3D; a colisão **segmento-esfera** retém navios e fecha rotas.
- Nas refinarias, cada carga passa por **reações balanceadas**: estequiometria, energia livre de Gibbs, eletrólise e **pureza graduável**.
- Um **grafo geopolítico** de tarifas e embargos evolui por **processos estocásticos** reprodutíveis por **seed**.
- Os **preços dos metais** reagem à oferta que de fato chega às refinarias.

O motor roda em **Java** e expõe o estado do mundo por **REST** e **WebSocket**; o **frontend web** em **Three.js** renderiza o globo em tempo real.

> Projeto didático. Os parâmetros não representam previsões reais — veja [Limitações do modelo](#limitações-do-modelo).

---

## Demonstração

<table>
  <tr>
    <td colspan="2" align="center"><img src="docs/images/visao-geral.png" alt="Visão geral da interface"><br><sub><b>Visão geral</b> — controles, zonas de bloqueio, matriz de relações, globo 3D, mercados e eventos</sub></td>
  </tr>
  <tr>
    <td width="62%" align="center"><img src="docs/images/globo.png" alt="Globo 3D"><br><sub><b>Globo 3D</b> — minas (laranja), refinarias (verde), rotas, navios e embargos (tracejado vermelho)</sub></td>
    <td width="38%" align="center"><img src="docs/images/celular.png" alt="Versão para celular" width="260"><br><sub><b>Celular</b> — rotação livre e bússola</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/mercados.png" alt="Painel de mercados" width="300"><br><sub><b>Mercados e indicadores</b></sub></td>
    <td align="center">
      <img src="docs/images/laboratorio.png" alt="Laboratório de refino" width="290"><br><sub><b>Laboratório de refino</b> — Hall-Héroult: ΔG &gt; 0, energia elétrica necessária</sub><br><br>
      <img src="docs/images/relacoes.png" alt="Matriz de relações bilaterais" width="290"><br><sub><b>Relações bilaterais</b> — cor = relação, número = tarifa (%), borda = embargo</sub>
    </td>
  </tr>
</table>

---

## Funcionalidades

### 🧮 Álgebra 3D
- Conversão geográfica (lat/lon) ↔ ℝ³ na convenção Y-up do Three.js.
- Quaternions: rotação eixo-ângulo, composição (produto de Hamilton), `fromTo` e **SLERP**.
- Arcos de grande círculo amostrados por rotação quaternion.
- Colisão **segmento-esfera** para rotas inteiras e para o passo de cada navio.

### ⚗️ Química de refino
- Parser de fórmulas (`Fe2O3`, `Ca(OH)2`) e massas molares IUPAC.
- Reações **validadas como balanceadas** no construtor.
- Fatores estequiométricos, subprodutos (CO₂, SO₂, CO) e conservação de massa.
- Termodinâmica: `ΔG(T) = ΔH − TΔS`, temperatura de inversão, constante de equilíbrio.
- **Pureza graduável**: número de passes calculado a partir da pureza-alvo, com perdas e custo energético por passe.
- Quatro processos: alto-forno (Fe), fundição de calcocita (Cu), Hall-Héroult (Al) e carbotermia (Zn).

### 🌐 Geopolítica e simulação
- Grafo dirigido de **relações, tarifas e embargos** entre 8 nações; **Dijkstra** para a rota comercial mais barata.
- Estabilidade das nações e relações bilaterais como processos de **Ornstein-Uhlenbeck**.
- Embargos com **histerese**; bloqueios aleatórios em 10 pontos de estrangulamento.
- Minas, despacho pela rota aberta de menor custo, navios e refinarias.
- Formação de preços com reversão à média e termo de escassez.
- **Determinismo**: mesma seed ⇒ mesma trajetória, em qualquer máquina.

### 🖥️ Interface web
- Globo no estilo de mapas por satélite, com rótulos de oceanos e continentes, Equador e trópicos.
- Navios interpolados entre ticks; bloqueios pulsantes; embargos como arcos entre países.
- Criação de bloqueios **clicando no globo**; embargos **clicando na matriz**.
- Laboratório de refino interativo; mercados com gráficos; registro de eventos.
- Rotação livre com **bússola**; layout responsivo com gavetas no celular.
- WebSocket com **fallback automático** para polling REST.

---

## Arquitetura

```mermaid
flowchart LR
    subgraph Backend["Backend — Java 21"]
        direction TB
        math["math<br/>Vec3 · Quaternion<br/>GeoMath · Collision"]
        chem["chemistry<br/>Compound · Reaction<br/>RefiningProcess"]
        geo["geopolitics<br/>Nation · TradeRelation<br/>TradeGraph"]
        engine["engine<br/>SimulationEngine · Scenario<br/>Snapshots (DTOs)"]
        api["api<br/>ApiServer (Javalin)"]
        math --> engine
        chem --> engine
        geo --> engine
        engine --> api
    end
    subgraph Frontend["Frontend — navegador"]
        direction TB
        apijs["api.js<br/>REST + WebSocket"]
        globe["globe.js<br/>Three.js"]
        ui["ui.js<br/>painéis"]
        apijs --> globe
        apijs --> ui
    end
    api -- "REST /api/*" --> apijs
    api -- "WS /ws/state (a cada tick)" --> apijs
```

O domínio (`math`, `chemistry`, `geopolitics`, `engine`) é **Java puro, sem frameworks**: é testável isoladamente e pode ganhar outra camada de API (Spring Boot, por exemplo) sem alterações. A cada tick, o motor publica um *snapshot* imutável, que a API envia aos navegadores conectados.

📐 Detalhes, diagramas de classes e de sequência: **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)**

---

## Tecnologias

| Camada | Tecnologia | Uso |
|---|---|---|
| Linguagem | Java 21 (records, switch expressions, `RandomGenerator`) | Motor e API |
| Build | Maven 3.9, Shade Plugin | Build, testes e *fat jar* executável |
| API | Javalin 6 (Jetty 11), Jackson | REST, WebSocket, arquivos estáticos |
| Testes | JUnit 5, JaCoCo | Testes unitários e de stress, cobertura |
| Frontend | Three.js r160, ES Modules, CSS2DRenderer | Globo WebGL, sem etapa de build |
| CI/CD | GitHub Actions, CodeQL, Dependabot | Testes, análise de segurança, releases |
| IDE | Eclipse (m2e) | Desenvolvimento |

---

## Instalação e execução

### Requisitos

- **JDK 21+** ([Temurin](https://adoptium.net))
- **Maven 3.9+** (já incluso no Eclipse)
- Navegador com **WebGL** (Chrome, Edge, Firefox)

### Início rápido

```bash
git clone https://github.com/adelheid-dev/geochem3d.git
cd geochem3d/backend
mvn package
java -jar target/geochem3d.jar --autostart
```

Abra **http://localhost:7070**. O backend serve a pasta `frontend/` automaticamente.

Também é possível baixar o `geochem3d-<versão>.jar` pronto na página de [Releases](https://github.com/adelheid-dev/geochem3d/releases).

### Opções de linha de comando

| Opção | Padrão | Descrição |
|---|---|---|
| `--port P` | `7070` | Porta HTTP |
| `--seed S` | `42` | Semente da simulação |
| `--tick-ms MS` | `250` | Intervalo real entre ticks (1 tick = 1 dia) |
| `--autostart` | — | Inicia a simulação ao subir o servidor |
| `--frontend DIR` | `./frontend` ou `../frontend` | Pasta do frontend a servir |
| `--console [N]` | `365` | Roda N ticks no console, sem servidor, e sai |
| `--version` | — | Mostra a versão e sai |

### No Eclipse

1. **File → Import → Maven → Existing Maven Projects** → selecione `backend/`.
2. Rode `io.geochem3d.App` com **Run As → Java Application**.
3. Para editar o frontend: **File → Open Projects from File System** → pasta raiz do repositório.

### Scripts

| Script | O que faz |
|---|---|
| `scripts/build-e-rodar.sh` / `.bat` | Testes → stress → modo console → servidor |
| `scripts/publicar-github.sh` / `.ps1` | Cria o repositório no GitHub e envia o código |

---

## Testes e validação

**34 testes automatizados**: 31 unitários e 3 de stress.

| Suíte | Testes | O que valida |
|---|:-:|---|
| `GeometryTest` | 10 | Conversões geográficas, quaternions, SLERP, arcos, colisão segmento-esfera |
| `ChemistryTest` | 9 | Massas molares, balanceamento, fatores estequiométricos, conservação de massa, ΔG, pureza |
| `TradeGraphTest` | 5 | Dijkstra, triangulação por embargo, tarifas, reset |
| `SimulationEngineTest` | 7 | Determinismo por seed, despacho, bloqueios, embargos, reset, topologia |
| `StressTest` | 3 | 10 anos com turbulência alta, 50 seeds, 8 threads concorrentes |

```bash
mvn test              # unitários
mvn test -Pstress     # stress
mvn verify -Pcoverage # unitários + relatório de cobertura (target/site/jacoco)
```

Resultado de referência do stress: **3650 dias simulados em ~0,15 s (~24 mil ticks/s)**, pico de 74 navios e 5146 entregas com a seed 2026, números idênticos em qualquer máquina.

🧪 Lista completa de testes e invariantes: **[docs/TESTING.md](docs/TESTING.md)**

---

## API

| | |
|---|---|
| `GET /api/world` | Topologia: nações, instalações, arcos das rotas |
| `GET /api/state` | Estado do tick atual |
| `POST /api/sim/start` · `pause` · `step?n=` · `reset` | Controle da simulação |
| `POST /api/blockades` · `DELETE /api/blockades/{id}` | Zonas de bloqueio |
| `PUT /api/relations/{A}/{B}` | Relação, tarifa e embargo |
| `POST /api/chemistry/refine` | Calcula um lote de refino |
| `WS /ws/state` | Estado enviado a cada tick |

```bash
curl -X POST localhost:7070/api/chemistry/refine -H "Content-Type: application/json" \
     -d '{"processId":"CU_SMELT","oreTonnes":1000,"oreGrade":0.4,"targetPurity":0.9999}'
```

📡 Referência completa com exemplos em curl, PowerShell, JavaScript e WebSocket: **[docs/API.md](docs/API.md)**

---

## Estrutura do repositório

```
geochem3d/
├── backend/                     # Maven (importar no Eclipse)
│   ├── pom.xml
│   └── src/
│       ├── main/java/io/geochem3d/
│       │   ├── math/            # Vec3, Quaternion, GeoMath, Collision
│       │   ├── chemistry/       # Element, Compound, Reaction, RefiningProcess, ProcessCatalog
│       │   ├── geopolitics/     # Nation, TradeRelation, TradeGraph
│       │   ├── engine/          # SimulationEngine, Scenario, Facility, Route, Ship, Market...
│       │   ├── api/             # ApiServer (REST + WebSocket)
│       │   └── App.java         # ponto de entrada (servidor ou console)
│       └── test/java/...        # JUnit 5: unitários + StressTest
├── frontend/                    # HTML/CSS/JS estáticos (Three.js via import map)
│   ├── index.html
│   ├── css/style.css
│   ├── js/{main,api,globe,ui}.js
│   └── assets/textures/         # texturas opcionais (offline)
├── docs/                        # ARCHITECTURE, API, TESTING, imagens
├── scripts/                     # build-e-rodar, publicar-github
├── .github/                     # CI, CodeQL, release, Dependabot, templates
├── CHANGELOG.md · CONTRIBUTING.md · SECURITY.md · LICENSE
└── README.md
```

---

## Limitações do modelo

> [!WARNING]
> **O GeoChem3D é um projeto didático e de demonstração técnica.** Os parâmetros químicos, econômicos e geopolíticos foram escolhidos para ilustrar os conceitos e **não representam previsões industriais, econômicas ou políticas reais**. Não use os resultados para decisões de investimento, comércio, engenharia de processos ou análise de risco.

**Química**
- ΔH° e ΔS° são valores-padrão a 298 K, aproximados a partir de tabelas e tratados como **constantes com a temperatura**. Não há capacidade calorífica dependente de T nem mudanças de fase. Por exemplo, o zinco é gás acima de 1180 K.
- Cada metal usa **uma reação global simplificada**. Processos reais têm várias etapas: sinterização, conversão, lixiviação, refino Bayer etc.
- O modelo de pureza por passes, as recuperações e as energias por passe são **paramétricos**, não medidos. O gasto de energia do Hall-Héroult cai na ordem de grandeza certa, mas não é um balanço de planta.
- Os teores de minério e concentrado são valores típicos, não de minas específicas.

**Geopolítica e economia**
- 8 nações, 6 minas e 8 refinarias representam um **recorte ilustrativo**, não o mercado global.
- Relações, estabilidade, embargos e bloqueios são **processos aleatórios** calibrados para gerar eventos visíveis. **Não são previsões nem refletem a política real** de nenhum país.
- Os preços seguem um modelo de reversão à média com termo de escassez. Não há demanda explícita, estoques de mercado, câmbio, frete nem especulação.

**Logística e geometria**
- As rotas são **arcos de grande círculo diretos** e podem atravessar continentes. Não há malha de rotas oceânicas.
- A Terra é uma esfera perfeita (raio 6371 km) e o raio dos bloqueios em unidades do globo é aproximado por `r/R`.
- Navios têm velocidade constante, sem clima, filas portuárias, combustível ou capacidade de frota.

**Software**
- O estado fica só **em memória**, sem persistência nem autenticação. A API é feita para uso local e não está pronta para exposição pública.
- Um único cenário vem embutido no código (`Scenario.standard()`).

---

## Roadmap

| Fase | Entrega | Status |
|---|---|:-:|
| 1 | Repositório, licença MIT, `.gitignore`, CI | ✅ |
| 2 | Motor Java (domínio + engine) testado no console | ✅ |
| 3 | API REST + WebSocket | ✅ |
| 4 | Frontend 3D conectado à API | ✅ |
| 5 | Testes de stress e refinamento visual | ✅ |

**Próximos passos**

- [ ] Rotas marítimas reais: grafo de waypoints oceânicos + A*
- [ ] Cenários em JSON/YAML carregáveis pela API
- [ ] Persistência e replay de execuções (H2/PostgreSQL)
- [ ] ΔH e ΔS dependentes da temperatura (polinômios de Shomate)
- [ ] Demanda explícita e elasticidade de preços
- [ ] Testes de integração da API no Maven (hoje cobertos pelo *smoke test* do CI)

---

## Versionamento

O projeto segue o [Versionamento Semântico](https://semver.org/lang/pt-BR/) (`MAJOR.MINOR.PATCH`). O histórico de mudanças está no **[CHANGELOG.md](CHANGELOG.md)**, e cada tag `vX.Y.Z` gera automaticamente uma [Release](https://github.com/adelheid-dev/geochem3d/releases) com o `.jar` executável.

---

## Contribuição

Contribuições são bem-vindas. Leia o **[CONTRIBUTING.md](CONTRIBUTING.md)**: fluxo de branches, padrão de commits ([Conventional Commits](https://www.conventionalcommits.org/pt-br/)), estilo de código e checklist de pull request. Para relatar vulnerabilidades, siga o **[SECURITY.md](SECURITY.md)**.

---

## Licença

Distribuído sob a licença **MIT**. Veja [LICENSE](LICENSE).

As texturas da Terra carregadas pela CDN vêm dos exemplos do [three.js](https://github.com/mrdoob/three.js). Para uso offline, recomenda-se a [NASA Blue Marble](https://visibleearth.nasa.gov/collection/1484/blue-marble), que é de domínio público.
