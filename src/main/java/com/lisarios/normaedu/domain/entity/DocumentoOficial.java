package com.lisarios.normaedu.domain.entity;

import com.lisarios.normaedu.domain.enums.StatusDocumentoOficial;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "documentos_oficiais", uniqueConstraints = @UniqueConstraint(
        name = "uk_documento_oficial_chave_origem", columnNames = "chave_origem"))
@Getter
@Setter
@NoArgsConstructor
public class DocumentoOficial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "numero_edicao", length = 30)
    private String numeroEdicao;

    @Column(name = "data_publicacao", nullable = false)
    private LocalDate dataPublicacao;

    @Column(nullable = false, length = 2000)
    private String titulo;

    @Column(name = "url_original", nullable = false, length = 2000)
    private String urlOriginal;

    @Column(nullable = false, length = 100)
    private String fonte;

    @Column(name = "chave_origem", nullable = false, length = 64)
    private String chaveOrigem;

    @Column(name = "hash_arquivo", length = 64)
    private String hashArquivo;

    @Column(name = "caminho_arquivo", length = 1000)
    private String caminhoArquivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusDocumentoOficial status;

    @Column(name = "coletado_em", nullable = false)
    private LocalDateTime coletadoEm;

    @Column(name = "analisado_em")
    private LocalDateTime analisadoEm;

    @PrePersist
    protected void prePersist() {
        if (coletadoEm == null) {
            coletadoEm = LocalDateTime.now();
        }
        if (status == null) {
            status = StatusDocumentoOficial.PENDENTE_ANALISE;
        }
    }
}
