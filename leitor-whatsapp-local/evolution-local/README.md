# Evolution API local — Windows (Docker Desktop)

Stack **só Evolution API + Postgres** no seu PC, para ler o QR com IP brasileiro e mandar webhooks para a API Hostinger (`api.appcompregado.com.br`).

Não sobe a API Spring nem o Postgres do app. Imagem: `evoapicloud/evolution-api:v2.3.7` (mesma família do deploy).

---

## Do zero até o QR (Windows)

### 1. Pré-requisito

1. Instale o [Docker Desktop](https://www.docker.com/products/docker-desktop/) e **deixe rodando** (ícone da baleia verde na bandeja).
2. Porta **8081** livre (e **5433** se for abrir o Postgres no host).
3. PowerShell nesta pasta.

Se `docker info` falhar com `dockerDesktopLinuxEngine`, o Desktop não está ligado — abra o app e espere ficar pronto.

### 2. Configurar `.env` (uma vez)

```powershell
cd C:\Users\romar\OneDrive\Documentos\app\leitor-whatsapp-local\evolution-local
copy .env.example .env
notepad .env
```

Troque pelo menos:

| Variável | O que colocar |
|---|---|
| `AUTHENTICATION_API_KEY` | Chave **nova** só deste PC (ex.: `openssl rand -hex 24`) — **não** invente/cole token de produção no git |
| `POSTGRES_PASSWORD` | Senha só letras/números (ex.: `openssl rand -hex 16`) |
| `WHATSAPP_WEBHOOK_TOKEN` | Mesmo valor da VPS (`deploy/.env`) — só quando for testar webhook Hostinger |
| `ROBO_TOKEN` | Mesmo da VPS — só se for testar o robô |

`.\subir.ps1` também cria o `.env` automaticamente se faltar (ainda com `CHANGE_ME`).

### 3. Subir

```powershell
.\subir.ps1
```

O script: checa se o Docker Desktop está no ar, valida o compose, sobe os containers e imprime a URL do Manager.

Aguarde ~30–60 s:

```powershell
docker compose ps
```

### 4. Manager + API Key

Abra: **http://localhost:8081/manager**

- **Server URL:** `http://localhost:8081`
- **API Key:** valor de `AUTHENTICATION_API_KEY` no `.env`

### 5. Criar instâncias

```powershell
.\criar-instancias.ps1
```

Cria:

| Instância | Papel |
|---|---|
| `compregado-system` | Chip sistema (OTP / alertas) |
| `compregado-scraper` | Chip radar (grupos → webhook Hostinger) |
| `compregado-consultant` | Chip consultor |

E configura o webhook do **scraper** para `https://api.appcompregado.com.br/api/webhook/whatsapp-scraper`.

### 6. Escanear o QR

1. No Manager, abra uma instância (comece pelo `compregado-scraper` se for testar captura).
2. Mostre o QR.
3. No celular: WhatsApp → **Aparelhos conectados** → **Conectar um aparelho** → leia o QR.
4. Status deve ir para `open` / conectado.

QR via API (opcional):

```powershell
$K = (Get-Content .env | Where-Object { $_ -match '^AUTHENTICATION_API_KEY=' }) -replace '^AUTHENTICATION_API_KEY=',''
Invoke-RestMethod -Headers @{ apikey = $K } "http://localhost:8081/instance/connect/compregado-scraper"
```

### 7. Parar

```powershell
.\parar.ps1
```

Volumes ficam (sessão WhatsApp preservada). Zerar tudo e forçar novo QR:

```powershell
.\parar.ps1 -Volumes
```

---

## Webhooks → API Hostinger

Configure **por instância** (não use webhook global neste stack). A Evolution no PC precisa de internet.

### Chip scraper

- **URL:** `https://api.appcompregado.com.br/api/webhook/whatsapp-scraper`
- **Evento:** `MESSAGES_UPSERT`
- **Header:** `X-Webhook-Token: <WHATSAPP_WEBHOOK_TOKEN da VPS>`
- **base64:** `true`

`.\criar-instancias.ps1` já faz isso. Sem token real → 401/503 na Hostinger.

### Endpoints Spring

| Método | Path | Header |
|---|---|---|
| POST | `/api/webhook/whatsapp-scraper` | `X-Webhook-Token` |
| POST | `/api/webhook/radar-ofertas` | `X-Webhook-Token` (formato do leitor Node — **não** use como webhook cru da Evolution) |
| POST | `/api/robo/entrada` | `X-Robo-Token` |
| GET | `/api/robo/fila?chip=CONSULTOR` | `X-Robo-Token` |

### Conferir se a API recebeu

```powershell
docker compose logs -f evolution-api
```

Teste rápido de token (espera 401 com token errado):

```powershell
Invoke-WebRequest -Method POST `
  -Uri "https://api.appcompregado.com.br/api/webhook/whatsapp-scraper" `
  -Headers @{ "X-Webhook-Token" = "token-errado"; "Content-Type" = "application/json" } `
  -Body '{}'
```

---

## Por que no PC (BR) e não na VPS França

O pareamento WhatsApp (QR) é sensível a IP/geo. Na Hostinger (FR) o QR costuma falhar; no Windows com IP brasileiro a chance é bem maior. Os webhooks ainda batem na API de produção.

A API Spring na VPS **não** chama esta Evolution do seu PC (`localhost` não é público). Este stack serve para: QR + receber mensagens + **empurrar** eventos para Hostinger.

---

## Troubleshooting

| Sintoma | O que checar |
|---|---|
| `dockerDesktopLinuxEngine` / daemon inacessível | Abrir Docker Desktop e esperar ícone verde |
| Manager não abre | `docker compose ps`; `SERVER_URL=http://localhost:8081`; porta 8081 livre |
| QR some / “not authorized” | Reconecte no Manager; QR expira ~40 s; use chip dedicado |
| Webhook 401 | `X-Webhook-Token` ≠ `WHATSAPP_WEBHOOK_TOKEN` da VPS |
| Webhook 503 | Token vazio na API de produção |
| Postgres “password authentication failed” | Trocou `POSTGRES_PASSWORD` sem `-Volumes` — use `.\parar.ps1 -Volumes` e suba de novo |
| Pouca RAM | `EVOLUTION_MEM_LIMIT=512m` no `.env` |

Volumes são **nomeados pelo Docker** (não bind mount de caminho Linux) — funcionam no Docker Desktop Windows sem ajuste de path.

---

## Arquivos

| Arquivo | Função |
|---|---|
| `docker-compose.yml` | Evolution + Postgres |
| `.env.example` | Placeholders → copie para `.env` |
| `subir.ps1` | Checa Docker Desktop + `up -d` + URL do Manager |
| `parar.ps1` | `down` (opcional `-Volumes`) |
| `criar-instancias.ps1` | 3 instâncias + webhook do scraper |

---

## Apêndice: Linux / Git Bash

Os `.sh` existem só como espelho. No Windows o caminho oficial é PowerShell + Docker Desktop.

```bash
cp .env.example .env   # edite as chaves
./subir.sh
./criar-instancias.sh
./parar.sh
```
