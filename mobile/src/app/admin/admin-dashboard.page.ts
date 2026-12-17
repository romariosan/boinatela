import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectorRef, Component, HostListener, NgZone, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { AlertController, ToastController } from '@ionic/angular/lazy';
import {
  AdminAnuncio,
  AdminAnuncioCriar,
  AdminAnuncioEditar,
  AdminAnuncioService,
} from '../services/admin-anuncio.service';
import { AnalyticsDashboard, AnalyticsService, PeriodoAnalytics } from '../services/analytics.service';
import { environment } from '../../environments/environment';
import { APTIDOES, CATEGORIAS_ANIMAL, RACAS, ROTULOS } from '../models/anuncio';
import { AuthService } from '../services/auth.service';
import { registrarFalhaHttp } from '../services/conexao.service';
import { comprimirImagem } from '../shared/comprimir-imagem';

const TAMANHO_MAXIMO_FOTO = 10 * 1024 * 1024;

type Aba = 'anuncios' | 'acessos';

interface FormEdicao {
  id: number;
  titulo: string;
  descricao: string;
  preco: number | null;
  cidade: string;
  quantidade: number | null;
  categoriaAnimal: string;
  aptidao: string;
  raca: string;
  tipoVenda: string;
  whatsapp: string;
  urlFoto: string;
}

@Component({
  selector: 'app-admin-dashboard',
  templateUrl: 'admin-dashboard.page.html',
  styleUrls: ['admin-dashboard.page.scss'],
  standalone: false,
})
export class AdminDashboardPage implements OnInit {
  aba: Aba = 'anuncios';
  periodo: PeriodoAnalytics = 'DAILY';
  painel: AnalyticsDashboard | null = null;
  carregando = false;
  busca = '';
  todos: AdminAnuncio[] = [];
  editando = false;
  salvandoEdicao = false;
  preparandoFoto = false;
  fotoArquivo: File | null = null;
  fotoPreview: string | null = null;
  form: FormEdicao | null = null;

  readonly categorias = CATEGORIAS_ANIMAL;
  readonly rotulos = ROTULOS;
  readonly aptidoes = APTIDOES;
  readonly tiposVenda = [
    { id: 'CABECA', rotulo: 'Por cabeça' },
    { id: 'KG', rotulo: 'Por kg' },
    { id: 'LOTE', rotulo: 'Lote fechado' },
  ];
  readonly racas = RACAS;

  /** Índice da foto em destaque por id do anúncio (galeria do card). */
  private readonly fotoIndice: Record<number, number> = {};
  /** Invalida uma compressão que ainda estava rodando quando a foto foi trocada ou o painel fechou. */
  private fotoGeracao = 0;

  constructor(
    private readonly admin: AdminAnuncioService,
    private readonly analytics: AnalyticsService,
    private readonly auth: AuthService,
    private readonly toast: ToastController,
    private readonly alert: AlertController,
    private readonly router: Router,
    private readonly zone: NgZone,
    private readonly cdr: ChangeDetectorRef
  ) {}

  get listaAnuncios(): AdminAnuncio[] {
    const q = this.busca.trim().toLowerCase();
    if (!q) {
      return this.todos;
    }
    return this.todos.filter(item => {
      const texto = [
        item.titulo,
        item.cidade,
        item.vendedorNome,
        item.telefoneVendedor,
        item.categoriaAnimal,
        String(item.id),
      ]
        .filter(Boolean)
        .join(' ')
        .toLowerCase();
      return texto.includes(q);
    });
  }

  ngOnInit(): void {
    void this.carregar();
  }

  @HostListener('document:keydown.escape')
  fecharComEscape(): void {
    if (this.editando && !this.salvandoEdicao) {
      this.fecharEdicao();
    }
  }

  async atualizarPuxando(ev: CustomEvent): Promise<void> {
    try {
      await this.carregar();
    } finally {
      (ev.target as HTMLIonRefresherElement).complete();
    }
  }

  async trocarAba(ev: CustomEvent): Promise<void> {
    this.aba = ev.detail.value as Aba;
    await this.carregar();
  }

