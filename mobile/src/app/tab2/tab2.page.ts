import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectorRef, Component, NgZone, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { Router } from '@angular/router';
import { AlertController, LoadingController, ToastController } from '@ionic/angular/lazy';
import { Subscription } from 'rxjs';
import { Anuncio, CATEGORIAS_ANIMAL, CategoriaAnimal, CategoriaEstoque, RACAS, Raca, ROTULOS } from '../models/anuncio';
import { RadarAlerta } from '../models/radar';
import { UFS, formatarCidade, separarCidade } from '../models/localidade';
import { AnuncioService, erroIndicaAlertaSalvo } from '../services/anuncio.service';
import { LocalidadesService } from '../services/localidades.service';
import { AtalhoBuscaService } from '../services/atalho-busca.service';
import { AuthService } from '../services/auth.service';
import { sessaoInvalida } from '../services/conexao.service';
import { LembreteAlerta, LembreteAlertaService } from '../services/lembrete-alerta.service';
import { SessaoService } from '../services/sessao.service';
import { SeletorCidadeService } from '../shared/seletor-cidade/seletor-cidade.service';

@Component({
  selector: 'app-tab2',
  templateUrl: 'tab2.page.html',
  styleUrls: ['tab2.page.scss'],
  standalone: false,
})
export class Tab2Page implements OnInit, OnDestroy {
  @ViewChild('campoBusca') campoBusca?: { value?: string | null };
  termo = '';
  categoria: CategoriaAnimal | '' = '';
  uf = '';
  cidade = '';
  categorias: CategoriaEstoque[] = [];
  cidades: string[] = [];
  anuncios: Anuncio[] = [];
  carregando = false;
  buscou = false;
  enviandoAlerta = false;
  radares: RadarAlerta[] = [];
  readonly rotulos = ROTULOS;
  readonly ufs = UFS;

  private ultimaBusca = 0;
  private assinatura?: Subscription;

  constructor(
    private readonly anunciosApi: AnuncioService,
    private readonly atalhoBusca: AtalhoBuscaService,
    private readonly auth: AuthService,
    private readonly lembretes: LembreteAlertaService,
    private readonly sessao: SessaoService,
    private readonly localidades: LocalidadesService,
    private readonly seletorCidade: SeletorCidadeService,
    private readonly router: Router,
    private readonly toastCtrl: ToastController,
    private readonly alertCtrl: AlertController,
    private readonly loadingCtrl: LoadingController,
    private readonly zone: NgZone,
    private readonly cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.assinatura = this.lembretes.ativar$.subscribe(lembrete => {
      if (this.lembretes.consumirPendente()) {
        this.aplicarLembrete(lembrete);
      }
    });
  }

  ngOnDestroy(): void {
    this.assinatura?.unsubscribe();
  }

  ionViewWillEnter(): void {
    const categoria = this.atalhoBusca.consumirCategoria();
    if (categoria) {
      // Atalho da vitrine: só a categoria. UF/cidade da busca anterior não entram no pedido.
      this.termo = '';
      this.categoria = categoria;
      this.uf = '';
      this.cidade = '';
    }
    void this.carregarRadares();
    const lembrete = this.lembretes.consumirPendente();
    if (lembrete) {
      this.aplicarLembrete(lembrete);
      return;
    }
    void this.carregarFiltros();
    void this.buscar();
  }

  /** A próxima abertura começa sem texto, UF, cidade nem animal. O atalho da vitrine entra depois, só com a categoria. */
  ionViewWillLeave(): void {
    this.termo = '';
    this.categoria = '';
    this.uf = '';
    this.cidade = '';
    this.anuncios = [];
    this.buscou = false;
    if (this.campoBusca) {
      this.campoBusca.value = '';
    }
  }

  get temFiltros(): boolean {
    return !!this.termo.trim() || !!this.categoria || !!this.cidade || !!this.uf;
  }

  /** O termo fica cru: aparar aqui apagaria o espaço que o usuário acabou de digitar no searchbar. */
  aoDigitar(event: Event): void {
    this.termo = (event as CustomEvent).detail.value ?? '';
    void this.buscar();
  }

  limparFiltros(): void {
    this.termo = '';
    this.categoria = '';
    this.uf = '';
    this.cidade = '';
    void this.buscar();
  }

  porId(_indice: number, anuncio: Anuncio): number {
    return anuncio.id;
  }

  aoMudarCategoria(event: Event): void {
    this.categoria = (event as CustomEvent).detail.value ?? '';
    void this.buscar();
  }

