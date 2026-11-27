---
name: compregado-app
description: >-
  Holds full product, stack, business, and architecture context for CompreGado
  (antigo Boi na Tela; classificados agropecuários no Brasil todo;
  appcompregado.com.br). Use whenever programming new features, designing
  Ionic/Angular screens, changing the Spring Boot API, JPA entities, Spring
  Security, WhatsApp login, deploy (Docker/Nginx), or cattle classifieds
  (BEZERRO, GARROTE, VACA, TOURO).
---

# App CompreGado - Contexto do Projeto

## Resumo
Projeto de MVP de um aplicativo de classificados agropecuários para o Brasil todo. A ideia é conectar produtores e compradores, com as transações fechadas via WhatsApp. Nome Oficial do Aplicativo (ASO): CompreGado: Venda de Gado e Bezerros (Ícone no celular: CompreGado). O app se chamava "Boi na Tela" até a troca de marca; não usar mais esse nome.

Domínio: `appcompregado.com.br` (site/PWA; `www` redireciona para ele) e `api.appcompregado.com.br` (API). appId do Capacitor: `br.com.appcompregado`.

## Stack Tecnológico
Backend: Java 17+, Spring Boot 3, Spring Data JPA, Spring Security, PostgreSQL. Pacote raiz `br.com.appcompregado` (classe `CompreGadoApplication`).
Frontend Mobile: Ionic 9 com Angular 22 (NgModule) + Capacitor (`mobile/capacitor.config.ts`). `environment.ts` usa a API local (`http://localhost:8080`); `environment.prod.ts` usa `https://api.appcompregado.com.br`.

## O Modelo de Negócios e Monetização
A versão 1.0 não processa pagamentos. O fechamento é via WhatsApp.

Monetização Futura: Anúncios em Destaque (taxa avulsa via PIX), Planos Premium (mensalidade para contas comerciais ilimitadas), Espaços Publicitários para lojistas (B2B) e Google AdMob.

## Estratégia de Captação e Crescimento (A Máquina)
Agente de IA (Listener de WhatsApp): Um bot usando chip dedicado escuta grupos de negócios rurais, extrai informações com a API da OpenAI (título, preço, descrição, foto), cadastra no banco de dados e avisa o vendedor no PV que ele ganhou um anúncio grátis.
Tráfego Pago: Utilizar os melhores anúncios pescados pelo bot para rodar anúncios no Instagram/Facebook geolocalizados, atraindo compradores que baixam o app para pegar o número do vendedor.
Abordagem Inicial (MVP): Começar o povoamento com anúncios reais de qualquer estado, mandando o link para os vendedores.

## O Pilar Inicial (MVP Restrito - O Laboratório)
Para garantir foco e validação rápida, o MVP será exclusivo para Gado (Corte, Leite e Genética).

## Arquitetura de Software e Fluxo do App
O banco de dados deve ser dinâmico (com todas as categorias da agronomia cadastradas), mas o App renderiza apenas o que tem estoque (count > 0).

Estratégia de Lazy Login: O usuário acessa a vitrine de produtos e faz buscas livremente sem precisar de senha (Zero atrito inicial).
Apenas publicar anúncio e reivindicar um lote exigem autenticação (OTP no WhatsApp). "Chamar no WhatsApp" abre o wa.me do vendedor na hora, sem pedir número. Se a pessoa estiver logada, o lead usa o WhatsApp da conta.
Autenticação: O login e cadastro (Silencioso e Rápido) é feito usando o Número do WhatsApp + Senha (Sem e-mail longo). Sessão no localStorage, chave `compregado-auth`.

