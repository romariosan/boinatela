#!/usr/bin/env bash
# Sobe só o CHIP SISTEMA (logs em arquivos).
set -euo pipefail
raiz="$(cd "$(dirname "$0")" && pwd)"
cd "$raiz"

if [[ ! -f "$raiz/.env" ]]; then
  echo "Falta o arquivo .env. Copie .env.example e preencha os tokens."
  exit 1
fi

unset PUPPETEER_CACHE_DIR PUPPETEER_TMP_DIR || true
: > sistema-saida.log
: > sistema-erro.log

nohup node sistema.js >> sistema-saida.log 2>> sistema-erro.log &
echo "Sistema PID $! - logs: sistema-saida.log / sistema-erro.log"