  aoMudarUf(event: Event): void {
    const uf = (event as CustomEvent).detail.value ?? '';
    if (uf === this.uf) {
      return;
    }
    this.uf = uf;
    this.cidade = '';
    void this.buscar();
  }

  /** Cidade, UF inteira ou qualquer estado — o mesmo recorte que o alerta grava. */
  get ondeDoRadar(): string {
    const lugar = this.cidadeDoRadar();
    if (this.ehMunicipio(lugar)) {
      return `Só em ${this.nomeCidade(lugar)}.`;
    }
    if (lugar) {
      return `Sem município: vale para todas as cidades de ${this.nomeUf(lugar)}.`;
    }
    return 'Sem estado e sem município: vale para qualquer cidade de qualquer estado.';
  }

  get mensagemSemGado(): string {
    if (this.cidade) {
      return `Nenhum gado em ${this.nomeCidade(this.cidade)} por enquanto.`;
    }
    if (this.uf) {
      return `Nenhum gado em ${this.uf} por enquanto.`;
    }
    return 'Nenhum anúncio encontrado. Tente outra palavra ou troque os filtros.';
  }

  async escolherCidade(): Promise<void> {
    const uf = this.uf;
    if (!uf) {
      await this.avisar('Escolha o estado para ver as outras cidades.', 'warning');
      return;
    }
    const cidade = await this.seletorCidade.escolher({
      titulo: `Cidades (${uf})`,
      carregar: () => this.cidadesDoFiltro(uf),
      selecionada: this.cidade,
      opcaoTodas: 'Qualquer cidade',
      exibir: item => this.nomeCidade(item),
    });
    if (cidade === null) {
      return;
    }
    this.atualizar(() => (this.cidade = cidade));
    void this.buscar();
  }

  /** Com estado escolhido, a lista é a do IBGE. Sem estado, só cidades que já têm anúncio. */
  private async cidadesDoFiltro(uf: string): Promise<string[]> {
    if (!uf) {
      return this.cidades;
    }
    const nomes = await this.localidades.municipios(uf);
    return nomes.map(nome => formatarCidade(nome, uf));
  }

  /** Com UF escolhida, mostra só o nome; em "Todas UF" mantém o sufixo para diferenciar homônimas. */
  nomeCidade(cidade: string): string {
    return this.uf ? separarCidade(cidade).nome : cidade;
  }

  verDetalhes(id: number): void {
    void this.router.navigate(['/tabs/tab2/anuncio', id]);
  }

  async abrirRadar(): Promise<void> {
    if (this.enviandoAlerta) {
      return;
    }
    this.enviandoAlerta = true;
    let loading: HTMLIonLoadingElement | null = null;
    try {
      const raca = this.racaDoTermo();
      // Sem cidade: UF escolhida vale o estado; sem UF, qualquer estado.
      // Ainda precisa de animal, raça ou lugar — senão o aviso não tem critério.
      if (!this.categoria && !this.cidadeDoRadar() && !raca) {
        await this.avisar('Escolha um animal, uma cidade ou busque uma raça para o radar saber o que avisar.', 'warning');
        return;
      }
      if (!this.auth.logado) {
        const querEntrar = await this.explicarLoginDoAlerta();
        if (!querEntrar) {
          return;
        }
      }
      const logado = await this.sessao.exigirLogin(
        'O alerta é grátis e chega no WhatsApp desta conta. Entre ou cadastre-se para ativar.'
      );
      if (!logado) {
        return;
      }
      const numero = this.numeroDaConta();
      const whatsapp = this.whatsappDaConta();
      if (!numero || whatsapp.length < 10) {
        await this.avisar('Sua conta não tem um WhatsApp para receber o alerta.', 'warning');
        return;
      }
      loading = await this.loadingCtrl.create({
        message: 'Ativando radar...',
        spinner: 'crescent',
        backdropDismiss: false,
      });
      await loading.present();
      let salvo = false;
      try {
        await this.anunciosApi.criarAlerta({
          whatsapp,
          raca,
          categoriaPilar: this.categoria,
          cidade: this.cidadeDoRadar(),
        });
        salvo = true;
        this.marcarRadarLocal();
        await this.carregarRadares();
        await this.avisar(this.textoRadarAtivado(numero), 'success');
      } catch (erro) {
        // O Angular transforma 200 com JSON inesperado em HttpErrorResponse
        // mantendo o status. A linha já existe: isso é sucesso, não falha.
        if (salvo || erroIndicaAlertaSalvo(erro)) {
          this.marcarRadarLocal();
          await this.carregarRadares();
          if (!salvo) {
            await this.avisar(this.textoRadarAtivado(numero), 'success');
          }
        } else if (sessaoInvalida(erro)) {
          this.auth.sair();
          await this.avisar('Sua sessão expirou. Entre de novo para receber o alerta.', 'warning');
        } else {
          const status = erro instanceof HttpErrorResponse ? erro.status : 0;
          await this.avisar(
            status === 429
              ? 'Você já tem 5 radares. Exclua um para cadastrar outro. O limite máximo é 5.'
              : 'Não foi possível ativar o radar agora.',
            'danger'
          );
        }
      }
    } catch {
      await this.avisar('Não foi possível ativar o radar agora.', 'danger');
    } finally {
      this.enviandoAlerta = false;
      await loading?.dismiss();
      this.cdr.detectChanges();
    }
  }