  async carregar(): Promise<void> {
    this.atualizar(() => {
      this.carregando = true;
    });
    try {
      if (this.aba === 'acessos') {
        const painel = await this.analytics.painel(this.periodo);
        this.atualizar(() => {
          this.painel = painel;
        });
        this.rolarGraficoAteOPico();
      } else {
        const todos = await this.admin.listarTodos();
        this.atualizar(() => {
          this.todos = todos;
        });
      }
    } catch (erro) {
      registrarFalhaHttp('admin-carregar', erro);
      await this.avisar(this.mensagemErro(erro, 'Não foi possível carregar.'));
      if (erro instanceof HttpErrorResponse && (erro.status === 401 || erro.status === 400)) {
        if (!this.auth.snapshot?.admin) {
          void this.router.navigateByUrl('/ranger');
        }
      }
    } finally {
      this.atualizar(() => {
        this.carregando = false;
      });
    }
  }

  async trocarPeriodo(ev: CustomEvent): Promise<void> {
    const valor = (ev.detail as { value?: PeriodoAnalytics }).value;
    if (!valor || valor === this.periodo) {
      return;
    }
    this.periodo = valor;
    await this.carregar();
  }

  get semAcessos(): boolean {
    return !!this.painel && this.painel.totalPageviews === 0;
  }

  get legendaSerie(): string {
    return this.periodo === 'DAILY' ? 'Visualizações por hora (hoje)' : 'Visualizações por dia';
  }

  mediaTelas(): string {
    if (!this.painel || this.painel.uniqueVisitors <= 0) {
      return '0';
    }
    return (this.painel.totalPageviews / this.painel.uniqueVisitors).toLocaleString('pt-BR', {
      maximumFractionDigits: 1,
    });
  }

  percentual(tipo: 'mobile' | 'desktop'): string {
    const aparelhos = this.painel?.deviceBreakdown;
    if (!aparelhos) {
      return '0%';
    }
    const total = aparelhos.mobile + aparelhos.desktop;
    if (total <= 0) {
      return '0%';
    }
    const valor = tipo === 'mobile' ? aparelhos.mobile : aparelhos.desktop;
    return `${Math.round((valor / total) * 100)}%`;
  }

  alturaBarra(pageviews: number): number {
    const maximo = Math.max(1, ...(this.painel?.timeSeries.map(ponto => ponto.pageviews) ?? [1]));
    if (pageviews <= 0) {
      return 0;
    }
    return Math.max(8, Math.round((pageviews / maximo) * 100));
  }

  rotuloOrigem(label: string): string {
    switch ((label || '').toLowerCase()) {
      case 'direto':
        return 'Direto';
      case 'whatsapp':
        return 'WhatsApp';
      case 'banner':
        return 'Banner';
      default:
        return label || 'Direto';
    }
  }

  /** Lista de fotos do card: API `fotos` + capa, sem repetir URL. */
  fotosDo(item: AdminAnuncio): string[] {
    const vistas = new Set<string>();
    const lista: string[] = [];
    const acrescentar = (url?: string | null) => {
      const limpa = (url ?? '').trim();
      if (!limpa || vistas.has(limpa)) {
        return;
      }
      vistas.add(limpa);
      lista.push(limpa.startsWith('/') ? `${environment.apiUrl}${limpa}` : limpa);
    };
    acrescentar(item.urlFotoPrincipal);
    for (const foto of item.fotos ?? []) {
      acrescentar(foto);
    }
    return lista;
  }

  fotoAtual(item: AdminAnuncio): string | null {
    const fotos = this.fotosDo(item);
    if (!fotos.length) {
      return null;
    }
    const i = this.indiceFoto(item);
    return fotos[i] ?? fotos[0];
  }

  indiceFoto(item: AdminAnuncio): number {
    const fotos = this.fotosDo(item);
    if (!fotos.length) {
      return 0;
    }
    const atual = this.fotoIndice[item.id] ?? 0;
    return Math.min(Math.max(atual, 0), fotos.length - 1);
  }

