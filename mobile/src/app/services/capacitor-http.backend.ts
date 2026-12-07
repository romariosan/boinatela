import {
  FetchBackend,
  HttpBackend,
  HttpErrorResponse,
  HttpEvent,
  HttpEventType,
  HttpHeaders,
  HttpRequest,
  HttpResponse,
} from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Capacitor, CapacitorHttp } from '@capacitor/core';
import { Observable, from } from 'rxjs';

/**
 * Parte do multipart no formato que o CapacitorHttp nativo (Android) grava.
 * `string` vira campo de texto; `base64File` vira arquivo (fotos).
 * Só entra se o WebView não tiver o XMLHttpRequest original.
 */
interface ParteFormulario {
  type: 'string' | 'base64File';
  key: string;
  value: string;
  fileName?: string;
  contentType?: string;
}

interface XhrOriginal {
  fullObject: new () => XMLHttpRequest;
  open: (method: string, url: string, async?: boolean) => void;
  send: (body?: Document | XMLHttpRequestBodyInit | null) => void;
  setRequestHeader: (name: string, value: string) => void;
}

interface DetalheFalha {
  status: number;
  data: unknown;
  codigo: string;
  mensagem: string;
}

/**
 * No Android, o patch do Capacitor desvia o fetch para
 * https://compregado.local/_capacitor_http_interceptor_. Esse host não existe na rede,
 * a WebView devolve status 0 e a vitrine aparece como sem internet.
 * JSON e GET saem pelo plugin, direto para a URL da API, sem Origin.
 *
 * O multipart de anúncio NÃO vai pelo plugin: a foto em base64 estoura a ponte
 * (postMessage) e o plugin rejeita. O catch antigo virava isso em status 0 com o
 * celular online, e a tela mostrava "Não foi possível salvar agora" sem o servidor
 * ter gravado nada. O XMLHttpRequest original manda o FormData direto; o CORS da API
 * já aceita https://compregado.local.
 */
@Injectable()
export class CapacitorHttpBackend implements HttpBackend {
  constructor(private readonly web: FetchBackend) {}

  handle(req: HttpRequest<unknown>): Observable<HttpEvent<unknown>> {
    if (!Capacitor.isNativePlatform()) {
      return this.web.handle(req);
    }
    if (req.body instanceof FormData) {
      const peloWebView = this.enviarFormularioNoWebView(req);
      if (peloWebView) {
        return peloWebView;
      }
    }
    return from(this.enviar(req));
  }

  /**
   * Upload de anúncio pelo WebView, sem base64 e sem a ponte do Capacitor.
   * Devolve null se o XMLHttpRequest original não estiver guardado.
   */
  private enviarFormularioNoWebView(req: HttpRequest<unknown>): Observable<HttpEvent<unknown>> | null {
    const original = xhrOriginal();
    if (!original || !(req.body instanceof FormData)) {
      return null;
    }
    const formulario = req.body;
    const url = req.urlWithParams;
    return new Observable(observer => {
      const xhr = new original.fullObject();
      let entregue = false;
      const falhar = (status: number, error: unknown, statusText = '') => {
        if (entregue) {
          return;
        }
        entregue = true;
        observer.error(new HttpErrorResponse({ error, status, statusText, url }));
      };
      const concluir = (status: number, body: unknown) => {
        if (entregue) {
          return;
        }
        entregue = true;
        observer.next(new HttpResponse({ body, status, statusText: String(status), url }));
        observer.complete();
      };

      original.open.call(xhr, req.method, url, true);
      xhr.responseType = 'text';
      for (const nome of req.headers.keys()) {
        if (nome.toLowerCase() === 'content-type') {
          continue;
        }
        const valor = req.headers.get(nome);
        if (valor) {
          original.setRequestHeader.call(xhr, nome, valor);
        }
      }
      if (!req.headers.has('Accept')) {
        original.setRequestHeader.call(xhr, 'Accept', 'application/json');
      }
      if (xhr.upload) {
        xhr.upload.onprogress = (evento: ProgressEvent) => {
          if (!evento.lengthComputable) {
            return;
          }
          observer.next({
            type: HttpEventType.UploadProgress,
            loaded: evento.loaded,
            total: evento.total,
          });
        };
      }
      xhr.onload = () => {
        const status = xhr.status;
        const texto = typeof xhr.response === 'string' ? xhr.response : (xhr.responseText ?? '');
        if (status >= 200 && status < 300) {
          concluir(status, corpoDeSucesso(texto, url));
          return;
        }
        if (status >= 400) {
          falhar(status, jsonSeguro(texto) ?? texto, String(status));
          return;
        }
        const salvo = anuncioGravado(texto);
        if (status === 0 && salvo && urlDeAnuncio(url)) {
          concluir(200, salvo);
          return;
        }
        falhar(0, texto || 'sem resposta', 'status 0');
      };
      xhr.onerror = () => falhar(0, 'erro de rede', 'error');
      xhr.onabort = () => falhar(0, 'envio cancelado', 'abort');
      xhr.ontimeout = () => falhar(0, 'tempo esgotado', 'timeout');
      try {
        original.send.call(xhr, formulario);
      } catch (erro) {
        falhar(0, erro instanceof Error ? erro.message : String(erro));
      }
      return () => {
        if (entregue) {
          return;
        }
        try {
          xhr.abort();
        } catch {
          // O envio já terminou.
        }
      };
    });
  }

