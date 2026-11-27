# Leitor WhatsApp local (chips CompreGado)

Núcleo Node compartilhado + pastas por SO.

```
leitor-whatsapp-local/
  shared/           # comum.js, deps (npm install aqui), testes
  windows/          # PowerShell/CMD, headless:false, abre QR no browser
  ubuntu/           # bash/systemd, headless, QR via PNG/HTML (xdg-open ou path)
  evolution-local/  # Docker Desktop: Evolution API + Postgres (QR no PC → webhooks Hostinger)
  README.md
```

| Pasta | Quando usar |
|---|---|
| `windows/` | PC Windows (fluxo atual com janela do Chrome + Start-Process) |
| `ubuntu/` | VPS/desktop Linux (scripts bash; QR sem PowerShell) |
| `shared/` | Código e `node_modules` — não precisa subir chips daqui no dia a dia |
| `evolution-local/` | **Teste na máquina Windows** (Docker Desktop): Evolution + Postgres, QR no PC (IP BR) → webhooks Hostinger — ver [evolution-local/README.md](evolution-local/README.md) |

Cada plataforma tem o próprio `.env`, `sessoes/` e `qr-*`. Os launchers (`sistema.js` / `radar.js` / `consultor.js`) apontam para `../shared/comum` e definem `LEITOR_PLATFORM` + `LEITOR_DATA_DIR`.

## Instalação (uma vez)

```bash
cd shared
npm install
```

Depois configure o SO:

- Windows: ver [windows/README.md](windows/README.md)
- Ubuntu: ver [ubuntu/README.md](ubuntu/README.md)

Webhooks/API (`API_URL`, tokens) continuam iguais ao `.env.example` — não mudam com a pasta.

### Evolution no Docker — teste na máquina Windows

Se a Evolution da VPS (França) falhar no QR, rode o stack no **Docker Desktop do Windows**:

```powershell
cd evolution-local
# Docker Desktop precisa estar aberto (ícone verde)
copy .env.example .env   # troque CHANGE_ME (chaves locais + tokens Hostinger se for webhook)
.\subir.ps1
# Manager: http://localhost:8081/manager
.\criar-instancias.ps1
# Leia o QR no Manager → WhatsApp → Aparelhos conectados
.\parar.ps1
```

Passo a passo do zero ao QR: [evolution-local/README.md](evolution-local/README.md).
