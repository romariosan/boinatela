import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

@Component({
  selector: 'app-admin-login',
  templateUrl: 'admin-login.page.html',
  styleUrls: ['admin-login.page.scss'],
  standalone: false,
})
export class AdminLoginPage implements OnInit {
  whatsapp = '';
  senha = '';
  erro = '';
  enviando = false;

  constructor(
    private readonly auth: AuthService,
    private readonly router: Router
  ) {}

  ngOnInit(): void {
    if (this.auth.snapshot?.token && this.auth.snapshot.admin === true) {
      void this.router.navigateByUrl('/ranger/painel', { replaceUrl: true });
    }
  }

  get contaComum(): boolean {
    return !!this.auth.snapshot?.token && this.auth.snapshot.admin !== true;
  }

  usarOutraConta(): void {
    this.auth.sair();
    this.erro = '';
  }

  async entrar(): Promise<void> {
    const whatsapp = this.whatsapp.replace(/\D/g, '');
    const senha = this.senha;
    if (whatsapp.length < 10 || !senha) {
      this.erro = 'Informe o WhatsApp com DDD e a senha.';
      return;
    }
    this.enviando = true;
    this.erro = '';
    try {
      const sessao = await this.auth.login(whatsapp, senha);
      if (!sessao.admin) {
        this.auth.sair();
        this.erro = 'Esta conta não tem acesso de administrador.';
        return;
      }
      await this.router.navigateByUrl('/ranger/painel', { replaceUrl: true });
    } catch (erro) {
      this.erro = this.mensagem(erro);
    } finally {
      this.enviando = false;
    }
  }

  private mensagem(erro: unknown): string {
    if (erro instanceof HttpErrorResponse) {
      if (erro.status === 401 || erro.status === 400) {
        return 'WhatsApp ou senha incorretos.';
      }
      if (erro.status === 0) {
        return 'Não foi possível falar com o servidor.';
      }
    }
    return 'Não foi possível entrar.';
  }
}
