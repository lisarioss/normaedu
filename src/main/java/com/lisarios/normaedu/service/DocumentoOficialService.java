package com.lisarios.normaedu.service;

import com.lisarios.normaedu.domain.entity.DocumentoOficial;
import com.lisarios.normaedu.domain.enums.StatusDocumentoOficial;
import com.lisarios.normaedu.dto.response.DocumentoOficialResponse;
import com.lisarios.normaedu.dto.response.ResultadoColetaDiarioOficialResponse;
import com.lisarios.normaedu.integration.diariooficial.DiarioOficialClient;
import com.lisarios.normaedu.integration.diariooficial.PublicacaoDiarioOficial;
import com.lisarios.normaedu.repository.DocumentoOficialRepository;
import com.lisarios.normaedu.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.nio.file.Files;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class DocumentoOficialService {

    private static final String FONTE = "Diário Oficial de Capim Grosso";
    private static final List<String> TERMOS_EDUCACAO_EXPLICITOS = List.of(
            "educacao", "educacional", "escola", "escolar", "ensino", "professor",
            "fundeb", "merenda", "transporte escolar"
    );

    private final DiarioOficialClient diarioOficialClient;
    private final DocumentoOficialRepository repository;
    private final ArquivoDocumentoOficialService arquivoService;
    private final List<String> termosEducacao;
    private PublicacaoOficialService publicacaoOficialService;

    public DocumentoOficialService(
            DiarioOficialClient diarioOficialClient,
            DocumentoOficialRepository repository,
            ArquivoDocumentoOficialService arquivoService,
            @Value("${normaedu.diario-oficial.termos-educacao}") String termosEducacao
    ) {
        this.diarioOficialClient = diarioOficialClient;
        this.repository = repository;
        this.arquivoService = arquivoService;
        this.termosEducacao = Arrays.stream(termosEducacao.split(","))
                .map(String::trim)
                .filter(termo -> !termo.isBlank())
                .map(DocumentoOficialService::normalizar)
                .toList();
    }

    @Autowired
    public void setPublicacaoOficialService(PublicacaoOficialService service) {
        this.publicacaoOficialService = service;
    }

    public synchronized ResultadoColetaDiarioOficialResponse coletar() {
        List<String> avisos = new ArrayList<>();
        LocalDateTime agora = LocalDateTime.now();

        // Backfill das edições já arquivadas, sem depender de uma nova coleta no portal.
        repository.findAll().forEach(this::indexarEdicaoExistente);

        List<PublicacaoDiarioOficial> consultadas;
        try {
            consultadas = diarioOficialClient.consultarPublicacoes();
        } catch (IllegalStateException e) {
            return new ResultadoColetaDiarioOficialResponse(
                    0, 0, 0, agora, 1, List.of("Portal do Diário Oficial indisponível: " + e.getMessage()));
        }
        List<PublicacaoDiarioOficial> relacionadas = consultadas.stream()
                .filter(publicacao -> relacionadaEducacao(publicacao.titulo() + " " + publicacao.textoContexto()))
                .toList();

        int novas = 0;

        // Aplica a regra nova também às publicações que já aguardavam revisão.
        for (DocumentoOficial documento : repository.findAllByStatus(StatusDocumentoOficial.PENDENTE_ANALISE)) {
            if (relacaoEducacionalExplicita(documento.getTitulo())) {
                documento.setStatus(StatusDocumentoOficial.RELACIONADO_EDUCACAO);
                documento.setAnalisadoEm(agora);
                repository.save(documento);
            }
        }

        for (PublicacaoDiarioOficial publicacao : relacionadas) {
            String chaveOrigem = sha256(publicacao.urlOriginal());
            if (repository.existsByChaveOrigem(chaveOrigem)) {
                repository.findByChaveOrigem(chaveOrigem).ifPresent(this::indexarEdicaoExistente);
                continue;
            }

            byte[] pdf;
            try {
                pdf = diarioOficialClient.baixarPdf(publicacao.urlOriginal());
            } catch (RuntimeException e) {
                avisos.add("Edição " + (publicacao.numeroEdicao() == null ? "sem número" : publicacao.numeroEdicao())
                        + ": " + e.getMessage());
                continue;
            }
            String hashArquivo = sha256(pdf);
            Path caminhoArquivo = arquivoService.salvar(hashArquivo, pdf);

            DocumentoOficial documento = new DocumentoOficial();
            documento.setNumeroEdicao(publicacao.numeroEdicao());
            documento.setDataPublicacao(publicacao.dataPublicacao());
            documento.setTitulo(publicacao.titulo().length() > 2000
                    ? publicacao.titulo().substring(0, 2000)
                    : publicacao.titulo());
            documento.setUrlOriginal(publicacao.urlOriginal());
            documento.setFonte(FONTE);
            documento.setChaveOrigem(chaveOrigem);
            documento.setHashArquivo(hashArquivo);
            documento.setCaminhoArquivo(caminhoArquivo.toString());
            String contextoEducacao = publicacao.titulo() + " " + publicacao.textoContexto();
            documento.setStatus(relacaoEducacionalExplicita(contextoEducacao)
                    ? StatusDocumentoOficial.RELACIONADO_EDUCACAO
                    : StatusDocumentoOficial.PENDENTE_ANALISE);
            documento.setColetadoEm(agora);
            if (documento.getStatus() == StatusDocumentoOficial.RELACIONADO_EDUCACAO) {
                documento.setAnalisadoEm(agora);
            }
            documento = repository.save(documento);
            if (publicacaoOficialService != null) {
                publicacaoOficialService.indexarSeNecessario(documento, pdf);
            }
            novas++;
        }

        return new ResultadoColetaDiarioOficialResponse(
                consultadas.size(), relacionadas.size(), novas, agora, avisos.size(), List.copyOf(avisos));
    }

    private void indexarEdicaoExistente(DocumentoOficial documento) {
        if (publicacaoOficialService == null || documento.getCaminhoArquivo() == null) return;
        try {
            publicacaoOficialService.indexarSeNecessario(documento, Files.readAllBytes(Path.of(documento.getCaminhoArquivo())));
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível indexar o PDF da edição " + documento.getId(), e);
        }
    }

    public DocumentoOficialResponse revisar(Long id, StatusDocumentoOficial status) {
        if (status == StatusDocumentoOficial.PENDENTE_ANALISE) {
            throw new IllegalArgumentException("A revisão precisa confirmar ou descartar a relação com Educação");
        }
        DocumentoOficial documento = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Documento oficial não encontrado: " + id));
        documento.setStatus(status);
        documento.setAnalisadoEm(LocalDateTime.now());
        return DocumentoOficialResponse.from(repository.save(documento));
    }

    public Path localizarArquivo(Long id) {
        DocumentoOficial documento = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Documento oficial não encontrado: " + id));
        if (documento.getCaminhoArquivo() == null) {
            throw new ResourceNotFoundException("O PDF ainda não foi armazenado para o documento " + id);
        }
        return Path.of(documento.getCaminhoArquivo());
    }

    @Transactional(readOnly = true)
    public List<DocumentoOficialResponse> listar() {
        return repository.findAllByOrderByDataPublicacaoDescNumeroEdicaoDesc()
                .stream()
                .map(DocumentoOficialResponse::from)
                .toList();
    }

    private boolean relacionadaEducacao(String titulo) {
        String normalizado = normalizar(titulo);
        return termosEducacao.stream().anyMatch(normalizado::contains);
    }

    private boolean relacaoEducacionalExplicita(String titulo) {
        String normalizado = normalizar(titulo);
        return TERMOS_EDUCACAO_EXPLICITOS.stream().anyMatch(normalizado::contains);
    }

    private static String normalizar(String valor) {
        return Normalizer.normalize(valor, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private static String sha256(String valor) {
        return sha256(valor.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256(byte[] valor) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(valor);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 não está disponível", e);
        }
    }
}
