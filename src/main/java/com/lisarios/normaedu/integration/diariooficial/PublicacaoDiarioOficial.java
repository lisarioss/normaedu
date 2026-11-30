package com.lisarios.normaedu.integration.diariooficial;

import java.time.LocalDate;

public record PublicacaoDiarioOficial(
        String numeroEdicao,
        LocalDate dataPublicacao,
        String titulo,
        String urlOriginal,
        String textoContexto
) {
    public PublicacaoDiarioOficial(String numeroEdicao, LocalDate dataPublicacao, String titulo, String urlOriginal) {
        this(numeroEdicao, dataPublicacao, titulo, urlOriginal, titulo);
    }
}