  escolherFoto(item: AdminAnuncio, indice: number, ev?: Event): void {
    ev?.preventDefault();
    ev?.stopPropagation();
    const fotos = this.fotosDo(item);
    if (!fotos.length) {
      return;
    }
    const i = Math.min(Math.max(indice, 0), fotos.length - 1);
    this.atualizar(() => {
      this.fotoIndice[item.id] = i;
    });
  }

  fotoAnterior(item: AdminAnuncio, ev?: Event): void {
    ev?.preventDefault();
    ev?.stopPropagation();
    const n = this.fotosDo(item).length;
    if (n < 2) {
      return;
    }
    const atual = this.indiceFoto(item);
    this.escolherFoto(item, (atual - 1 + n) % n);
  }

  fotoProxima(item: AdminAnuncio, ev?: Event): void {
    ev?.preventDefault();
    ev?.stopPropagation();
    const n = this.fotosDo(item).length;
    if (n < 2) {
      return;
    }
    const atual = this.indiceFoto(item);
    this.escolherFoto(item, (atual + 1) % n);
  }

  /** Fetch no web sai fora do NgZone; sem isso a tela fica em "Carregando…". */
  private atualizar(mudanca: () => void): void {
    this.zone.run(() => {
      mudanca();
      this.cdr.detectChanges();
    });
  }

  /** Leva a primeira hora ou dia com acessos para o centro da rolagem. */
  private rolarGraficoAteOPico(): void {
    const serie = this.painel?.timeSeries ?? [];
    const indice = serie.findIndex(ponto => ponto.pageviews > 0);
    if (indice < 0) {
      return;
    }
    window.setTimeout(() => {
      const roll = document.querySelector('.grafico-rolagem') as HTMLElement | null;
      const barra = roll?.querySelectorAll('.barra')[indice] as HTMLElement | undefined;
      if (!roll || !barra) {
        return;
      }
      roll.scrollLeft = Math.max(0, barra.offsetLeft - (roll.clientWidth - barra.offsetWidth) / 2);
    }, 0);
  }

  abrirEdicao(item: AdminAnuncio): void {
    this.atualizar(() => {
      this.form = {
        id: item.id,
        titulo: item.titulo ?? '',
        descricao: item.descricao ?? '',
        preco: item.preco ?? null,
        cidade: item.cidade ?? '',
        quantidade: item.quantidade ?? null,
        categoriaAnimal: item.categoriaAnimal ?? '',
        aptidao: item.aptidao ?? '',
        raca: item.raca ?? '',
        tipoVenda: item.tipoVenda ?? '',
        whatsapp: item.telefoneVendedor ?? '',
        urlFoto: item.urlFotoPrincipal ?? '',
      };
      this.editando = true;
    });
  }

  abrirCriacao(): void {
    this.atualizar(() => {
      this.soltarFoto();
      this.form = {
        id: 0,
        titulo: '',
        descricao: '',
        preco: null,
        cidade: '',
        quantidade: null,
        categoriaAnimal: 'BEZERRO',
        aptidao: 'CORTE',
        raca: 'NELORE',
        tipoVenda: 'CABECA',
        whatsapp: '',
        urlFoto: '',
      };
      this.editando = true;
    });
  }

  get criando(): boolean {
    return !!this.form && this.form.id === 0;
  }

  fecharEdicao(): void {
    this.atualizar(() => {
      this.editando = false;
      this.form = null;
      this.salvandoEdicao = false;
      this.soltarFoto();
    });
  }