## Entidades Principais no Backend (JPA - Foco em Gado)
Usuario: id, nome, whatsapp (login), senha, isPremium, telefoneVerificado, codigoVerificacao ("CG-" + 6 dígitos; validação reversa: o usuário manda o código do próprio WhatsApp para o bot, a Evolution API v2 chama POST /api/webhook/evolution (MESSAGES_UPSERT, header X-Webhook-Token; @lid resolvido por remoteJidAlt/senderPn) e a API responde ao usuário em segundo plano; /api/webhook/whatsapp {remetente, mensagem} fica para simulação; publicar exige verificado; verificar-status devolve whatsappBot de WHATSAPP_BOT_NUMERO).
CodigoRecuperacao: id, fk_usuario, whatsapp, codigoHash (BCrypt do código de 4 dígitos), dataCriacao, dataExpiracao (10 min), utilizado, tentativas (5 erros bloqueiam). "Esqueci minha senha": POST /api/auth/esqueci-senha (404 se não cadastrado, 429 com reenvio a cada 60 s e no máximo 5 por hora) envia o código pelo bot (WhatsappBotService: POST {WHATSAPP_BOT_URL}/message/sendText/{instância} com header apikey e corpo {number, text}, tempo limite 20 s); POST /api/auth/redefinir-senha (400 código errado, 410 expirado/usado/bloqueado) devolve AuthResponse para auto-login e marca o telefone verificado.
Anuncio: id, titulo, descricao, preco, cidade (sempre "Cidade - UF", ex.: "Formosa - GO"), fotos (List<String>, @ElementCollection em anuncio_foto, até 5, a primeira é a capa), CategoriaAnimal (Enum: BEZERRO, GARROTE, VACA, TOURO), Aptidao (Enum: CORTE, LEITE, REPRODUCAO), Raca (Enum: NELORE, ANGUS, GIROLANDO, BRAHMAN, SENEPOL, BRANGUS, GUZERA, TABAPUA, GIR, HOLANDES, CARACU, CANCHIM, MISTO, OUTRA), TipoVenda (Enum: CABECA, KG, LOTE), status (AnuncioStatus: ATIVO, PAUSADO, VENDIDO), dataCriacao (nula nos anúncios anteriores à coluna = mais antigos), fk_vendedor.

Anúncio VENDIDO some da vitrine/busca/contagens, mas abre por id; o contato responde 409.

Limite gratuito (paywall MVP): sem `isPremium`, no máximo `compregado.limite.anuncios.gratis` (3) anúncios ATIVOS por vendedor, checado ao criar e ao reativar (VENDIDO → ATIVO), com o usuário relido do banco com trava. Estourar responde 400 (não 403: o app desloga em 403) com `{"erro":"LIMITE_ANUNCIOS_ATINGIDO","mensagem":"..."}`. O app (`PlanoProService`) mostra o alerta "Limite Atingido!" com "Assinar via WhatsApp" para `environment.whatsappPlanoPro`; o PRO é ativado à mão no banco (`is_premium` + `data_expiracao_premium` = último dia, normalmente hoje + 30; nulo = não expira). Sem cartão nem checkout no app.

Expiração do PRO: `AssinaturaJobService` (`@Scheduled`, `compregado.assinatura.cron`, padrão 00:01 em America/Sao_Paulo; "-" desliga, como no perfil de teste) rebaixa quem tem `dataExpiracaoPremium` antes de hoje, uma transação por vendedor com a linha travada, e deixa ATIVOS só os N mais recentes (dataCriacao DESC NULLS LAST, id DESC); o resto vira PAUSADO. PAUSADO some da vitrine/busca/contagens, o contato responde 409 e o dono reativa em Meus anúncios (passa pela checagem do limite). `@EnableScheduling` cria um `taskScheduler` que também é TaskExecutor: injetar o executor comum com `@Qualifier("applicationTaskExecutor")`.

## Diretrizes de Desenvolvimento
Sempre obedeça a regra de permitAll() no GET de Anúncios e authenticated() nas transações de criação, contato e gestão (GET /api/anuncios/meus, PUT, DELETE e PATCH /status — estes só pelo dono).

