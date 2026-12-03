import {
  HttpClient,
  HttpErrorResponse,
  HttpEventType,
  HttpHeaders,
  HttpParams,
  HttpRequest,
  HttpResponse,
} from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Capacitor, CapacitorHttp } from '@capacitor/core';
import { filter, firstValueFrom, lastValueFrom, map, tap } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  Anuncio,
  AnuncioFiltro,
  AnuncioStatus,
  CategoriaEstoque,
  ContatoVendedor,
  NovoAnuncio,
} from '../models/anuncio';
import { AvisoRadar, RadarAlerta, RadarNovidade } from '../models/radar';
import { AuthService } from './auth.service';

@Injectable({ providedIn: 'root' })
export class AnuncioService {
  constructor(
    private readonly http: HttpClient,
    private readonly auth: AuthService
  ) {}

  listar(filtro: AnuncioFiltro = {}): Promise<Anuncio[]> {
    let params = new HttpParams();
    if (filtro.q) {
      params = params.set('q', filtro.q);
    }
    if (filtro.cidade) {
      params = params.set('cidade', filtro.cidade);
    }
    if (filtro.uf) {
      params = params.set('uf', filtro.uf);
    }
    if (filtro.categoria) {
      params = params.set('categoria', filtro.categoria);
    }
    if (filtro.aptidao) {
      params = params.set('aptidao', filtro.aptidao);
    }
    if (filtro.raca) {
      params = params.set('raca', filtro.raca);
    }
    return firstValueFrom(
      this.http.get<Anuncio[]>(`${environment.apiUrl}/api/anuncios`, { params })
    );
  }

  meus(): Promise<Anuncio[]> {
    return firstValueFrom(
      this.http.get<Anuncio[]>(`${environment.apiUrl}/api/anuncios/meus`, {
        headers: this.authHeaders(),
      })
    );
  }

  buscar(id: number): Promise<Anuncio> {
    return firstValueFrom(
      this.http.get<Anuncio>(`${environment.apiUrl}/api/anuncios/${id}`)
    );
  }

  reivindicar(id: number, whatsapp: string, otp: string): Promise<Anuncio> {
    return firstValueFrom(
      this.http.post<Anuncio>(`${environment.apiUrl}/api/anuncios/${id}/reivindicar`, { whatsapp, otp })
    );
  }

  categorias(): Promise<CategoriaEstoque[]> {
    return firstValueFrom(
      this.http.get<CategoriaEstoque[]>(`${environment.apiUrl}/api/categorias`)
    );
  }

  cidades(): Promise<string[]> {
    return firstValueFrom(this.http.get<string[]>(`${environment.apiUrl}/api/cidades`));
  }

  /** @param aoProgredir percentual (0–100) do envio; as fotos dominam o tempo em conexão lenta. */
  criar(dados: NovoAnuncio, imagens: File[], aoProgredir?: (percentual: number) => void): Promise<Anuncio> {
    return this.enviar('POST', `${environment.apiUrl}/api/anuncios`, this.multipart(dados, imagens), aoProgredir);
  }

  atualizar(
    id: number,
    dados: NovoAnuncio,
    novasImagens: File[],
    aoProgredir?: (percentual: number) => void
  ): Promise<Anuncio> {
    return this.enviar(
      'PUT',
      `${environment.apiUrl}/api/anuncios/${id}`,
      this.multipart(dados, novasImagens),
      aoProgredir
    );
  }

  private enviar(
    metodo: 'POST' | 'PUT',
    url: string,
    corpo: FormData,
    aoProgredir?: (percentual: number) => void
  ): Promise<Anuncio> {
    const requisicao = new HttpRequest<FormData>(metodo, url, corpo, {
      headers: this.authHeaders(),
      reportProgress: true,
    });
    return lastValueFrom(
      this.http.request<Anuncio>(requisicao).pipe(
        tap(evento => {
          if (evento.type === HttpEventType.UploadProgress && evento.total) {
            aoProgredir?.(Math.round((100 * evento.loaded) / evento.total));
          }
        }),
        filter((evento): evento is HttpResponse<Anuncio> => evento.type === HttpEventType.Response),
        map(resposta => resposta.body as Anuncio)
      )
    );
  }

