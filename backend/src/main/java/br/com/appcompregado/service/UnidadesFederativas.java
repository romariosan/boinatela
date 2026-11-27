package br.com.appcompregado.service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Mesma lista da busca no app ({@code mobile/src/app/models/localidade.ts}, UFS).
 * Não é um catálogo novo: sigla e nome oficiais de cada UF.
 */
public final class UnidadesFederativas {

    public record Uf(String sigla, String nome) {
    }

    private static final List<Uf> TODAS = List.of(
            new Uf("AC", "Acre"),
            new Uf("AL", "Alagoas"),
            new Uf("AP", "Amapá"),
            new Uf("AM", "Amazonas"),
            new Uf("BA", "Bahia"),
            new Uf("CE", "Ceará"),
            new Uf("DF", "Distrito Federal"),
            new Uf("ES", "Espírito Santo"),
            new Uf("GO", "Goiás"),
            new Uf("MA", "Maranhão"),
            new Uf("MT", "Mato Grosso"),
            new Uf("MS", "Mato Grosso do Sul"),
            new Uf("MG", "Minas Gerais"),
            new Uf("PA", "Pará"),
            new Uf("PB", "Paraíba"),
            new Uf("PR", "Paraná"),
            new Uf("PE", "Pernambuco"),
            new Uf("PI", "Piauí"),
            new Uf("RJ", "Rio de Janeiro"),
            new Uf("RN", "Rio Grande do Norte"),
            new Uf("RS", "Rio Grande do Sul"),
            new Uf("RO", "Rondônia"),
            new Uf("RR", "Roraima"),
            new Uf("SC", "Santa Catarina"),
            new Uf("SP", "São Paulo"),
            new Uf("SE", "Sergipe"),
            new Uf("TO", "Tocantins"));

    private UnidadesFederativas() {
    }

    /** "GO" ou "Goiás" (o estado). "Goiás - GO" não entra: isso é o município. */
    public static Optional<String> siglaSeEstado(String valor) {
        if (valor == null || valor.isBlank()) {
            return Optional.empty();
        }
        String texto = valor.trim();
        String normal = semAcento(texto);
        if ("estado de goias".equals(normal)) {
            return Optional.of("GO");
        }
        for (Uf uf : TODAS) {
            if (uf.sigla().equalsIgnoreCase(texto) || semAcento(uf.nome()).equals(normal)) {
                return Optional.of(uf.sigla());
            }
        }
        return Optional.empty();
    }

    public static boolean ehSigla(String valor) {
        if (valor == null || valor.length() != 2) {
            return false;
        }
        for (Uf uf : TODAS) {
            if (uf.sigla().equals(valor)) {
                return true;
            }
        }
        return false;
    }

    static String semAcento(String valor) {
        String sem = Normalizer.normalize(valor, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sem.toLowerCase(Locale.ROOT).trim();
    }
}
