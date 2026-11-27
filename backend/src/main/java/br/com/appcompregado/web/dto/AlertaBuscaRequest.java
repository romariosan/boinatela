package br.com.appcompregado.web.dto;

import jakarta.validation.constraints.Size;

public record AlertaBuscaRequest(
        @Size(max = 40) String raca,
        @Size(max = 40) String categoriaPilar,
        @Size(max = 80) String cidade) {
}
