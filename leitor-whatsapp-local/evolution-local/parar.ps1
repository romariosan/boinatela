# Para os containers (mantém volumes / sessão WhatsApp).
# Uso: .\parar.ps1
# Para apagar sessão e banco: .\parar.ps1 -Volumes
param(
  [switch]$Volumes
)

$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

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

if ($Volumes) {
  Write-Host "Parando e APAGANDO volumes (sessao WhatsApp e Postgres locais) ..." -ForegroundColor Yellow
  & docker compose down -v
} else {
  & docker compose down
}

if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

if ($Volumes) {
  Write-Host "Containers e volumes removidos. Proximo QR precisara ser lido de novo." -ForegroundColor Green
} else {
  Write-Host "Containers parados. Volumes preservados (QR nao precisa ser lido de novo)." -ForegroundColor Green
  Write-Host "Para apagar sessao: .\parar.ps1 -Volumes"
}
