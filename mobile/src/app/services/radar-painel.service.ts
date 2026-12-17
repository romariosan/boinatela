import { Injectable, NgZone } from '@angular/core';
import { Router } from '@angular/router';
import { App } from '@capacitor/app';
import { Capacitor } from '@capacitor/core';
import { Haptics } from '@capacitor/haptics';
import { Importance, LocalNotifications, Visibility } from '@capacitor/local-notifications';
import { PushNotifications } from '@capacitor/push-notifications';
import { BehaviorSubject } from 'rxjs';
import { environment } from '../../environments/environment';
import { AvisoRadar } from '../models/radar';
import { AnuncioService } from './anuncio.service';
import { AuthService } from './auth.service';
import { RadarVigia } from './radar-vigia.plugin';

const CHAVE_DISPOSITIVO = 'compregado-dispositivo';
const CHAVE_FCM = 'compregado-fcm';
const CANAL_RADAR = 'radar-lotes-alto';

/**
 * O sino lista os avisos. No Android, o FCM entrega o lote com o app fechado.
 * A vigia em primeiro plano continua como complemento enquanto o app não foi morto.
 * Arrastar o app dos recentes pode matá-la em alguns aparelhos; a notificação permanente é o que a segura.
 */
@Injectable({ providedIn: 'root' })
export class RadarPainelService {
  private readonly avisosAssunto = new BehaviorSubject<AvisoRadar[]>([]);
  readonly avisos$ = this.avisosAssunto.asObservable();
  private timer?: number;
  private idsConhecidos: Set<number> | null = null;
  private dispositivoEnviado = false;
  private canalPronto = false;
  private ouvindoToque = false;
  private observando = false;
  private vigiaNativa = false;
  private ouvindoPush = false;
  private pedidoRegistro = false;
  private tokenFcm: string | null = null;
  private tokenEnviado: string | null = null;

  constructor(
    private readonly anuncios: AnuncioService,
    private readonly auth: AuthService,
    private readonly router: Router,
    private readonly zone: NgZone
  ) {
    this.auth.antesDeSair(() => this.revogarTokenDoAparelho());
    if (Capacitor.isNativePlatform() && Capacitor.getPlatform() === 'android') {
      void this.ouvirPush();
    }
  }

