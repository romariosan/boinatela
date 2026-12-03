package br.com.appcompregado.service;

import br.com.appcompregado.domain.DispositivoToken;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.repository.DispositivoTokenRepository;
import java.time.LocalDateTime;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DispositivoTokenService {

    private final DispositivoTokenRepository dispositivos;

    public DispositivoTokenService(DispositivoTokenRepository dispositivos) {
        this.dispositivos = dispositivos;
    }

    @Transactional
    public void registrar(Usuario usuario, String token, String plataforma) {
        String whatsapp = whatsapp(usuario);
        String limpo = token == null ? "" : token.trim();
        if (limpo.length() < 8 || limpo.length() > 4096) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token do aparelho inválido.");
        }
        DispositivoToken existente = dispositivos.findByToken(limpo).orElse(null);
        DispositivoToken alvo = existente == null ? new DispositivoToken() : existente;
        if (existente == null) {
            alvo.setToken(limpo);
        }
        alvo.setWhatsapp(whatsapp);
        alvo.setPlataforma(plataformaDe(plataforma));
        alvo.setAtualizadoEm(LocalDateTime.now());
        dispositivos.save(alvo);
    }

    @Transactional
    public void remover(Usuario usuario, String token) {
        String whatsapp = whatsapp(usuario);
        String limpo = token == null ? "" : token.trim();
        if (limpo.isEmpty()) {
            return;
        }
        DispositivoToken existente = dispositivos.findByToken(limpo).orElse(null);
        if (existente != null && whatsapp.equals(existente.getWhatsapp())) {
            dispositivos.delete(existente);
        }
    }

    private static String plataformaDe(String plataforma) {
        if (plataforma == null || plataforma.isBlank()) {
            return "android";
        }
        String valor = plataforma.trim().toLowerCase(Locale.ROOT);
        return valor.length() > 20 ? valor.substring(0, 20) : valor;
    }

    private static String whatsapp(Usuario usuario) {
        if (usuario == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Entre de novo para registrar o aparelho.");
        }
        String numero = AuthService.normalizarWhatsapp(usuario.getWhatsapp());
        if (!PhoneUtils.celularBrasileiro(numero)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A conta não tem um celular válido.");
        }
        return numero;
    }
}
