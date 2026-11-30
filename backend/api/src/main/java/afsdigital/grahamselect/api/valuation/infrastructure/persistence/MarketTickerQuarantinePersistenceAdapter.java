package afsdigital.grahamselect.api.valuation.infrastructure.persistence;

import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities.MarketTickerQuarantineEntity;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository.MarketTickerQuarantineJpaRepository;
import afsdigital.grahamselect.common.portfolio.application.usecase.PortfolioTagFilterSupport;
import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class MarketTickerQuarantinePersistenceAdapter implements MarketTickerQuarantinePort {

    private final MarketTickerQuarantineJpaRepository jpaRepository;

    @Override
    public Optional<MarketTickerQuarantine> findByTicker(String ticker) {
        if (ticker == null || ticker.isBlank()) {
            return Optional.empty();
        }
        String normalized = normalizeTicker(ticker);
        return jpaRepository.findByTickerIgnoreCase(normalized)
                .map(MarketTickerQuarantinePersistenceAdapter::toDomain);
    }

    @Override
    public MarketTickerQuarantine save(MarketTickerQuarantine quarantine) {
        if (quarantine == null || quarantine.getTicker() == null) {
            throw new IllegalArgumentException("MarketTickerQuarantine and ticker must not be null");
        }
        String normalized = normalizeTicker(quarantine.getTicker());

        MarketTickerQuarantineEntity entityToSave;
        Optional<MarketTickerQuarantineEntity> existingOpt = (quarantine.getId() != null)
                ? jpaRepository.findById(quarantine.getId())
                : jpaRepository.findByTickerIgnoreCase(normalized);

        if (existingOpt.isPresent()) {
            MarketTickerQuarantineEntity existing = existingOpt.get();
            existing.setTicker(normalized);
            existing.setStatus(quarantine.getStatus());
            existing.setFrozenPrice(quarantine.getFrozenPrice());
            existing.setAnomalousPrice(quarantine.getAnomalousPrice());
            existing.setVariationPercent(quarantine.getVariationPercent());
            existing.setUpdatedAt(quarantine.getUpdatedAt());
            existing.setOverriddenAt(quarantine.getOverriddenAt());
            existing.setOverriddenByUserId(quarantine.getOverriddenByUserId());
            entityToSave = existing;
        } else {
            entityToSave = toEntity(quarantine, normalized);
        }

        MarketTickerQuarantineEntity saved = jpaRepository.save(entityToSave);
        return toDomain(saved);
    }

    @Override
    public List<MarketTickerQuarantine> findActiveByTickers(Collection<String> tickers) {
        if (tickers == null || tickers.isEmpty()) {
            return List.of();
        }
        List<String> normalized = tickers.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(MarketTickerQuarantinePersistenceAdapter::normalizeTicker)
                .distinct()
                .toList();
        if (normalized.isEmpty()) {
            return List.of();
        }
        return jpaRepository.findByTickerInAndStatus(normalized, MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO)
                .stream()
                .map(MarketTickerQuarantinePersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public boolean isQuarantined(String ticker) {
        if (ticker == null || ticker.isBlank()) {
            return false;
        }
        String normalized = normalizeTicker(ticker);
        return jpaRepository.existsByTickerIgnoreCaseAndStatus(
                normalized,
                MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO
        );
    }

    private static String normalizeTicker(String ticker) {
        return PortfolioTagFilterSupport.stripFractionalSuffix(ticker).trim().toUpperCase(Locale.ROOT);
    }

    private static MarketTickerQuarantine toDomain(MarketTickerQuarantineEntity entity) {
        return MarketTickerQuarantine.builder()
                .id(entity.getId())
                .ticker(entity.getTicker())
                .status(entity.getStatus())
                .frozenPrice(entity.getFrozenPrice())
                .anomalousPrice(entity.getAnomalousPrice())
                .variationPercent(entity.getVariationPercent())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .overriddenAt(entity.getOverriddenAt())
                .overriddenByUserId(entity.getOverriddenByUserId())
                .build();
    }

    private static MarketTickerQuarantineEntity toEntity(MarketTickerQuarantine domain, String normalizedTicker) {
        return MarketTickerQuarantineEntity.builder()
                .id(domain.getId())
                .ticker(normalizedTicker)
                .status(domain.getStatus())
                .frozenPrice(domain.getFrozenPrice())
                .anomalousPrice(domain.getAnomalousPrice())
                .variationPercent(domain.getVariationPercent())
                .createdAt(domain.getCreatedAt())
                .updatedAt(domain.getUpdatedAt())
                .overriddenAt(domain.getOverriddenAt())
                .overriddenByUserId(domain.getOverriddenByUserId())
                .build();
    }
}
