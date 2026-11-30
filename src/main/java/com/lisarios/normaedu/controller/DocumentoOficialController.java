package com.lisarios.normaedu.controller;

import com.lisarios.normaedu.domain.enums.StatusDocumentoOficial;
import com.lisarios.normaedu.dto.request.RevisaoDocumentoOficialRequest;
import com.lisarios.normaedu.dto.response.DocumentoOficialResponse;
import com.lisarios.normaedu.dto.response.ResultadoColetaDiarioOficialResponse;
import com.lisarios.normaedu.service.DocumentoOficialService;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@RestController
@RequestMapping("/api/v1/documentos-oficiais")
public class DocumentoOficialController {

    private final DocumentoOficialService documentoOficialService;

    public DocumentoOficialController(DocumentoOficialService documentoOficialService) {
        this.documentoOficialService = documentoOficialService;
    }

    @PostMapping("/coletar")
    public ResponseEntity<ResultadoColetaDiarioOficialResponse> coletar() {
        return ResponseEntity.ok(documentoOficialService.coletar());
    }

    @GetMapping
    public ResponseEntity<List<DocumentoOficialResponse>> listar() {
        return ResponseEntity.ok(documentoOficialService.listar());
    }

    @GetMapping("/{id}/arquivo")
    public ResponseEntity<Resource> baixarArquivo(@PathVariable Long id) {
        Path arquivo = documentoOficialService.localizarArquivo(id);
        if (!Files.isRegularFile(arquivo) || !Files.isReadable(arquivo)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("documento-oficial-" + id + ".pdf").build().toString())
                .body(new FileSystemResource(arquivo));
    }

    @PatchMapping("/{id}/revisao")
    public ResponseEntity<DocumentoOficialResponse> revisar(
            @PathVariable Long id,
            @Valid @RequestBody RevisaoDocumentoOficialRequest request
    ) {
        StatusDocumentoOficial status = request.status();
        return ResponseEntity.ok(documentoOficialService.revisar(id, status));
    }
}
