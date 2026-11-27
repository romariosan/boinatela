import { Injectable, NgZone } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { BehaviorSubject, Observable, distinctUntilChanged } from 'rxjs';

/**
 * Só é falta de internet quando o aparelho está offline e a resposta nem chegou (status 0).
 * Com sinal, status 0 é CORS, SSL ou falha da API: a tela mostra erro do servidor.
 */
export function pedidoNaoSaiu(erro: unknown): boolean {
  return erro instanceof HttpErrorResponse && erro.status === 0 && navigator.onLine === false;
}

const SINAL_DE_REDE =
  /failed to fetch|networkerror|network request failed|load failed|err_internet_disconnected|err_name_not_resolved|err_connection_|err_address_unreachable|err_network_changed|unknown host|unable to resolve host|enotfound|econnrefused|etimedout|eai_again|timed out|timeout|the internet connection appears to be offline|net::err_/i;

function textoDaFalha(erro: unknown): string {
  if (typeof erro === 'string') {
    return erro;
  }
  if (erro instanceof HttpErrorResponse) {
    const detalhe =
      erro.error instanceof Error
        ? `${erro.error.name} ${erro.error.message}`
        : typeof erro.error === 'string'
          ? erro.error
          : '';
    return `${erro.message} ${erro.statusText} ${detalhe}`;
  }
  if (erro instanceof Error) {
    return `${erro.name} ${erro.message}`;
  }
  return '';
}

/**
 * Rede do Capacitor em "none", quando o plugin está no app.
 * Não é dependência: o emulador atual não traz @capacitor/network.
 */
async function capacitorSemRede(): Promise<boolean> {
  const network = (
    globalThis as {
      Capacitor?: {
        Plugins?: {
          Network?: {
            getStatus?: () => Promise<{ connected?: boolean; connectionType?: string }>;
          };
        };
      };
    }
  ).Capacitor?.Plugins?.Network;
  if (typeof network?.getStatus !== 'function') {
    return false;
  }
  try {
    const status = await network.getStatus();
    return status.connected === false || status.connectionType === 'none';
  } catch {
    return false;
  }
}

/**
 * A vitrine usa isto para o aviso "Sem internet.".
 * navigator.onLine fica true no emulador com a rede derrubada, então não basta.
 * Status 0, TypeError, "Failed to fetch", host desconhecido, timeout e rede "none" do Capacitor
 * são falta de conexão. 4xx/5xx são resposta da API.
 */
export async function semInternet(erro: unknown): Promise<boolean> {
  if (erro instanceof HttpErrorResponse && erro.status >= 400) {
    return false;
  }
  if (await capacitorSemRede()) {
    return true;
  }
  if (typeof navigator !== 'undefined' && navigator.onLine === false) {
    return true;
  }
  if (erro instanceof HttpErrorResponse && erro.status === 0) {
    return true;
  }
  if (erro instanceof TypeError) {
    return true;
  }
  if (erro instanceof Error && erro.name === 'TimeoutError') {
    return true;
  }
  return SINAL_DE_REDE.test(textoDaFalha(erro));
}

function textoHttp(erro: HttpErrorResponse): string {
  const partes = [erro.message ?? '', erro.statusText ?? ''];
  const corpo = erro.error;
  if (typeof corpo === 'string') {
    partes.push(corpo);
  } else if (corpo && typeof corpo === 'object') {
    const registro = corpo as Record<string, unknown>;
    for (const chave of ['message', 'mensagem', 'detail', 'error', 'title', 'erro']) {
      const valor = registro[chave];
      if (typeof valor === 'string') {
        partes.push(valor);
      }
    }
  }
  return partes.join(' ');
}

/** 403 com frase da API ("não é seu", confirmar lote). Não é CORS nem token inválido. */
function regraDeNegocio(erro: HttpErrorResponse): boolean {
  const texto = textoHttp(erro).toLowerCase();
  return texto.includes('não é seu') || texto.includes('nao e seu') || texto.includes('confirmar este lote');
}

function corpoVazio(erro: HttpErrorResponse): boolean {
  const corpo = erro.error;
  return corpo == null || (typeof corpo === 'string' && corpo.trim() === '');
}

/**
 * Recusa de CORS ou rede, não uma resposta de negócio da API.
 * "Invalid CORS request", status 0, ou 403 sem corpo nenhum (a WebView esconde o corpo).
 */
export function recusaCors(erro: unknown): boolean {
  if (!(erro instanceof HttpErrorResponse)) {
    return false;
  }
  if (erro.status === 0) {
    return true;
  }
  if (/invalid cors request/i.test(textoHttp(erro))) {
    return true;
  }
  return erro.status === 403 && corpoVazio(erro) && !regraDeNegocio(erro);
}

/** 401 e 403 de token/sessão. 403 de CORS ou de regra de negócio não entram. */
export function sessaoInvalida(erro: unknown): boolean {
  if (!(erro instanceof HttpErrorResponse) || recusaCors(erro)) {
    return false;
  }
  if (erro.status === 401) {
    return true;
  }
  return erro.status === 403 && !regraDeNegocio(erro);
}

/** Loga status, URL e a mensagem crua (status 0, ERR_CLEARTEXT_NOT_PERMITTED, ERR_NAME_NOT_RESOLVED, SSL). */
export function registrarFalhaHttp(contexto: string, erro: unknown): void {
  if (erro instanceof HttpErrorResponse) {
    const detalhe =
      erro.error instanceof Error ? erro.error.message : typeof erro.error === 'string' ? erro.error : '';
    console.error(
      `[HTTP] ${contexto} status=${erro.status} url=${erro.url ?? ''} mensagem=${erro.message} detalhe=${detalhe}`
    );
    return;
  }
  console.error(`[HTTP] ${contexto}`, erro);
}

/** Estado da internet do aparelho, pelos eventos online/offline da WebView. */
@Injectable({ providedIn: 'root' })
export class ConexaoService {
  private readonly online = new BehaviorSubject<boolean>(navigator.onLine);

  readonly online$: Observable<boolean> = this.online.pipe(distinctUntilChanged());

  constructor(zone: NgZone) {
    console.info(`[rede] navigator.onLine=${navigator.onLine}`);
    window.addEventListener('online', () => zone.run(() => this.online.next(true)));
    window.addEventListener('offline', () => zone.run(() => this.online.next(false)));
  }
}