  excluir(id: number): Promise<void> {
    return firstValueFrom(
      this.http.delete<void>(`${environment.apiUrl}/api/anuncios/${id}`, { headers: this.authHeaders() })
    );
  }

  alterarStatus(id: number, status: AnuncioStatus): Promise<Anuncio> {
    return firstValueFrom(
      this.http.patch<Anuncio>(
        `${environment.apiUrl}/api/anuncios/${id}/status`,
        { status },
        { headers: this.authHeaders() }
      )
    );
  }

  // Sem Content-Type manual: o navegador precisa gerar o boundary do multipart.
  private multipart(dados: NovoAnuncio, imagens: File[]): FormData {
    const form = new FormData();
    for (const imagem of imagens) {
      form.append('imagens', imagem, imagem.name);
    }
    form.append('dados', new Blob([JSON.stringify(dados)], { type: 'application/json' }));
    return form;
  }

  /** Não bloqueia a abertura do WhatsApp: o aviso ao vendedor sai em segundo plano. */
  registrarInteresse(id: number): Promise<void> {
    return firstValueFrom(
      this.http.post<void>(`${environment.apiUrl}/api/anuncios/${id}/registrar-intere-contato`, null, {
        headers: this.authHeaders(),
      })
    );
  }

  /**
   * A API em produção ainda exige o WhatsApp no corpo (@NotBlank, 10 a 20 caracteres).
   * O app manda só o número da conta logada, nunca um número digitado na hora.
   *
   * O 200 de sucesso é `{"id","whatsapp","raca","categoriaPilar","cidade"}`.
   * No Android o patch de fetch/XHR do Capacitor chega a rejeitar esse JSON
   * depois que a linha já foi gravada (corpo vira "[object Object]" ou o
   * ProgressEvent estoura). Por isso o aparelho fala direto com o plugin e
   * qualquer 2xx conta como alerta salvo, sem depender do parse.
   */
  criarAlerta(dados: {
    whatsapp: string;
    raca?: string;
    categoriaPilar?: string;
    cidade?: string;
  }): Promise<{ id: number }> {
    const url = `${environment.apiUrl}/api/alertas`;
    const corpo = {
      whatsapp: dados.whatsapp,
      raca: dados.raca ?? '',
      categoriaPilar: dados.categoriaPilar ?? '',
      // "" = qualquer estado. "GO" = o estado. "Cidade - UF" = o município.
      cidade: dados.cidade ?? '',
    };
    if (Capacitor.isNativePlatform()) {
      return this.criarAlertaNoAparelho(url, corpo);
    }
    return firstValueFrom(
      this.http.post(url, corpo, {
        headers: this.authHeaders(),
        responseType: 'text',
      })
    ).then(texto => ({ id: idDaResposta(texto) }));
  }

