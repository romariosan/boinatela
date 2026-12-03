export const environment = {
  production: true,
  // Host da API. As chamadas acrescentam /api (https://api-compregado.romaapp.cloud/api/...).
  apiUrl: 'https://api-compregado.romaapp.cloud',
  /** Número do bot que recebe o código de verificação (DDI + DDD + número). */
  whatsappVerificacao: '5561994044146',
  whatsappSimulado: null as string | null,
  webBaseUrl: 'https://appcompregado.com.br',
  googlePlayUrl: 'https://play.google.com/store/apps/details?id=br.com.appcompregado',
};
