package br.com.appcompregado.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DispositivoTokenRequest(
        @NotBlank @Size(min = 8, max = 4096) String token,
        @Size(max = 20) String plataforma) {}
