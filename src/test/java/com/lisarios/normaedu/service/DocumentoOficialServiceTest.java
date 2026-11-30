package com.lisarios.normaedu.service;

import com.lisarios.normaedu.domain.entity.DocumentoOficial;
import com.lisarios.normaedu.domain.enums.StatusDocumentoOficial;
import com.lisarios.normaedu.exception.ResourceNotFoundException;
import com.lisarios.normaedu.integration.diariooficial.DiarioOficialClient;
import com.lisarios.normaedu.integration.diariooficial.PublicacaoDiarioOficial;
import com.lisarios.normaedu.repository.DocumentoOficialRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DocumentoOficialServiceTest {

    private DiarioOficialClient client;
    private DocumentoOficialRepository repository;
    private ArquivoDocumentoOficialService arquivoService;
    private DocumentoOficialService service;

    @BeforeEach
    void configurar() {
        client = mock(DiarioOficialClient.class);
        repository = mock(DocumentoOficialRepository.class);
        arquivoService = mock(ArquivoDocumentoOficialService.class);
        service = new DocumentoOficialService(client, repository, arquivoService,
                "educacao,escolar,professor,fundeb");
    }

    @Test
    void coletaSomentePublicacaoEducacionalEArmazenaPdf() {
        PublicacaoDiarioOficial educacao = publicacao("PLANO MUNICIPAL DE EDUCAÇÃO",
                "https://portal.test/edicao-1.pdf");
        PublicacaoDiarioOficial licitacao = publicacao("PREGÃO ELETRÔNICO",
                "https://portal.test/edicao-2.pdf");
        when(client.consultarPublicacoes()).thenReturn(List.of(educacao, licitacao));
        when(repository.existsByChaveOrigem(anyString())).thenReturn(false);
        when(client.baixarPdf(educacao.urlOriginal())).thenReturn(new byte[]{'%', 'P', 'D', 'F', '-'});
        when(arquivoService.salvar(anyString(), any())).thenReturn(Path.of("data/arquivo.pdf"));
        when(repository.save(any(DocumentoOficial.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var resultado = service.coletar();

        assertEquals(2, resultado.publicacoesConsultadas());
        assertEquals(1, resultado.publicacoesRelacionadasEducacao());
        assertEquals(1, resultado.novasPublicacoes());
        verify(client).baixarPdf(educacao.urlOriginal());
        verify(client, never()).baixarPdf(licitacao.urlOriginal());
        verify(repository).save(argThat(documento ->
                documento.getStatus() == StatusDocumentoOficial.PENDENTE_ANALISE
                        && documento.getHashArquivo() != null
                        && documento.getCaminhoArquivo().endsWith("arquivo.pdf")));
    }

    @Test
    void naoBaixaNemSalvaOrigemJaImportada() {
        PublicacaoDiarioOficial educacao = publicacao("CONSELHO DO FUNDEB",
                "https://portal.test/edicao-existente.pdf");
        when(client.consultarPublicacoes()).thenReturn(List.of(educacao));
        when(repository.existsByChaveOrigem(anyString())).thenReturn(true);

        var resultado = service.coletar();

        assertEquals(1, resultado.publicacoesRelacionadasEducacao());
        assertEquals(0, resultado.novasPublicacoes());
        verify(client, never()).baixarPdf(anyString());
        verify(arquivoService, never()).salvar(anyString(), any());
        verify(repository, never()).save(any());
    }

    @Test
    void revisaoAtualizaSituacaoEData() {
        DocumentoOficial documento = documento(7L);
        when(repository.findById(7L)).thenReturn(Optional.of(documento));
        when(repository.save(documento)).thenReturn(documento);

        var response = service.revisar(7L, StatusDocumentoOficial.RELACIONADO_EDUCACAO);

        assertEquals(StatusDocumentoOficial.RELACIONADO_EDUCACAO, response.status());
        assertNotNull(response.analisadoEm());
    }

    @Test
    void naoAceitaPendenteComoResultadoDaRevisao() {
        assertThrows(IllegalArgumentException.class,
                () -> service.revisar(7L, StatusDocumentoOficial.PENDENTE_ANALISE));
        verify(repository, never()).findById(any());
    }

    @Test
    void informaQuandoDocumentoNaoExiste() {
        when(repository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.revisar(404L, StatusDocumentoOficial.DESCARTADO));
    }

    private static PublicacaoDiarioOficial publicacao(String titulo, String url) {
        return new PublicacaoDiarioOficial("9.583", LocalDate.of(2026, 11, 30), titulo, url);
    }

    private static DocumentoOficial documento(Long id) {
        DocumentoOficial documento = new DocumentoOficial();
        documento.setId(id);
        documento.setNumeroEdicao("9.583");
        documento.setDataPublicacao(LocalDate.of(2026, 11, 30));
        documento.setTitulo("CONSELHO MUNICIPAL DE EDUCAÇÃO");
        documento.setUrlOriginal("https://portal.test/doc.pdf");
        documento.setFonte("Diário Oficial de Capim Grosso");
        documento.setStatus(StatusDocumentoOficial.PENDENTE_ANALISE);
        return documento;
    }
}
