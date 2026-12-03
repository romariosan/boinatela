export interface RadarAlerta {
  id: number;
  raca: string;
  categoriaPilar: string;
  cidade: string;
  ativo: boolean;
}

export interface RadarNovidade {
  id: number;
  anuncioId: number;
  titulo: string;
  cidade: string;
  preco: number | null;
  foto: string | null;
  visto: boolean;
}

export interface AvisoRadar {
  id: number;
  anuncioId: number;
  alertaId: number;
  titulo: string;
  cidade: string;
  preco: number | null;
  foto: string | null;
  lido: boolean;
}
