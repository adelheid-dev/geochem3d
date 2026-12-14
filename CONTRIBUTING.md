# Como contribuir

Obrigado pelo interesse no GeoChem3D. Este guia explica como preparar o ambiente, organizar o trabalho em branches, escrever commits e abrir pull requests.

- [Ambiente](#ambiente)
- [Fluxo de trabalho](#fluxo-de-trabalho)
- [Padrão de commits](#padrão-de-commits)
- [Padrões de código](#padrões-de-código)
- [Testes](#testes)
- [Pull requests](#pull-requests)
- [Lançando uma versão](#lançando-uma-versão)

---

## Ambiente

| Ferramenta | Versão |
|---|---|
| JDK | 21 ou superior (o CI usa Temurin 21) |
| Maven | 3.9+ (ou o embutido no Eclipse) |
| Node.js | 22+ (opcional; só para o smoke test e a verificação de sintaxe do JS) |
| Navegador | com WebGL |

```bash
git clone https://github.com/adelheid-dev/geochem3d.git
cd geochem3d/backend
mvn verify                       # compila e roda os testes
java -jar target/geochem3d.jar   # http://localhost:7070
```

No Eclipse, importe `backend/` como **Existing Maven Project**. Veja o [README](README.md#no-eclipse).

---

## Fluxo de trabalho

A branch `main` está sempre verde no CI e pronta para gerar uma release.

1. Abra (ou escolha) uma **issue** descrevendo o problema ou a ideia.
2. Crie uma branch a partir da `main`:

   | Prefixo | Uso | Exemplo |
   |---|---|---|
   | `feat/` | funcionalidade | `feat/rotas-oceanicas` |
   | `fix/` | correção | `fix/bussola-polo-norte` |
   | `docs/` | documentação | `docs/exemplos-python` |
   | `refactor/`, `test/`, `ci/`, `chore/` | demais | `ci/cache-node` |

3. Faça commits pequenos e coerentes, seguindo o [padrão de commits](#padrão-de-commits).
4. Rode os testes localmente.
5. Abra um **pull request** para a `main` e preencha o checklist.
6. Depois de aprovado e com o CI verde, faça o merge por **squash** (o título do PR vira o commit) ou por **rebase**.

---

## Padrão de commits

O projeto usa **[Conventional Commits](https://www.conventionalcommits.org/pt-br/v1.0.0/)**, com mensagens em **português**, no **imperativo** e com **até 72 caracteres** no título.

```
<tipo>(<escopo opcional>): <descrição curta no imperativo>

[corpo opcional: o quê e por quê, não o como]

[rodapé opcional: BREAKING CHANGE: ..., Fecha #12]
```

### Tipos

| Tipo | Uso | Efeito na versão |
|---|---|---|
| `feat` | nova funcionalidade | MINOR |
| `fix` | correção de bug | PATCH |
| `perf` | melhoria de desempenho | PATCH |
| `refactor` | mudança interna sem alterar comportamento | — |
| `test` | testes novos ou ajustados | — |
| `docs` | apenas documentação | — |
| `build` | Maven, dependências, empacotamento | — |
| `ci` | workflows do GitHub Actions | — |
| `style` | formatação, sem mudança de lógica | — |
| `chore` | manutenção geral | — |

### Escopos

`math` · `chemistry` · `geopolitics` · `engine` · `api` · `frontend` · `docs` · `ci` · `build`

### Exemplos

```text
feat(chemistry): adicionar processo de lixiviação de níquel
fix(frontend): corrigir bússola quando a câmera passa sobre o polo
perf(engine): evitar recálculo de colisão de rotas sem bloqueios ativos
docs(api): incluir exemplos em Python
test(math): cobrir colisão de segmento degenerado
ci: adicionar cache do npm no job de frontend
build(deps): atualizar Javalin para 6.4.0
```

### Mudanças que quebram compatibilidade

Marque com `!` e explique no rodapé:

```text
feat(api)!: renomear campo cargoKt para cargoTonnes

BREAKING CHANGE: clientes que leem ships[].cargoKt devem usar ships[].cargoTonnes.
```

> **Atenção ao determinismo.** Qualquer mudança que altere a sequência de números aleatórios ou o modelo (nova etapa no tick, outra ordem de iteração, novo parâmetro com efeito) **muda as trajetórias por seed**. Isso é permitido, mas deve ser dito no corpo do commit e registrado no CHANGELOG em *Alterado*. Os números de referência do `StressTest` e da documentação também precisam ser atualizados.

---

## Padrões de código

### Java

- **Java 21**: prefira `record` para dados imutáveis, `switch` com setas e `var` quando o tipo for óbvio.
- Indentação de **4 espaços**, chaves na mesma linha, linhas de até ~120 colunas.
- **Javadoc e comentários em português**; nomes de classes e métodos em inglês, como no código existente.
- **Camadas** (veja [ARCHITECTURE.md](docs/ARCHITECTURE.md#2-separação-em-camadas)):
  - `math`, `chemistry` e `geopolitics` **não importam** nada de outros pacotes do projeto nem bibliotecas externas.
  - Só o `engine` usa aleatoriedade, sempre pelo `RandomGenerator` do motor, **nunca** `Math.random()` ou `new Random()`.
  - Só a `api` conhece Javalin e Jackson.
- Coleções que a simulação percorre devem ter ordem estável (`LinkedHashMap`, `List`), nunca `HashMap` ou `HashSet` iterados.
- Valide entradas públicas com `IllegalArgumentException` e mensagem em português; a API converte isso em 400.
- Constantes físicas e parâmetros de modelo levam comentário com **unidade** e, quando aplicável, **fonte**.

### JavaScript / CSS

- ES Modules, sem etapa de build; indentação de **2 espaços**; `const`/`let`, nunca `var`.
- `globe.js` só cuida da cena 3D; `ui.js`, só do DOM dos painéis; `api.js`, só da comunicação.
- Cores e espaçamentos via variáveis CSS em `:root`.

### Arquivos

O [`.editorconfig`](.editorconfig) define codificação UTF-8, fim de linha e indentação. O Eclipse respeita esse arquivo com o plugin *EditorConfig* do Marketplace.

---

## Testes

| Mudou | Rode |
|---|---|
| Qualquer código Java | `mvn verify` |
| `engine/` | `mvn verify` e `mvn test -Pstress` |
| `api/` | suba o servidor e rode `bash scripts/smoke-test.sh` |
| Frontend | abra no navegador e confira o console (F12); o CI verifica a sintaxe |

Regras:

- Toda correção de bug vem com um teste que falhava antes.
- Toda funcionalidade de domínio vem com testes unitários.
- Use seed fixa em testes do motor.

Detalhes em [docs/TESTING.md](docs/TESTING.md).

---

## Pull requests

- Um PR resolve **um** assunto. Refatorações grandes vão em PR separado.
- O título segue o padrão de commits, por exemplo `feat(engine): bloqueios com raio variável`.
- Para mudanças visuais, anexe um print ou GIF.
- O CI precisa estar verde: testes, stress, smoke test, frontend e CodeQL.
- Atualize o `CHANGELOG.md` na seção **[Não lançado]**.

---

## Lançando uma versão

_Para mantenedores._

1. Escolha a versão pelo [SemVer](https://semver.org/lang/pt-BR/) e pela tabela no topo do [CHANGELOG](CHANGELOG.md).
2. Atualize `<version>` em `backend/pom.xml`.
3. No `CHANGELOG.md`, renomeie **[Não lançado]** para `[X.Y.Z] - AAAA-MM-DD`, crie uma nova seção [Não lançado] vazia e atualize os links no fim do arquivo.
4. Faça o commit e crie a tag:

   ```bash
   git commit -am "chore(release): 0.2.0"
   git tag -a v0.2.0 -m "GeoChem3D 0.2.0"
   git push origin main --follow-tags
   ```

5. O workflow **Release** confere se a tag bate com o `pom.xml`, roda todos os testes e publica a release com o `geochem3d-v0.2.0.jar` e as notas extraídas do CHANGELOG.
