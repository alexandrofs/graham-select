package afsdigital.grahamselect.common.gps.application.usecase;

import afsdigital.grahamselect.common.cerrado.application.service.CerradoAssetGradeService;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoAssetGradeService.CerradoAllocationSnapshot;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAssetAllocation;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoMacroClassSummary;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.domain.entities.ValuationCompletedEvent;
import afsdigital.grahamselect.common.gps.application.dto.ContributionGpsOutput;
import afsdigital.grahamselect.common.gps.application.dto.ContributionGpsOutput.MacroClassAggregate;
import afsdigital.grahamselect.common.gps.application.repository.GpsFundamentalsPort;
import afsdigital.grahamselect.common.gps.application.repository.GpsFundamentalsPort.GpsFundamentals;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsLine;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsResult;
import afsdigital.grahamselect.common.gps.domain.model.GpsPosition;
import afsdigital.grahamselect.common.gps.domain.service.ContributionGpsSimulator;
import afsdigital.grahamselect.common.portfolio.application.dto.CustodyPositionDTO;
import afsdigital.grahamselect.common.portfolio.application.usecase.PortfolioTagFilterSupport;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Orquestra a simulacao do GPS de Aporte: metas do Cerrado, custodia, cotacoes, fundamentos de Graham
 * e motor stateless. Nenhuma simulacao e persistida.
 */
@Slf4j
public class SimulateContributionGpsUseCase {

    private static final int OUTPUT_SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;
    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(OUTPUT_SCALE, ROUNDING);
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final Set<MacroClass> QUOTED_CLASSES = Set.of(MacroClass.ACOES_BR, MacroClass.FIIS, MacroClass.INTERNACIONAL);

    private final CerradoAssetGradeService cerradoAssetGradeService;
    private final GpsFundamentalsPort fundamentalsPort;
    private final ContributionGpsSimulator simulator;

    public SimulateContributionGpsUseCase(
            CerradoAssetGradeService cerradoAssetGradeService,
            GpsFundamentalsPort fundamentalsPort,
            ContributionGpsSimulator simulator
    ) {
        this.cerradoAssetGradeService = Objects.requireNonNull(cerradoAssetGradeService);
        this.fundamentalsPort = Objects.requireNonNull(fundamentalsPort);
        this.simulator = Objects.requireNonNull(simulator);
    }

    public ContributionGpsOutput execute(Long userId, BigDecimal amount) {
        CerradoAllocationSnapshot snapshot = cerradoAssetGradeService.resolveAllocation(userId);
        Map<String, CerradoAssetAllocation> assetByTicker = new HashMap<>();
        for (CerradoAssetAllocation asset : snapshot.result().allocations()) {
            assetByTicker.put(asset.ticker().trim().toUpperCase(Locale.ROOT), asset);
        }

        List<String> equityTickers = assetByTicker.values().stream()
                .filter(a -> a.macroClass() == MacroClass.ACOES_BR)
                .map(a -> PortfolioTagFilterSupport.stripFractionalSuffix(a.ticker().trim().toUpperCase(Locale.ROOT)))
                .distinct()
                .toList();
        Map<String, GpsFundamentals> fundamentals = equityTickers.isEmpty()
                ? Map.of()
                : fundamentalsPort.findLatestByTickers(equityTickers);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        List<GpsPosition> positions = new ArrayList<>();
        for (CustodyPositionDTO custody : snapshot.custody()) {
            if (custody == null || custody.ticker() == null || custody.ticker().isBlank()) {
                continue;
            }
            String ticker = custody.ticker().trim().toUpperCase(Locale.ROOT);
            CerradoAssetAllocation asset = assetByTicker.get(ticker);
            boolean quoted = asset != null
                    && QUOTED_CLASSES.contains(asset.macroClass())
                    && !ticker.startsWith("TESOURO");
            // Somente ativos cotados em bolsa dependem de cotação de mercado; Renda Fixa/Cripto usam o preço da custódia.
            boolean fallback = quoted && custody.priceFallback();
            if (fallback) {
                log.warn("GPS: cotacao de mercado indisponivel para ticker={}; ativo excluido da alocacao", ticker);
            }
            GpsFundamentals f = fundamentals.get(PortfolioTagFilterSupport.stripFractionalSuffix(ticker));
            boolean stale = f != null && isStale(f.calculationDate(), today);
            positions.add(GpsPosition.builder()
                    .ticker(ticker)
                    .currentValue(custody.marketValue())
                    .unitPrice(fallback ? null : custody.currentPrice())
                    .quotedOnExchange(quoted)
                    .lpa(f != null && !stale ? f.lpa() : null)
                    .vpa(f != null && !stale ? f.vpa() : null)
                    .fundamentalsStale(stale)
                    .build());
        }

        ContributionGpsResult result = simulator.simulate(
                amount,
                snapshot.result(),
                positions,
                snapshot.preferences().getGrahamMultiplier()
        );
        log.info("GPS simulado userId={}, ativos={}, linhas={}", userId, positions.size(), result.lines().size());

        return new ContributionGpsOutput(
                result,
                aggregateByMacroClass(snapshot, positions, result),
                ContributionGpsOutput.GPS_CVM_DISCLAIMER
        );
    }

    private static boolean isStale(LocalDate calculationDate, LocalDate today) {
        return calculationDate == null
                || ChronoUnit.DAYS.between(calculationDate, today) > ValuationCompletedEvent.STALE_DATA_THRESHOLD_DAYS;
    }

    private List<MacroClassAggregate> aggregateByMacroClass(
            CerradoAllocationSnapshot snapshot,
            List<GpsPosition> positions,
            ContributionGpsResult result
    ) {
        Map<String, BigDecimal> valueByTicker = positions.stream()
                .collect(Collectors.toMap(GpsPosition::ticker, GpsPosition::currentValue, BigDecimal::add));
        Map<MacroClass, BigDecimal> allocatedByClass = new EnumMap<>(MacroClass.class);
        for (ContributionGpsLine line : result.lines()) {
            allocatedByClass.merge(line.macroClass(), line.allocatedAmount(), BigDecimal::add);
        }

        List<MacroClassAggregate> aggregates = new ArrayList<>();
        for (MacroClass macroClass : MacroClass.values()) {
            CerradoMacroClassSummary summary = snapshot.result().macroClasses().get(macroClass);
            BigDecimal target = summary != null && summary.targetPct() != null ? summary.targetPct() : ZERO_2;
            BigDecimal current = ZERO_2;
            if (summary != null) {
                for (CerradoAssetAllocation asset : summary.assets()) {
                    current = current.add(valueByTicker.getOrDefault(
                            asset.ticker().trim().toUpperCase(Locale.ROOT), BigDecimal.ZERO));
                }
            }
            current = current.setScale(OUTPUT_SCALE, ROUNDING);
            BigDecimal allocated = allocatedByClass.getOrDefault(macroClass, ZERO_2).setScale(OUTPUT_SCALE, ROUNDING);
            aggregates.add(MacroClassAggregate.builder()
                    .macroClass(macroClass)
                    .targetPct(target)
                    .currentValue(current)
                    .allocatedAmount(allocated)
                    .preContributionPct(pct(current, result.currentPortfolioValue()))
                    .postContributionPct(pct(current.add(allocated), result.projectedPortfolioValue()))
                    .build());
        }
        return aggregates;
    }

    private static BigDecimal pct(BigDecimal part, BigDecimal total) {
        if (total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            return ZERO_2;
        }
        return part.multiply(ONE_HUNDRED).divide(total, OUTPUT_SCALE, ROUNDING);
    }
}
