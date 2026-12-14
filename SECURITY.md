# Política de segurança

## Versões suportadas

| Versão | Suporte |
|---|---|
| 0.1.x | ✅ correções de segurança |
| < 0.1 | ❌ |

## Como relatar uma vulnerabilidade

**Não abra uma issue pública.** Use o relato privado do GitHub:

👉 [Report a vulnerability](https://github.com/adelheid-dev/geochem3d/security/advisories/new)

Inclua:

- a descrição do problema e o impacto;
- os passos para reproduzir (versão, comando, requisição);
- uma sugestão de correção, se tiver.

Você deve receber uma resposta inicial em até **7 dias**. Depois da correção, a vulnerabilidade é divulgada num *security advisory*, com crédito a quem relatou, se desejar.

## Escopo e modelo de ameaça

O GeoChem3D é uma **aplicação didática para execução local**. Por projeto:

- a API **não tem autenticação** e aceita requisições de qualquer origem (CORS aberto);
- o estado fica só em memória;
- o servidor escuta em todas as interfaces (`0.0.0.0`) na porta configurada.

Portanto, **não exponha o servidor à internet** nem a redes não confiáveis. Para isso, coloque-o atrás de um proxy reverso com autenticação e TLS.

Relatos sobre a ausência de autenticação ou CORS aberto são **esperados** e não são considerados vulnerabilidades. São bem-vindos relatos de, por exemplo:

- execução de código ou leitura de arquivos fora da pasta do frontend (*path traversal*);
- negação de serviço com requisições pequenas (por exemplo, entradas que travem o motor);
- injeção de conteúdo (XSS) no frontend a partir de dados da API;
- dependências com vulnerabilidades conhecidas que não foram atualizadas.

## Verificações automáticas

- **CodeQL** analisa Java e JavaScript a cada push, pull request e semanalmente.
- **Dependabot** propõe atualizações de dependências Maven e de GitHub Actions toda semana.
- **Dependency Review** bloqueia pull requests que introduzam dependências com vulnerabilidades de severidade alta.

Recomenda-se também ativar, em *Settings → Code security*: **Dependabot alerts**, **Secret scanning** e **Private vulnerability reporting**.
