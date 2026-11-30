package com.lisarios.normaedu.repository;

import com.lisarios.normaedu.domain.entity.PublicacaoOficial;
import com.lisarios.normaedu.domain.enums.StatusPublicacaoOficial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PublicacaoOficialRepository extends JpaRepository<PublicacaoOficial, Long> {

    boolean existsByDocumentoOficialId(Long documentoOficialId);

    List<PublicacaoOficial> findAllByStatus(StatusPublicacaoOficial status);

    List<PublicacaoOficial> findAllByDocumentoOficial_Id(Long documentoOficialId);

    void deleteAllByDocumentoOficial_Id(Long documentoOficialId);
}
