package com.lisarios.normaedu.domain.entity;

import com.lisarios.normaedu.domain.enums.StatusPublicacaoOficial;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "publicacoes_oficiais")
@Getter
@Setter
@NoArgsConstructor
public class PublicacaoOficial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "documento_oficial_id", nullable = false)
    private DocumentoOficial documentoOficial;

    @Column(nullable = false, length = 2000)
    private String titulo;

    @Column(nullable = false, length = 80)
    private String tipo;

    @Column(length = 40)
    private String numero;

    @Column(name = "pagina_inicial", nullable = false)
    private Integer paginaInicial;

    @Column(name = "pagina_final", nullable = false)
    private Integer paginaFinal;

    @Lob
    @Column(name = "texto_integral")
    private String textoIntegral;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusPublicacaoOficial status;

    @Column(name = "analisado_em")
    private LocalDateTime analisadoEm;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "versao_segmentacao")
    private Integer versaoSegmentacao;

    @PrePersist
    protected void prePersist() {
        if (criadoEm == null) criadoEm = LocalDateTime.now();
        if (status == null) status = StatusPublicacaoOficial.OUTRO_ASSUNTO;
    }
}
