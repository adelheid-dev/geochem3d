#!/usr/bin/env bash
# Publica o GeoChem3D no GitHub. Uso: ./scripts/publicar-github.sh <usuario> [public|private]
set -euo pipefail
USER_GH="${1:?Informe seu usuário do GitHub}"
VIS="${2:-public}"
cd "$(dirname "$0")/.."
git branch -M main
if command -v gh >/dev/null 2>&1; then
  gh repo create "$USER_GH/geochem3d" --"$VIS" --source . --remote origin --push \
     --description "Simulação geoquímica e geopolítica 3D (Java + Three.js)"
else
  echo "GitHub CLI não encontrado: crie o repositório vazio 'geochem3d' em https://github.com/new e pressione Enter."
  read -r
  git remote add origin "https://github.com/$USER_GH/geochem3d.git" 2>/dev/null || true
  git push -u origin main
fi
