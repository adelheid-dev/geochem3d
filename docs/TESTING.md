# Testes e validação

O GeoChem3D tem **34 testes automatizados** em JUnit 5 (31 unitários e 3 de stress), uma **verificação de fumaça da API** no CI e **análise estática de segurança** (CodeQL).

- [Como executar](#como-executar)
- [Pirâmide de testes](#pirâmide-de-testes)
- [Testes unitários](#testes-unitários)
- [Testes de stress](#testes-de-stress)
- [Invariantes verificados](#invariantes-verificados)
- [Smoke test da API (CI)](#smoke-test-da-api-ci)
- [Cobertura](#cobertura)
- [Escrevendo novos testes](#escrevendo-novos-testes)

---

## Como executar

### Linha de comando

```bash
cd backend
mvn test                  # 31 testes unitários (~2 s)
mvn test -Pstress         # 3 testes de stress (~1 s)
mvn verify -Pcoverage     # unitários + relatório JaCoCo em target/site/jacoco/index.html
```

Para rodar uma única classe ou método:

```bash
mvn test -Dtest=ChemistryTest
mvn test -Dtest=GeometryTest#segmentSphereCollisionCases
```

### No Eclipse

| Objetivo | Como |
|---|---|
| Todos os unitários | Botão direito em `src/test/java` → **Run As → JUnit Test** |
| Uma classe | Botão direito no arquivo `*Test.java` → **Run As → JUnit Test** |
| Stress | **Run As → Maven build...** → Goals: `test`, Profiles: `stress` |
| Cobertura | **Run As → Maven build...** → Goals: `verify`, Profiles: `coverage` |

> Ao rodar pelo JUnit do Eclipse, o `StressTest` também executa, porque o filtro por tag é do Maven. Ele leva menos de 1 s.

### No GitHub Actions

Cada push e cada pull request para `main` executam, nesta ordem: testes unitários com cobertura → testes de stress → *smoke test* da API com o `.jar` real → verificação de sintaxe do frontend → CodeQL. Veja [`.github/workflows/`](../.github/workflows).

---

## Pirâmide de testes

```
                 ┌───────────────────────┐
                 │  Smoke test da API    │  CI: jar real, HTTP + WebSocket
                 ├───────────────────────┤
                 │  Stress (3)           │  10 anos, 50 seeds, 8 threads
              ┌──┴───────────────────────┴──┐
              │  Motor (7)                  │  determinismo, bloqueios, embargos
          ┌───┴─────────────────────────────┴───┐
          │  Domínio puro (24)                  │  geometria, química, grafo
          └─────────────────────────────────────┘
```

---

## Testes unitários

### `GeometryTest` — álgebra 3D (10 testes)

| Teste | O que verifica |
|---|---|
| `geographicToCartesianRoundTrip` | lat/lon → ℝ³ → lat/lon devolve o original (erro < 1e-7°) e o vetor tem norma 1 |
| `axesConventionIsYUp` | Polo norte = +Y; (0°, 0°) = +X; (0°, 90°L) = −Z (convenção do Three.js) |
| `greatCircleDistanceSaoPauloLisbon` | São Paulo–Lisboa ≈ 7 930 km (±40 km) |
| `quaternionRotates90DegreesAroundY` | Girar +X em 90° em torno de Y dá −Z |
| `quaternionCompositionAndInverse` | `(a·b)v = a(b v)`; `q* (q v) = v`; a rotação preserva a norma |
| `fromToAlignsVectors` | `fromTo(a, b)` leva *a* em *b*, inclusive no caso antipodal (180°) |
| `slerpHalfwayIsHalfAngle` | SLERP em t = 0,5 entre 0° e 90° dá exatamente 45° |
| `greatCircleArcStaysOnSphereAndHitsEndpoints` | O arco começa em *a*, termina em *b*, todos os pontos têm norma 1 e o ponto do meio coincide com o SLERP |
| `segmentSphereCollisionCases` | 7 casos: atravessa, passa ao lado, tangente, inteiramente dentro, termina antes, se afasta, termina dentro |
| `routeArcVsBlockadeOnGlobe` | Um arco no Equador colide com um bloqueio sobre ele e não com outro 40° ao norte |

### `ChemistryTest` — química (9 testes)

| Teste | O que verifica |
|---|---|
| `molarMasses` | Fe₂O₃ = 159,69; Al₂O₃ = 101,96; Ca(OH)₂ = 74,09 (parênteses); Cu₂S = 159,15; fração de Fe em Fe₂O₃ = 0,699 |
| `parserRejectsGarbage` | Elemento inexistente, parêntese aberto e minúsculas geram erro |
| `unbalancedReactionIsRejected` | Uma reação desbalanceada lança exceção no construtor |
| `stoichiometricFactors` | Fe/Fe₂O₃ = 0,6994; Al/Al₂O₃ = 0,5293; Cu/Cu₂S = 0,7986; CO₂/Fe₂O₃ = 0,8268 |
| `massIsConservedAcrossReaction` | Para **todos** os processos do catálogo: Σ massa dos reagentes = Σ massa dos produtos |
| `thermodynamics` | Alto-forno espontâneo; Hall-Héroult não espontâneo; ZnO + C inverte em ~1264 K; K > 1 a 1400 K |
| `graduatedPurity` | Número de passes exato (0 e 3); pureza 1,0 é rejeitada; mais pureza ⇒ menos metal e mais energia |
| `refineBatchBlastFurnace` | Lote de 1000 t: metal teórico, produto entre 600 e 660 t, CO₂ estequiométrico, 1 passe |
| `electrolyticEnergyDominatesAluminium` | Alumínio exige energia elétrica; consumo entre 8 e 25 MWh/t (ordem de grandeza industrial) |

### `TradeGraphTest` — geopolítica (5 testes)

| Teste | O que verifica |
|---|---|
| `directPathWhenCheap` | Sem tarifa, a rota direta A → C é a mais barata |
| `embargoForcesTriangulation` | Com embargo C ← A, o Dijkstra encontra A → B → C |
| `unreachableWhenIsolated` | Se C embarga todos, não há caminho |
| `tariffIsImporterSide` | A tarifa é a do importador sobre o exportador (assimetria) |
| `resetRestoresBaseline` | `reset()` restaura relação, tarifa e embargo iniciais |

### `SimulationEngineTest` — motor (7 testes)

| Teste | O que verifica |
|---|---|
| `sameSeedSameTrajectory` | Duas instâncias com seed 123 → após 300 ticks: mesmos navios, entregas, produção, preços (bit a bit) e eventos |
| `differentSeedsDiverge` | As seeds 1 e 2 geram preços diferentes |
| `shipsAreDispatchedAndDelivered` | Em 120 dias há navios no mar, entregas e produção > 0 de **todos** os metais; todo navio está na superfície (norma 1 ± 1e-3) |
| `manualBlockadeClosesRoutesAndHoldsShips` | Um bloqueio de 1500 km sobre Carajás fecha as 2 rotas de Carajás e retém navios no tick seguinte |
| `manualEmbargoClosesRoute` | Um embargo BRA↔CHN fecha Carajás → Baoshan; a relação fixada (`pinned`) não muda após 50 ticks |
| `resetRestartsTrajectory` | `reset()` com a mesma seed reproduz o mesmo preço após 100 ticks |
| `topologyHasArcsForEveryRoute` | 8 nações; toda rota tem 65 pontos de arco |

---

## Testes de stress

Classe `StressTest`, marcada com `@Tag("stress")` e excluída do `mvn test` padrão.

| Teste | Cenário | Critérios de aprovação |
|---|---|---|
| `tenYearsHighTurbulence` | 3650 ticks, taxa de bloqueio 0,25 (6× o padrão), seed 2026 | Invariantes válidos a cada ano; **< 30 s** no total; frota **< 5000** navios (sem crescimento descontrolado) |
| `manySeedsNoNaN` | 50 seeds × 400 ticks, taxa de bloqueio 0,10 | Nenhuma exceção; invariantes válidos em todas |
| `concurrentSnapshotsWhileRunning` | Loop em 10 ms/tick + 8 threads × 300 iterações lendo snapshots e criando/removendo bloqueios | Nenhum deadlock (timeout de 60 s), nenhuma exceção, invariantes válidos, listeners notificados |

**Resultado de referência** (seed 2026, igual em qualquer máquina, por causa do determinismo):

```
[stress] 3650 ticks em 0,15s (24161 ticks/s), pico de navios=74, entregas=5146
Tests run: 3, Failures: 0, Errors: 0, Skipped: 0
```

O tempo varia conforme o hardware. O pico de navios e as entregas devem ser **exatamente** esses números; se mudarem sem alteração intencional no modelo, alguma coisa quebrou o determinismo.

---

## Invariantes verificados

O método `StressTest.assertInvariants` é aplicado a cada snapshot verificado:

| Domínio | Invariante |
|---|---|
| Mercados | Preço finito e > 0, dentro de `[P₀/20, 20·P₀]` (sem explosão nem colapso) |
| Navios | `0 ≤ progress ≤ 1`; coordenadas finitas |
| Relações | `−1 ≤ relation ≤ 1`; `0 ≤ tariff ≤ 1` |
| Nações | `0 ≤ stability ≤ 1` |
| Instalações | Estoque ≥ 0; produção finita |
| Agregados | Energia total finita |

Invariantes garantidos **por construção** e cobertos pelos testes unitários:

| Invariante | Onde é garantido |
|---|---|
| Toda reação é balanceada | Construtor de `Reaction` |
| Massa conservada | `ChemistryTest.massIsConservedAcrossReaction` |
| Posições sobre a esfera unitária | `GeometryTest`, `SimulationEngineTest` |
| Determinismo por seed | `SimulationEngineTest.sameSeedSameTrajectory` |
| Pureza-alvo em (0, 1) e ≤ 12 passes | `RefiningProcess.passesFor` |
| Raio de bloqueio em (0, 5000] km e coordenadas válidas | `SimulationEngine.addBlockade` |

---

## Smoke test da API (CI)

O script [`scripts/smoke-test.sh`](../scripts/smoke-test.sh) roda no CI contra o `.jar` real e valida a camada HTTP/WebSocket, que os testes JUnit não sobem:

| Verificação | Esperado |
|---|---|
| `GET /api/health` | `status: ok` |
| `GET /api/world` | 8 nações, rotas com arcos |
| `POST /api/sim/step?n=30` | `tick` = 30 |
| `POST /api/blockades` → `DELETE` | 201 e depois 204 |
| `PUT /api/relations/BRA/CHN` | `ok: true` |
| `POST /api/chemistry/refine` (AL_HALL) | `feasible: true`, `electricMWh > 0` |
| Entrada inválida | 400 com campo `error` |
| `GET /` | serve o `index.html` do frontend |
| `WS /ws/state` | recebe `topology` e `state` |

Para rodar localmente, com o servidor no ar:

```bash
bash scripts/smoke-test.sh http://localhost:7070
```

---

## Cobertura

O perfil `coverage` usa o **JaCoCo**:

```bash
mvn verify -Pcoverage
# relatório: backend/target/site/jacoco/index.html
```

No CI, o percentual de linhas cobertas aparece no **resumo da execução** e o relatório HTML fica disponível como *artifact* por 14 dias.

> As classes `ApiServer` e `App` não são cobertas pelo JUnit, porque exigem um servidor HTTP. Elas são validadas pelo smoke test.

---

## Escrevendo novos testes

- Coloque o teste no mesmo pacote da classe testada, em `backend/src/test/java/`.
- Para lógica do domínio (`math`, `chemistry`, `geopolitics`), prefira testes **puros**, sem `SimulationEngine`.
- Para comportamento do motor, use uma **seed fixa** e, quando o acaso atrapalhar, `SimConfig.defaults(seed).withBlockadeRate(0)`.
- Testes lentos (> 1 s) devem levar `@Tag("stress")`.
- Para valores físicos, compare com tolerância (`assertEquals(esperado, atual, delta)`) e cite a origem do valor num comentário.
