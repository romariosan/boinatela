import { Component, OnDestroy, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AvisoRadar } from '../../models/radar';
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
  aberto = false;
  private readonly assinaturas = new Subscription();

  constructor(
    private readonly painel: RadarPainelService,
    private readonly auth: AuthService,
    private readonly sessao: SessaoService,
    private readonly lembreteAlerta: LembreteAlertaService,
    private readonly router: Router
  ) {
    this.assinaturas.add(painel.avisos$.subscribe(lista => (this.avisos = lista)));
    this.assinaturas.add(lembreteAlerta.lista$.subscribe(lista => (this.lembretes = lista)));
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
    const avisos = this.avisos.filter(item => !item.lido).length;
    const lembretes = this.lembretes.filter(item => !item.lido).length;
    return avisos + lembretes;
  }

  async abrir(): Promise<void> {
    this.aberto = true;
    await this.painel.atualizar();
  }

  fechar(): void {
    this.aberto = false;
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
    this.aberto = false;
    await this.painel.marcarLido(item);
    void this.router.navigate(['/lote', item.anuncioId]);
  }

  abrirLembrete(item: LembreteAlerta): void {
    this.aberto = false;
    this.lembreteAlerta.pedirAtivacao(item);
    void this.router.navigate(['/tabs/tab2']);
  }

  meusRadares(): void {
    this.aberto = false;
    void this.router.navigate(['/tabs/tab2']);
  }

  async entrar(): Promise<void> {
    this.aberto = false;
    const entrou = await this.sessao.exigirLogin('O sino mostra os lotes que os seus radares acharem.');
    if (entrou) {
      await this.painel.atualizar();
    }
  }

  usarPlaceholder(evento: Event): void {
    const img = evento.target as HTMLImageElement;
    img.src = 'assets/icon/favicon.png';
  }
}
