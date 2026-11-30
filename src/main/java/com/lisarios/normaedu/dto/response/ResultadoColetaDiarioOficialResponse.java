package com.lisarios.normaedu.dto.response;

import java.time.LocalDateTime;
import java.util.List;

public record ResultadoColetaDiarioOficialResponse(
        int publicacoesConsultadas,
        int publicacoesRelacionadasEducacao,
        int novasPublicacoes,
        LocalDateTime coletadoEm,
        int edicoesIgnoradas,
        List<String> avisos
) {
}
