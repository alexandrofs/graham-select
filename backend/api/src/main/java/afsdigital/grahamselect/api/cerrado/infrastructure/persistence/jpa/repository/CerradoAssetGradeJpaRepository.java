package afsdigital.grahamselect.api.cerrado.infrastructure.persistence.jpa.repository;

import afsdigital.grahamselect.api.cerrado.infrastructure.persistence.jpa.entities.CerradoAssetGradeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface CerradoAssetGradeJpaRepository extends JpaRepository<CerradoAssetGradeEntity, Long> {

    List<CerradoAssetGradeEntity> findAllByUserId(Long userId);

    Optional<CerradoAssetGradeEntity> findByUserIdAndTicker(Long userId, String ticker);

    void deleteByUserId(Long userId);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE CerradoAssetGradeEntity g SET g.quarantineCorporateEvent = :quarantine, g.updatedAt = :now WHERE UPPER(g.ticker) = UPPER(:ticker)")
    int updateCorporateQuarantineByTicker(
            @Param("ticker") String ticker,
            @Param("quarantine") boolean quarantine,
            @Param("now") LocalDateTime now
    );
}