  private async enviar(req: HttpRequest<unknown>): Promise<HttpResponse<unknown>> {
    const url = req.urlWithParams;
    try {
      const formulario = req.body instanceof FormData ? await this.partesFormulario(req.body) : null;
      const headers = this.cabecalhos(req, formulario != null);
      if (formulario) {
        // Sem boundary aqui: o nativo gera um e monta o multipart. O fetch da WebView não entra.
        headers['Content-Type'] = 'multipart/form-data';
      }
      const resposta = await CapacitorHttp.request({
        url,
        method: req.method,
        headers,
        data: formulario ?? req.body ?? undefined,
        dataType: formulario ? 'formData' : undefined,
        responseType: 'text',
      });
      return this.respostaDoPlugin(url, resposta?.status, resposta?.data, resposta?.headers);
    } catch (erro) {
      if (erro instanceof HttpErrorResponse) {
        if (erro.status >= 200 && erro.status < 300) {
          return new HttpResponse({
            body: corpoDeSucesso(erro.error, url),
            status: erro.status,
            statusText: erro.statusText,
            url,
          });
        }
        if (erro.status >= 400) {
          throw erro;
        }
      }
      const falha = detalheDaFalha(erro);
      if (falha.status >= 200 && falha.status < 300) {
        return new HttpResponse({
          body: corpoDeSucesso(falha.data ?? falha.mensagem, url),
          status: falha.status,
          statusText: falha.codigo || String(falha.status),
          url,
        });
      }
      if (falha.status >= 400) {
        throw new HttpErrorResponse({
          error: falha.data ?? falha.mensagem,
          status: falha.status,
          statusText: falha.codigo || String(falha.status),
          url,
        });
      }
      const salvo = anuncioGravado(falha.data) ?? anuncioGravado(falha.mensagem);
      if (salvo && urlDeAnuncio(url)) {
        return new HttpResponse({ body: salvo, status: 200, statusText: '200', url });
      }
      throw new HttpErrorResponse({
        error: falha.mensagem || (erro instanceof Error ? erro.message : String(erro)),
        status: 0,
        statusText: falha.codigo,
        url,
      });
    }
  }

  /** 2xx (mesmo com corpo "[object Object]") é sucesso. 4xx/5xx continuam erro, com o status real. */
  private respostaDoPlugin(
    url: string,
    statusBruto: unknown,
    data: unknown,
    headersBrutos: unknown
  ): HttpResponse<unknown> {
    const status = numeroHttp(statusBruto);
    const body = corpoRecebido(data);
    if (status >= 200 && status < 300) {
      return new HttpResponse({
        body: body ?? (urlDeAnuncio(url) ? { id: idNoValor(data) } : data),
        headers: cabecalhosSeguros(headersBrutos),
        status,
        statusText: String(status),
        url,
      });
    }
    if (status >= 400) {
      throw new HttpErrorResponse({
        error: body ?? data,
        headers: cabecalhosSeguros(headersBrutos),
        status,
        statusText: String(status),
        url,
      });
    }
    const salvo = anuncioGravado(data);
    if (salvo && urlDeAnuncio(url)) {
      return new HttpResponse({ body: salvo, status: 200, statusText: '200', url });
    }
    throw new HttpErrorResponse({
      error: body ?? data,
      status: 0,
      statusText: 'status 0',
      url,
    });
  }

