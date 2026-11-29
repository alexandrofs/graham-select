package afsdigital.grahamselect.api.ai.application;

import afsdigital.grahamselect.common.ai.application.dto.AiLocalMetricsDto;
import afsdigital.grahamselect.common.ai.domain.model.RawPortfolioPosition;
import afsdigital.grahamselect.common.ai.domain.model.RawPortfolioSnapshot;
import afsdigital.grahamselect.common.cerrado.application.repository.CerradoPreferencesPort;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoAssetGradeService;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoGradesSnapshot;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoPreferences;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.portfolio.application.dto.CustodyPositionDTO;
import afsdigital.grahamselect.common.portfolio.application.usecase.GetCustodyPositionsUseCase;
import afsdigital.grahamselect.common.user.domain.entities.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Consolidates the deterministic Kerno AI input for a user: the unsanitized
 * {@link RawPortfolioSnapshot} (custody positions + Cerrado grades + macro-class targets)
 * and the local BRL metrics ({@link AiLocalMetricsDto}) rendered only as UI badges.
 * All arithmetic uses {@link BigDecimal} with {@link RoundingMode#HALF_EVEN}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiPortfolioSnapshotAssembler {

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final int WEIGHT_SCALE = 4;
    private static final int MONEY_SCALE = 2;
    private static final int GRADE_SCALE = 1;

    private final GetCustodyPositionsUseCase getCustodyPositionsUseCase;
    private final CerradoAssetGradeService cerradoAssetGradeService;
    private final CerradoPreferencesPort cerradoPreferencesPort;

    public AssembledPortfolio assemble(User user) {
        Long userId = user.getId();
        String googleSub = user.getGoogleSub();

        List<CustodyPositionDTO> custody = (googleSub == null || googleSub.isBlank())
                ? List.of()
                : Optional.ofNullable(getCustodyPositionsUseCase.execute(googleSub)).orElse(List.of());

        Map<String, BigDecimal> marketValueByTicker = new LinkedHashMap<>();
        Map<String, BigDecimal> quantityByTicker = new HashMap<>();
        for (CustodyPositionDTO position : custody) {
            if (position == null || position.ticker() == null || position.ticker().isBlank()) {
                continue;
            }
            BigDecimal marketValue = nonNegative(position.marketValue());
            if (marketValue.signum() <= 0) {
                continue;
            }
            String ticker = normalize(position.ticker());
            marketValueByTicker.merge(ticker, marketValue, BigDecimal::add);
            quantityByTicker.merge(ticker, nonNegative(position.quantity()), BigDecimal::add);
        }

        Map<MacroClass, BigDecimal> targets = resolveTargets(userId);
        BigDecimal totalNetWorth = marketValueByTicker.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (marketValueByTicker.isEmpty() || totalNetWorth.signum() <= 0) {
            RawPortfolioSnapshot empty = RawPortfolioSnapshot.builder()
                    .userId(userId)
                    .totalNetWorthBrl(BigDecimal.ZERO)
                    .positions(List.of())
                    .targetAllocationsPercent(targets)
                    .build();
            return new AssembledPortfolio(empty, AiLocalMetricsDto.empty());
        }

        Map<String, CerradoGradesSnapshot.CerradoGradeItem> gradeByTicker = new HashMap<>();
        CerradoGradesSnapshot grades = cerradoAssetGradeService.getGrades(userId);
        if (grades != null) {
            for (CerradoGradesSnapshot.CerradoGradeItem item : grades.items()) {
                if (item != null && item.ticker() != null) {
                    gradeByTicker.put(normalize(item.ticker()), item);
                }
            }
        }

        List<RawPortfolioPosition> positions = new ArrayList<>(marketValueByTicker.size());
        BigDecimal gradedValue = BigDecimal.ZERO;
        BigDecimal gradeWeightedSum = BigDecimal.ZERO;
        BigDecimal quarantineValue = BigDecimal.ZERO;

        for (Map.Entry<String, BigDecimal> entry : marketValueByTicker.entrySet()) {
            CerradoGradesSnapshot.CerradoGradeItem grade = gradeByTicker.get(entry.getKey());
            if (grade == null || grade.macroClass() == null) {
                log.warn("Kerno AI snapshot skipping position without Cerrado classification userId={} ticker={}",
                        userId, entry.getKey());
                continue;
            }
            BigDecimal marketValue = entry.getValue();
            BigDecimal weightPercent = clampPercent(
                    marketValue.multiply(ONE_HUNDRED).divide(totalNetWorth, WEIGHT_SCALE, RoundingMode.HALF_EVEN)
            );
            Integer qualityGrade = isValidGrade(grade.qualityGrade()) ? grade.qualityGrade() : null;

            positions.add(RawPortfolioPosition.builder()
                    .rawTicker(entry.getKey())
                    .macroClass(grade.macroClass())
                    .subClass(grade.subClass())
                    .quantity(quantityByTicker.getOrDefault(entry.getKey(), BigDecimal.ZERO))
                    .weightPercent(weightPercent)
                    .marketValueBrl(marketValue)
                    .qualityGrade(qualityGrade)
                    .quarantineCorporateEvent(grade.quarantineCorporateEvent())
                    .build());

            if (qualityGrade != null) {
                gradedValue = gradedValue.add(marketValue);
                gradeWeightedSum = gradeWeightedSum.add(marketValue.multiply(BigDecimal.valueOf(qualityGrade)));
            }
            if (grade.quarantined()) {
                quarantineValue = quarantineValue.add(marketValue);
            }
        }

        BigDecimal weightedAverageGrade = gradedValue.signum() > 0
                ? gradeWeightedSum.divide(gradedValue, GRADE_SCALE, RoundingMode.HALF_EVEN)
                : null;

        RawPortfolioSnapshot raw = RawPortfolioSnapshot.builder()
                .userId(userId)
                .totalNetWorthBrl(totalNetWorth)
                .positions(positions)
                .targetAllocationsPercent(targets)
                .build();

        AiLocalMetricsDto metrics = new AiLocalMetricsDto(
                totalNetWorth.setScale(MONEY_SCALE, RoundingMode.HALF_EVEN),
                marketValueByTicker.size(),
                weightedAverageGrade,
                quarantineValue.setScale(MONEY_SCALE, RoundingMode.HALF_EVEN),
                true
        );
        return new AssembledPortfolio(raw, metrics);
    }

    private Map<MacroClass, BigDecimal> resolveTargets(Long userId) {
        Map<MacroClass, BigDecimal> targets = new EnumMap<>(MacroClass.class);
        Optional<CerradoPreferences> preferences = cerradoPreferencesPort.findByUserId(userId);
        if (preferences.isEmpty()) {
            return targets;
        }
        CerradoPreferences prefs = preferences.get();
        putTarget(targets, MacroClass.ACOES_BR, prefs.getTargetAcoesBr());
        putTarget(targets, MacroClass.FIIS, prefs.getTargetFiis());
        putTarget(targets, MacroClass.RENDA_FIXA, prefs.getTargetRendaFixa());
        putTarget(targets, MacroClass.INTERNACIONAL, prefs.getTargetInternacional());
        putTarget(targets, MacroClass.CRIPTO, prefs.getTargetCripto());
        return targets;
    }

    private static void putTarget(Map<MacroClass, BigDecimal> targets, MacroClass macroClass, BigDecimal value) {
        targets.put(macroClass, clampPercent(nonNegative(value)));
    }

    private static boolean isValidGrade(int grade) {
        return grade >= 1 && grade <= 10;
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        if (value == null || value.signum() < 0) {
            return BigDecimal.ZERO;
        }
        return value;
    }

    private static BigDecimal clampPercent(BigDecimal value) {
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return value.compareTo(ONE_HUNDRED) > 0 ? ONE_HUNDRED : value;
    }

    private static String normalize(String ticker) {
        return ticker.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Raw (unsanitized) snapshot paired with its deterministic local metrics.
     */
    public record AssembledPortfolio(RawPortfolioSnapshot rawSnapshot, AiLocalMetricsDto localMetrics) {
    }
}
