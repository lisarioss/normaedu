package com.lisarios.normaedu.dto.response;

import com.lisarios.normaedu.domain.entity.DocumentoOficial;
import com.lisarios.normaedu.domain.enums.StatusDocumentoOficial;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record DocumentoOficialResponse(
        Long id,
        String numeroEdicao,
        LocalDate dataPublicacao,
        String titulo,
        String urlOriginal,
        String fonte,
        String hashArquivo,
        String urlArquivoLocal,
        StatusDocumentoOficial status,
        LocalDateTime coletadoEm,
        LocalDateTime analisadoEm
) {
    public static DocumentoOficialResponse from(DocumentoOficial documento) {
        return new DocumentoOficialResponse(
                documento.getId(),
                documento.getNumeroEdicao(),
                documento.getDataPublicacao(),
                documento.getTitulo(),
                documento.getUrlOriginal(),
                documento.getFonte(),
                documento.getHashArquivo(),
                "/api/v1/documentos-oficiais/" + documento.getId() + "/arquivo",
                documento.getStatus(),
                documento.getColetadoEm(),
                documento.getAnalisadoEm()
        );
    }
}
