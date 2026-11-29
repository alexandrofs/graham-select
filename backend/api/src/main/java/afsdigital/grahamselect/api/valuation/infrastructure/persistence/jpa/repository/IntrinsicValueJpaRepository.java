package afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository;

import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities.IntrinsicValueEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface IntrinsicValueJpaRepository extends JpaRepository<IntrinsicValueEntity, String> {

    @Query("SELECT c.ticker, iv.eps, iv.bvps, iv.calculationDate "
            + "FROM IntrinsicValueEntity iv, CompanyEntity c "
            + "WHERE c.id = iv.companyId AND c.ticker IN :tickers "
            + "AND iv.calculationDate = (SELECT MAX(i2.calculationDate) FROM IntrinsicValueEntity i2 WHERE i2.companyId = iv.companyId)")
    List<Object[]> findLatestFundamentalsByTickers(@Param("tickers") Collection<String> tickers);
}
