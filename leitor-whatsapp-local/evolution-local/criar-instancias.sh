#!/usr/bin/env sh
# Cria as 3 instâncias CompreGado e configura o webhook do scraper → Hostinger.
set -eu
cd "$(dirname "$0")"

if [ ! -f .env ]; then
  echo "Falta .env — rode ./subir.sh ou copie .env.example para .env e preencha." >&2
  exit 1
fi

# shellcheck disable=SC1091
set -a
# Lê só KEY=VALUE sem exportar comentários
while IFS= read -r line || [ -n "$line" ]; do
  case "$line" in
    ''|\#*) continue ;;
    *=*) eval "export $line" ;;
  esac
done < .env
set +a

BASE="${SERVER_URL:-http://localhost:8081}"
BASE="${BASE%/}"
APIKEY="${AUTHENTICATION_API_KEY:-}"
TOKEN="${WHATSAPP_WEBHOOK_TOKEN:-}"
WEBHOOK_SCRAPER_URL="${WEBHOOK_SCRAPER_URL:-https://api.appcompregado.com.br/api/webhook/whatsapp-scraper}"
SYS="${INSTANCE_SYSTEM:-compregado-system}"
SCR="${INSTANCE_SCRAPER:-compregado-scraper}"
CON="${INSTANCE_CONSULTANT:-compregado-consultant}"

if [ -z "$APIKEY" ] || echo "$APIKEY" | grep -q '^CHANGE_ME'; then
  echo "Defina AUTHENTICATION_API_KEY real no .env (não deixe CHANGE_ME)." >&2
  exit 1
fi

criar() {
  nome="$1"
  echo "Criando instância $nome ..."
  code=$(curl -s -o /tmp/evo-create.json -w "%{http_code}" -X POST "$BASE/instance/create" \
    -H "apikey: $APIKEY" -H "Content-Type: application/json" \
    -d "{\"instanceName\":\"$nome\",\"integration\":\"WHATSAPP-BAILEYS\",\"qrcode\":true}" || true)
  if [ "$code" = "201" ] || [ "$code" = "200" ]; then
    echo "  ok: $nome"
  else
    echo "  resposta HTTP $code ao criar $nome (pode já existir). Corpo:"
    cat /tmp/evo-create.json 2>/dev/null || true
    echo ""
  fi
}

criar "$SYS"
criar "$SCR"
criar "$CON"

echo "Configurando webhook do scraper → $WEBHOOK_SCRAPER_URL"
if [ -z "$TOKEN" ] || echo "$TOKEN" | grep -q '^CHANGE_ME'; then
  echo "WHATSAPP_WEBHOOK_TOKEN ainda é placeholder — a Hostinger vai responder 401/503 até o token real da VPS."
fi

curl -s -X POST "$BASE/webhook/set/$SCR" \
  -H "apikey: $APIKEY" -H "Content-Type: application/json" \
  -d "{\"enabled\":true,\"url\":\"$WEBHOOK_SCRAPER_URL\",\"webhookByEvents\":false,\"webhookBase64\":true,\"headers\":{\"X-Webhook-Token\":\"$TOKEN\"},\"events\":[\"MESSAGES_UPSERT\"]}" \
  && echo "" && echo "  webhook enviado"

echo ""
echo "Próximos passos:"
echo "  1. Abra $BASE/manager"
echo "  2. Conecte cada instância e leia o QR no celular"
echo "  3. No grupo do scraper, mande uma oferta e confira a API Hostinger"
echo "  QR via API: curl -s -H \"apikey: \$AUTHENTICATION_API_KEY\" $BASE/instance/connect/$SCR"
