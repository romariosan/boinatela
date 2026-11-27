# CompreGado — Inventário de funcionalidades + roteiro E2E

> **Nota:** a skill (`.cursor/skills/compregado-app/SKILL.md`) pode estar desatualizada (Evolution/OpenAI, `api.appcompregado.com.br`). A **verdade é o código**. O app atual usa chips Node (whatsapp-web.js), Gemini + ExtracaoLocal, e API em `https://appcompregado.com.br/api/...`.

---

## Parte 1 — Inventário de funcionalidades

### 1. Público / vitrine

| O que faz | Onde |
|-----------|------|
| Landing institucional | `/` → `landing/` |
| Vitrine (lista, chips de categoria, skeleton, aviso offline, cache) | `/tabs/tab1` → `tab1/` · `GET /api/anuncios` · `GET /api/categorias` |
| Busca (animal, UF, cidade, filtros) | `/tabs/tab2` → `tab2/` · mesmos endpoints + query |
| Detalhe do lote (ficha, fotos, CTA WhatsApp) | `/lote/:id` · `GET /api/anuncios/{id}` |
| Contato vendedor (grava lead, abre WA) | `POST /api/anuncios/{id}/contato` (público) |
| Política de privacidade | `/politica-de-privacidade` |

**Regra de vitrine (crítica):** só entra se `statusPublicacao = APROVADO` + ativo + não rascunho sem foto + foto + cidade válida (inclui **"Local a combinar"**). PENDENTE/REJEITADO não listam e `GET /{id}` público também bloqueia limbo (`AnuncioBusca` + `AnuncioService.buscarPorId`).

---

### 2. Auth

| O que faz | Onde |
|-----------|------|
| Login WhatsApp + senha | Conta (`tab3`) · `POST /api/auth/login` · sessão `localStorage` chave `compregado-auth` |
| Cadastro | `POST /api/auth/cadastro` (+ fluxo solicitar/confirmar) |
| OTP cadastro/reivindicar / recuperar senha | `POST /api/auth/otp/...` · `POST /api/auth/esqueci-senha` · `POST /api/auth/redefinir-senha` |
| Verificar telefone | `POST /api/auth/verificar/solicitar\|confirmar` · `GET /api/auth/verificar-status` |
| Alterar senha | `/tabs/alterar-senha` · `PUT /api/usuarios/alterar-senha` |

**Bot de verificação (prod):** `environment.whatsappVerificacao` = `5561994044146`. Chip **Sistema** envia códigos (não escuta grupo).

**Importante:** resposta **403** no app desloga. Erros de negócio (ex.: limite de anúncios) devem ser **400**.

---

### 3. Publicar / Meus anúncios

| O que faz | Onde |
|-----------|------|
| Publicar (multipart, fotos, preço, cidade, categoria…) | `/tabs/publicar` · `POST /api/anuncios` (auth) → nasce **APROVADO** + reivindicado |
| Editar próprio anúncio | `/tabs/editar/:id` · `PUT /api/anuncios/{id}` |
| Meus anúncios (status ATIVO/PAUSADO/VENDIDO) | `tab3` · `GET /api/anuncios/meus` · `PATCH .../status` · `DELETE` |
| Marcar vendido / reivindicar lote capturado | `PUT .../marcar-vendido` · `POST .../reivindicar` |
| Limite grátis (paywall) | `compregado.limite.anuncios.gratis` (3) · `PlanoProService` · WA `whatsappPlanoPro` · HTTP **400** `LIMITE_ANUNCIOS_ATINGIDO` |

Fila offline de publicação: `fila-publicacao.service.ts` + aviso de conexão (`conexao.service.ts`).

---

### 4. Captura Radar (WhatsApp → limbo)

| O que faz | Onde |
|-----------|------|
| Escuta grupos, resolve celular BR (não @lid), agrupa texto+fotos (~30–35 s), download com retry | `leitor-whatsapp-local/windows|ubuntu/radar.js` + `shared/comum.js` → `POST /api/webhook/radar-ofertas` |
| Ingestão | `RadarWebhookController` → `ScraperAnuncioService` |
| Extração | `ExtracaoLocal` na hora; Gemini async (`GeminiEnrichmentJobService`) se pendente |
| Cidade | **1º texto** → **2º nome do grupo** → **"Local a combinar"** (nunca inventar Formosa) · apelidos tipo `cabeceira go` → Cabeceiras |
| Preço | formatos `N mil`, `N cada/cadas uma`, `R$…`; update 14 dias **sobrescreve** preço claro do texto |
| Status captura | `statusPublicacao = PENDENTE`; re-captura no mesmo tel (14 dias) **volta a PENDENTE** |
| Sem foto | `RASCUNHO_SEM_FOTO` / `ativo=false` → fora da vitrine |

---

