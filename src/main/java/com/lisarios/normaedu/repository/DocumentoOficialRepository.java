package com.lisarios.normaedu.repository;

import com.lisarios.normaedu.domain.entity.DocumentoOficial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentoOficialRepository extends JpaRepository<DocumentoOficial, Long> {

    boolean existsByChaveOrigem(String chaveOrigem);

    List<DocumentoOficial> findAllByOrderByDataPublicacaoDescNumeroEdicaoDesc();

    Optional<DocumentoOficial> findById(Long id);
}
