#!/usr/bin/env sh
# Espelho Linux/Git Bash. No Windows use .\parar.ps1 (caminho oficial).
set -eu
cd "$(dirname "$0")"
docker compose down
echo "Containers parados. Volumes preservados (QR nao precisa ser lido de novo)."
echo "Para apagar sessao: docker compose down -v"