  private async criarAlertaNoAparelho(
    url: string,
    corpo: { whatsapp: string; raca: string; categoriaPilar: string; cidade: string }
  ): Promise<{ id: number }> {
    const headers: Record<string, string> = { 'Content-Type': 'application/json', Accept: 'application/json' };
    const token = this.auth.token;
    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }
    try {
      const resposta = await CapacitorHttp.request({
        url,
        method: 'POST',
        headers,
        data: corpo,
        responseType: 'text',
      });
      console.info(`[alerta] POST /api/alertas status=${resposta.status} cidade=${JSON.stringify(corpo.cidade)}`);
      const gravado = alertaDaResposta(resposta.status, resposta.data, corpo.whatsapp);
      if (gravado) {
        return gravado;
      }
      throw new HttpErrorResponse({ error: resposta.data, status: resposta.status, url });
    } catch (erro) {
      if (erro instanceof HttpErrorResponse && erro.status >= 400) {
        throw erro;
      }
      // O plugin às vezes rejeita a promise depois que a API já gravou.
      // O 2xx e o JSON do alerta, se ainda estiverem no erro, são sucesso.
      const falha = falhaDoPlugin(erro);
      const gravado =
        alertaDaResposta(falha.status, falha.data, corpo.whatsapp) ||
        alertaDaResposta(falha.status, falha.mensagem, corpo.whatsapp);
      if (gravado) {
        return gravado;
      }
      const statusHttp = statusDeFalha(falha);
      if (statusHttp >= 400) {
        console.info(`[alerta] POST /api/alertas status=${statusHttp} cidade=${JSON.stringify(corpo.cidade)}`);
        throw new HttpErrorResponse({ error: falha.data, status: statusHttp, statusText: falha.codigo, url });
      }
      const confirmado = await this.confirmarAlertaGravado(url, headers, corpo);
      if (confirmado === 'existe') {
        return { id: 0 };
      }
      if (confirmado === 'ausente') {
        throw new HttpErrorResponse({ error: falha.data, status: 0, statusText: falha.codigo, url });
      }
      console.warn(`[alerta] POST rejeitado status=0 code=${falha.codigo} msg=${falha.mensagem.slice(0, 180)}`);
      throw new HttpErrorResponse({ error: falha.data ?? falha.mensagem, status: 0, statusText: falha.codigo, url });
    }
  }

  /**
   * Só confirma quando a API lista os alertas da conta.
   * 404/405 (não existe essa lista) ou falha de rede não viram sucesso.
   * Lista 200 sem este critério também não: o POST não gravou.
   */
  private async confirmarAlertaGravado(
    url: string,
    headers: Record<string, string>,
    corpo: { whatsapp: string; raca: string; categoriaPilar: string; cidade: string }
  ): Promise<'existe' | 'ausente' | 'indisponivel'> {
    try {
      const resposta = await CapacitorHttp.request({
        url,
        method: 'GET',
        headers,
        responseType: 'text',
      });
      if (resposta.status < 200 || resposta.status >= 300) {
        return 'indisponivel';
      }
      const lista = listaDeAlertas(resposta.data);
      if (!lista) {
        return 'indisponivel';
      }
      return lista.some(item => mesmoAlerta(item, corpo)) ? 'existe' : 'ausente';
    } catch (erro) {
      const falha = falhaDoPlugin(erro);
      if (falha.status >= 200 && falha.status < 300) {
        const lista = listaDeAlertas(falha.data);
        if (!lista) {
          return 'indisponivel';
        }
        return lista.some(item => mesmoAlerta(item, corpo)) ? 'existe' : 'ausente';
      }
      return 'indisponivel';
    }
  }

  listarRadares(): Promise<RadarAlerta[]> {
    return this.chamar('GET', `${environment.apiUrl}/api/alertas`).then(corpo => listaRadares(corpo));
  }

  definirAtivoRadar(id: number, ativo: boolean): Promise<void> {
    return this.chamar('PATCH', `${environment.apiUrl}/api/alertas/${id}`, { ativo }).then(() => undefined);
  }

  excluirRadar(id: number): Promise<void> {
    return this.chamar('DELETE', `${environment.apiUrl}/api/alertas/${id}`).then(() => undefined);
  }

  listarNovidadesRadar(): Promise<RadarNovidade[]> {
    return this.chamar('GET', `${environment.apiUrl}/api/alertas/novidades`).then(corpo => listaNovidades(corpo));
  }

  marcarNovidadesVistas(): Promise<void> {
    return this.chamar('POST', `${environment.apiUrl}/api/alertas/novidades/vistas`).then(() => undefined);
  }

  listarAvisos(): Promise<AvisoRadar[]> {
    return this.chamar('GET', `${environment.apiUrl}/api/avisos`).then(corpo => listaAvisos(corpo));
  }

  contarAvisosNaoLidos(): Promise<number> {
    return this.chamar('GET', `${environment.apiUrl}/api/avisos/nao-lidos`).then(corpo => {
      const valor = jsonSePossivel(corpo);
      if (valor && typeof valor === 'object' && 'quantidade' in valor) {
        const quantidade = Number((valor as { quantidade: unknown }).quantidade);
        return Number.isFinite(quantidade) ? quantidade : 0;
      }
      return 0;
    });
  }

  marcarAvisoLido(id: number): Promise<void> {
    return this.chamar('POST', `${environment.apiUrl}/api/avisos/${id}/lido`).then(() => undefined);
  }

  registrarDispositivo(token: string, plataforma: string): Promise<void> {
    return this.chamar('POST', `${environment.apiUrl}/api/dispositivos`, { token, plataforma }).then(() => undefined);
  }

  removerDispositivo(token: string): Promise<void> {
    return this.chamar('DELETE', `${environment.apiUrl}/api/dispositivos`, { token, plataforma: 'android' }).then(
      () => undefined
    );
  }

  private async chamar(method: 'GET' | 'POST' | 'PATCH' | 'DELETE', url: string, data?: unknown): Promise<unknown> {
    if (Capacitor.isNativePlatform()) {
      const headers: Record<string, string> = { Accept: 'application/json', 'Content-Type': 'application/json' };
      const token = this.auth.token;
      if (token) {
        headers['Authorization'] = `Bearer ${token}`;
      }
      const resposta = await CapacitorHttp.request({
        url,
        method,
        headers,
        data,
        responseType: 'text',
      });
      if (resposta.status < 200 || resposta.status >= 300) {
        throw new HttpErrorResponse({ error: resposta.data, status: resposta.status, url });
      }
      return jsonSePossivel(resposta.data);
    }
    const headers = this.authHeaders();
    if (method === 'GET') {
      return firstValueFrom(this.http.get(url, { headers }));
    }
    if (method === 'PATCH') {
      return firstValueFrom(this.http.patch(url, data ?? null, { headers }));
    }
    if (method === 'DELETE') {
      const texto = await firstValueFrom(
        this.http.request('DELETE', url, {
          headers,
          ...(data !== undefined ? { body: data } : {}),
          responseType: 'text',
        })
      );
      return jsonSePossivel(texto);
    }
    const texto = await firstValueFrom(this.http.post(url, data ?? null, { headers, responseType: 'text' }));
    return jsonSePossivel(texto);
  }

  marcarVendido(id: number, token: string | null): Promise<Anuncio> {
    const params = token ? new HttpParams().set('token', token) : undefined;
    return firstValueFrom(
      this.http.put<Anuncio>(`${environment.apiUrl}/api/anuncios/${id}/marcar-vendido`, null, {
        headers: this.authHeaders(),
        params,
      })
    );
  }

  contato(id: number, whatsapp: string): Promise<ContatoVendedor> {
    return firstValueFrom(
      this.http.post<ContatoVendedor>(`${environment.apiUrl}/api/anuncios/${id}/contato`, { whatsapp })
    );
  }

  private authHeaders(): HttpHeaders {
    const token = this.auth.token;
    return new HttpHeaders({
      Authorization: token ? `Bearer ${token}` : '',
    });
  }
}

