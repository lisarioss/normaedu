package com.lisarios.normaedu.service;

import com.lisarios.normaedu.domain.entity.Norma;
import com.lisarios.normaedu.integration.diariooficial.DiarioOficialClient;
import com.lisarios.normaedu.dto.response.ProcessamentoNormaPdfResponse;
import com.lisarios.normaedu.dto.response.ReferenciaNormativaAnalisadaResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.io.IOException;

@Service
public class ProcessamentoNormaService {

    private final NormaService normaService;
    private final RelacaoNormaService relacaoNormaService;
    private final DiarioOficialClient diarioOficialClient;
    private final ArquivoNormaService arquivoNormaService;

    public ProcessamentoNormaService(
            NormaService normaService,
            RelacaoNormaService relacaoNormaService,
            DiarioOficialClient diarioOficialClient,
            ArquivoNormaService arquivoNormaService
    ) {
        this.normaService = normaService;
        this.relacaoNormaService = relacaoNormaService;
        this.diarioOficialClient = diarioOficialClient;
        this.arquivoNormaService = arquivoNormaService;
    }

    public ProcessamentoNormaPdfResponse processarPdf(
            Long normaId,
            MultipartFile arquivo
    ) {
        try {
            return processarPdf(normaId, arquivo.getBytes(), arquivo.getOriginalFilename());
        } catch (IOException e) {
            throw new IllegalArgumentException("Não foi possível ler o arquivo enviado", e);
        }
    }

    public ProcessamentoNormaPdfResponse importarPdfDoDiarioOficial(Long normaId, String url) {
        byte[] conteudo = diarioOficialClient.baixarPdfDoPortal(url);
        return processarPdf(normaId, conteudo, "diario-oficial-" + normaId + ".pdf");
    }

    private ProcessamentoNormaPdfResponse processarPdf(Long normaId, byte[] conteudo, String nomeArquivo) {
        ProcessamentoNormaPdfResponse processamento = normaService.processarPdf(normaId, conteudo, nomeArquivo);
        ArquivoNormaService.ArquivoSalvo arquivo = arquivoNormaService.salvar(conteudo);
        normaService.registrarArquivoPdf(normaId, arquivo.hash(), arquivo.caminho());

        Norma normaOrigem =
                normaService.buscarPorId(normaId);

        List<ReferenciaNormativaAnalisadaResponse> referencias =
                processamento.referenciasAnalisadas();

        for (ReferenciaNormativaAnalisadaResponse referencia : referencias) {

            if (!referencia.normaEncontrada()
                    || referencia.normaId() == null) {
                continue;
            }

            Norma normaDestino =
                    normaService.buscarPorId(referencia.normaId());

                    relacaoNormaService.criarCandidata(
                            normaOrigem,
                            normaDestino,
                            referencia.tipoRelacao(),
                            referencia.evidenciaTextual()
                    );
        }

        return processamento;
    }
}
