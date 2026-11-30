package com.lisarios.normaedu.repository;

import com.lisarios.normaedu.domain.entity.DocumentoOficial;
import com.lisarios.normaedu.domain.enums.StatusDocumentoOficial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentoOficialRepository extends JpaRepository<DocumentoOficial, Long> {

    boolean existsByChaveOrigem(String chaveOrigem);

    Optional<DocumentoOficial> findByChaveOrigem(String chaveOrigem);

    List<DocumentoOficial> findAllByOrderByDataPublicacaoDescNumeroEdicaoDesc();

    List<DocumentoOficial> findAllByStatus(StatusDocumentoOficial status);

    Optional<DocumentoOficial> findById(Long id);
}