interface FalhaPlugin {
  status: number;
  data: unknown;
  codigo: string;
  mensagem: string;
}

/** 2xx, ou o JSON do alerta salvo quando o plugin estoura e ainda carrega esse corpo. */
function alertaDaResposta(status: number, data: unknown, whatsapp: string): { id: number } | null {
  if (status >= 400) {
    return null;
  }
  if (status >= 200 && status < 300) {
    return { id: idDaResposta(data) };
  }
  if (corpoDeAlertaSalvo(data, whatsapp)) {
    return { id: idDaResposta(data) };
  }
  return null;
}

/** Status 0 só conta se o corpo for o alerta gravado. 400/401/403/429 continuam falha. */
export function erroIndicaAlertaSalvo(erro: unknown): boolean {
  if (erro instanceof HttpErrorResponse) {
    if (erro.status >= 200 && erro.status < 300) {
      return true;
    }
    if (erro.status >= 400) {
      return false;
    }
  }
  const falha = falhaDoPlugin(erro);
  if (falha.status >= 400) {
    return false;
  }
  if (falha.status >= 200 && falha.status < 300) {
    return true;
  }
  return corpoDeAlertaSalvo(falha.data) || corpoDeAlertaSalvo(falha.mensagem);
}

function falhaDoPlugin(erro: unknown): FalhaPlugin {
  const falha: FalhaPlugin = { status: 0, data: erro, codigo: '', mensagem: '' };
  visitarFalha(erro, falha, 0, new Set());
  if (falha.status === 0) {
    falha.status = statusNaMensagem(falha.mensagem);
  }
  return falha;
}

