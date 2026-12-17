package br.com.appcompregado.service;

import java.util.Locale;

/** Janela do painel de acessos. DAILY é o dia corrente em America/Sao_Paulo. */
public enum PeriodoAnalytics {
    DAILY,
    WEEKLY,
    MONTHLY;

    public static PeriodoAnalytics interpretar(String valor) {
        if (valor == null || valor.isBlank()) {
            return DAILY;
        }
        try {
            return valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return DAILY;
        }
    }
}
