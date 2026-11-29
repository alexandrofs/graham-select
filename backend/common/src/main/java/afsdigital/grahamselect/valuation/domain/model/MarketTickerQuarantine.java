package afsdigital.grahamselect.valuation.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class MarketTickerQuarantine {

    private Long id;
    private String ticker;
    private MarketQuarantineStatus status;
    private BigDecimal frozenPrice;
    private BigDecimal anomalousPrice;
    private BigDecimal variationPercent;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime overriddenAt;
    private Long overriddenByUserId;

    public boolean isQuarantined() {
        return status == MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO;
    }
}