function statusDeFalha(falha: FalhaPlugin): number {
  if (falha.status >= 400 && falha.status < 600) {
    return falha.status;
  }
  return 0;
}

function visitarFalha(valor: unknown, falha: FalhaPlugin, profundidade: number, vistos: Set<unknown>): void {
  if (valor == null || profundidade > 4) {
    return;
  }
  if (typeof valor === 'string') {
    if (!falha.mensagem) {
      falha.mensagem = valor;
    }
    const json = jsonSePossivel(valor);
    if (json !== valor) {
      visitarFalha(json, falha, profundidade + 1, vistos);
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
      visitarFalha(obj[chave], falha, profundidade + 1, vistos);
    }
  }
}

function statusNaMensagem(mensagem: string): number {
  if (/alertas demais|exclua um|limite máximo|too many requests/i.test(mensagem)) {
    return 429;
  }
  const json = mensagem.match(/"status"\s*:\s*(\d{3})/);
  if (json) {
    return Number(json[1]);
  }
  return 0;
}

function numeroHttp(valor: unknown): number {
  const status = typeof valor === 'number' ? valor : typeof valor === 'string' && /^\d{3}$/.test(valor) ? Number(valor) : 0;
  return status >= 100 && status < 600 ? status : 0;
}

/** JSON do POST bem-sucedido: id, whatsapp e pelo menos um critério. Não é o corpo de erro do Spring. */
function corpoDeAlertaSalvo(data: unknown, whatsapp?: string): boolean {
  if (objetoDeAlerta(jsonSePossivel(data), whatsapp)) {
    return true;
  }
  if (typeof data !== 'string') {
    return false;
  }
  const embutido = data.match(/\{[^{}]*"id"\s*:\s*\d+[^{}]*\}/);
  return !!embutido && objetoDeAlerta(jsonSePossivel(embutido[0]), whatsapp);
}

function objetoDeAlerta(valor: unknown, whatsapp?: string): boolean {
  if (!valor || typeof valor !== 'object' || Array.isArray(valor)) {
    return false;
  }
  const obj = valor as Record<string, unknown>;
  const status = numeroHttp(obj['status']);
  if (status >= 400) {
    return false;
  }
  const id = Number(obj['id']);
  if (!Number.isFinite(id) || id <= 0) {
    return false;
  }
  const zap = String(obj['whatsapp'] ?? '').replace(/\D/g, '');
  if (zap.length < 10) {
    return false;
  }
  if (whatsapp) {
    const esperado = whatsapp.replace(/\D/g, '');
    if (esperado && zap !== esperado && !zap.endsWith(esperado) && !esperado.endsWith(zap)) {
      return false;
    }
  }
  return 'raca' in obj || 'categoriaPilar' in obj || 'cidade' in obj;
}

