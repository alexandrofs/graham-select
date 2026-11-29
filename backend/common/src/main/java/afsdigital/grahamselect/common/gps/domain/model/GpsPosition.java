package afsdigital.grahamselect.common.gps.domain.model;

import afsdigital.grahamselect.common.gps.domain.exceptions.GpsValidationException;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * Posição de custódia e cotação de mercado para um ativo no GPS de Aporte.
 */
@Builder
public record GpsPosition(
        String ticker,
        BigDecimal currentValue,
        BigDecimal unitPrice,
        boolean quotedOnExchange,
        BigDecimal lpa,
        BigDecimal vpa,
        boolean fundamentalsStale
) {
    public GpsPosition {
        if (ticker == null || ticker.isBlank()) {
            throw new GpsValidationException("Ticker da posição não pode ser nulo ou em branco.");
        }
        ticker = ticker.trim().toUpperCase(Locale.ROOT);
        if (currentValue == null) {
            currentValue = BigDecimal.ZERO;
        } else if (currentValue.compareTo(BigDecimal.ZERO) < 0) {
            throw new GpsValidationException("Valor atual da posição não pode ser negativo para o ativo: " + ticker);
        }
        if (unitPrice != null && unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new GpsValidationException("Cotação unitária não pode ser negativa para o ativo: " + ticker);
        }
    }
}
