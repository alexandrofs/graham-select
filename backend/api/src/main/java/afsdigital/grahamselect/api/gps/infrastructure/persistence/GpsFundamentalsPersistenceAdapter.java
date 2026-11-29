package afsdigital.grahamselect.api.gps.infrastructure.persistence;

import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository.IntrinsicValueJpaRepository;
import afsdigital.grahamselect.common.gps.application.repository.GpsFundamentalsPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class GpsFundamentalsPersistenceAdapter implements GpsFundamentalsPort {

    private final IntrinsicValueJpaRepository intrinsicValueJpaRepository;

    @Override
    public Map<String, GpsFundamentals> findLatestByTickers(Collection<String> tickers) {
        if (tickers == null || tickers.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = intrinsicValueJpaRepository.findLatestFundamentalsByTickers(tickers);
        Map<String, GpsFundamentals> result = new HashMap<>();
        for (Object[] row : rows) {
            String ticker = ((String) row[0]).trim().toUpperCase(Locale.ROOT);
            result.putIfAbsent(ticker, new GpsFundamentals(
                    ticker,
                    (BigDecimal) row[1],
                    (BigDecimal) row[2],
                    (LocalDate) row[3]
            ));
        }
        return result;
    }
}
