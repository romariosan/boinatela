import { registerPlugin } from '@capacitor/core';

export interface RadarVigiaPlugin {
  ligar(opcoes: { apiBase: string }): Promise<void>;
  desligar(): Promise<void>;
}

/** No Android nativo existe. No navegador a chamada falha e o sino segue só com a página aberta. */
export const RadarVigia = registerPlugin<RadarVigiaPlugin>('RadarVigia');
