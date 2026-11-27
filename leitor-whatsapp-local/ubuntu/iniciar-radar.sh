#!/usr/bin/env bash
# Sobe só o CHIP RADAR (logs em arquivos).
set -euo pipefail
raiz="$(cd "$(dirname "$0")" && pwd)"
cd "$raiz"

if [[ ! -f "$raiz/.env" ]]; then
  echo "Falta o arquivo .env. Copie .env.example e preencha os tokens."
  exit 1
fi

unset PUPPETEER_CACHE_DIR PUPPETEER_TMP_DIR || true
: > radar-saida.log
: > radar-erro.log

nohup node radar.js >> radar-saida.log 2>> radar-erro.log &
echo "Radar PID $! - logs: radar-saida.log / radar-erro.log"
