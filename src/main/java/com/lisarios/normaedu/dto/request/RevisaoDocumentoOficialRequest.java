package com.lisarios.normaedu.dto.request;

import com.lisarios.normaedu.domain.enums.StatusDocumentoOficial;
import jakarta.validation.constraints.NotNull;

public record RevisaoDocumentoOficialRequest(
        @NotNull StatusDocumentoOficial status
) {
}
