# GeoChem3D

Simulação full-stack de cadeias globais de minerais: **álgebra 3D** (globo, quaternions, colisão), **química de refino** (estequiometria, pureza graduável, termodinâmica) e **geopolítica estocástica** (grafo comercial com tarifas, embargos e bloqueios), com visualização em um globo 3D no navegador.

```
┌──────────────────────── backend (Java 21) ────────────────────────┐        ┌──────── frontend (Three.js) ────────┐
│ math/         Vec3 · Quaternion · GeoMath · Collision             │        │ globo WebGL, rotas, navios,         │
│ chemistry/    Compound · Reaction · RefiningProcess               │  REST  │ zonas de bloqueio, embargos,        │
│ geopolitics/  Nation · TradeRelation · TradeGraph (Dijkstra)      │ ─────▶ │ mercados, matriz de relações,       │
│ engine/       SimulationEngine (tick) · Scenario · Snapshots      │  WS    │ laboratório de refino               │
│ api/          ApiServer (Javalin: REST + WebSocket)               │ ─────▶ │                                     │
└───────────────────────────────────────────────────────────────────┘        └─────────────────────────────────────┘
```

## Requisitos

- JDK 21+ (Temurin recomendado)
- Maven 3.9+ (o Eclipse já traz o m2e embutido)
- Navegador com WebGL (Chrome, Firefox, Edge)

## Início rápido

```bash
cd backend
mvn package                       # compila, roda testes e gera target/geochem3d.jar
java -jar target/geochem3d.jar --autostart
```

Abra **http://localhost:7070** — o backend serve a pasta `frontend/` automaticamente.

Modo console (Fase 2, sem servidor):

```bash
java -jar target/geochem3d.jar --console 365 --seed 7
```

Opções: `--seed S`, `--port P`, `--tick-ms MS`, `--frontend DIR`, `--autostart`, `--console [N]`.

## Eclipse IDE

1. **File → Import → Maven → Existing Maven Projects** e selecione a pasta `backend/`.
2. Rode `io.geochem3d.App` com **Run As → Java Application**.
   - Para o modo console: *Run Configurations → Arguments →* `--console 365`.
   - O servidor encontra `../frontend` sozinho (o diretório de trabalho padrão do Eclipse é `backend/`);
     em outro layout, passe `--frontend <pasta>`.
   - Acentos no console: *Run Configurations → Common → Encoding → UTF-8*.
3. Testes: clique direito em `src/test/java` → **Run As → JUnit Test**.
4. Frontend: são arquivos estáticos (ES modules + import map, sem build). Edite em `frontend/`
   e recarregue o navegador. Se preferir servi-los separadamente (ex.: Live Server na porta 5500),
   o cliente aponta para `http://localhost:7070` sozinho; para outro host use `?api=http://host:porta`.

## Testes

```bash
mvn test            # unitários: geometria, química, grafo, motor (determinismo por seed)
mvn test -Pstress   # Fase 5: 10 anos simulados, 50 seeds, leitores concorrentes
```

## Roadmap

| Fase | Entrega | Status |
|------|---------|--------|
| 1 | Repositório, `LICENSE` (MIT), `.gitignore`, CI no GitHub Actions | ✅ |
| 2 | Motor Java (`math`, `chemistry`, `geopolitics`, `engine`) testado no console | ✅ |
| 3 | API REST + WebSocket (Javalin) acoplada ao motor | ✅ |
| 4 | Frontend Three.js consumindo a API | ✅ |
| 5 | Testes de stress e refinamento visual | ✅ base; ver *Próximos passos* |

### Próximos passos sugeridos

- Roteamento marítimo real (grafo de waypoints oceânicos + A*), em vez de grandes círculos diretos.
- Carregar cenários de JSON/YAML (`src/main/resources/scenarios/`).
- Persistência de execuções e replay por seed (H2/PostgreSQL).
- Frontend com Vite + TypeScript, se o projeto crescer.

## Tudo de uma vez

```bash
./scripts/build-e-rodar.sh        # Linux/macOS: testes → stress → console → servidor
scripts\build-e-rodar.bat         # Windows
```

## Publicar no GitHub

O repositório já vem com o histórico git (um commit por fase). Para publicar:

```bash
./scripts/publicar-github.sh <seu-usuario> public               # Linux/macOS
.\scripts\publicar-github.ps1 -Usuario <seu-usuario>            # Windows (PowerShell)
```

Com o [GitHub CLI](https://cli.github.com) (`gh auth login`) o script cria o repositório e faz o push;
sem ele, peça para você criar o repositório vazio em github.com/new e então faz o push.

## Documentação

- [Arquitetura e modelos](docs/ARCHITECTURE.md)
- [Referência da API](docs/API.md)

## Licença

[MIT](LICENSE)