  get logado(): boolean {
    return this.auth.logado;
  }

  async carregarRadares(): Promise<void> {
    if (!this.auth.logado) {
      this.radares = [];
      this.cdr.detectChanges();
      return;
    }
    try {
      this.radares = await this.anunciosApi.listarRadares();
    } catch {
      // A lista anterior fica na tela se a rede falhar.
    }
    this.cdr.detectChanges();
  }

  rotuloRadar(radar: RadarAlerta): string {
    const cidade = radar.cidade.trim();
    if (!cidade) {
      return 'Qualquer cidade';
    }
    if (/^[A-Za-z]{2}$/.test(cidade)) {
      return `Todo o estado ${cidade.toUpperCase()}`;
    }
    return cidade;
  }

  detalheRadar(radar: RadarAlerta): string {
    const raca = radar.raca ? this.rotulos[radar.raca as Raca] ?? radar.raca : 'Qualquer raça';
    const categoria = radar.categoriaPilar
      ? this.rotulos[radar.categoriaPilar as CategoriaAnimal] ?? radar.categoriaPilar
      : 'Qualquer animal';
    return `${raca} · ${categoria}`;
  }

  async excluirRadar(radar: RadarAlerta): Promise<void> {
    const alerta = await this.alertCtrl.create({
      header: 'Excluir radar',
      message: `Parar os avisos de ${this.rotuloRadar(radar)}? O WhatsApp e o sino deixam de usar esse radar.`,
      buttons: [
        { text: 'Cancelar', role: 'cancel' },
        { text: 'Excluir', role: 'destructive' },
      ],
    });
    await alerta.present();
    const escolha = await alerta.onDidDismiss();
    if (escolha.role !== 'destructive') {
      return;
    }
    try {
      await this.anunciosApi.excluirRadar(radar.id);
      this.radares = this.radares.filter(item => item.id !== radar.id);
    } catch (erro) {
      if (sessaoInvalida(erro)) {
        this.auth.sair();
        await this.avisar('Sua sessão expirou. Entre de novo para excluir o radar.', 'warning');
      } else {
        await this.avisar('Não foi possível excluir esse radar agora.', 'danger');
      }
    }
    this.cdr.detectChanges();
  }

  /** Avisa por que a conta é necessária e só segue se a pessoa quiser entrar ou se cadastrar. */
  private async explicarLoginDoAlerta(): Promise<boolean> {
    const alerta = await this.alertCtrl.create({
      header: 'Para receber o alerta',
      message:
        'O aviso chega no sino do aplicativo. Entre ou cadastre-se para ativar. É grátis e leva menos de um minuto.',
      cssClass: 'alerta-radar',
      buttons: [
        { text: 'Agora não', role: 'cancel' },
        { text: 'Entrar ou cadastrar', role: 'confirm', cssClass: 'botao-seguir' },
      ],
    });
    await alerta.present();
    const { role } = await alerta.onDidDismiss();
    return role === 'confirm';
  }

  /** Dígitos que a API aceita: DDD + número, sem o 55. */
  private whatsappDaConta(): string {
    const digitos = (this.auth.snapshot?.whatsapp ?? '').replace(/\D/g, '');
    if (digitos.startsWith('55') && (digitos.length === 12 || digitos.length === 13)) {
      return digitos.slice(2);
    }
    return digitos;
  }

  /** Máscara do WhatsApp da sessão, para o aviso dizer para onde o alerta vai. */
  private numeroDaConta(): string {
    const local = this.whatsappDaConta();
    if (local.length === 11) {
      return `(${local.slice(0, 2)}) ${local.slice(2, 7)}-${local.slice(7)}`;
    }
    if (local.length === 10) {
      return `(${local.slice(0, 2)}) ${local.slice(2, 6)}-${local.slice(6)}`;
    }
    return local;
  }

