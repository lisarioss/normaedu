package com.lisarios.normaedu.service;

import com.lisarios.normaedu.domain.entity.DocumentoOficial;
import com.lisarios.normaedu.domain.entity.PublicacaoOficial;
import com.lisarios.normaedu.domain.enums.StatusPublicacaoOficial;
import com.lisarios.normaedu.dto.response.PublicacaoOficialResponse;
import com.lisarios.normaedu.exception.ResourceNotFoundException;
import com.lisarios.normaedu.integration.diariooficial.SeparadorPublicacoesPdf;
import com.lisarios.normaedu.repository.PublicacaoOficialRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicacaoOficialService {

    private static final List<String> TERMOS_EXPLICITOS = List.of(
            "educacao", "educacional", "escola", "escolar", "ensino",
            "professor", "fundeb", "merenda", "transporte escolar"
    );
    private static final Pattern NUMERO = Pattern.compile("\\b\\d{1,6}(?:[./-]\\d{2,4})+\\b");
    private static final List<String> TIPOS = List.of("ACORDO", "ADJUDICACAO", "APOSTILAMENTO", "APOSTILA", "ATA", "AVISO", "CHAMAMENTO PUBLICO",
            "CREDENCIAMENTO", "CONTRATO", "DECRETO", "DISPENSA", "EDITAL", "EXTRATO", "HOMOLOGACAO",
            "INEXIGIBILIDADE", "INSTRUCAO NORMATIVA", "LEI", "NOTIFICACAO", "PARECER", "PORTARIA", "RESOLUCAO", "TERMO ADITIVO",
            "TERMO DE APOSTILAMENTO", "TERMO DE RESCISAO", "TERMO DE CONTRATO", "TERMO DE COOPERACAO", "NOTA TECNICA");
    private static final int VERSAO_SEGMENTACAO = 5;

    private final PublicacaoOficialRepository repository;
    private final SeparadorPublicacoesPdf separador;
    private final List<String> termosEducacao;

    public PublicacaoOficialService(
            PublicacaoOficialRepository repository,
            SeparadorPublicacoesPdf separador,
            @Value("${normaedu.diario-oficial.termos-educacao}") String termosEducacao
    ) {
        this.repository = repository;
        this.separador = separador;
        this.termosEducacao = Arrays.stream(termosEducacao.split(","))
                .map(PublicacaoOficialService::normalizar)
                .filter(termo -> !termo.isBlank())
                .toList();
    }

    @Transactional
    public int indexarSeNecessario(DocumentoOficial edicao, byte[] pdf) {
        List<PublicacaoOficial> anteriores = repository.findAllByDocumentoOficial_Id(edicao.getId());
        if (!anteriores.isEmpty() && anteriores.stream()
                .allMatch(item -> Integer.valueOf(VERSAO_SEGMENTACAO).equals(item.getVersaoSegmentacao()))) {
            return 0;
        }
        Map<String, PublicacaoOficial> revisadas = anteriores.stream()
                .filter(item -> item.getAnalisadoEm() != null)
                .collect(java.util.stream.Collectors.toMap(
                        item -> chave(item.getTitulo(), item.getPaginaInicial()), Function.identity(), (a, b) -> a));
        repository.deleteAllByDocumentoOficial_Id(edicao.getId());
        List<SeparadorPublicacoesPdf.PublicacaoSeparada> separadas = separador.separar(pdf);
        for (var separada : separadas) {
            PublicacaoOficial publicacao = new PublicacaoOficial();
            publicacao.setDocumentoOficial(edicao);
            publicacao.setTitulo(cortar(separada.titulo(), 2000));
            publicacao.setTipo(cortar(separada.tipo(), 80));
            publicacao.setNumero(extrairNumero(separada.titulo()));
            publicacao.setPaginaInicial(separada.paginaInicial());
            publicacao.setPaginaFinal(separada.paginaFinal());
            publicacao.setTextoIntegral(separada.texto());
            publicacao.setStatus(classificar(separada.titulo(), separada.texto()));
            publicacao.setVersaoSegmentacao(VERSAO_SEGMENTACAO);
            PublicacaoOficial revisada = revisadas.get(chave(separada.titulo(), separada.paginaInicial()));
            if (revisada != null) {
                publicacao.setStatus(revisada.getStatus());
                publicacao.setAnalisadoEm(revisada.getAnalisadoEm());
            }
            repository.save(publicacao);
        }
        return separadas.size();
    }

    @Transactional(readOnly = true)
    public List<PublicacaoOficialResponse> listar() {
        return repository.findAll().stream()
                .sorted(Comparator
                        .comparing((PublicacaoOficial item) -> item.getDocumentoOficial().getDataPublicacao())
                        .thenComparing(item -> item.getDocumentoOficial().getNumeroEdicao(),
                                Comparator.nullsLast(String::compareTo))
                        .thenComparing(PublicacaoOficial::getPaginaInicial)
                        .reversed())
                .map(PublicacaoOficialResponse::from)
                .toList();
    }

    public PublicacaoOficialResponse revisar(Long id, StatusPublicacaoOficial status) {
        if (status == null) {
            throw new IllegalArgumentException("O status da publicação é obrigatório");
        }
        PublicacaoOficial publicacao = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Publicação oficial não encontrada: " + id));
        publicacao.setStatus(status);
        publicacao.setAnalisadoEm(LocalDateTime.now());
        return PublicacaoOficialResponse.from(repository.save(publicacao));
    }

    private StatusPublicacaoOficial classificar(String titulo, String texto) {
        String material = normalizar(titulo + " " + texto);
        if (TERMOS_EXPLICITOS.stream().anyMatch(material::contains)) {
            return StatusPublicacaoOficial.RELACIONADO_EDUCACAO;
        }
        if (termosEducacao.stream().anyMatch(material::contains)) {
            return StatusPublicacaoOficial.PENDENTE_ANALISE;
        }
        return StatusPublicacaoOficial.OUTRO_ASSUNTO;
    }

    private String extrairNumero(String titulo) {
        Matcher matcher = NUMERO.matcher(titulo);
        return matcher.find() ? matcher.group() : null;
    }

    private java.util.Optional<String> identificarTipo(String titulo) {
        String texto = normalizar(titulo);
        return TIPOS.stream().filter(tipo -> texto.startsWith(normalizar(tipo))).findFirst();
    }

    private String chave(String titulo, Integer pagina) {
        return normalizar(titulo) + "|" + pagina;
    }

    private static String cortar(String valor, int maximo) {
        return valor.length() > maximo ? valor.substring(0, maximo) : valor;
    }

    private static String normalizar(String valor) {
        return Normalizer.normalize(valor == null ? "" : valor, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
