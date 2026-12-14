# Arquitetura e modelos

## Camadas

| Pacote | Responsabilidade | Dependências |
|--------|------------------|--------------|
| `io.geochem3d.math` | Vetores, quaternions, conversão geográfica, colisão | nenhuma |
| `io.geochem3d.chemistry` | Fórmulas, reações balanceadas, refino | nenhuma |
| `io.geochem3d.geopolitics` | Nações e grafo comercial dirigido | nenhuma |
| `io.geochem3d.engine` | Cenário, estado do mundo, loop de simulação, DTOs | as três acima |
| `io.geochem3d.api` | REST/JSON + WebSocket | `engine`, Javalin, Jackson |

O domínio (`math`, `chemistry`, `geopolitics`, `engine`) é Java puro, sem frameworks: pode ser
testado no console e trocado de camada de API (Spring Boot, por exemplo) sem mudanças.

## Loop de integração

```
 ┌────────── backend ──────────┐            ┌────────── navegador ──────────┐
 │ ScheduledExecutor           │            │                               │
 │   └─ engine.step()  (1 dia) │            │ GET /api/world (1×)           │
 │   └─ engine.snapshot()      │──WS push──▶│ onState → Globe.update()      │
 │        └─ listeners         │            │   interpola navios até o      │
 │ GET /api/state  ◀───────────┼──polling───│   próximo tick (fallback)     │
 └─────────────────────────────┘            └───────────────────────────────┘
```

O motor é `synchronized`: o agendador escreve, a API lê snapshots imutáveis (records).
O frontend tenta WebSocket; após 3 falhas usa polling REST a cada 1 s.

## Álgebra 3D

**Geográfico → R³** (globo unitário, Y para cima, igual ao Three.js):

```
x =  cos(φ) cos(λ)      y = sin(φ)      z = −cos(φ) sin(λ)
```

**Rotas**: arco de grande círculo amostrado girando `a` em torno de `a × b` com quaternions
(`GeoMath.greatCircleArc`). Os navios usam SLERP vetorial para a posição na fração `t`.

**Quaternions**: `q = (cos θ/2, n̂ sin θ/2)`; rotação `v' = q v q*` (forma otimizada
`v + 2w(u×v) + 2u×(u×v)`), composição pelo produto de Hamilton e SLERP.

**Colisão segmento-esfera** (`Collision.segmentIntersectsSphere`): com `d = B − A`, `m = A − C`,
resolve `|d|² t² + 2(m·d) t + (|m|² − r²) = 0` e verifica raiz em `[0, 1]`. Usado em dois níveis:

1. **Rota inteira** × bloqueio → rota marcada `BLOCKADE` e excluída do despacho.
2. **Passo do navio** (posição atual → próxima) × bloqueio → navio `HELD` até o bloqueio expirar.

Raio do bloqueio em unidades do globo: `r_km / 6371`.

## Química

- `Compound.of("Ca(OH)2")` — parser recursivo, massa molar por elementos IUPAC.
- `Reaction` valida o balanceamento atômico no construtor.
- **Fator estequiométrico**: `(ν_metal · M_metal) / (ν_mineral · M_mineral)`.
- **Termodinâmica**: `ΔG(T) = ΔH − TΔS`; `T* = ΔH/ΔS`; `K = exp(−ΔG/RT)`.
  Processos com `ΔG > 0` só são viáveis se eletrolíticos (Hall-Héroult), e a energia elétrica mínima
  é `ΔG / η`.
- **Pureza graduável**: cada passe remove a fração η das impurezas, então
  `p_n = 1 − (1 − p₀)(1 − η)ⁿ`; o número de passes para a pureza-alvo `p*` é
  `n = ⌈ln((1 − p*)/(1 − p₀)) / ln(1 − η)⌉`. Cada passe custa energia e perde `(1 − r)` do metal.
- **Energia do lote**: aquecimento sensível + `max(0, ΔH)` + eletrólise + passes.

| Processo | Reação | ΔH (kJ) | ΔS (J/K) | T (K) |
|----------|--------|---------|----------|-------|
| FE_BLAST | Fe₂O₃ + 3CO → 2Fe + 3CO₂ | −24,8 | +15,2 | 1800 |
| CU_SMELT | Cu₂S + O₂ → 2Cu + SO₂ | −217,3 | −11,5 | 1500 |
| AL_HALL | 2Al₂O₃ + 3C → 4Al + 3CO₂ | +2170,9 | +635,7 | 1233 |
| ZN_CARBO | ZnO + C → Zn + CO | +240,0 | +189,9 | 1373 |

Valores padrão a 298 K, aproximados a partir de ΔH°f e S° tabelados; o modelo é didático e não
substitui dados de processo industrial.

## Geopolítica e simulação estocástica

Gerador: `SplittableRandom(seed)`. Mesma seed + mesmos parâmetros ⇒ trajetória idêntica (há teste).
Todas as coleções iteradas na simulação são ordenadas (`LinkedHashMap`/listas) para manter o determinismo.

A cada tick (1 dia):

1. **Estabilidade** de cada nação: Ornstein-Uhlenbeck em torno do valor base.
2. **Relações** de cada par: choque compartilhado `0,8·ε₁` + idiossincrático `0,6·ε₂`, reversão à
   média θ e volatilidade amplificada pela instabilidade do par.
   Tarifa = base + 0,4·max(0, −relação). Embargo com **histerese**: liga abaixo de −0,55, desliga acima de −0,25.
   Relações ajustadas pela API ficam fixadas (`pinned`) e não sofrem a dinâmica.
3. **Bloqueios**: probabilidade por tick `p = taxa · (0,5 + 2·instabilidade média)`, num chokepoint
   aleatório, com raio de 300–1200 km e duração de 10–60 dias.
4. **Rotas**: `EMBARGO` se exportador ou importador embargou o outro; `BLOCKADE` se o arco colide.
5. **Navios** avançam `v / L` por tick; ao chegar, o lote é refinado (`RefiningProcess.refine`).
6. **Minas** produzem `taxa · max(0, 1 + 0,15ε) · (0,5 + 0,5·estabilidade)` e despacham navios pela
   rota aberta de menor custo `L · (1 + tarifa)`.
7. **Preços**: `ln P' = ln P + κ(ln P₀ − ln P) + β·escassez + σε`, com escassez medida pela oferta
   suavizada (EMA) em relação à nominal.

O grafo também expõe `cheapestTradePath` (Dijkstra sobre custo = 1 + tarifa + hostilidade, com
arestas embargadas excluídas) — útil para analisar triangulação comercial.