  async aoEscolherArquivoFoto(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const escolhido = input.files?.[0] ?? null;
    input.value = '';
    if (!escolhido) {
      return;
    }
    const tipo = tipoFotoAdmin(escolhido);
    if (!tipo) {
      await this.avisar('Use uma foto JPG, PNG ou WEBP.');
      return;
    }
    const geracao = ++this.fotoGeracao;
    const normalizado = escolhido.type === tipo
      ? escolhido
      : new File([escolhido], escolhido.name, { type: tipo, lastModified: escolhido.lastModified });
    this.atualizar(() => {
      this.preparandoFoto = true;
    });
    try {
      const comprimido = await comprimirImagem(normalizado);
      if (geracao !== this.fotoGeracao) {
        return;
      }
      if (comprimido.size > TAMANHO_MAXIMO_FOTO) {
        await this.avisar('A foto passou de 10 MB mesmo depois de reduzir. Escolha outra.');
        return;
      }
      const preview = URL.createObjectURL(comprimido);
      this.atualizar(() => {
        if (geracao !== this.fotoGeracao) {
          URL.revokeObjectURL(preview);
          return;
        }
        if (this.fotoPreview) {
          URL.revokeObjectURL(this.fotoPreview);
        }
        this.fotoArquivo = comprimido;
        this.fotoPreview = preview;
      });
    } finally {
      if (geracao === this.fotoGeracao) {
        this.atualizar(() => {
          this.preparandoFoto = false;
        });
      }
    }
  }

  removerFotoArquivo(): void {
    this.atualizar(() => this.soltarFoto());
  }

  async salvarEdicao(): Promise<void> {
    if (!this.form) {
      return;
    }
    if (this.form.id === 0) {
      await this.criarAnuncio();
      return;
    }
    const titulo = (this.form.titulo ?? '').trim();
    if (!titulo) {
      await this.avisar('Informe o título.');
      return;
    }
    const body: AdminAnuncioEditar = {
      titulo,
      descricao: this.form.descricao ?? '',
      preco: this.form.preco ?? 0,
      cidade: (this.form.cidade ?? '').trim() || 'Local a combinar',
      quantidade: this.form.quantidade,
      categoriaAnimal: this.form.categoriaAnimal || null,
      aptidao: this.form.aptidao || null,
      raca: this.form.raca || null,
      tipoVenda: this.form.tipoVenda || null,
    };
    this.atualizar(() => {
      this.salvandoEdicao = true;
    });
    try {
      const atualizado = await this.admin.editar(this.form.id, body);
      this.atualizar(() => {
        const trocar = (lista: AdminAnuncio[]) => lista.map(a => (a.id === atualizado.id ? atualizado : a));
        this.todos = trocar(this.todos);
        this.editando = false;
        this.form = null;
      });
      await this.avisar('Anúncio atualizado.');
    } catch (erro) {
      registrarFalhaHttp('admin-editar', erro);
      await this.avisar(this.mensagemErro(erro, 'Não foi possível salvar.'));
    } finally {
      this.atualizar(() => {
        this.salvandoEdicao = false;
      });
    }
  }

  async excluir(item: AdminAnuncio): Promise<void> {
    const alerta = await this.alert.create({
      header: 'Excluir anúncio',
      message: `Excluir “${item.titulo}”? Essa ação não desfaz.`,
      buttons: [
        { text: 'Cancelar', role: 'cancel' },
        {
          text: 'Excluir',
          role: 'destructive',
          handler: () => {
            void this.confirmarExclusao(item);
          },
        },
      ],
    });
    await alerta.present();
  }

  irParaSite(): void {
    void this.router.navigateByUrl('/');
  }

  sair(): void {
    this.auth.sair();
    void this.router.navigateByUrl('/ranger');
  }

  rotuloStatus(item: AdminAnuncio): string {
    if (item.status === 'VENDIDO') {
      return 'Vendido';
    }
    if (item.status === 'PAUSADO') {
      return 'Pausado';
    }
    if (item.statusPublicacao === 'PENDENTE') {
      return 'Pendente';
    }
    if (item.statusPublicacao === 'REJEITADO') {
      return 'Rejeitado';
    }
    return 'Ativo';
  }