### 5. Admin (limbo + prospecção)

| O que faz | Onde |
|-----------|------|
| Tela | `/admin` · `AdminDashboardPage` · `AdminGuard` (usuário `admin=true`) |
| Entrada | Conta → **Moderação e prospecção** (só se admin) |
| Moderação | lista PENDENTE · ver fotos (thumbs/setas) · Editar · Aprovar · Rejeitar |
| Prospecção | APROVADO + NAO_CONTATADO · wa.me com texto **honesto** CompreGado · Marcar contatado |
| APIs | `GET /api/admin/anuncios/pendentes` · `.../prospeccao` · `PATCH .../{id}/publicacao` · `PATCH .../{id}/contato` · `PATCH .../{id}` (editar) |
| Auth admin | flag `Usuario.admin` (não é número hardcoded); WhatsApp `61999990001` (senha da sessão) |

Aprovar exige **foto**; cidade vazia/SEM_CIDADE vira **"Local a combinar"**.

---

### 6. Chips WhatsApp (`leitor-whatsapp-local`)

Núcleo em `shared/`; rode por `windows/` (PS1) ou `ubuntu/` (bash). Sessão/QR por pasta da plataforma.

| Chip | Script | Papel |
|------|--------|--------|
| **Radar** | `radar.js` → `iniciar('radar')` | `escutaGrupo: true` — captura |
| **Sistema** | `sistema.js` | OTP/alertas — **não** escuta grupo |
| **Consultor** | `consultor.js` | privado / fila `mensagem_saida` — **não** escuta grupo |

Identidade = **qual processo sobe** + pasta `sessoes/session-<nome>` (QR) em `windows/` ou `ubuntu/`, não constante de MSISDN no handler.

Se Sistema/Consultor receber `@g.us`: log  
`[GRUPO] Este chip nao escuta grupo. Tire este numero dos grupos.`  
e ignora a mensagem.

**Consultor / abordagem:** `LeadAbordagemService` + `TextoAbordagem` (equipe CompreGado, link só depois do sim). Fila: `GET/POST /api/robo/fila...` · `POST /api/robo/entrada`.

---

### 7. Outros (teste / ops)

- **CORS / Android Capacitor:** origem `https://compregado.local`; `CapacitorHttp` precisa `Content-Type: application/json` (senão 415).
- **Deploy real (Hostinger):** jar systemd `compregado-api` em `/var/www/compregado-api/app.jar`; site em `/var/www/appcompregado.com.br/html`; Postgres Docker `boinatela-postgres-1`.
- **PRO:** ativação manual no banco; job `AssinaturaJobService` rebaixa expirados.

---

## Parte 2 — Roteiro de teste completo

### 1. Pré-requisitos

| # | Ação | Esperado | Falha se |
|---|------|----------|----------|
| 1.1 | `GET https://appcompregado.com.br/api/anuncios` | HTTP 200 (JSON array) | 5xx / timeout |
| 1.2 | Radar: log “Escutando grupos” | Processo `radar.js` ativo | Chip morto / QR pedindo sem necessidade |
| 1.3 | Sistema + Consultor no ar | Processos vivos; **sem** aviso `[GRUPO]` contínuo | Número do Sistema/Consultor ainda em grupos |
| 1.4 | Login admin `61999990001` + senha da sessão | Entra; Conta mostra Moderação | 401 / sem link admin |
| 1.5 | Ctrl+F5 em `/admin` | Painel Moderação/Prospecção (não “Carregando…” eterno) | Tela vazia / bundle antigo |

*(Opcional: truncar anúncios mantendo usuários, se quiser vitrine limpa.)*

---

### 2. Vitrine pública

| # | Ação | Esperado | Falha se |
|---|------|----------|----------|
| 2.1 | Abrir `/tabs/tab1` | Lista só APROVADOS com foto; skeleton → cards | PENDENTE aparece |
| 2.2 | Chip de categoria | Filtra; categorias sem estoque somem/não inventam | Contagem errada |
| 2.3 | Abrir `/lote/{id}` de item da lista | Detalhe + fotos + CTA WA | 404 em lote aprovado |
| 2.4 | Abrir id PENDENTE conhecido (se houver) | Não na lista; detalhe público 404/bloqueado | Limbo vaza por URL |
| 2.5 | Modo avião → voltar | Aviso offline / cache se implementado | Crash |

---

### 3. Auth

| # | Ação | Esperado | Falha se |
|---|------|----------|----------|
| 3.1 | Cadastro WA + senha | Conta criada / fluxo OTP | 500 |
| 3.2 | Login certo | Token em `compregado-auth` | Loop de login |
| 3.3 | Login senha errada | 401 + mensagem; **não** trata como “sessão inválida” genérica se for só senha | Desloga sessão antiga à toa |
| 3.4 | Esqueci senha | Código chega via Sistema; redefinir loga | Código não chega / 429 abusivo |
| 3.5 | Alterar senha logado | OK; próximo login com senha nova | 403 (desloga indevido) |

