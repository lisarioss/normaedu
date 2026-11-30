package com.lisarios.normaedu.dto.response;

import com.lisarios.normaedu.domain.entity.PublicacaoOficial;
import com.lisarios.normaedu.domain.enums.StatusPublicacaoOficial;
import com.lisarios.normaedu.service.ApresentacaoPublicacaoOficial;

import java.time.LocalDate;

public record PublicacaoOficialResponse(
        Long id,
        Long edicaoId,
        String numeroEdicao,
        LocalDate dataPublicacao,
        String titulo,
        String tituloExibicao,
        String resumo,
        String tipo,
        String numero,
        Integer paginaInicial,
        Integer paginaFinal,
        String urlArquivoLocal,
        String urlOriginal,
        StatusPublicacaoOficial status
) {
    public static PublicacaoOficialResponse from(PublicacaoOficial publicacao) {
        var edicao = publicacao.getDocumentoOficial();
        String arquivo = "/api/v1/documentos-oficiais/" + edicao.getId()
                + "/arquivo#page=" + publicacao.getPaginaInicial();
        return new PublicacaoOficialResponse(
                publicacao.getId(), edicao.getId(), edicao.getNumeroEdicao(),
                edicao.getDataPublicacao(), publicacao.getTitulo(),
                ApresentacaoPublicacaoOficial.tituloExibicao(publicacao),
                ApresentacaoPublicacaoOficial.resumo(publicacao),
                ApresentacaoPublicacaoOficial.tipoExibicao(publicacao),
                publicacao.getNumero(), publicacao.getPaginaInicial(), publicacao.getPaginaFinal(),
                arquivo, edicao.getUrlOriginal(), publicacao.getStatus());
    }
}
