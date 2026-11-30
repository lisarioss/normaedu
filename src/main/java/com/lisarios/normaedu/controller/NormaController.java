package com.lisarios.normaedu.controller;

import com.lisarios.normaedu.domain.entity.Norma;
import com.lisarios.normaedu.domain.enums.StatusNorma;
import com.lisarios.normaedu.domain.enums.TipoNorma;
import com.lisarios.normaedu.dto.request.NormaRequest;
import com.lisarios.normaedu.dto.request.ImportacaoPdfNormaRequest;
import com.lisarios.normaedu.dto.response.HistoricoNormaResponse;
import com.lisarios.normaedu.dto.response.NormaResponse;
import com.lisarios.normaedu.mapper.NormaMapper;
import com.lisarios.normaedu.service.NormaService;
import com.lisarios.normaedu.service.RelacaoNormaService;
import com.lisarios.normaedu.dto.response.ProcessamentoNormaPdfResponse;
import com.lisarios.normaedu.service.ProcessamentoNormaService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ContentDisposition;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.List;

@RestController
@RequestMapping("/api/v1/normas")
public class NormaController {

    private final NormaService normaService;
    private final RelacaoNormaService relacaoNormaService;
    private final ProcessamentoNormaService processamentoNormaService;
    
    public NormaController(
            NormaService normaService,
            RelacaoNormaService relacaoNormaService,
            ProcessamentoNormaService processamentoNormaService
    ) {
        this.normaService = normaService;
        this.relacaoNormaService = relacaoNormaService;
        this.processamentoNormaService = processamentoNormaService;
    }

    @PostMapping("/orgao/{orgaoId}")
    public ResponseEntity<NormaResponse> criar(
            @PathVariable Long orgaoId,
            @Valid @RequestBody NormaRequest request
    ) {
        Norma norma = NormaMapper.toEntity(request);
        Norma salva = normaService.criar(orgaoId, norma);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(NormaMapper.toResponse(salva));
    }

    @GetMapping
    public ResponseEntity<List<NormaResponse>> listarTodas() {
        List<NormaResponse> normas =
                normaService.listarTodas()
                        .stream()
                        .map(NormaMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(normas);
    }

    @GetMapping("/{id}")
    public ResponseEntity<NormaResponse> buscarPorId(
            @PathVariable Long id
    ) {
        Norma norma = normaService.buscarPorId(id);

        return ResponseEntity.ok(
                NormaMapper.toResponse(norma)
        );
    }

    @GetMapping("/orgao/{orgaoId}")
    public ResponseEntity<List<NormaResponse>> listarPorOrgao(
            @PathVariable Long orgaoId
    ) {
        List<NormaResponse> normas =
                normaService.listarPorOrgao(orgaoId)
                        .stream()
                        .map(NormaMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(normas);
    }

    @GetMapping("/orgao/{orgaoId}/status/{status}")
    public ResponseEntity<List<NormaResponse>> listarPorOrgaoEStatus(
            @PathVariable Long orgaoId,
            @PathVariable StatusNorma status
    ) {
        List<NormaResponse> normas =
                normaService.listarPorOrgaoEStatus(
                        orgaoId,
                        status
                )
                        .stream()
                        .map(NormaMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(normas);
    }

    @PostMapping("/{normaId}/assuntos/{assuntoId}")
    public ResponseEntity<NormaResponse> adicionarAssunto(
            @PathVariable Long normaId,
            @PathVariable Long assuntoId
    ) {
        Norma norma = normaService.adicionarAssunto(
                normaId,
                assuntoId
        );

        return ResponseEntity.ok(
                NormaMapper.toResponse(norma)
        );
    }

    @GetMapping("/assunto/{assuntoId}")
    public ResponseEntity<List<NormaResponse>> listarPorAssunto(
            @PathVariable Long assuntoId
    ) {
        List<NormaResponse> normas =
                normaService.listarPorAssunto(assuntoId)
                        .stream()
                        .map(NormaMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(normas);
    }

    @PostMapping("/{normaId}/objetos/{objetoId}")
    public ResponseEntity<NormaResponse> adicionarObjeto(
            @PathVariable Long normaId,
            @PathVariable Long objetoId
    ) {
        Norma norma = normaService.adicionarObjeto(
                normaId,
                objetoId
        );

        return ResponseEntity.ok(
                NormaMapper.toResponse(norma)
        );
    }

    @GetMapping("/objeto/{objetoId}")
    public ResponseEntity<List<NormaResponse>> listarPorObjeto(
            @PathVariable Long objetoId
    ) {
        List<NormaResponse> normas =
                normaService.listarPorObjeto(objetoId)
                        .stream()
                        .map(NormaMapper::toResponse)
                        .toList();

        return ResponseEntity.ok(normas);
    }

    @GetMapping("/{id}/historico")
    public ResponseEntity<HistoricoNormaResponse> buscarHistorico(
            @PathVariable Long id
    ) {
        HistoricoNormaResponse historico =
                relacaoNormaService.montarHistorico(id);

        return ResponseEntity.ok(historico);
    }

    @GetMapping("/busca")
        public ResponseEntity<List<NormaResponse>> buscar(
                @RequestParam(required = false) String termo,
                @RequestParam(required = false) Integer ano,
                @RequestParam(required = false) TipoNorma tipo,
                @RequestParam(required = false) StatusNorma status,
                @RequestParam(required = false) Long orgaoId
        ) {
        List<NormaResponse> normas = normaService
                .buscar(termo, ano, tipo, status, orgaoId)
                .stream()
                .map(NormaMapper::toResponse)
                .toList();

        return ResponseEntity.ok(normas);
        }

        @PostMapping("/{normaId}/pdf")
        public ResponseEntity<ProcessamentoNormaPdfResponse> processarPdf(
                @PathVariable Long normaId,
                @RequestParam("arquivo") MultipartFile arquivo
        ) {

        ProcessamentoNormaPdfResponse response =
            processamentoNormaService.processarPdf(normaId, arquivo);

        return ResponseEntity.ok(response);
        }

        @PostMapping("/{normaId}/pdf/url")
        public ResponseEntity<ProcessamentoNormaPdfResponse> importarPdfDoDiarioOficial(
                @PathVariable Long normaId,
                @Valid @RequestBody ImportacaoPdfNormaRequest request
        ) {
            return ResponseEntity.ok(
                    processamentoNormaService.importarPdfDoDiarioOficial(normaId, request.url())
            );
        }

        @GetMapping("/{normaId}/pdf")
        public ResponseEntity<Resource> baixarPdf(@PathVariable Long normaId) {
            Path arquivo = normaService.localizarPdf(normaId);
            if (!Files.isRegularFile(arquivo) || !Files.isReadable(arquivo)) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.inline().filename("norma-" + normaId + ".pdf").build().toString())
                    .body(new FileSystemResource(arquivo));
        }
}
