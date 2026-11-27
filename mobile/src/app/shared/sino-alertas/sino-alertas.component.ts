import { Component, OnDestroy, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { environment } from '../../../environments/environment';
import { RadarNovidade } from '../../models/radar';
import { RadarPainelService } from '../../services/radar-painel.service';
import { AuthService } from '../../services/auth.service';
import { SessaoService } from '../../services/sessao.service';

@Component({
  selector: 'app-sino-alertas',
  templateUrl: './sino-alertas.component.html',
  styleUrls: ['./sino-alertas.component.scss'],
  standalone: false,
})
export class SinoAlertasComponent implements OnInit, OnDestroy {
  novidades: RadarNovidade[] = [];
  aberto = false;
  private readonly assinatura: Subscription;

  constructor(
    private readonly painel: RadarPainelService,
    private readonly auth: AuthService,
    private readonly sessao: SessaoService,
    private readonly router: Router
  ) {
    this.assinatura = painel.novidades$.subscribe(lista => (this.novidades = lista));
  }

  ngOnInit(): void {
    this.painel.observar();
  }

  ngOnDestroy(): void {
    this.assinatura.unsubscribe();
  }

  get logado(): boolean {
    return this.auth.logado;
  }

  get naoLidos(): number {
    return this.novidades.filter(item => !item.visto).length;
  }

  async abrir(): Promise<void> {
    this.aberto = true;
    await this.painel.atualizar();
    await this.painel.marcarVistas();
  }

  fechar(): void {
    this.aberto = false;
  }

  foto(item: RadarNovidade): string {
    const foto = (item.foto ?? '').trim();
    if (!foto) {
      return 'assets/icon/favicon.png';
    }
    if (/^https?:\/\//i.test(foto)) {
      return foto;
    }
    return `${environment.apiUrl}${foto.startsWith('/') ? foto : `/${foto}`}`;
  }

  preco(item: RadarNovidade): string {
    if (item.preco == null || Number.isNaN(item.preco)) {
      return '';
    }
    return item.preco.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
  }

  abrirLote(item: RadarNovidade): void {
    this.aberto = false;
    void this.router.navigate(['/lote', item.anuncioId]);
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
