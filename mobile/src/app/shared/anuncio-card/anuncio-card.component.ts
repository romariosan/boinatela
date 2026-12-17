import { Component, EventEmitter, Input, Output } from '@angular/core';
import {
  Anuncio,
  FOTO_PLACEHOLDER_GADO,
  ROTULOS,
  formatarPreco,
  precoComplementar,
  resumoLote,
  rotuloPublicacao,
  urlCapa,
} from '../../models/anuncio';

@Component({
  selector: 'app-anuncio-card',
  templateUrl: './anuncio-card.component.html',
  styleUrls: ['./anuncio-card.component.scss'],
  standalone: false,
})
export class AnuncioCardComponent {
  @Input({ required: true }) anuncio!: Anuncio;
  @Output() abrir = new EventEmitter<number>();

  readonly fotoPlaceholder = FOTO_PLACEHOLDER_GADO;
  readonly rotulos = ROTULOS;

  usarPlaceholder(event: Event): void {
    const img = event.target as HTMLImageElement;
    const original = this.fotoOriginal;
    if (original && img.src.includes('/uploads/capa/') && !img.src.endsWith(FOTO_PLACEHOLDER_GADO)) {
      img.src = original;
      return;
    }
    if (!img.src.endsWith(FOTO_PLACEHOLDER_GADO)) {
      img.src = FOTO_PLACEHOLDER_GADO;
    }
  }

  get fotoCapa(): string {
    return urlCapa(this.fotoOriginal) || this.fotoPlaceholder;
  }

  get publicado(): string | null {
    return rotuloPublicacao(this.anuncio.dataCriacao);
  }

  private get fotoOriginal(): string | null {
    return this.anuncio.fotos?.[0] || this.anuncio.urlFotoPrincipal || null;
  }

  get precoLabel(): string {
    return formatarPreco(this.anuncio);
  }

  get complemento(): string | null {
    return precoComplementar(this.anuncio);
  }

  get lote(): string | null {
    return resumoLote(this.anuncio);
  }

  /** O leitor de tela lê o card inteiro de uma vez, na ordem em que o comprador decide. */
  get descricaoAcessivel(): string {
    const partes = [
      this.precoLabel,
      `${ROTULOS[this.anuncio.categoriaAnimal]} ${ROTULOS[this.anuncio.raca]}`,
      this.lote,
      this.publicado,
      this.anuncio.cidade,
      this.anuncio.titulo,
      this.coletadoDeGrupo ? 'coletado de um grupo, vendedor ainda não confirmou' : null,
      this.anuncio.status === 'VENDIDO' ? 'vendido' : null,
    ];
    return partes.filter(Boolean).join(', ');
  }

  /** Lote ouvido no grupo e ainda sem o dono. */
  get coletadoDeGrupo(): boolean {
    return !!this.anuncio.capturado && !this.anuncio.reivindicado;
  }
}