---

### 4. Publicar pelo app

| # | Ação | Esperado | Falha se |
|---|------|----------|----------|
| 4.1 | `/tabs/publicar` com 1–3 fotos | Cria; **APROVADO**; aparece na vitrine (se ativo+foto+cidade) | Fica PENDENTE |
| 4.2 | Ver em Meus anúncios | Lista o lote | Vazio |
| 4.3 | Pausar / reativar / vender | Some/volta da vitrine conforme status | VENDIDO ainda na lista pública |
| 4.4 | 4º anúncio ATIVO sem PRO | 400 limite + alerta Assinar WA | **403** |

---

### 5. Captura grupo (Radar)

| # | Ação | Esperado | Falha se |
|---|------|----------|----------|
| 5.1 | No grupo (só número do **Radar**): texto tipo vacas + preço + cidade | Log `[MENSAGEM]` | Sistema/Consultor loga `[GRUPO]` |
| 5.2 | Em seguida 1–N fotos; esperar **~30 s** | HTTP 200 webhook; anúncio novo/atualizado | 504 / sem POST |
| 5.3 | Admin → Moderação | Item **PENDENTE** com foto(s) | Não aparece / sem foto |
| 5.4 | Vitrine | **Não** lista o item | Já público sem aprovar |
| 5.5 | Mesmo celular &lt; 14 dias, novo texto | Atualiza id; volta **PENDENTE** | Fica APROVADO sem nova moderação |

---

### 6. Admin — moderação

| # | Ação | Esperado | Falha se |
|---|------|----------|----------|
| 6.1 | Thumbs/setas das fotos | Troca a imagem principal | Números “1–4” só funil / não clicam |
| 6.2 | Editar título/preço/cidade → Salvar | PATCH ok; card atualiza | Não persiste |
| 6.3 | Aprovar (com foto) | Some da fila pendente; entra vitrine | Aprova sem foto (deve 400) / não entra vitrine |
| 6.4 | Rejeitar outro | Some do limbo; nunca na vitrine | Ainda listado |

---

### 7. Prospecção

| # | Ação | Esperado | Falha se |
|---|------|----------|----------|
| 7.1 | Aba Prospecção | Só APROVADO + NAO_CONTATADO | PENDENTE na fila |
| 7.2 | Chamar no WhatsApp | wa.me com texto **CompreGado / honesto** | Funil enganoso / sem identificação |
| 7.3 | Marcar contatado | Sai da fila | Continua listado |

---

### 8. Cidade / preço (casos reais)

| # | Texto / contexto | Esperado | Falha se |
|---|------------------|----------|----------|
| 8.1 | `… está em cabeceira go` | Cidade **Cabeceiras - GO** | Local a combinar / Formosa |
| 8.2 | `… abadiania 5000 cada uma` | **Abadiânia** + **R$ 5.000** (não 8500 antigo) | Preço velho no update 14 dias |
| 8.3 | Sem cidade no texto nem no grupo | **"Local a combinar"** | Formosa inventada |
| 8.4 | Grupo “Gado Formosa” + texto “em Planaltina” | **Planaltina** (texto ganha) | Formosa do grupo |
| 8.5 | Aprovar com Local a combinar + foto | Entra na vitrine | Barrado por cidade |

---

### 9. Regressões críticas

| # | Ação | Esperado | Falha se |
|---|------|----------|----------|
| 9.1 | Limite anúncios / validação negócio | **400** | **403** (desloga) |
| 9.2 | Sistema/Consultor em grupo | Aviso tire o número; captura só no Radar | Captura duplicada/errática |
| 9.3 | Login Android (se app instalado) | JSON com Content-Type correto | Toast genérico / 415 |
| 9.4 | `/admin` sem login admin | Redireciona Conta + login | Painel aberto para não-admin |
| 9.5 | Consultor: resposta do produtor | Fluxo honesto; link só após sim | Link na primeira mensagem |

---

### Ordem sugerida de execução (1 sessão)

1. Pré-requisitos (1.x)
2. Auth rápido (3.2–3.3)
3. Captura grupo (5.x)
4. Admin fotos/editar/aprovar (6.x) → conferir vitrine (2.x)
5. Prospecção (7.x)
6. Casos cidade/preço (8.x) em posts separados
7. Publicar pelo app (4.x) + limite (4.4)
8. Regressões (9.x)

---

### Critério de “MVP captura+moderação OK”

Post no grupo → PENDENTE no admin (com fotos) → **fora** da vitrine → aprovar → **na** vitrine com cidade/preço coerentes → prospecção → contatado.