  /**
   * O plugin nativo não aceita FormData. As fotos vão em base64; `dados` (JSON do anúncio)
   * continua o campo de texto que o backend lê em @RequestPart("dados").
   */
  private async partesFormulario(form: FormData): Promise<ParteFormulario[]> {
    const partes: ParteFormulario[] = [];
    for (const [key, value] of form.entries()) {
      if (typeof value === 'string') {
        partes.push({ type: 'string', key, value });
        continue;
      }
      const tipo = value.type || 'application/octet-stream';
      if (key === 'dados' || tipo.includes('json') || tipo.startsWith('text/')) {
        partes.push({ type: 'string', key, value: await value.text() });
        continue;
      }
      const nome = value instanceof File ? value.name : 'foto.jpg';
      partes.push({
        type: 'base64File',
        key,
        value: await this.blobParaBase64(value),
        fileName: nome.replace(/["\r\n]/g, '') || 'foto.jpg',
        contentType: tipo,
      });
    }
    return partes;
  }

  /** Pedaços pequenos: o spread de 32 mil bytes estoura a pilha do WebView do Galaxy A31. */
  private async blobParaBase64(blob: Blob): Promise<string> {
    const bytes = new Uint8Array(await blob.arrayBuffer());
    const bloco = 0x2000;
    const partes: string[] = [];
    for (let i = 0; i < bytes.length; i += bloco) {
      const pedaco = bytes.subarray(i, i + bloco);
      let trecho = '';
      for (let j = 0; j < pedaco.length; j++) {
        trecho += String.fromCharCode(pedaco[j]);
      }
      partes.push(trecho);
    }
    return btoa(partes.join(''));
  }

  private cabecalhos(req: HttpRequest<unknown>, ignorarContentType: boolean): Record<string, string> {
    const headers: Record<string, string> = {};
    for (const nome of req.headers.keys()) {
      const chave = nome.toLowerCase();
      if (chave === 'origin' || (ignorarContentType && chave === 'content-type')) {
        continue;
      }
      const valores = req.headers.getAll(nome);
      if (valores?.length) {
        headers[nome] = valores.join(', ');
      }
    }
    // O XhrBackend faz isso sozinho. Sem o header, o plugin Android grava o POST como
    // application/x-www-form-urlencoded e a API responde 415. O login cai no toast genérico.
    if (!ignorarContentType && !Object.keys(headers).some(nome => nome.toLowerCase() === 'content-type')) {
      const detectado = req.detectContentTypeHeader();
      if (detectado) {
        headers['Content-Type'] = detectado;
      }
    }
    return headers;
  }
}

function xhrOriginal(): XhrOriginal | null {
  const guardado = (
    window as Window & {
      CapacitorWebXMLHttpRequest?: Partial<XhrOriginal>;
    }
  ).CapacitorWebXMLHttpRequest;
  if (!guardado?.fullObject || !guardado.open || !guardado.send || !guardado.setRequestHeader) {
    return null;
  }
  return guardado as XhrOriginal;
}

function urlDeAnuncio(url: string): boolean {
  const caminho = url.split('?')[0];
  return /\/api\/anuncios(?:\/\d+)?$/.test(caminho);
}

/** 2xx de verdade, ou o JSON do anúncio salvo (id + título) quando o plugin estoura depois de gravar. */
function corpoDeSucesso(data: unknown, url: string): unknown {
  const corpo = corpoRecebido(data);
  if (corpo && typeof corpo === 'object') {
    return corpo;
  }
  const salvo = anuncioGravado(data);
  if (salvo) {
    return salvo;
  }
  if (urlDeAnuncio(url)) {
    return { id: idNoValor(data) };
  }
  return corpo ?? data;
}

function corpoRecebido(data: unknown): unknown {
  if (typeof data !== 'string') {
    return data && typeof data === 'object' ? data : jsonSeguro(data);
  }
  const json = jsonSeguro(data);
  if (json && typeof json === 'object') {
    return json;
  }
  return null;
}

function jsonSeguro(data: unknown): unknown {
  if (typeof data !== 'string') {
    return data == null ? null : data;
  }
  const texto = data.trim();
  if (!texto || texto === '[object Object]') {
    return null;
  }
  try {
    return JSON.parse(texto);
  } catch {
    return null;
  }
}

/** Resposta do POST/PUT de anúncio. Corpo de erro do Spring (status >= 400, sem título) não entra. */
function anuncioGravado(data: unknown): { id: number; titulo: string } | null {
  const valor = objetoComId(data) ?? objetoEmbutido(data);
  if (!valor) {
    return null;
  }
  const status = numeroHttp(valor['status']);
  if (status >= 400) {
    return null;
  }
  if (valor['erro'] === 'LIMITE_ANUNCIOS_ATINGIDO') {
    return null;
  }
  const id = Number(valor['id']);
  const titulo = valor['titulo'];
  if (!Number.isFinite(id) || id <= 0 || typeof titulo !== 'string' || !titulo.trim()) {
    return null;
  }
  return { id, titulo };
}

function objetoComId(data: unknown): Record<string, unknown> | null {
  const valor = jsonSeguro(data);
  if (!valor || typeof valor !== 'object' || Array.isArray(valor)) {
    return null;
  }
  return valor as Record<string, unknown>;
}

function objetoEmbutido(data: unknown): Record<string, unknown> | null {
  if (typeof data !== 'string') {
    return null;
  }
  const embutido = data.match(/\{[^{}]*"id"\s*:\s*\d+[^{}]*\}/);
  if (!embutido) {
    return null;
  }
  return objetoComId(embutido[0]);
}

function idNoValor(data: unknown): number {
  const objeto = objetoComId(data);
  const id = Number(objeto?.['id']);
  if (Number.isFinite(id) && id > 0) {
    return id;
  }
  if (typeof data === 'string') {
    const achado = data.match(/"id"\s*:\s*(\d+)/);
    if (achado) {
      return Number(achado[1]);
    }
  }
  return 0;
}

function cabecalhosSeguros(headers: unknown): HttpHeaders {
  let seguros = new HttpHeaders();
  if (!headers || typeof headers !== 'object') {
    return seguros;
  }
  for (const [nome, valor] of Object.entries(headers as Record<string, unknown>)) {
    if (!nome || nome === 'null' || typeof valor !== 'string' || !valor || /[\r\n]/.test(nome + valor)) {
      continue;
    }
    try {
      seguros = seguros.set(nome, valor);
    } catch {
      // Cabeçalho inválido não pode transformar um 2xx em falha.
    }
  }
  return seguros;
}

function detalheDaFalha(erro: unknown): DetalheFalha {
  const falha: DetalheFalha = { status: 0, data: erro, codigo: '', mensagem: '' };
  visitar(erro, falha, 0, new Set());
  if (falha.status === 0) {
    falha.status = statusNoTexto(falha.mensagem);
  }
  return falha;
}

function visitar(valor: unknown, falha: DetalheFalha, profundidade: number, vistos: Set<unknown>): void {
  if (valor == null || profundidade > 4) {
    return;
  }
  if (typeof valor === 'string') {
    if (!falha.mensagem) {
      falha.mensagem = valor;
    }
    const json = jsonSeguro(valor);
    if (json !== valor && json != null) {
      visitar(json, falha, profundidade + 1, vistos);
    }
    return;
  }
  if (typeof valor !== 'object' || vistos.has(valor)) {
    return;
  }
  vistos.add(valor);
  const obj = valor as Record<string, unknown>;
  const status = numeroHttp(obj['status']);
  // 4xx/5xx ganham de um 2xx achado no meio do objeto. Status 0 não apaga o que já vimos.
  if (status >= 400) {
    falha.status = status;
  } else if (falha.status === 0 && status >= 200) {
    falha.status = status;
  }
  if (typeof obj['code'] === 'string' && !falha.codigo) {
    falha.codigo = obj['code'];
  }
  if (typeof obj['message'] === 'string' && !falha.mensagem) {
    falha.mensagem = obj['message'];
  }
  if ('data' in obj && obj['data'] != null) {
    falha.data = obj['data'];
  }
  for (const chave of ['data', 'error', 'cause', 'body']) {
    if (chave in obj) {
      visitar(obj[chave], falha, profundidade + 1, vistos);
    }
  }
}

function statusNoTexto(mensagem: string): number {
  const achados = [...mensagem.matchAll(/"status"\s*:\s*(\d{3})/g)].map(item => Number(item[1]));
  const erro = achados.find(status => status >= 400 && status < 600);
  if (erro) {
    return erro;
  }
  const ok = achados.find(status => status >= 200 && status < 300);
  return ok ?? 0;
}

function numeroHttp(valor: unknown): number {
  const status = typeof valor === 'number' ? valor : typeof valor === 'string' && /^\d{3}$/.test(valor) ? Number(valor) : 0;
  return status >= 100 && status < 600 ? status : 0;
}
