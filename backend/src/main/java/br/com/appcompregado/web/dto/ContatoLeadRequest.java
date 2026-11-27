package br.com.appcompregado.web.dto;

/** WhatsApp do comprador é opcional: logado, a conta vira lead; deslogado, só abre o vendedor. */
public record ContatoLeadRequest(String whatsapp) {
}
