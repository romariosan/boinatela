import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';
import { AuthService } from './auth.service';

export interface AdminAnuncio {
  id: number;
  titulo: string;
  descricao?: string;
  preco?: number;
  precoFormatado: string;
  cidade?: string;
  quantidade?: number;
  categoriaAnimal?: string;
  aptidao?: string;
  raca?: string;
  tipoVenda?: string;
  status?: string;
  urlFotoPrincipal?: string;
  fotos?: string[];
  telefoneVendedor?: string;
  vendedorNome?: string;
  statusPublicacao: string;
  statusContato: string;
  statusProcessamento?: string;
  /** false quando sem foto (ou cidade vazia / SEM_CIDADE legado). Local a combinar vale. */
  aptoVitrine?: boolean;
  mensagemWhatsapp: string;
}

export interface AdminAnuncioEditar {
  titulo?: string;
  descricao?: string;
  preco?: number;
  cidade?: string;
  quantidade?: number | null;
  categoriaAnimal?: string | null;
  aptidao?: string | null;
  raca?: string | null;
  tipoVenda?: string | null;
}

export interface AdminAnuncioCriar {
  titulo: string;
  descricao: string;
  preco: number;
  cidade: string;
  quantidade: number | null;
  categoriaAnimal: string;
  aptidao: string;
  raca: string;
  tipoVenda: string;
  whatsapp: string | null;
  urlFoto: string | null;
}

@Injectable({ providedIn: 'root' })
export class AdminAnuncioService {
  constructor(
    private readonly http: HttpClient,
    private readonly auth: AuthService
  ) {}

  listarTodos(): Promise<AdminAnuncio[]> {
    return firstValueFrom(
      this.http.get<AdminAnuncio[]>(`${environment.apiUrl}/api/admin/anuncios`, {
        headers: this.headers(),
      })
    );
  }

  criar(body: AdminAnuncioCriar): Promise<AdminAnuncio> {
    return firstValueFrom(
      this.http.post<AdminAnuncio>(`${environment.apiUrl}/api/admin/anuncios`, body, {
        headers: this.headers(),
      })
    );
  }

  /** Mesmo multipart da publicação do app: parte `dados` e parte `imagens`. */
  criarComFoto(body: AdminAnuncioCriar, imagem: File): Promise<AdminAnuncio> {
    const form = new FormData();
    form.append('imagens', imagem, imagem.name);
    form.append('dados', new Blob([JSON.stringify(body)], { type: 'application/json' }));
    return firstValueFrom(
      this.http.post<AdminAnuncio>(`${environment.apiUrl}/api/admin/anuncios`, form, {
        headers: this.headers(),
      })
    );
  }

  excluir(id: number): Promise<void> {
    return firstValueFrom(
      this.http.delete(`${environment.apiUrl}/api/admin/anuncios/${id}`, {
        headers: this.headers(),
      })
    ).then(() => undefined);
  }

  editar(id: number, body: AdminAnuncioEditar): Promise<AdminAnuncio> {
    return firstValueFrom(
      this.http.patch<AdminAnuncio>(
        `${environment.apiUrl}/api/admin/anuncios/${id}`,
        body,
        { headers: this.headers() }
      )
    );
  }

  private headers(): HttpHeaders {
    return new HttpHeaders({ Authorization: `Bearer ${this.auth.token ?? ''}` });
  }
}
