package com.lisarios.normaedu.dto.request;

import com.lisarios.normaedu.domain.enums.StatusPublicacaoOficial;
import jakarta.validation.constraints.NotNull;

public record RevisaoPublicacaoOficialRequest(
        @NotNull(message = "O status da publicação é obrigatório")
        StatusPublicacaoOficial status
) {
}
