package com.lisarios.normaedu.dto.response;

import java.time.LocalDateTime;

public record ResultadoColetaDiarioOficialResponse(
        int publicacoesConsultadas,
        int publicacoesRelacionadasEducacao,
        int novasPublicacoes,
        LocalDateTime coletadoEm
) {
}
