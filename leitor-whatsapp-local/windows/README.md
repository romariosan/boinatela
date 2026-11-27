# Chips WhatsApp — Windows

Mesmo comportamento de antes: Chrome visível (`headless: false`), LocalAuth em `sessoes/`, QR aberto via PowerShell/`start`.

Dependências Node em `..\shared` (rode `npm install` uma vez lá). `.env`, sessões e QR ficam **nesta** pasta.

## Preparar

```powershell
cd ..\shared
npm install

cd ..\windows
copy .env.example .env
```

Preencha `ROBO_TOKEN` e `WHATSAPP_WEBHOOK_TOKEN` no `.env`.

## Subir

```powershell
.\iniciar-chips.ps1
```

Ou um chip:

```powershell
node sistema.js
.\iniciar-radar.ps1
```

Abre a página do QR com o nome do chip. No celular: **Aparelhos conectados** → **Conectar um aparelho**.

Sistema e consultor fora dos grupos; o radar entra nos grupos.
