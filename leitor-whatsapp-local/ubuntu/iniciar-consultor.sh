#!/usr/bin/env bash
# Sobe só o CHIP CONSULTOR (logs em arquivos).
set -euo pipefail
raiz="$(cd "$(dirname "$0")" && pwd)"
cd "$raiz"

if [[ ! -f "$raiz/.env" ]]; then
  echo "Falta o arquivo .env. Copie .env.example e preencha os tokens."
  exit 1
fi

unset PUPPETEER_CACHE_DIR PUPPETEER_TMP_DIR || true
: > consultor-saida.log
: > consultor-erro.log

nohup node consultor.js >> consultor-saida.log 2>> consultor-erro.log &
echo "Consultor PID $! - logs: consultor-saida.log / consultor-erro.log"