  private async criarAnuncio(): Promise<void> {
    if (!this.form) {
      return;
    }
    if (this.preparandoFoto) {
      await this.avisar('Aguarde a foto ficar pronta.');
      return;
    }
    const titulo = (this.form.titulo ?? '').trim();
    if (!titulo) {
      await this.avisar('Informe o título.');
      return;
    }
    if (this.form.preco == null || this.form.preco < 0) {
      await this.avisar('Informe um preço válido. Use 0 para “a combinar”.');
      return;
    }
    const cidade = (this.form.cidade ?? '').trim();
    if (cidade && !/^.+ - [A-Za-z]{2}$/.test(cidade) && cidade.toLowerCase() !== 'local a combinar') {
      await this.avisar('Use o formato Cidade - UF, por exemplo Formosa - GO.');
      return;
    }
    const body: AdminAnuncioCriar = {
      titulo,
      descricao: this.form.descricao ?? '',
      preco: this.form.preco,
      cidade: cidade || 'Local a combinar',
      quantidade: this.form.quantidade,
      categoriaAnimal: this.form.categoriaAnimal,
      aptidao: this.form.aptidao,
      raca: this.form.raca,
      tipoVenda: this.form.tipoVenda || 'CABECA',
      whatsapp: (this.form.whatsapp ?? '').replace(/\D/g, '') || null,
      urlFoto: (this.form.urlFoto ?? '').trim() || null,
    };
    const arquivo = this.fotoArquivo;
    this.atualizar(() => {
      this.salvandoEdicao = true;
    });
    try {
      const criado = arquivo
        ? await this.admin.criarComFoto(body, arquivo)
        : await this.admin.criar(body);
      this.atualizar(() => {
        this.todos = [criado, ...this.todos.filter(a => a.id !== criado.id)];
        this.editando = false;
        this.form = null;
        this.aba = 'anuncios';
        this.soltarFoto();
      });
      await this.avisar(criado.urlFotoPrincipal ? 'Anúncio publicado na vitrine.' : 'Anúncio criado. Sem foto, fica fora da vitrine.');
    } catch (erro) {
      registrarFalhaHttp('admin-criar', erro);
      await this.avisar(this.mensagemErro(erro, 'Não foi possível criar o anúncio.'));
    } finally {
      this.atualizar(() => {
        this.salvandoEdicao = false;
      });
    }
  }

  private async confirmarExclusao(item: AdminAnuncio): Promise<void> {
    try {
      await this.admin.excluir(item.id);
      this.atualizar(() => {
        this.todos = this.todos.filter(a => a.id !== item.id);
      });
      await this.avisar('Anúncio excluído.');
    } catch (erro) {
      registrarFalhaHttp('admin-excluir', erro);
      await this.avisar(this.mensagemErro(erro, 'Não foi possível excluir.'));
    }
  }

  private soltarFoto(): void {
    this.fotoGeracao++;
    if (this.fotoPreview) {
      URL.revokeObjectURL(this.fotoPreview);
    }
    this.fotoArquivo = null;
    this.fotoPreview = null;
    this.preparandoFoto = false;
  }

  private mensagemErro(erro: unknown, padrao: string): string {
    if (erro instanceof HttpErrorResponse) {
      const corpo = erro.error;
      if (typeof corpo === 'string' && corpo.trim()) {
        return corpo;
      }
      if (corpo && typeof corpo === 'object' && typeof (corpo as { message?: string }).message === 'string') {
        return (corpo as { message: string }).message;
      }
    }
    return padrao;
  }

  private async avisar(mensagem: string): Promise<void> {
    const t = await this.toast.create({ message: mensagem, duration: 2800, position: 'bottom' });
    await t.present();
  }
}

function tipoFotoAdmin(arquivo: File): string | null {
  const tipo = (arquivo.type || '').toLowerCase();
  if (tipo === 'image/jpg' || tipo === 'image/jpeg') {
    return 'image/jpeg';
  }
  if (tipo === 'image/png' || tipo === 'image/webp') {
    return tipo;
  }
  const nome = arquivo.name.toLowerCase();
  if (nome.endsWith('.png')) {
    return 'image/png';
  }
  if (nome.endsWith('.webp')) {
    return 'image/webp';
  }
  if (nome.endsWith('.jpg') || nome.endsWith('.jpeg')) {
    return 'image/jpeg';
  }
  return null;
}
