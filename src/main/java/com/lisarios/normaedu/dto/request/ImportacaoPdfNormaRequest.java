package com.lisarios.normaedu.dto.request;

import jakarta.validation.constraints.NotBlank;

public record ImportacaoPdfNormaRequest(
        @NotBlank(message = "O link do Diário Oficial é obrigatório")
        String url
) {
}
