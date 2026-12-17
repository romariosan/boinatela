import { Component, ElementRef, NgZone, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { NavigationStart, Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CategoriaAnimal, Raca, ROTULOS } from '../../models/anuncio';
import { AvisoRadar, RadarAlerta } from '../../models/radar';
import { AnuncioService } from '../../services/anuncio.service';
import { RadarPainelService } from '../../services/radar-painel.service';
import { AuthService } from '../../services/auth.service';
import { SessaoService } from '../../services/sessao.service';
import { LembreteAlerta, LembreteAlertaService } from '../../services/lembrete-alerta.service';

@Component({
  selector: 'app-sino-alertas',
  templateUrl: './sino-alertas.component.html',
  styleUrls: ['./sino-alertas.component.scss'],
  standalone: false,
})
export class SinoAlertasComponent implements OnInit, OnDestroy {
  avisos: AvisoRadar[] = [];
  lembretes: LembreteAlerta[] = [];
  radares: RadarAlerta[] = [];
  aberto = false;
  @ViewChild('painelAvisos', { read: ElementRef }) painelAvisos?: ElementRef<HTMLIonModalElement>;
  private cargaRadares = 0;
  private fechando = false;
  /** Ignora o clique que atravessa o sheet e acerta o sino no mesmo toque. */
  private ignorarAberturaAte = 0;
  private readonly assinaturas = new Subscription();
  private readonly rotulos = ROTULOS;

  constructor(
    private readonly painel: RadarPainelService,
    private readonly anuncios: AnuncioService,
    private readonly auth: AuthService,
    private readonly sessao: SessaoService,
    private readonly lembreteAlerta: LembreteAlertaService,
    private readonly router: Router,
    private readonly zone: NgZone,
    private readonly host: ElementRef<HTMLElement>
  ) {
    this.assinaturas.add(painel.avisos$.subscribe(lista => (this.avisos = lista)));
    this.assinaturas.add(
      this.router.events.subscribe(evento => {
        if (evento instanceof NavigationStart && (this.aberto || this.painelVisivel())) {
          this.ocultarPainel();
        }
      })
    );
    this.assinaturas.add(lembreteAlerta.lista$.subscribe(lista => (this.lembretes = lista)));
    this.assinaturas.add(
      auth.currentUser$.subscribe(() => {
        this.cargaRadares++;
        this.radares = [];
        if (this.auth.logado) {
          void this.carregarRadares();
        }
      })
    );
  }

  ngOnInit(): void {
    this.painel.observar();
  }

  ngOnDestroy(): void {
    this.assinaturas.unsubscribe();
  }

  get logado(): boolean {
    return this.auth.logado;
  }

  get naoLidos(): number {
    if (!this.logado) {
      return 0;
    }
    const avisos = this.avisos.filter(item => !item.lido).length;
    const lembretes = this.lembretes.filter(item => !item.lido).length;
    return avisos + lembretes;
  }

  async abrir(evento?: Event): Promise<void> {
    evento?.stopPropagation();
    if (Date.now() < this.ignorarAberturaAte) {
      return;
    }
    this.aberto = true;
    await this.painel.atualizar();
    if (this.auth.logado) {
      await this.carregarRadares();
    } else {
      this.radares = [];
    }
  }

  fechar(evento?: Event): void {
    evento?.stopPropagation();
    void this.fecharPainel();
  }

  /**
   * O dismiss do Ionic tira o ion-modal do DOM. Sem devolver o elemento,
   * o Fechar seguinte não acha o sheet — e, se a flag já está false, o [isOpen] nem dispara.
   */
  aoDispensar(): void {
    window.setTimeout(() => {
      this.zone.run(() => {
        this.aberto = false;
        this.ignorarAberturaAte = Date.now() + 400;
        this.restaurarModal();
      });
    });
  }

  aoApresentar(): void {
    if (!this.aberto) {
      this.ocultarPainel();
    }
  }

  foto(item: AvisoRadar): string {
    const foto = (item.foto ?? '').trim();
    if (!foto) {
      return 'assets/icon/favicon.png';
    }
    if (/^https?:\/\//i.test(foto)) {
      return foto;
    }
    return `${environment.apiUrl}${foto.startsWith('/') ? foto : `/${foto}`}`;
  }

  preco(item: AvisoRadar): string {
    if (item.preco == null || Number.isNaN(item.preco)) {
      return '';
    }
    return item.preco.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
  }

  async abrirLote(item: AvisoRadar): Promise<void> {
    await this.fecharPainel();
    await this.painel.marcarLido(item);
    await this.router.navigate(['/lote', item.anuncioId]);
  }

  async abrirLembrete(item: LembreteAlerta): Promise<void> {
    await this.fecharPainel();
    this.lembreteAlerta.pedirAtivacao(item);
    await this.router.navigate(['/tabs/tab2']);
  }

  async meusRadares(): Promise<void> {
    await this.fecharPainel();
    await this.router.navigate(['/tabs/tab2']);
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
    const pausado = radar.ativo ? '' : ' · pausado';
    return `${raca} · ${categoria}${pausado}`;
  }

  private async carregarRadares(): Promise<void> {
    if (!this.auth.logado) {
      this.radares = [];
      return;
    }
    const carga = ++this.cargaRadares;
    try {
      const lista = await this.anuncios.listarRadares();
      if (carga !== this.cargaRadares || !this.auth.logado) {
        return;
      }
      this.radares = lista;
    } catch {
      // A lista anterior fica se a rede falhar e a conta for a mesma.
    }
  }

  async entrar(): Promise<void> {
    await this.fecharPainel();
    const entrou = await this.sessao.exigirLogin('O sino mostra os lotes que os seus radares acharem.');
    if (entrou) {
      await this.painel.atualizar();
    }
  }

  usarPlaceholder(evento: Event): void {
    const img = evento.target as HTMLImageElement;
    img.src = 'assets/icon/favicon.png';
  }

  private async fecharPainel(): Promise<void> {
    if (this.fechando) {
      return;
    }
    this.fechando = true;
    this.ignorarAberturaAte = Date.now() + 400;
    this.aberto = false;
    const el = this.painelAvisos?.nativeElement;
    try {
      if (el) {
        await Promise.race([
          el.dismiss().catch(() => false),
          new Promise<boolean>(resolve => window.setTimeout(() => resolve(false), 450)),
        ]);
      }
    } finally {
      this.ignorarAberturaAte = Date.now() + 400;
      this.restaurarModal();
      this.fechando = false;
    }
  }

  /** Esconde na hora, sem esperar a animação — a volta da rota não pode reexibir o sheet. */
  private ocultarPainel(): void {
    this.ignorarAberturaAte = Date.now() + 400;
    this.aberto = false;
    this.restaurarModal();
    void this.painelAvisos?.nativeElement.dismiss().catch(() => undefined);
  }

  private restaurarModal(): void {
    const el = this.painelAvisos?.nativeElement;
    if (el && !el.isConnected) {
      this.host.nativeElement.appendChild(el);
    }
    if (el && !this.aberto) {
      el.classList.add('overlay-hidden');
      el.classList.remove('show-modal');
      el.style.removeProperty('pointer-events');
    }
    if (!this.aberto) {
      document.body.classList.remove('backdrop-no-scroll');
    }
  }

  private painelVisivel(): boolean {
    const el = this.painelAvisos?.nativeElement;
    return !!el && el.isConnected && el.classList.contains('show-modal') && !el.classList.contains('overlay-hidden');
  }
}
