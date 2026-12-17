import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { NavigationEnd, Router } from '@angular/router';
import { catchError, filter, firstValueFrom, of } from 'rxjs';
import { environment } from '../../environments/environment';
import { AuthService } from './auth.service';

const VISITANTE = 'compregado-visitor-id';
const ORIGEM = 'compregado-origem';

export type PeriodoAnalytics = 'DAILY' | 'WEEKLY' | 'MONTHLY';

export interface PontoAcesso {
  label: string;
  pageviews: number;
  uniqueVisitors: number;
}

export interface ContagemAcesso {
  label: string;
  count: number;
}

export interface AnalyticsDashboard {
  totalPageviews: number;
  uniqueVisitors: number;
  timeSeries: PontoAcesso[];
  topPages: ContagemAcesso[];
  topSources: ContagemAcesso[];
  deviceBreakdown: { mobile: number; desktop: number };
}

@Injectable({ providedIn: 'root' })
export class AnalyticsService {
  private ligado = false;
  private ultimo = '';
  private ultimoEm = 0;

  constructor(
    private readonly http: HttpClient,
    private readonly router: Router,
    private readonly auth: AuthService
  ) {}

  /** Passa a registrar cada NavigationEnd. Rotas com /ranger ficam de fora. */
  iniciar(): void {
    if (this.ligado) {
      return;
    }
    this.ligado = true;
    this.router.events
      .pipe(filter((evento): evento is NavigationEnd => evento instanceof NavigationEnd))
      .subscribe(evento => this.registrar(evento.urlAfterRedirects));
  }

  painel(periodo: PeriodoAnalytics): Promise<AnalyticsDashboard> {
    return firstValueFrom(
      this.http.get<AnalyticsDashboard>(`${environment.apiUrl}/api/admin/analytics/dashboard`, {
        headers: new HttpHeaders({ Authorization: `Bearer ${this.auth.token ?? ''}` }),
        params: { period: periodo },
      })
    );
  }

  private registrar(url: string): void {
    try {
      const semHash = url.split('#')[0] ?? '';
      const corte = semHash.indexOf('?');
      const path = corte >= 0 ? semHash.slice(0, corte) : semHash;
      if (!path.startsWith('/') || path.toLowerCase().includes('/ranger') || path.length > 500) {
        return;
      }
      const params = new URLSearchParams(corte >= 0 ? semHash.slice(corte + 1) : '');
      const source = this.origem(params);
      const agora = Date.now();
      const chave = `${path}|${source}`;
      if (chave === this.ultimo && agora - this.ultimoEm < 1500) {
        return;
      }
      this.ultimo = chave;
      this.ultimoEm = agora;
      const referrer = (typeof document !== 'undefined' ? document.referrer : '').slice(0, 500);
      this.http
        .post(
          `${environment.apiUrl}/api/analytics/track`,
          {
            visitorId: this.visitante(),
            path,
            source: source || null,
            referrer: referrer || null,
            deviceType: this.dispositivo(),
          },
          { responseType: 'text' }
        )
        .pipe(catchError(() => of(null)))
        .subscribe();
    } catch {
      // A navegação segue mesmo se o rastreio falhar antes do POST.
    }
  }

  private origem(params: URLSearchParams): string {
    const daUrl = (params.get('origem') || params.get('utm_source') || '').trim().slice(0, 80);
    try {
      if (daUrl) {
        sessionStorage.setItem(ORIGEM, daUrl);
        return daUrl;
      }
      return (sessionStorage.getItem(ORIGEM) || '').slice(0, 80);
    } catch {
      return daUrl;
    }
  }

  private visitante(): string {
    try {
      const atual = localStorage.getItem(VISITANTE);
      if (atual && /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(atual)) {
        return atual;
      }
      const id = crypto.randomUUID();
      localStorage.setItem(VISITANTE, id);
      return id;
    } catch {
      return crypto.randomUUID();
    }
  }

  private dispositivo(): 'MOBILE' | 'DESKTOP' {
    const ua = typeof navigator !== 'undefined' ? navigator.userAgent : '';
    return /Android|webOS|iPhone|iPad|iPod|BlackBerry|IEMobile|Opera Mini|Mobile/i.test(ua)
      ? 'MOBILE'
      : 'DESKTOP';
  }
}
