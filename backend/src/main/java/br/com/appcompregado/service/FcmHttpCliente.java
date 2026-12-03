package br.com.appcompregado.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.jsonwebtoken.Jwts;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** FCM HTTP v1 com a conta de serviço lida de um arquivo fora do repositório. */
@Component
public class FcmHttpCliente implements FcmCliente {

    private static final Logger log = LoggerFactory.getLogger(FcmHttpCliente.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final String ESCOPO = "https://www.googleapis.com/auth/firebase.messaging";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final Duration VALIDADE_JWT = Duration.ofMinutes(55);

    private final String caminho;
    private volatile Conta conta;
    private volatile boolean carregou;
    private volatile String accessToken;
    private volatile long accessTokenExpiraEm;

    public FcmHttpCliente(@Value("${compregado.push.fcm.service-account:}") String caminho) {
        this.caminho = caminho == null ? "" : caminho.trim();
    }

    @PostConstruct
    void confirmarCredencial() {
        if (conta() != null) {
            log.info("Credencial Firebase do radar presente.");
            return;
        }
        if (!caminho.isBlank()) {
            log.info("Credencial Firebase do radar não carregou. O aviso fica no sino.");
        }
    }

    @Override
    public boolean disponivel() {
        return conta() != null;
    }

    @Override
    public FcmResultado enviar(String token, FcmAviso aviso) {
        Conta credencial = conta();
        if (credencial == null || token == null || token.isBlank() || aviso == null) {
            return FcmResultado.IGNORADO;
        }
        try {
            String acesso = accessToken(credencial);
            if (acesso == null || acesso.isBlank()) {
                return FcmResultado.FALHOU;
            }
            HttpRequest pedido = HttpRequest.newBuilder()
                    .uri(URI.create("https://fcm.googleapis.com/v1/projects/" + credencial.projeto + "/messages:send"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + acesso)
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(corpo(token, aviso)))
                    .build();
            HttpResponse<String> resposta = HTTP.send(pedido, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            FcmResultado resultado = classificar(resposta.statusCode(), resposta.body());
            if (resultado == FcmResultado.FALHOU) {
                log.warn("FCM respondeu {} ({}) para o envio do radar.", resposta.statusCode(), codigoDe(resposta.body()));
            }
            return resultado;
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("FCM sem resposta para o envio do radar.");
            return FcmResultado.FALHOU;
        } catch (RuntimeException e) {
            log.warn("FCM não enviou o aviso do radar.");
            return FcmResultado.FALHOU;
        }
    }

    static String corpo(String token, FcmAviso aviso) {
        ObjectNode raiz = JSON.createObjectNode();
        ObjectNode mensagem = raiz.putObject("message");
        mensagem.put("token", token);
        ObjectNode notificacao = mensagem.putObject("notification");
        notificacao.put("title", aviso.titulo());
        notificacao.put("body", aviso.corpo());
        ObjectNode dados = mensagem.putObject("data");
        dados.put("anuncioId", Long.toString(aviso.anuncioId()));
        if (aviso.avisoId() != null) {
            dados.put("avisoId", Long.toString(aviso.avisoId()));
        }
        ObjectNode android = mensagem.putObject("android");
        android.put("priority", "HIGH");
        android.putObject("notification").put("channel_id", "radar-lotes-alto");
        return raiz.toString();
    }

    static FcmResultado classificar(int status, String corpo) {
        if (status >= 200 && status < 300) {
            return FcmResultado.ENVIADO;
        }
        String codigo = codigoDe(corpo);
        if ("UNREGISTERED".equals(codigo) || status == 404) {
            return FcmResultado.NAO_REGISTRADO;
        }
        return FcmResultado.FALHOU;
    }

    private static String codigoDe(String corpo) {
        if (corpo == null || corpo.isBlank()) {
            return "";
        }
        try {
            JsonNode detalhes = JSON.readTree(corpo).path("error").path("details");
            if (detalhes.isArray()) {
                for (JsonNode detalhe : detalhes) {
                    String achado = detalhe.path("errorCode").asText("");
                    if (!achado.isBlank()) {
                        return achado;
                    }
                }
            }
        } catch (RuntimeException | IOException ignorado) {
            return "";
        }
        return "";
    }

    private Conta conta() {
        if (carregou) {
            return conta;
        }
        synchronized (this) {
            if (carregou) {
                return conta;
            }
            carregou = true;
            conta = carregar();
            return conta;
        }
    }

    private Conta carregar() {
        if (caminho.isBlank()) {
            return null;
        }
        Path arquivo = Path.of(caminho);
        if (!Files.isRegularFile(arquivo)) {
            return null;
        }
        try {
            JsonNode json = JSON.readTree(Files.readAllBytes(arquivo));
            String projeto = json.path("project_id").asText("");
            String email = json.path("client_email").asText("");
            String pem = json.path("private_key").asText("");
            if (!projeto.matches("[a-z0-9-]{4,80}") || email.isBlank() || !email.contains("@") || pem.isBlank()) {
                return null;
            }
            return new Conta(projeto, email, chave(pem));
        } catch (RuntimeException | IOException | GeneralSecurityException e) {
            return null;
        }
    }

    private String accessToken(Conta credencial) {
        long agora = System.currentTimeMillis();
        if (accessToken != null && agora < accessTokenExpiraEm - 60_000L) {
            return accessToken;
        }
        synchronized (this) {
            agora = System.currentTimeMillis();
            if (accessToken != null && agora < accessTokenExpiraEm - 60_000L) {
                return accessToken;
            }
            try {
                String jwt = assertion(credencial.email, credencial.chave, Instant.now());
                String formulario = "grant_type="
                        + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                        + "&assertion=" + URLEncoder.encode(jwt, StandardCharsets.UTF_8);
                HttpRequest pedido = HttpRequest.newBuilder()
                        .uri(URI.create(TOKEN_URL))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(formulario))
                        .build();
                HttpResponse<String> resposta = HTTP.send(pedido, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resposta.statusCode() < 200 || resposta.statusCode() >= 300) {
                    log.warn("FCM não autenticou o envio do radar ({} {}).", resposta.statusCode(), erroOAuth(resposta.body()));
                    return null;
                }
                JsonNode json = JSON.readTree(resposta.body());
                String token = json.path("access_token").asText("");
                int segundos = json.path("expires_in").asInt(0);
                if (token.isBlank() || segundos <= 0) {
                    return null;
                }
                accessToken = token;
                accessTokenExpiraEm = System.currentTimeMillis() + segundos * 1000L;
                return accessToken;
            } catch (IOException | InterruptedException e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                log.warn("FCM não autenticou o envio do radar.");
                return null;
            } catch (RuntimeException e) {
                log.warn("FCM não autenticou o envio do radar.");
                return null;
            }
        }
    }

    /** aud tem de ser texto. O audience() do jjwt grava um array e o Google responde 400. */
    static String assertion(String email, PrivateKey chave, Instant emitido) {
        return Jwts.builder()
                .issuer(email)
                .claim("scope", ESCOPO)
                .claim("aud", TOKEN_URL)
                .issuedAt(Date.from(emitido))
                .expiration(Date.from(emitido.plus(VALIDADE_JWT)))
                .signWith(chave, Jwts.SIG.RS256)
                .compact();
    }

    private static String erroOAuth(String corpo) {
        if (corpo == null || corpo.isBlank()) {
            return "sem-codigo";
        }
        try {
            String erro = JSON.readTree(corpo).path("error").asText("");
            return erro.isBlank() ? "sem-codigo" : erro;
        } catch (RuntimeException | IOException ignorado) {
            return "sem-codigo";
        }
    }

    private static PrivateKey chave(String pem) throws GeneralSecurityException {
        String base64 = pem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] bytes = Base64.getDecoder().decode(base64);
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(bytes));
    }

    private record Conta(String projeto, String email, PrivateKey chave) {
    }
}
