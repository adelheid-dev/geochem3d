#!/usr/bin/env bash
# Publica o GeoChem3D no GitHub. Uso: ./scripts/publicar-github.sh <usuario> [public|private]
# Pode ser rodado de novo sem problemas: reaproveita o repositório e o remote se já existirem.
set -euo pipefail
USER_GH="${1:?Informe seu usuário do GitHub}"
VIS="${2:-public}"
URL="https://github.com/$USER_GH/geochem3d.git"
cd "$(dirname "$0")/.."
git branch -M main
if command -v gh >/dev/null 2>&1; then
  if gh repo view "$USER_GH/geochem3d" >/dev/null 2>&1; then
    echo "Repositório $USER_GH/geochem3d já existe; só vou enviar o código."
  else
    gh repo create "$USER_GH/geochem3d" --"$VIS" --description "Simulação geoquímica e geopolítica 3D (Java + Three.js)"
  fi
else
  read -rp "GitHub CLI não encontrado: crie o repositório vazio 'geochem3d' em https://github.com/new e pressione Enter "
fi
if git remote get-url origin >/dev/null 2>&1; then git remote set-url origin "$URL"; else git remote add origin "$URL"; fi
git push -u origin main
echo "Publicado: https://github.com/$USER_GH/geochem3d"
