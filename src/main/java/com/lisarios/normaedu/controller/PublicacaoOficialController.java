package com.lisarios.normaedu.controller;

import com.lisarios.normaedu.domain.enums.StatusPublicacaoOficial;
import com.lisarios.normaedu.dto.request.RevisaoPublicacaoOficialRequest;
import com.lisarios.normaedu.dto.response.PublicacaoOficialResponse;
import com.lisarios.normaedu.service.PublicacaoOficialService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/publicacoes-oficiais")
public class PublicacaoOficialController {
    private final PublicacaoOficialService service;

    public PublicacaoOficialController(PublicacaoOficialService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<PublicacaoOficialResponse>> listar() {
        return ResponseEntity.ok(service.listar());
    }

    @PatchMapping("/{id}/revisao")
    public ResponseEntity<PublicacaoOficialResponse> revisar(
            @PathVariable Long id, @Valid @RequestBody RevisaoPublicacaoOficialRequest request) {
        return ResponseEntity.ok(service.revisar(id, request.status()));
    }
}
