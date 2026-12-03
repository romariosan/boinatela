package br.com.appcompregado.service;

/** Envio de um aviso do radar para um token FCM. Testes trocam a implementação e não chamam o Google. */
public interface FcmCliente {

    boolean disponivel();

    FcmResultado enviar(String token, FcmAviso aviso);

    enum FcmResultado {
        ENVIADO,
        NAO_REGISTRADO,
        FALHOU,
        IGNORADO
    }

    record FcmAviso(String titulo, String corpo, long anuncioId, Long avisoId) {
    }
}
