package br.com.appcompregado.web.dto;

import jakarta.validation.constraints.NotNull;

public record AtivoAlertaRequest(@NotNull Boolean ativo) {
}
