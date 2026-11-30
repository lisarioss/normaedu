package com.lisarios.normaedu.service;

import com.lisarios.normaedu.domain.entity.Assunto;
import com.lisarios.normaedu.domain.entity.Norma;
import com.lisarios.normaedu.domain.entity.Orgao;
import com.lisarios.normaedu.domain.enums.StatusNorma;
import com.lisarios.normaedu.domain.enums.TipoNorma;
import com.lisarios.normaedu.exception.ResourceNotFoundException;
import com.lisarios.normaedu.repository.NormaRepository;
import org.springframework.stereotype.Service;
import com.lisarios.normaedu.domain.entity.ObjetoNormativo;
import com.lisarios.normaedu.dto.response.ProcessamentoNormaPdfResponse;
import com.lisarios.normaedu.dto.response.ReferenciaNormativaAnalisadaResponse;
import com.lisarios.normaedu.dto.response.ReferenciaNormativaDetectadaResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.nio.file.Path;

@Service
public class NormaService {

    private final NormaRepository normaRepository;
    private final OrgaoService orgaoService;
    private final AssuntoService assuntoService;
    private final ObjetoNormativoService objetoNormativoService;
    private final DocumentoService documentoService;
    private final ReferenciaNormativaService referenciaNormativaService;
    private final AnaliseReferenciaNormativaService analiseReferenciaNormativaService;

    public NormaService(
            NormaRepository normaRepository,
            OrgaoService orgaoService,
            AssuntoService assuntoService,
            ObjetoNormativoService objetoNormativoService,
            DocumentoService documentoService,
            ReferenciaNormativaService referenciaNormativaService,
            AnaliseReferenciaNormativaService analiseReferenciaNormativaService
    ) {
        this.normaRepository = normaRepository;
        this.orgaoService = orgaoService;
        this.assuntoService = assuntoService;
        this.objetoNormativoService = objetoNormativoService;
        this.documentoService = documentoService;
        this.referenciaNormativaService = referenciaNormativaService;
        this.analiseReferenciaNormativaService = analiseReferenciaNormativaService;
    }

    public Norma criar(Long orgaoId, Norma norma) {
        Orgao orgao = orgaoService.buscarPorId(orgaoId);

        norma.setOrgao(orgao);

        if (norma.getStatus() == null) {
            norma.setStatus(StatusNorma.SEM_INFORMACAO);
        }

        return normaRepository.save(norma);
    }

    public List<Norma> listarTodas() {
        return normaRepository.findAll();
    }

    public Norma buscarPorId(Long id) {
        return normaRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Norma não encontrada com id: " + id
                        )
                );
    }

    public List<Norma> listarPorOrgao(Long orgaoId) {
        orgaoService.buscarPorId(orgaoId);

        return normaRepository.findByOrgaoId(orgaoId);
    }

    public List<Norma> listarPorOrgaoEStatus(
            Long orgaoId,
            StatusNorma status
    ) {
        orgaoService.buscarPorId(orgaoId);

        return normaRepository.findByOrgaoIdAndStatus(
                orgaoId,
                status
        );
    }

    public Norma adicionarAssunto(Long normaId, Long assuntoId) {
        Norma norma = buscarPorId(normaId);
        Assunto assunto = assuntoService.buscarPorId(assuntoId);

        norma.getAssuntos().add(assunto);

        return normaRepository.save(norma);
    }

    public List<Norma> listarPorAssunto(Long assuntoId) {
        assuntoService.buscarPorId(assuntoId);

        return normaRepository.findByAssuntosId(assuntoId);
    }

    public Norma adicionarObjeto(Long normaId, Long objetoId) {
        Norma norma = buscarPorId(normaId);

        ObjetoNormativo objeto =
                objetoNormativoService.buscarPorId(objetoId);

        norma.getObjetos().add(objeto);

        return normaRepository.save(norma);
    }

        public List<Norma> listarPorObjeto(Long objetoId) {
        objetoNormativoService.buscarPorId(objetoId);

        return normaRepository.findByObjetosId(objetoId);
    }

    public List<Norma> buscarPorEmenta(String termo) {

        if (termo == null || termo.isBlank()) {
            return List.of();
        }

        return normaRepository.findByEmentaContainingIgnoreCase(
                termo.trim()
        );
    }

    public List<Norma> buscar(
        String termo,
        Integer ano,
        TipoNorma tipo,
        StatusNorma status,
        Long orgaoId
    ) {
    String termoNormalizado =
            termo == null || termo.isBlank()
                    ? null
                    : termo.trim();

        return normaRepository.buscarComFiltros(
            termoNormalizado,
            ano,
            tipo,
            status,
            orgaoId
        );
    }

    public ProcessamentoNormaPdfResponse processarPdf(
        Long normaId,
        MultipartFile arquivo
    ) {
        documentoService.validarPdf(arquivo);
        try {
            return processarPdf(normaId, arquivo.getBytes(), arquivo.getOriginalFilename());
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("Não foi possível ler o arquivo enviado", e);
        }
    }

    public ProcessamentoNormaPdfResponse processarPdf(
            Long normaId,
            byte[] arquivo,
            String nomeArquivo
    ) {
        Norma norma = buscarPorId(normaId);

        String textoExtraido =
            documentoService.extrairTexto(arquivo);

        ReferenciaNormativaDetectadaResponse identificacao =
            referenciaNormativaService.identificarNorma(textoExtraido);

        boolean mesmaNorma =
            norma.getTipo() == identificacao.tipoNorma()
                    && norma.getNumero().equals(identificacao.numero())
                    && norma.getAno().equals(identificacao.ano());

        if (!mesmaNorma) {
        throw new IllegalArgumentException(
                "O documento enviado pertence à "
                        + identificacao.tipoNorma()
                        + " "
                        + identificacao.numero()
                        + "/"
                        + identificacao.ano()
                        + ", mas o cadastro selecionado corresponde à "
                        + norma.getTipo()
                        + " "
                        + norma.getNumero()
                        + "/"
                        + norma.getAno()
        );
    }

    norma.setTextoIntegral(textoExtraido);
        normaRepository.save(norma);

        List<ReferenciaNormativaDetectadaResponse> referenciasDetectadas =
            referenciaNormativaService.detectar(textoExtraido);

        Long orgaoId = norma.getOrgao().getId();

        List<ReferenciaNormativaAnalisadaResponse> referenciasAnalisadas =
            analiseReferenciaNormativaService.analisar(
                    referenciasDetectadas,
                    orgaoId
            );

        return new ProcessamentoNormaPdfResponse(
            norma.getId(),
            nomeArquivo,
            textoExtraido,
            referenciasAnalisadas
    );
    }

    public Norma registrarArquivoPdf(Long normaId, String hash, Path caminho) {
        Norma norma = buscarPorId(normaId);
        norma.setHashPdf(hash);
        norma.setCaminhoPdf(caminho.toString());
        return normaRepository.save(norma);
    }

    public Path localizarPdf(Long normaId) {
        Norma norma = buscarPorId(normaId);
        if (norma.getCaminhoPdf() == null) {
            throw new ResourceNotFoundException("A norma ainda não possui PDF arquivado");
        }
        return Path.of(norma.getCaminhoPdf());
    }
}
