export const environment = {
  production: true,
  // Host da API. As chamadas acrescentam /api (https://api-compregado.romaapp.cloud/api/...).
  apiUrl: 'https://api-compregado.romaapp.cloud',
  /** Número do bot que recebe o código de verificação (DDI + DDD + número). */
  whatsappVerificacao: '5561994044146',
  whatsappSimulado: null as string | null,
  /** WhatsApp que fecha o plano Vendedor PRO (DDI + DDD + número). Substituir pelo telefone real. */
  whatsappPlanoPro: '5561999999999',
  webBaseUrl: 'https://appcompregado.com.br',
  googlePlayUrl: 'https://play.google.com/store/apps/details?id=br.com.appcompregado',
};
