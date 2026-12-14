#!/usr/bin/env bash
# Fases 2–5 em sequência: testes, stress, console, servidor. Uso: ./scripts/build-e-rodar.sh
set -euo pipefail
cd "$(dirname "$0")/../backend"
mvn -B package                      # compila + testes unitários + jar
mvn -B test -Pstress                # Fase 5: stress
java -jar target/geochem3d.jar --console 365    # Fase 2: console
echo "Abrindo servidor em http://localhost:7070 (Ctrl+C para sair)"
java -jar target/geochem3d.jar --autostart --frontend ../frontend