Ao mudar enums de entidade, crie um script SQL em `backend/db/` (o ddl-auto não atualiza as CHECK constraints do Hibernate).

## Design System (mobile)
App sempre escuro (`dark.always.css`); cores em `mobile/src/theme/variables.scss`:
- `primary` #1F4931 (Verde CompreGado, extraído do logo): toolbars, avatar, botão sólido de ação da marca. Não usar como cor de texto sobre o fundo escuro.
- `secondary` #71502F (Marrom Terra do logo: carrinho e "Gado"): detalhes e ações secundárias da marca.
- Ícones e splash: fontes em `mobile/resources/` (Custom Mode do @capacitor/assets: `icon-only`, `icon-foreground`, `icon-background` 1024 px e `splash` 2732 px, fundo creme #F7F3EA; o ícone usa só o símbolo, sem o texto). Gerar com `npm run assets` depois de `npx cap add android/ios`. Splash: plugin `@capacitor/splash-screen`, 2 s, `CENTER_INSIDE`.
- `success` #22C55E (Verde Vibrante, texto preto): preços, badges, destaques, aba selecionada.
- `--color-whatsapp` #25D366: só botões de conversa e login, via classe global `botao-whatsapp`.
- Fundo #121212, texto #E0E0E0, cards #1E1E1E. Selo VENDIDO: classe global `selo-vendido` (cor `danger`).

## Layout do repositório
- `backend/` Spring Boot 3 (Java 17)
- `mobile/` Ionic/Angular/Capacitor
- `docker-compose.yml` PostgreSQL de desenvolvimento (container `compregado-postgres-dev`, banco/usuário/senha `compregado`, volume `compregado_pg_dev`)
- `build-e-teste.sh` build completo + stack de produção local isolada (`STACK_NOME=compregado-teste`, API 18080, Evolution 18081, Postgres 55432, segredos em `deploy/.env.teste`) + `nginx -t` + testes de fumaça
- `deploy/` produção em VPS (Hostinger). `docker-compose.yml` com `name: ${STACK_NOME:-compregado}` (prefixa containers, rede `compregado-net` e volumes): `postgres` (um só, bancos `compregado` e `evolution`; usuário `evolution` criado por `postgres-init` + `scripts/init-evolution-db.sh`), `evolution-api` (evoapicloud v2.3.7, CORS `*`, instância `compregado`, só em 127.0.0.1:8081), `compregado-api` (`backend/Dockerfile`, perfil `prod`, segredos só por env, DataSeeder `@Profile("!prod")`, publicada só em 127.0.0.1:${API_PORT:-8080}). Volumes `compregado_pg_data`, `compregado_evolution_instances`, `compregado_uploads`. Sem Caddy: o Nginx da VPS (`deploy/nginx/nginx-compregado.conf`, Certbot standalone com pre/post hook) faz HTTPS, serve o build web em `/var/www/appcompregado` e faz proxy de `api.appcompregado.com.br` para 127.0.0.1:8080 (`client_max_body_size 55m`, X-Forwarded-*). Scripts: `scripts/whatsapp-conectar.sh` (instância + webhook `http://compregado-api:8080/api/webhook/evolution` + QR) e `scripts/backup-full.sh` (/var/backups/compregado, 7 dias).

## Como aplicar este contexto
- Não introduzir pagamento, PIX, AdMob, planos premium ou categorias fora de gado no código do MVP, a menos que o pedido seja explícito.
- Manter a vitrine e a busca públicas. "Chamar no WhatsApp" abre o vendedor direto. Exigir token em "Publicar Anúncio" (modal bottom sheet) e "Ativar Alerta Grátis" (POST /api/alertas autenticado, número da conta).
- Login/cadastro: WhatsApp + senha, sem e-mail.
- App mostra só categorias com estoque (count > 0), mesmo que o banco tenha o restante da agronomia.
- Fechamento da transação é sempre WhatsApp, nunca checkout in-app na v1.0.
