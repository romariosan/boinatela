# Deploy gallery+price build. Password via temp file (never echoed).
# Usage: .\deploy-admin-gallery.ps1
$ErrorActionPreference = 'Stop'
$pwFile = Join-Path $env:TEMP 'cg-pw.txt'
if (-not (Test-Path $pwFile)) {
  throw "Crie $pwFile com a senha root (uma linha, sem echo no chat)."
}
$pscp = 'C:\Program Files\PuTTY\pscp.exe'
$plink = 'C:\Program Files\PuTTY\plink.exe'
$hostName = 'root@72.60.44.212'
$www = Join-Path $PSScriptRoot 'mobile\www'
$jar = Join-Path $PSScriptRoot 'backend\target\backend-0.0.1-SNAPSHOT.jar'

Write-Host '1) Conferir API / restaurar jar se < 1MB'
& $plink -batch -pwfile $pwFile $hostName @'
set -e
sz=$(stat -c%s /var/www/compregado-api/app.jar)
echo JAR_SIZE=$sz
if [ "$sz" -lt 1000000 ]; then
  bak=$(ls -t /var/www/compregado-api/app.jar.bak* | head -1)
  cp -a "$bak" /var/www/compregado-api/app.jar
  systemctl restart compregado-api
  sleep 3
fi
systemctl is-active compregado-api
stat -c%s /var/www/compregado-api/app.jar
'@

Write-Host '2) Enviar chunk admin + index'
& $pscp -batch -pwfile $pwFile (Join-Path $www 'chunk-CgdTPgQd2.js') "${hostName}:/var/www/appcompregado.com.br/html/chunk-CgdTPgQd2.js"
& $pscp -batch -pwfile $pwFile (Join-Path $www 'index.html') "${hostName}:/var/www/appcompregado.com.br/html/index.html"

Write-Host '3) Enviar main em partes 48KB'
$parts = Join-Path $env:TEMP 'cg-main-parts'
Remove-Item $parts -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory $parts | Out-Null
$bytes = [IO.File]::ReadAllBytes((Join-Path $www 'main-GN4SVGTI.js'))
$chunk = 48KB
$n = 0
for ($off = 0; $off -lt $bytes.Length; $off += $chunk) {
  $len = [Math]::Min($chunk, $bytes.Length - $off)
  $slice = New-Object byte[] $len
  [Array]::Copy($bytes, $off, $slice, 0, $len)
  [IO.File]::WriteAllBytes((Join-Path $parts ("m-{0:D3}.bin" -f $n)), $slice)
  $n++
}
& $plink -batch -pwfile $pwFile $hostName 'rm -rf /tmp/cg-main-parts; mkdir -p /tmp/cg-main-parts'
Get-ChildItem $parts | Sort-Object Name | ForEach-Object {
  $ok = $false
  for ($t = 1; $t -le 8; $t++) {
    & $pscp -batch -pwfile $pwFile $_.FullName "${hostName}:/tmp/cg-main-parts/$($_.Name)"
    if ($LASTEXITCODE -eq 0) { $ok = $true; break }
    Start-Sleep -Seconds 2
  }
  if (-not $ok) { throw "Falha em $($_.Name)" }
}
& $plink -batch -pwfile $pwFile $hostName @'
set -e
cat /tmp/cg-main-parts/m-*.bin > /var/www/appcompregado.com.br/html/main-GN4SVGTI.js
stat -c%s /var/www/appcompregado.com.br/html/main-GN4SVGTI.js
rm -rf /tmp/cg-main-parts
grep -oE "main-[A-Za-z0-9_-]+\.js" /var/www/appcompregado.com.br/html/index.html | head -1
'@

Write-Host '4) Jar novo (opcional — se a rede aguentar)'
if (Test-Path $jar) {
  & $pscp -batch -pwfile $pwFile $jar "${hostName}:/tmp/app-new.jar"
  if ($LASTEXITCODE -eq 0) {
    & $plink -batch -pwfile $pwFile $hostName @'
set -e
cp -a /var/www/compregado-api/app.jar /var/www/compregado-api/app.jar.bak-pre-gallery
mv /tmp/app-new.jar /var/www/compregado-api/app.jar
systemctl restart compregado-api
sleep 3
systemctl is-active compregado-api
stat -c%s /var/www/compregado-api/app.jar
'@
  } else {
    Write-Host 'Jar nao subiu (rede). API permanece no backup restaurado.'
  }
}

Write-Host 'OK — Ctrl+F5 em /admin'
