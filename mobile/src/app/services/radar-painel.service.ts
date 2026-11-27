import { Injectable, NgZone } from '@angular/core';
import { BehaviorSubject } from 'rxjs';
import { RadarNovidade } from '../models/radar';
import { AnuncioService } from './anuncio.service';
import { AuthService } from './auth.service';

/** Novidades do radar compartilhadas pelos sinos da vitrine e da busca. */
@Injectable({ providedIn: 'root' })
export class RadarPainelService {
  private readonly novidadesAssunto = new BehaviorSubject<RadarNovidade[]>([]);
  readonly novidades$ = this.novidadesAssunto.asObservable();
  private timer?: number;

  constructor(
    private readonly anuncios: AnuncioService,
    private readonly auth: AuthService,
    private readonly zone: NgZone
  ) {}

  observar(): void {
    if (this.timer != null) {
      void this.atualizar();
      return;
    }
    void this.atualizar();
    this.timer = window.setInterval(() => void this.atualizar(), 45000);
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') {
        void this.atualizar();
      }
    });
  }

  async atualizar(): Promise<void> {
    if (!this.auth.logado) {
      this.publicar([]);
      return;
    }
    try {
      this.publicar(await this.anuncios.listarNovidadesRadar());
    } catch {
      // Mantém a lista anterior se a rede falhar.
    }
  }

  private publicar(lista: RadarNovidade[]): void {
    this.zone.run(() => this.novidadesAssunto.next(lista));
  }

  async marcarVistas(): Promise<void> {
    if (!this.auth.logado) {
      return;
    }
    const atuais = this.novidadesAssunto.value;
    if (!atuais.some(item => !item.visto)) {
      return;
    }
    this.publicar(atuais.map(item => ({ ...item, visto: true })));
    try {
      await this.anuncios.marcarNovidadesVistas();
    } catch {
      this.publicar(atuais);
    }
  }
}
