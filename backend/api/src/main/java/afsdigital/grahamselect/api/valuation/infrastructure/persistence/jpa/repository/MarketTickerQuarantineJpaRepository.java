package afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository;

import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities.MarketTickerQuarantineEntity;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MarketTickerQuarantineJpaRepository extends JpaRepository<MarketTickerQuarantineEntity, Long> {

    Optional<MarketTickerQuarantineEntity> findByTickerIgnoreCase(String ticker);

    List<MarketTickerQuarantineEntity> findByTickerInAndStatus(Collection<String> tickers, MarketQuarantineStatus status);

    boolean existsByTickerIgnoreCaseAndStatus(String ticker, MarketQuarantineStatus status);
}