  observar(): void {
    if (this.observando) {
      void this.atualizar();
      return;
    }
    this.observando = true;
    void this.atualizar();
    this.timer = window.setInterval(() => void this.atualizar(), 12000);
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') {
        void this.atualizar();
      }
    });
    window.addEventListener('compregado-radar', () => void this.atualizar());
    window.addEventListener('compregado-aviso', evento => {
      const detalhe = (evento as CustomEvent<{ anuncioId?: number; avisoId?: number }>).detail;
      const anuncioId = Number(detalhe?.anuncioId);
      const avisoId = Number(detalhe?.avisoId);
      this.zone.run(() => {
        const aviso = this.avisosAssunto.value.find(item => item.id === avisoId);
        if (aviso) {
          void this.marcarLido(aviso);
        }
        if (anuncioId) {
          void this.router.navigate(['/lote', anuncioId]);
        }
      });
    });
    void App.addListener('appStateChange', estado => {
      if (estado.isActive) {
        this.vigiaNativa = false;
        void this.atualizar();
      }
    }).catch(() => undefined);
    this.auth.isLoggedIn$.subscribe(() => {
      void this.sincronizarVigia();
      void this.atualizar();
    });
  }

  async atualizar(): Promise<void> {
    if (!this.auth.logado) {
      this.idsConhecidos = null;
      this.dispositivoEnviado = false;
      this.publicar([]);
      void this.sincronizarVigia();
      return;
    }
    if (this.router.url.toLowerCase().includes('/ranger')) {
      return;
    }
    void this.registrarDispositivo();
    void this.garantirCanal();
    if (!this.vigiaNativa) {
      void this.sincronizarVigia();
    }
    try {
      this.publicar(await this.anuncios.listarAvisos());
    } catch {
      // Mantém a lista anterior se a rede falhar.
    }
  }

  async marcarLido(aviso: AvisoRadar): Promise<void> {
    if (!this.auth.logado || aviso.lido) {
      return;
    }
    const atuais = this.avisosAssunto.value;
    this.publicar(atuais.map(item => (item.id === aviso.id ? { ...item, lido: true } : item)), false);
    try {
      await this.anuncios.marcarAvisoLido(aviso.id);
    } catch {
      this.publicar(atuais, false);
    }
  }

  private publicar(lista: AvisoRadar[], avisarChegada = true): void {
    if (avisarChegada) {
      this.avisarChegada(lista);
    }
    this.zone.run(() => this.avisosAssunto.next(lista));
  }

  private avisarChegada(lista: AvisoRadar[]): void {
    const naoLidos = lista.filter(item => !item.lido);
    if (this.idsConhecidos) {
      const chegou = naoLidos.filter(item => !this.idsConhecidos?.has(item.id));
      if (chegou.length) {
        void this.notificarLocal(chegou);
      }
    }
    this.idsConhecidos = new Set(lista.map(item => item.id));
  }

  private async garantirCanal(): Promise<boolean> {
    if (!Capacitor.isNativePlatform()) {
      return false;
    }
    const pedido = await LocalNotifications.requestPermissions();
    if (pedido.display !== 'granted') {
      console.warn('CompreGado: permissão de notificação negada');
      return false;
    }
    if (!this.canalPronto) {
      await LocalNotifications.createChannel({
        id: CANAL_RADAR,
        name: 'Radar de lotes',
        description: 'Aviso quando chega um lote no seu radar',
        importance: 4 satisfies Importance,
        visibility: 1 satisfies Visibility,
        vibration: true,
        lights: true,
        lightColor: '#1F4931',
      });
      this.canalPronto = true;
    }
    if (!this.ouvindoToque) {
      this.ouvindoToque = true;
      await LocalNotifications.addListener('localNotificationActionPerformed', evento => {
        const extra = evento.notification.extra as { anuncioId?: number; avisoId?: number } | undefined;
        const anuncioId = Number(extra?.anuncioId);
        const avisoId = Number(extra?.avisoId);
        this.zone.run(() => {
          const aviso = this.avisosAssunto.value.find(item => item.id === avisoId);
          if (aviso) {
            void this.marcarLido(aviso);
          }
          if (anuncioId) {
            void this.router.navigate(['/lote', anuncioId]);
          }
        });
      });
    }
    return true;
  }

  /** Com a conta logada, o Android mantém a vigia. Sem permissão de notificação ela não sobe. */
  private async sincronizarVigia(): Promise<void> {
    if (!Capacitor.isNativePlatform() || Capacitor.getPlatform() !== 'android') {
      return;
    }
    if (!this.auth.logado || !this.auth.token) {
      this.vigiaNativa = false;
      try {
        await RadarVigia.desligar();
      } catch {
        // Fora do Android nativo.
      }
      return;
    }
    if (document.visibilityState !== 'visible') {
      return;
    }
    const permitido = await this.garantirCanal();
    if (!permitido) {
      return;
    }
    const apiBase = environment.apiUrl.replace(/\/$/, '');
    const ponte = (window as Window & { CompregadoVigia?: { sessao: (token: string, apiBase: string) => void } })
      .CompregadoVigia;
    if (!ponte) {
      return;
    }
    ponte.sessao(this.auth.token, apiBase);
    try {
      await RadarVigia.ligar({ apiBase });
      this.vigiaNativa = true;
    } catch (erro) {
      this.vigiaNativa = false;
      console.warn('CompreGado vigia não ligou', erro);
    }
  }

  private async notificarLocal(chegou: AvisoRadar[]): Promise<void> {
    if (this.vigiaNativa && Capacitor.getPlatform() === 'android') {
      return;
    }
    if (!Capacitor.isNativePlatform()) {
      this.notificarNavegador(chegou);
      return;
    }
    const permitido = await this.garantirCanal();
    if (!permitido) {
      return;
    }
    const notifications = chegou.map(aviso => {
      const titulo = (aviso.titulo || 'gado').trim();
      const cidade = (aviso.cidade || 'sua região').trim();
      return {
        id: this.idNotificacao(aviso.id),
        title: `Chegou um lote de ${titulo} em ${cidade}`,
        body: `${titulo} · ${cidade}`,
        channelId: CANAL_RADAR,
        autoCancel: true,
        foreground: true,
        isExactNotification: false,
        extra: { anuncioId: aviso.anuncioId, avisoId: aviso.id },
      };
    });
    await LocalNotifications.schedule({ notifications });
    console.info('CompreGado notificação local', notifications.map(item => item.title).join(' | '));
    try {
      await Haptics.vibrate({ duration: 500 });
    } catch {
      // Emulador sem motor de vibração.
    }
    if (typeof navigator.vibrate === 'function') {
      navigator.vibrate([0, 400, 200, 400]);
    }
  }

  private notificarNavegador(chegou: AvisoRadar[]): void {
    const Notificacao = window.Notification;
    if (!Notificacao || Notificacao.permission === 'denied') {
      return;
    }
    if (Notificacao.permission === 'default') {
      void Notificacao.requestPermission();
      return;
    }
    const primeiro = chegou[0];
    const titulo = (primeiro.titulo || 'gado').trim();
    const cidade = (primeiro.cidade || 'sua região').trim();
    const nota = new Notificacao(`Chegou um lote de ${titulo} em ${cidade}`, { body: `${titulo} · ${cidade}` });
    nota.onclick = () => {
      window.focus();
      this.zone.run(() => {
        void this.marcarLido(primeiro);
        void this.router.navigate(['/lote', primeiro.anuncioId]);
      });
    };
  }

  private idNotificacao(avisoId: number): number {
    const id = Math.abs(avisoId % 2147483646) + 1;
    return id;
  }

  private async registrarDispositivo(): Promise<void> {
    if (!this.auth.logado) {
      return;
    }
    if (Capacitor.isNativePlatform() && Capacitor.getPlatform() === 'android') {
      await this.ligarPushAndroid();
      return;
    }
    if (this.dispositivoEnviado) {
      return;
    }
    this.dispositivoEnviado = true;
    try {
      await this.anuncios.registrarDispositivo(this.tokenDoAparelho(), Capacitor.getPlatform());
    } catch {
      this.dispositivoEnviado = false;
    }
  }

  private async ligarPushAndroid(): Promise<void> {
    await this.ouvirPush();
    if (this.tokenFcm) {
      void this.enviarTokenFcm(this.tokenFcm);
    }
    if (this.pedidoRegistro) {
      return;
    }
    this.pedidoRegistro = true;
    try {
      let permissao = await PushNotifications.checkPermissions();
      if (permissao.receive !== 'granted') {
        permissao = await PushNotifications.requestPermissions();
      }
      if (permissao.receive !== 'granted') {
        this.pedidoRegistro = false;
        console.warn('CompreGado: permissão de notificação negada');
        return;
      }
      await PushNotifications.register();
    } catch (erro) {
      this.pedidoRegistro = false;
      console.warn('CompreGado FCM não registrou', erro);
    }
  }

  private async ouvirPush(): Promise<void> {
    if (this.ouvindoPush) {
      return;
    }
    this.ouvindoPush = true;
    await PushNotifications.addListener('registration', evento => {
      const valor = evento.value?.trim();
      if (!valor || valor.length < 8) {
        return;
      }
      this.tokenFcm = valor;
      this.guardarChave(CHAVE_FCM, valor);
      if (this.auth.logado) {
        void this.enviarTokenFcm(valor);
      }
    });
    await PushNotifications.addListener('registrationError', erro => {
      this.pedidoRegistro = false;
      console.warn('CompreGado FCM não registrou', erro);
    });
    await PushNotifications.addListener('pushNotificationReceived', () => {
      void this.atualizar();
    });
    await PushNotifications.addListener('pushNotificationActionPerformed', evento => {
      const data = evento.notification?.data as Record<string, unknown> | undefined;
      this.abrirDoPush(data);
    });
  }

  private async enviarTokenFcm(token: string): Promise<void> {
    if (!this.auth.logado || !token || token === this.tokenEnviado) {
      return;
    }
    try {
      await this.anuncios.registrarDispositivo(token, 'android');
      this.tokenEnviado = token;
    } catch {
      this.tokenEnviado = null;
    }
  }

  private revogarTokenDoAparelho(): Promise<void> {
    const token = this.tokenFcm || this.lerChave(CHAVE_FCM);
    this.tokenFcm = null;
    this.tokenEnviado = null;
    this.pedidoRegistro = false;
    this.dispositivoEnviado = false;
    this.apagarChave(CHAVE_FCM);
    if (!token) {
      return Promise.resolve();
    }
    return this.anuncios.removerDispositivo(token).catch(() => undefined);
  }

  private abrirDoPush(data: Record<string, unknown> | undefined): void {
    if (!data) {
      return;
    }
    const anuncioId = Number(data['anuncioId']);
    const avisoId = Number(data['avisoId']);
    this.zone.run(() => {
      if (Number.isFinite(avisoId) && avisoId > 0) {
        const aviso = this.avisosAssunto.value.find(item => item.id === avisoId);
        if (aviso) {
          void this.marcarLido(aviso);
        } else if (this.auth.logado) {
          void this.anuncios.marcarAvisoLido(avisoId).then(() => this.atualizar()).catch(() => undefined);
        }
      }
      if (Number.isFinite(anuncioId) && anuncioId > 0) {
        void this.router.navigate(['/lote', anuncioId]);
      }
    });
  }

  private guardarChave(chave: string, valor: string): void {
    try {
      localStorage.setItem(chave, valor);
    } catch {
      // Navegador sem armazenamento.
    }
  }

  private lerChave(chave: string): string | null {
    try {
      return localStorage.getItem(chave);
    } catch {
      return null;
    }
  }

  private apagarChave(chave: string): void {
    try {
      localStorage.removeItem(chave);
    } catch {
      // Navegador sem armazenamento.
    }
  }

  private tokenDoAparelho(): string {
    try {
      const salvo = localStorage.getItem(CHAVE_DISPOSITIVO);
      if (salvo && salvo.length >= 8) {
        return salvo;
      }
      const token = `cg-${crypto.randomUUID()}`;
      localStorage.setItem(CHAVE_DISPOSITIVO, token);
      return token;
    } catch {
      return `cg-sessao-${Date.now()}`;
    }
  }
}
