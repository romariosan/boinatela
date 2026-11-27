import { Injectable } from '@angular/core';
import { BehaviorSubject, Subject } from 'rxjs';
import { CategoriaAnimal, ROTULOS } from '../models/anuncio';

const CHAVE = 'compregado-lembretes-alerta';
const MAXIMO = 8;

export interface PedidoLembrete {
  categoria: CategoriaAnimal | '';
  cidade: string;
  uf: string;
  raca: string;
  termo: string;
}

export interface LembreteAlerta extends PedidoLembrete {
  id: string;
  titulo: string;
  detalhe: string;
  criadoEm: number;
  lido: boolean;
}

interface Gravado {
  pendentes: LembreteAlerta[];
  /** Perfis que o usuário já ativou ou dispensou: a mesma busca não volta a encher o sino. */
  ignorados: string[];
}

@Injectable({ providedIn: 'root' })
export class LembreteAlertaService {
  private readonly lista = new BehaviorSubject<LembreteAlerta[]>(this.ler().pendentes);
  private pendenteAtivacao: LembreteAlerta | null = null;

  readonly lista$ = this.lista.asObservable();
  /** A busca escuta isto para aplicar o perfil e abrir o fluxo de ativar o alerta. */
  readonly ativar$ = new Subject<LembreteAlerta>();

  get naoLidos(): number {
    return this.lista.value.filter(item => !item.lido).length;
  }

  registrar(pedido: PedidoLembrete): void {
    if (!pedido.categoria && !pedido.cidade && !pedido.raca) {
      return;
    }
    const id = this.idDe(pedido);
    const gravado = this.ler();
    if (gravado.ignorados.includes(id) || gravado.pendentes.some(item => item.id === id)) {
      return;
    }
    const lembrete: LembreteAlerta = {
      ...pedido,
      id,
      titulo: this.tituloDe(pedido),
      detalhe: 'Nenhum lote agora. Ative o alerta grátis e avisamos no WhatsApp da sua conta.',
      criadoEm: Date.now(),
      lido: false,
    };
    this.publicar({
      pendentes: [lembrete, ...gravado.pendentes].slice(0, MAXIMO),
      ignorados: gravado.ignorados,
    });
  }

  marcarLidos(): void {
    const gravado = this.ler();
    if (gravado.pendentes.every(item => item.lido)) {
      return;
    }
    this.publicar({
      ...gravado,
      pendentes: gravado.pendentes.map(item => ({ ...item, lido: true })),
    });
  }

  dispensar(id: string): void {
    const gravado = this.ler();
    this.publicar({
      pendentes: gravado.pendentes.filter(item => item.id !== id),
      ignorados: [...gravado.ignorados, id].slice(-40),
    });
  }

  /** O alerta desse perfil foi ativado: sai do sino e não volta. */
  concluir(pedido: PedidoLembrete): void {
    const id = this.idDe(pedido);
    const gravado = this.ler();
    this.publicar({
      pendentes: gravado.pendentes.filter(item => item.id !== id),
      ignorados: gravado.ignorados.includes(id) ? gravado.ignorados : [...gravado.ignorados, id].slice(-40),
    });
  }

  pedirAtivacao(lembrete: LembreteAlerta): void {
    this.pendenteAtivacao = lembrete;
    this.ativar$.next(lembrete);
  }

  consumirPendente(): LembreteAlerta | null {
    const pedido = this.pendenteAtivacao;
    this.pendenteAtivacao = null;
    return pedido;
  }

  private idDe(pedido: PedidoLembrete): string {
    return [pedido.categoria, pedido.cidade.trim(), pedido.uf, pedido.raca, pedido.termo.trim().toLowerCase()].join('|');
  }

  private tituloDe(pedido: PedidoLembrete): string {
    const animal = [pedido.categoria ? ROTULOS[pedido.categoria] : '', pedido.raca ? ROTULOS[pedido.raca as keyof typeof ROTULOS] : '']
      .filter(Boolean)
      .join(' ');
    const onde = pedido.cidade || (pedido.uf ? pedido.uf : 'no Brasil');
    return animal ? `${animal} · ${onde}` : onde;
  }

  private ler(): Gravado {
    try {
      const salvo = JSON.parse(localStorage.getItem(CHAVE) ?? 'null') as Gravado | null;
      if (!salvo?.pendentes) {
        return { pendentes: [], ignorados: [] };
      }
      return { pendentes: salvo.pendentes, ignorados: salvo.ignorados ?? [] };
    } catch {
      return { pendentes: [], ignorados: [] };
    }
  }

  private publicar(gravado: Gravado): void {
    this.lista.next(gravado.pendentes);
    try {
      localStorage.setItem(CHAVE, JSON.stringify(gravado));
    } catch {
      // Sem espaço no aparelho o sino continua valendo nesta sessão.
    }
  }
}
