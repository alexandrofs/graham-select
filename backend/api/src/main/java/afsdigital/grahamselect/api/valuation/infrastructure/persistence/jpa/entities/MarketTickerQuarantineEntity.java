package afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities;

import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tb_market_ticker_quarantine")
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class MarketTickerQuarantineEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticker", nullable = false, length = 50)
    private String ticker;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private MarketQuarantineStatus status;

    @Column(name = "frozen_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal frozenPrice;

    @Column(name = "anomalous_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal anomalousPrice;

    @Column(name = "variation_percent", nullable = false, precision = 10, scale = 4)
    private BigDecimal variationPercent;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "overridden_at")
    private LocalDateTime overriddenAt;

    @Column(name = "overridden_by_user_id")
    private Long overriddenByUserId;
}
