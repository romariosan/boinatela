import { Injectable } from '@angular/core';
import { AlertController } from '@ionic/angular/lazy';
import { AuthService } from './auth.service';

/** O mesmo aviso da aba Conta e da página /excluir-conta. */
export const AVISO_EXCLUSAO_CONTA =
  'A conta, os radares, os alertas e os anúncios desta conta serão apagados. Isso não pode ser desfeito.';

@Injectable({ providedIn: 'root' })
export class ExclusaoContaService {
  private ocupado = false;

  constructor(
    private readonly auth: AuthService,
    private readonly alertCtrl: AlertController
  ) {}

  /**
   * Pede confirmação, apaga a conta na API e encerra a sessão.
   * A revogação do token FCM acontece no sair(); se a conta já não existir, a falha não trava a saída.
   */
  async confirmarEExcluir(): Promise<boolean> {
    if (this.ocupado || !this.auth.logado) {
      return false;
    }
    const alerta = await this.alertCtrl.create({
      header: 'Excluir conta',
      message: AVISO_EXCLUSAO_CONTA,
      buttons: [
        { text: 'Cancelar', role: 'cancel' },
        { text: 'Excluir conta', role: 'destructive' },
      ],
    });
    await alerta.present();
    const { role } = await alerta.onDidDismiss();
    if (role !== 'destructive') {
      return false;
    }
    this.ocupado = true;
    try {
      await this.auth.excluirConta();
      this.auth.sair();
      return true;
    } finally {
      this.ocupado = false;
    }
  }
}
