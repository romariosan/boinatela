package br.com.appcompregado.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class FcmHttpClienteTest {

    @Test
    void audienciaDoGoogleEhTexto() throws Exception {
        PrivateKey chave = KeyPairGenerator.getInstance("RSA").generateKeyPair().getPrivate();
        String jwt = FcmHttpCliente.assertion("conta@teste.local", chave, Instant.parse("2026-12-03T16:00:00Z"));
        JsonNode corpo = new ObjectMapper().readTree(Base64.getUrlDecoder().decode(pad(jwt.split("\\.")[1])));
        assertTrue(corpo.get("aud").isTextual());
        assertEquals("https://oauth2.googleapis.com/token", corpo.get("aud").asText());
    }

    private static String pad(String valor) {
        int resto = valor.length() % 4;
        return resto == 0 ? valor : valor + "=".repeat(4 - resto);
    }
}
