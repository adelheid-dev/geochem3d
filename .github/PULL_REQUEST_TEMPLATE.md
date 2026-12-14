## O que muda

<!-- Descreva a mudança em 1–3 frases. Referencie a issue: "Fecha #12". -->

## Tipo

- [ ] `feat` — nova funcionalidade
- [ ] `fix` — correção de bug
- [ ] `docs` — documentação
- [ ] `refactor` / `perf` / `test` / `build` / `ci` / `chore`
- [ ] **Quebra compatibilidade** (API REST/WS, formato do estado ou trajetória por seed)

## Como foi testado

<!-- Comandos executados, cenários manuais, prints do globo se a mudança for visual. -->

## Checklist

- [ ] `mvn verify` passa
- [ ] `mvn test -Pstress` passa (obrigatório se tocar `engine/`)
- [ ] Testes novos ou atualizados para a mudança
- [ ] Mudou o modelo? `docs/ARCHITECTURE.md` atualizado
- [ ] Mudou a API? `docs/API.md` e `scripts/smoke-test.sh` atualizados
- [ ] Entrada adicionada em `CHANGELOG.md` → `[Não lançado]`
- [ ] Commits seguem o [padrão do projeto](../CONTRIBUTING.md#padrão-de-commits)
