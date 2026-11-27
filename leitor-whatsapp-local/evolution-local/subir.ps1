# Sobe Evolution API + Postgres no Docker Desktop (Windows).
# Uso: .\subir.ps1
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

function Test-DockerDesktop {
  if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Write-Host "Docker nao encontrado no PATH." -ForegroundColor Red
    Write-Host "Instale o Docker Desktop: https://www.docker.com/products/docker-desktop/" -ForegroundColor Yellow
    exit 1
  }

  # Native stderr + $ErrorActionPreference=Stop vira excecao; isolamos a checagem.
  $prevEap = $ErrorActionPreference
  $ErrorActionPreference = "Continue"
  $info = & docker info 2>&1
  $code = $LASTEXITCODE
  $ErrorActionPreference = $prevEap

  if ($code -ne 0) {
    Write-Host "Docker Desktop nao esta rodando (daemon inacessivel)." -ForegroundColor Red
    Write-Host "Abra o Docker Desktop, espere o icone ficar verde e rode .\subir.ps1 de novo." -ForegroundColor Yellow
    $detalhe = ($info | Select-Object -First 2 | Out-String).Trim()
    if ($detalhe) {
      Write-Host ""
      Write-Host "Detalhe: $detalhe" -ForegroundColor DarkGray
    }
    exit 1
  }
}

Test-DockerDesktop

if (-not (Test-Path ".env")) {
  Copy-Item ".env.example" ".env"
  Write-Host "Criei .env a partir de .env.example." -ForegroundColor Yellow
  Write-Host "Edite AUTHENTICATION_API_KEY, POSTGRES_PASSWORD e (para webhook) WHATSAPP_WEBHOOK_TOKEN / ROBO_TOKEN." -ForegroundColor Yellow
  Write-Host "Valores CHANGE_ME bastam para subir o Manager; tokens Hostinger so precisam ser reais no webhook." -ForegroundColor Yellow
  Write-Host ""
}

function Ler-Env([string]$chave) {
  $linha = Get-Content ".env" -ErrorAction SilentlyContinue | Where-Object { $_ -match "^$chave=" } | Select-Object -First 1
  if (-not $linha) { return "" }
  return ($linha -replace "^$chave=", "").Trim()
}

$port = Ler-Env "EVOLUTION_PORT"
if (-not $port) { $port = "8081" }
$serverUrl = (Ler-Env "SERVER_URL").TrimEnd("/")
if (-not $serverUrl) { $serverUrl = "http://localhost:$port" }
$apikey = Ler-Env "AUTHENTICATION_API_KEY"

Write-Host "Validando docker-compose.yml ..." -ForegroundColor Cyan
& docker compose config --quiet
if ($LASTEXITCODE -ne 0) {
  Write-Host "Compose invalido. Confira .env e docker-compose.yml." -ForegroundColor Red
  exit $LASTEXITCODE
}

Write-Host "Subindo containers (primeira vez pode baixar imagens) ..." -ForegroundColor Cyan
& docker compose up -d
if ($LASTEXITCODE -ne 0) {
  Write-Host "Falha no docker compose up. Veja a mensagem acima." -ForegroundColor Red
  exit $LASTEXITCODE
}

Write-Host ""
Write-Host "Evolution local no ar." -ForegroundColor Green
Write-Host "  Manager:   $serverUrl/manager"
Write-Host "  SERVER_URL: $serverUrl"
if ($apikey -and $apikey -notlike "CHANGE_ME*") {
  Write-Host "  API Key:   (definida no .env)"
} else {
  Write-Host "  API Key:   ainda CHANGE_ME — troque no .env antes de autenticar no Manager" -ForegroundColor Yellow
}
Write-Host "  Status:    docker compose ps"
Write-Host "  Instâncias: .\criar-instancias.ps1"
Write-Host "  Parar:     .\parar.ps1"
Write-Host ""
Write-Host "Aguarde ~30-60 s e abra o Manager no browser." -ForegroundColor Cyan
