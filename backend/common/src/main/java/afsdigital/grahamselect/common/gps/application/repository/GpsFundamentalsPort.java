package afsdigital.grahamselect.common.gps.application.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;

/**
 * Port de leitura em lote dos fundamentos de Graham (LPA/VPA) mais recentes por ticker.
 */
public interface GpsFundamentalsPort {

    /**
     * @param tickers tickers normalizados (maiusculos)
     * @return mapa ticker -> ultimo fundamento disponivel; tickers sem valuation ficam ausentes
     */
    Map<String, GpsFundamentals> findLatestByTickers(Collection<String> tickers);

    record GpsFundamentals(String ticker, BigDecimal lpa, BigDecimal vpa, LocalDate calculationDate) {
    }
}
