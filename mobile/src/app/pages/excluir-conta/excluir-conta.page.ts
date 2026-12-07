import { Component, OnInit } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { ToastController } from '@ionic/angular/lazy';
import { Observable } from 'rxjs';
import { AuthPayload } from '../../models/anuncio';
import { pedidoNaoSaiu, registrarFalhaHttp, sessaoInvalida } from '../../services/conexao.service';
import { AuthService } from '../../services/auth.service';
import { ExclusaoContaService } from '../../services/exclusao-conta.service';
import { SessaoService } from '../../services/sessao.service';

@Component({
  selector: 'app-excluir-conta',
  templateUrl: './excluir-conta.page.html',
  styleUrls: ['./excluir-conta.page.scss'],
  standalone: false,
})
export class ExcluirContaPage implements OnInit {
  readonly usuario$: Observable<AuthPayload | null>;
  excluida = false;
  ocupado = false;

  constructor(
    private readonly auth: AuthService,
    private readonly sessao: SessaoService,
    private readonly exclusao: ExclusaoContaService,
    private readonly router: Router,
    private readonly toastCtrl: ToastController,
    private readonly titulo: Title
  ) {
    this.usuario$ = this.auth.currentUser$;
  }

  ngOnInit(): void {
    this.titulo.setTitle('Excluir conta — CompreGado');
  }

  async entrar(): Promise<void> {
    const entrou = await this.sessao.exigirLogin(
      'Para excluir a conta do CompreGado, entre com o WhatsApp dessa conta.'
    );
    if (!entrou) {
      return;
    }
  }

  async excluir(): Promise<void> {
    if (this.ocupado || this.excluida) {
      return;
    }
    this.ocupado = true;
    try {
      const excluiu = await this.exclusao.confirmarEExcluir();
      if (excluiu) {
        this.excluida = true;
        this.titulo.setTitle('Conta excluída — CompreGado');
      }
    } catch (erro) {
      await this.tratarErro(erro);
    } finally {
      this.ocupado = false;
    }
  }

  inicio(): void {
    void this.router.navigateByUrl('/');
  }

  formatarWhatsapp(numero: string): string {
    const digitos = numero.replace(/\D/g, '');
    if (digitos.length === 11) {
      return `(${digitos.slice(0, 2)}) ${digitos.slice(2, 7)}-${digitos.slice(7)}`;
    }
    if (digitos.length === 10) {
      return `(${digitos.slice(0, 2)}) ${digitos.slice(2, 6)}-${digitos.slice(6)}`;
    }
    return numero;
  }

  private async tratarErro(erro: unknown): Promise<void> {
    registrarFalhaHttp('excluir-conta', erro);
    if (sessaoInvalida(erro)) {
      this.auth.sair();
      await this.avisar('Sua sessão expirou. Entre de novo para excluir a conta.');
      return;
    }
    if (pedidoNaoSaiu(erro)) {
      await this.avisar('Sem internet. A conta continua no ar.');
      return;
    }
    await this.avisar('Não foi possível excluir a conta. Tente de novo.');
  }

  private async avisar(message: string): Promise<void> {
    const toast = await this.toastCtrl.create({
      message,
      color: 'warning',
      position: 'top',
      duration: 4000,
      buttons: [{ text: 'OK', role: 'cancel' }],
    });
    await toast.present();
  }
}
