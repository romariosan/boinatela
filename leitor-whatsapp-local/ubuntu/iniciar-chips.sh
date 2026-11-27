#!/usr/bin/env bash
# Sobe os três chips em background.
set -euo pipefail
raiz="$(cd "$(dirname "$0")" && pwd)"
cd "$raiz"

if [[ ! -f "$raiz/.env" ]]; then
  echo "Falta o arquivo .env. Copie .env.example e preencha os dois tokens."
  exit 1
fi

"$raiz/iniciar-sistema.sh"
"$raiz/iniciar-radar.sh"
"$raiz/iniciar-consultor.sh"
