import { Component } from '@angular/core';
import { Router } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  add,
  addCircleOutline,
  alertCircleOutline,
  arrowBackOutline,
  cameraOutline,
  checkmark,
  chevronDownOutline,
  close,
  cloudOfflineOutline,
  cloudUploadOutline,
  createOutline,
  flagOutline,
  imagesOutline,
  layersOutline,
  locationOutline,
  lockClosedOutline,
  logOutOutline,
  logoWhatsapp,
  moonOutline,
  notifications,
  notificationsOutline,
  pawOutline,
  personOutline,
  pricetagOutline,
  refreshOutline,
  ribbonOutline,
  scaleOutline,
  searchOutline,
  shareSocialOutline,
  shieldCheckmarkOutline,
  storefrontOutline,
  sunnyOutline,
  trashOutline,
} from 'ionicons/icons';
import { Observable } from 'rxjs';
import { aplicativoInstalado } from './landing/abrir-vitrine-no-aplicativo.guard';
import { AnalyticsService } from './services/analytics.service';
import { ConexaoService } from './services/conexao.service';
import { FilaPublicacaoService } from './services/fila-publicacao.service';
import { RadarPainelService } from './services/radar-painel.service';
import { TemaService } from './services/tema.service';

@Component({
  selector: 'app-root',
  templateUrl: 'app.component.html',
  styleUrls: ['app.component.scss'],
  standalone: false,
})
export class AppComponent {
  readonly online$: Observable<boolean>;

  // TemaService entra aqui só para aplicar o modo sol salvo antes da primeira tela.
  constructor(
    conexao: ConexaoService,
    _tema: TemaService,
    fila: FilaPublicacaoService,
    radar: RadarPainelService,
    router: Router,
    analytics: AnalyticsService
  ) {
    this.online$ = conexao.online$;
    fila.iniciar();
    radar.observar();
    analytics.iniciar();
    const caminho = window.location.pathname;
    if (aplicativoInstalado() && (caminho === '/' || caminho === '/index.html')) {
      void router.navigateByUrl('/tabs/tab1', { replaceUrl: true });
    }
    addIcons({
      add,
      storefrontOutline,
      searchOutline,
      personOutline,
      cameraOutline,
      close,
      logoWhatsapp,
      addCircleOutline,
      logOutOutline,
      checkmark,
      chevronDownOutline,
      createOutline,
      pricetagOutline,
      refreshOutline,
      trashOutline,
      shieldCheckmarkOutline,
      arrowBackOutline,
      alertCircleOutline,
      cloudOfflineOutline,
      flagOutline,
      imagesOutline,
      layersOutline,
      locationOutline,
      pawOutline,
      ribbonOutline,
      scaleOutline,
      shareSocialOutline,
      sunnyOutline,
      moonOutline,
      notifications,
      notificationsOutline,
      cloudUploadOutline,
      lockClosedOutline,
    });
  }
}
