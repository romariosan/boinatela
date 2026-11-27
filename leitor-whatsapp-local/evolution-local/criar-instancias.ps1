# Cria as 3 instancias CompreGado e configura o webhook do scraper → Hostinger.
# Uso: .\criar-instancias.ps1   (depois de .\subir.ps1 e com Manager respondendo)
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

if (-not (Test-Path ".env")) {
  throw "Falta .env — rode .\subir.ps1 (ele copia de .env.example) e preencha as chaves."
}

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
  Write-Host "Docker nao encontrado no PATH." -ForegroundColor Red
  exit 1
}

$prevEap = $ErrorActionPreference
$ErrorActionPreference = "Continue"
& docker info 2>&1 | Out-Null
$code = $LASTEXITCODE
$ErrorActionPreference = $prevEap
if ($code -ne 0) {
  Write-Host "Docker Desktop nao esta rodando. Abra o Docker Desktop e tente de novo." -ForegroundColor Red
  exit 1
}

function Ler-Env([string]$chave) {
  $linha = Get-Content ".env" | Where-Object { $_ -match "^$chave=" } | Select-Object -First 1
  if (-not $linha) { return "" }
  return ($linha -replace "^$chave=", "").Trim()
}

$base = (Ler-Env "SERVER_URL").TrimEnd("/")
if (-not $base) { $base = "http://localhost:8081" }
$apikey = Ler-Env "AUTHENTICATION_API_KEY"
$token = Ler-Env "WHATSAPP_WEBHOOK_TOKEN"
$webhookScraper = Ler-Env "WEBHOOK_SCRAPER_URL"
$sys = Ler-Env "INSTANCE_SYSTEM"; if (-not $sys) { $sys = "compregado-system" }
$scr = Ler-Env "INSTANCE_SCRAPER"; if (-not $scr) { $scr = "compregado-scraper" }
$con = Ler-Env "INSTANCE_CONSULTANT"; if (-not $con) { $con = "compregado-consultant" }

if (-not $apikey -or $apikey -like "CHANGE_ME*") {
  throw "Defina AUTHENTICATION_API_KEY real no .env (nao deixe CHANGE_ME). Gere com: openssl rand -hex 24"
}
if (-not $webhookScraper) {
  $webhookScraper = "https://api.appcompregado.com.br/api/webhook/whatsapp-scraper"
}

Write-Host "Checando se a Evolution responde em $base ..." -ForegroundColor Cyan
try {
  Invoke-WebRequest -Uri "$base/" -UseBasicParsing -TimeoutSec 5 | Out-Null
} catch {
  Write-Host "Evolution ainda nao responde em $base" -ForegroundColor Red
  Write-Host "Rode .\subir.ps1, espere ~30-60 s (docker compose ps) e tente de novo." -ForegroundColor Yellow
  exit 1
}

$headers = @{ apikey = $apikey; "Content-Type" = "application/json" }

function Criar-Instancia([string]$nome) {
  Write-Host "Criando instancia $nome ..." -ForegroundColor Cyan
  $corpo = @{
    instanceName = $nome
    integration  = "WHATSAPP-BAILEYS"
    qrcode       = $true
  } | ConvertTo-Json
  try {
    Invoke-RestMethod -Method POST -Uri "$base/instance/create" -Headers $headers -Body $corpo | Out-Null
    Write-Host "  ok: $nome" -ForegroundColor Green
  } catch {
    $msg = $_.ErrorDetails.Message
    if ($msg -match "already|exist|já|já") {
      Write-Host "  ja existia: $nome" -ForegroundColor Yellow
    } else {
      Write-Host "  aviso ao criar $nome : $($_.Exception.Message)" -ForegroundColor Yellow
      if ($msg) { Write-Host "  $msg" -ForegroundColor Yellow }
    }
  }
}

Criar-Instancia $sys
Criar-Instancia $scr
Criar-Instancia $con

Write-Host "Configurando webhook do scraper → $webhookScraper" -ForegroundColor Cyan
if (-not $token -or $token -like "CHANGE_ME*") {
  Write-Host "WHATSAPP_WEBHOOK_TOKEN ainda e placeholder — a Hostinger vai responder 401/503 ate voce colocar o token real da VPS." -ForegroundColor Yellow
}

$webhookBody = @{
  enabled          = $true
  url              = $webhookScraper
  webhookByEvents  = $false
  webhookBase64    = $true
  headers          = @{ "X-Webhook-Token" = $token }
  events           = @("MESSAGES_UPSERT")
} | ConvertTo-Json -Depth 5

try {
  Invoke-RestMethod -Method POST -Uri "$base/webhook/set/$scr" -Headers $headers -Body $webhookBody | Out-Null
  Write-Host "  webhook ok" -ForegroundColor Green
} catch {
  Write-Host "  falha no webhook: $($_.Exception.Message)" -ForegroundColor Red
  if ($_.ErrorDetails.Message) { Write-Host $_.ErrorDetails.Message -ForegroundColor Red }
}

Write-Host ""
Write-Host "Proximos passos (QR no Windows):" -ForegroundColor Green
Write-Host "  1. Abra $base/manager"
Write-Host "  2. Server URL = $base  |  API Key = AUTHENTICATION_API_KEY do .env"
Write-Host "  3. Abra cada instancia e leia o QR no celular (WhatsApp → Aparelhos conectados)"
Write-Host "  4. Status open = conectado. No grupo do scraper, mande uma oferta e confira a API Hostinger"
Write-Host "  QR via API: Invoke-RestMethod -Headers @{ apikey = 'SUA_CHAVE' } '$base/instance/connect/$scr'"
