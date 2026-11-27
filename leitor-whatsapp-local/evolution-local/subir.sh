#!/usr/bin/env sh
# Espelho Linux/Git Bash. No Windows use .\subir.ps1 (caminho oficial).
set -eu
cd "$(dirname "$0")"

if ! command -v docker >/dev/null 2>&1; then
  echo "Docker nao encontrado. No Windows: instale/abra o Docker Desktop."
  exit 1
fi
if ! docker info >/dev/null 2>&1; then
  echo "Docker daemon inacessivel. No Windows: abra o Docker Desktop (icone verde) e tente de novo."
  exit 1
fi

if [ ! -f .env ]; then
  cp .env.example .env
  echo "Criei .env a partir de .env.example — edite AUTHENTICATION_API_KEY, POSTGRES_PASSWORD e os tokens Hostinger."
fi

docker compose up -d

echo ""
echo "Evolution local no ar."
echo "  Manager:  http://localhost:8081/manager"
echo "  Instâncias: ./criar-instancias.sh"
echo "  Parar:     ./parar.sh"
