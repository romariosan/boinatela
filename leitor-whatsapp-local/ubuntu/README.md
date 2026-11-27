# Chips WhatsApp — Ubuntu / VPS

Node 18+. Dependências em `../shared` (um `npm install` só). Sessão, `.env` e QR ficam **nesta** pasta.

> VPS na Europa (ex.: Hostinger FR) pode falhar no login do WhatsApp por geo. Os scripts ainda são entregues; prefira IP/VPS no Brasil se o QR não conectar.

## Preparar

```bash
cd ../shared
npm install

cd ../ubuntu
cp .env.example .env
# preencha ROBO_TOKEN e WHATSAPP_WEBHOOK_TOKEN

sudo apt update
sudo apt install -y chromium-browser   # ou chromium / google-chrome-stable
# libs comuns do Puppeteer, se o Chrome não abrir:
# sudo apt install -y ca-certificates fonts-liberation libasound2 libatk-bridge2.0-0 \
#   libatk1.0-0 libcups2 libdbus-1-3 libdrm2 libgbm1 libgtk-3-0 libnspr4 libnss3 \
#   libx11-xcb1 libxcomposite1 libxdamage1 libxrandr2 xdg-utils
```

Opcional no `.env` ou no shell:

```bash
export CHROME_PATH=/usr/bin/chromium-browser
# headless é o padrão no Ubuntu; force janela com:
# export PUPPETEER_HEADLESS=false
# sem display gráfico, use xvfb:
# xvfb-run -a node radar.js
```

## Subir

```bash
chmod +x iniciar-*.sh
./iniciar-chips.sh
# ou um chip:
node radar.js
# ./iniciar-radar.sh
```

## QR (sem PowerShell)

O processo grava `qr-<chip>.png` e `qr-<chip>.html` aqui.

- Com display: tenta `xdg-open` no HTML.
- Sem display (VPS): o log mostra o caminho. Copie o PNG/HTML para o PC ou sirva a pasta:

```bash
python3 -m http.server 8765
# no navegador do PC (tunel/SSH): http://127.0.0.1:8765/qr-radar.html
```

No celular: **Aparelhos conectados** → **Conectar um aparelho** → leia o QR.

## systemd (opcional)

Exemplo para o radar (`/etc/systemd/system/compregado-radar.service`):

```ini
[Unit]
Description=CompreGado chip radar WhatsApp
After=network.target

[Service]
Type=simple
WorkingDirectory=/caminho/para/leitor-whatsapp-local/ubuntu
Environment=LEITOR_PLATFORM=ubuntu
EnvironmentFile=-/caminho/para/leitor-whatsapp-local/ubuntu/.env
ExecStart=/usr/bin/node radar.js
Restart=on-failure
RestartSec=10

[Install]
WantedBy=multi-user.target
```

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now compregado-radar
```

Sistema e consultor: repita com `sistema.js` / `consultor.js`.
