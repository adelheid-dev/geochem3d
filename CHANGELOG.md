# Changelog

Todas as mudanças relevantes do projeto são registradas aqui.

O formato segue o [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/) e o projeto adota o [Versionamento Semântico](https://semver.org/lang/pt-BR/).

**Como ler as versões** (`MAJOR.MINOR.PATCH`):

| Incrementa | Quando |
|---|---|
| **MAJOR** | Quebra a API REST/WebSocket ou o formato do estado. Enquanto estiver em `0.x`, quebras incrementam o **MINOR** |
| **MINOR** | Nova funcionalidade compatível, ou mudança de modelo que **altera as trajetórias por seed** (sinalizada em *Alterado*) |
| **PATCH** | Correções sem mudança de comportamento observável |

---

## [Não lançado]

_Nada ainda._

---

## [0.1.0] - 2026-12-14

Primeira versão pública.

### Adicionado

**Motor e domínio (Java 21)**
- `math`: `Vec3`, `Quaternion` (eixo-ângulo, `fromTo`, Hamilton, SLERP), `GeoMath` (lat/lon ↔ ℝ³, grande círculo), `Collision` (segmento-esfera, polilinha-esfera).
- `chemistry`: parser de fórmulas com parênteses, massas molares IUPAC, `Reaction` com validação de balanceamento, ΔG(T), temperatura de inversão, constante de equilíbrio; `RefiningProcess` com pureza graduável, energia e subprodutos; catálogo com Fe (alto-forno), Cu (fundição), Al (Hall-Héroult) e Zn (carbotermia).
- `geopolitics`: `Nation`, `TradeRelation` (relação, tarifa, embargo, fixação), `TradeGraph` com Dijkstra.
- `engine`: `SimulationEngine` com tick diário, processos de Ornstein-Uhlenbeck, embargos com histerese, bloqueios em 10 pontos de estrangulamento, despacho por custo, navios retidos por colisão, refino na chegada, formação de preços; cenário padrão com 8 nações, 6 minas e 8 refinarias; determinismo por seed.
- Modo console: `--console [N]`.

**API**
- REST com Javalin 6: simulação, bloqueios, relações, rota comercial, química.
- WebSocket `/ws/state` com envio a cada tick e comandos `start`/`pause`/`step`.
- O servidor também serve o frontend estático; CORS liberado.
- Mensagem clara quando a porta está ocupada; opção `--version`.

**Frontend**
- Globo Three.js no estilo de mapas por satélite: oceano azul-marinho, rótulos de oceanos e continentes, Equador, trópicos e círculos polares, atmosfera fina.
- Rotas, navios interpolados (InstancedMesh), bloqueios pulsantes, embargos como arcos entre países.
- Rotação livre com bússola; criação de bloqueios por clique; matriz de relações clicável.
- Painéis de mercados (sparklines), indicadores, eventos e laboratório de refino.
- Layout responsivo com gavetas no celular; WebSocket com fallback para polling.

**Qualidade e projeto**
- 31 testes unitários e 3 testes de stress (JUnit 5); perfil de cobertura com JaCoCo.
- CI no GitHub Actions: testes, cobertura, stress, smoke test da API com o jar real, verificação estática do frontend e ShellCheck.
- CodeQL (Java e JavaScript), Dependabot e revisão de dependências em pull requests.
- Release automática por tag `vX.Y.Z` com o `.jar` anexado.
- Documentação: README, arquitetura com diagramas UML, referência da API, testes, guia de contribuição, política de segurança.
- Scripts de build/execução e de publicação no GitHub (Windows e Linux/macOS).

### Limitações conhecidas
- Rotas em grande círculo direto (podem cruzar continentes).
- Parâmetros químicos e geopolíticos didáticos; veja *Limitações do modelo* no README.
- API sem autenticação, para uso local.

[Não lançado]: https://github.com/adelheid-dev/geochem3d/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/adelheid-dev/geochem3d/releases/tag/v0.1.0