  private async carregarFiltros(): Promise<void> {
    try {
      const [categorias, cidades] = await Promise.all([
        this.anunciosApi.categorias(),
        this.anunciosApi.cidades(),
      ]);
      this.atualizar(() => {
        const contagem = new Map(categorias.map(item => [item.categoria, item.count]));
        this.categorias = CATEGORIAS_ANIMAL.map(categoria => ({
          categoria,
          count: contagem.get(categoria) ?? 0,
        }));
        this.cidades = cidades;
      });
    } catch {
      // Sem filtros a busca por texto continua funcionando; o erro aparece em buscar().
    }
  }

  private async buscar(): Promise<void> {
    // Respostas fora de ordem (digitação rápida) não podem sobrescrever a busca mais recente.
    const busca = ++this.ultimaBusca;
    this.atualizar(() => (this.carregando = true));
    try {
      const anuncios = await this.anunciosApi.listar({
        q: this.termo.trim(),
        cidade: this.cidade,
        uf: this.uf,
        categoria: this.categoria,
      });
      if (busca !== this.ultimaBusca) {
        return;
      }
      this.atualizar(() => {
        this.anuncios = anuncios;
        this.carregando = false;
        this.buscou = true;
      });
      if (!anuncios.length && this.auth.logado) {
        this.lembretes.registrar(this.pedidoDoRadar());
      }
    } catch {
      if (busca !== this.ultimaBusca) {
        return;
      }
      this.atualizar(() => (this.carregando = false));
      const toast = await this.toastCtrl.create({
        message: 'Busca indisponível. Confira sua conexão.',
        duration: 2500,
        color: 'warning',
      });
      await toast.present();
    }
  }

  private aplicarLembrete(lembrete: LembreteAlerta): void {
    this.termo = lembrete.termo;
    this.categoria = lembrete.categoria;
    this.cidade = lembrete.cidade;
    this.uf = lembrete.uf;
    void this.carregarFiltros();
    void this.buscar();
    void this.abrirRadar();
  }

  /** Falha do sino no aparelho não desfaz o alerta que a API já gravou. */
  private marcarRadarLocal(): void {
    try {
      this.lembretes.concluir(this.pedidoDoRadar());
    } catch {
      // O aviso de sucesso continua valendo.
    }
  }

  /**
   * "Formosa - GO" = só o município. "GO" = todas as cidades da UF.
   * "" = qualquer cidade de qualquer estado. "Goiás - GO" não vira o estado.
   */
  private cidadeDoRadar(): string {
    const cidade = this.cidade.trim();
    if (cidade && !SEM_MUNICIPIO.has(semAcento(cidade))) {
      return cidade;
    }
    const uf = this.uf.trim().toUpperCase();
    if (UFS.some(item => item.sigla === uf)) {
      return uf;
    }
    return '';
  }

  private textoRadarAtivado(numero: string): string {
    const lugar = this.cidadeDoRadar();
    const onde = this.ehMunicipio(lugar)
      ? this.nomeCidade(lugar)
      : lugar
        ? `qualquer cidade de ${this.nomeUf(lugar)}`
        : 'qualquer cidade de qualquer estado';
    return `Radar ativado. Avisamos no ${numero} quando chegar um lote assim em ${onde}.`;
  }

  private nomeUf(sigla: string): string {
    return UFS.find(item => item.sigla === sigla)?.nome ?? sigla;
  }

  private ehMunicipio(lugar: string): boolean {
    return / - [A-Z]{2}$/.test(lugar);
  }

  private pedidoDoRadar() {
    return {
      categoria: this.categoria,
      cidade: this.cidade,
      uf: this.uf,
      raca: this.racaDoTermo(),
      termo: this.termo.trim(),
    };
  }

  private racaDoTermo(): string {
    const termo = this.termo.trim().toLowerCase();
    if (!termo) {
      return '';
    }
    const achou = RACAS.find(raca => ROTULOS[raca].toLowerCase() === termo || raca.toLowerCase() === termo);
    return achou ?? '';
  }

  private async avisar(message: string, color: string): Promise<void> {
    const toast = await this.toastCtrl.create({ message, color, duration: 3500, position: 'top' });
    await toast.present();
  }

  private atualizar(mudanca: () => void): void {
    this.zone.run(() => {
      mudanca();
      this.cdr.detectChanges();
    });
  }
}

/** Texto do seletor quando não há município. A sigla da UF não entra: ela restringe o estado. */
const SEM_MUNICIPIO = new Set([
  'todo o estado',
  'todas as cidades',
  'qualquer cidade',
  'entorno',
  'entorno do df',
  'entorno df',
]);

function semAcento(valor: string): string {
  return valor.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
}