function listaRadares(data: unknown): RadarAlerta[] {
  const lista = Array.isArray(data) ? data : listaDeAlertas(data);
  if (!lista) {
    return [];
  }
  return lista
    .map(item => item as Record<string, unknown>)
    .filter(item => Number(item['id']) > 0)
    .map(item => ({
      id: Number(item['id']),
      raca: String(item['raca'] ?? ''),
      categoriaPilar: String(item['categoriaPilar'] ?? ''),
      cidade: String(item['cidade'] ?? ''),
      ativo: item['ativo'] !== false,
    }));
}

function listaAvisos(data: unknown): AvisoRadar[] {
  const lista = Array.isArray(data) ? data : listaDeAlertas(data);
  if (!lista) {
    return [];
  }
  return lista
    .map(item => item as Record<string, unknown>)
    .filter(item => Number(item['anuncioId']) > 0 && Number(item['id']) > 0)
    .map(item => ({
      id: Number(item['id']),
      anuncioId: Number(item['anuncioId']),
      alertaId: Number(item['alertaId']) || 0,
      titulo: String(item['titulo'] ?? 'Lote novo'),
      cidade: String(item['cidade'] ?? ''),
      preco: item['preco'] == null || item['preco'] === '' ? null : Number(item['preco']),
      foto: item['foto'] ? String(item['foto']) : null,
      lido: item['lido'] === true,
    }));
}

function listaNovidades(data: unknown): RadarNovidade[] {
  const lista = Array.isArray(data) ? data : listaDeAlertas(data);
  if (!lista) {
    return [];
  }
  return lista
    .map(item => item as Record<string, unknown>)
    .filter(item => Number(item['anuncioId']) > 0)
    .map(item => ({
      id: Number(item['id']),
      anuncioId: Number(item['anuncioId']),
      titulo: String(item['titulo'] ?? 'Lote novo'),
      cidade: String(item['cidade'] ?? ''),
      preco: item['preco'] == null || item['preco'] === '' ? null : Number(item['preco']),
      foto: item['foto'] ? String(item['foto']) : null,
      visto: item['visto'] === true,
    }));
}

function listaDeAlertas(data: unknown): Record<string, unknown>[] | null {
  const valor = jsonSePossivel(data);
  if (Array.isArray(valor)) {
    return valor.filter(item => item && typeof item === 'object') as Record<string, unknown>[];
  }
  return null;
}

function mesmoAlerta(
  item: Record<string, unknown>,
  corpo: { whatsapp: string; raca: string; categoriaPilar: string; cidade: string }
): boolean {
  const zap = String(item['whatsapp'] ?? '').replace(/\D/g, '');
  const esperado = corpo.whatsapp.replace(/\D/g, '');
  if (!zap || (zap !== esperado && !zap.endsWith(esperado) && !esperado.endsWith(zap))) {
    return false;
  }
  return (
    textoIgual(item['raca'], corpo.raca) &&
    textoIgual(item['categoriaPilar'], corpo.categoriaPilar) &&
    textoIgual(item['cidade'], corpo.cidade)
  );
}

function textoIgual(valor: unknown, esperado: string): boolean {
  return String(valor ?? '').trim() === esperado.trim();
}

/** O id é só informativo. Corpo vazio, objeto ou texto que não é JSON continuam sucesso. */
function idDaResposta(corpo: unknown): number {
  const valor = jsonSePossivel(corpo);
  if (!valor || typeof valor !== 'object') {
    return 0;
  }
  const id = Number((valor as { id?: unknown }).id);
  return Number.isFinite(id) ? id : 0;
}

function jsonSePossivel(corpo: unknown): unknown {
  if (typeof corpo !== 'string') {
    return corpo;
  }
  const texto = corpo.trim();
  if (!texto || texto === '[object Object]') {
    return null;
  }
  try {
    return JSON.parse(texto);
  } catch {
    return null;
  }
}
