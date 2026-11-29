package afsdigital.grahamselect.common.gps.domain.service;

import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAllocationResult;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAssetAllocation;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoMacroClassSummary;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.gps.domain.exceptions.GpsValidationException;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsLine;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsResult;
import afsdigital.grahamselect.common.gps.domain.model.GpsPosition;
import afsdigital.grahamselect.common.graham.domain.model.GrahamEvaluation;
import afsdigital.grahamselect.common.graham.domain.service.GrahamValuationEngine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Motor de domínio puro, stateless e determinístico para simulação do GPS de Aporte,
 * priorizando ativos por defasagem relativa, alocando cotas inteiras para ativos cotados
 * em bolsa com transbordamento (spillover) automático e categorização de saldos não alocados.
 */
public class ContributionGpsSimulator {

    private static final int INTERMEDIATE_SCALE = 4;
    private static final int OUTPUT_SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(OUTPUT_SCALE, ROUNDING);
    private static final BigDecimal ZERO_4 = BigDecimal.ZERO.setScale(INTERMEDIATE_SCALE, ROUNDING);
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.00");
    public static final String STATUS_STALE_FUNDAMENTALS = "N/A (dados desatualizados)";
    public static final BigDecimal DEFAULT_GRAHAM_MULTIPLIER = new BigDecimal("1.30");

    private final GrahamValuationEngine grahamValuationEngine;

    public ContributionGpsSimulator() {
        this(new GrahamValuationEngine());
    }

    public ContributionGpsSimulator(GrahamValuationEngine grahamValuationEngine) {
        this.grahamValuationEngine = grahamValuationEngine != null ? grahamValuationEngine : new GrahamValuationEngine();
    }

    /**
     * Executa a simulação de distribuição do aporte de forma puramente stateless,
     * utilizando o multiplicador padrão de Graham (1.30x).
     *
     * @param amount        valor do aporte X > 0 em R$
     * @param cerradoResult resultado consolidado do Diagrama do Cerrado com metas efetivas e tetos
     * @param positions     posições atuais de custódia e cotações de mercado
     * @return resultado consolidado com linhas de aporte e saldos categorizados
     */
    public ContributionGpsResult simulate(
            BigDecimal amount,
            CerradoAllocationResult cerradoResult,
            List<GpsPosition> positions
    ) {
        return simulate(amount, cerradoResult, positions, DEFAULT_GRAHAM_MULTIPLIER);
    }

    /**
     * Executa a simulação de distribuição do aporte de forma puramente stateless,
     * com multiplicador de Graham parametrizável.
     *
     * @param amount           valor do aporte X > 0 em R$
     * @param cerradoResult    resultado consolidado do Diagrama do Cerrado com metas efetivas e tetos
     * @param positions        posições atuais de custódia e cotações de mercado
     * @param grahamMultiplier multiplicador de prioridade de Graham (mínimo 1.00)
     * @return resultado consolidado com linhas de aporte e saldos categorizados
     */
    public ContributionGpsResult simulate(
            BigDecimal amount,
            CerradoAllocationResult cerradoResult,
            List<GpsPosition> positions,
            BigDecimal grahamMultiplier
    ) {
        validateInputs(amount, cerradoResult, positions, grahamMultiplier);

        Map<String, GpsPosition> positionByTicker = new HashMap<>();
        BigDecimal currentPortfolioSum = ZERO_2;

        for (GpsPosition pos : positions) {
            if (pos == null) {
                throw new GpsValidationException("Posição na custódia não pode ser nula.");
            }
            String ticker = pos.ticker();
            if (positionByTicker.put(ticker, pos) != null) {
                throw new GpsValidationException("Ticker duplicado na lista de posições: " + ticker);
            }
            currentPortfolioSum = currentPortfolioSum.add(pos.currentValue().setScale(OUTPUT_SCALE, ROUNDING));
        }

        BigDecimal pProjected = currentPortfolioSum.add(amount).setScale(OUTPUT_SCALE, ROUNDING);
        BigDecimal pIntermediate = pProjected.setScale(INTERMEDIATE_SCALE, ROUNDING);

        List<CerradoAssetAllocation> allocations = cerradoResult.allocations() == null
                ? List.of()
                : cerradoResult.allocations();

        List<Candidate> eligibleCandidates = new ArrayList<>();
        BigDecimal sumRiskProtected = ZERO_4;

        for (CerradoAssetAllocation asset : allocations) {
            if (asset == null || asset.ticker() == null || asset.ticker().isBlank()) {
                continue;
            }
            String ticker = asset.ticker().trim().toUpperCase(Locale.ROOT);
            GpsPosition pos = positionByTicker.get(ticker);

            BigDecimal valAtual4 = (pos != null && pos.currentValue() != null)
                    ? pos.currentValue().setScale(INTERMEDIATE_SCALE, ROUNDING)
                    : ZERO_4;

            BigDecimal effectivePct = asset.effectiveTargetPct() != null
                    ? asset.effectiveTargetPct()
                    : ZERO_2;

            BigDecimal targetValue4 = effectivePct
                    .multiply(pIntermediate)
                    .divide(ONE_HUNDRED, INTERMEDIATE_SCALE, ROUNDING);

            BigDecimal deficit4 = targetValue4.subtract(valAtual4);
            if (deficit4.compareTo(BigDecimal.ZERO) < 0) {
                deficit4 = ZERO_4;
            }

            BigDecimal folgaDeTeto4 = null;
            if (asset.ceilingApplied() && asset.riskCeilingPct() != null) {
                BigDecimal ceilingValue4 = asset.riskCeilingPct()
                        .multiply(pIntermediate)
                        .divide(ONE_HUNDRED, INTERMEDIATE_SCALE, ROUNDING);
                folgaDeTeto4 = ceilingValue4.subtract(valAtual4);

                BigDecimal maxFolga4 = folgaDeTeto4.compareTo(BigDecimal.ZERO) > 0 ? folgaDeTeto4 : ZERO_4;
                BigDecimal riskProtected4 = deficit4.subtract(maxFolga4);
                if (riskProtected4.compareTo(BigDecimal.ZERO) > 0) {
                    sumRiskProtected = sumRiskProtected.add(riskProtected4);
                }
            }

            boolean isQuarantined = asset.quarantined() || asset.quarantineCorporateEvent();
            boolean hasTarget = effectivePct.compareTo(BigDecimal.ZERO) > 0;
            boolean hasPrice = pos != null && pos.unitPrice() != null && pos.unitPrice().compareTo(BigDecimal.ZERO) > 0;
            boolean hasDeficit = deficit4.compareTo(BigDecimal.ZERO) > 0;
            boolean hasFolga = folgaDeTeto4 == null || folgaDeTeto4.compareTo(BigDecimal.ZERO) > 0;

            if (!isQuarantined && hasTarget && hasPrice && hasDeficit && hasFolga) {
                GrahamEvaluation grahamEval;
                boolean bonusApplied = false;
                BigDecimal appliedMultiplier = BigDecimal.ONE.setScale(INTERMEDIATE_SCALE, ROUNDING);

                if (asset.macroClass() == MacroClass.ACOES_BR && pos.fundamentalsStale()) {
                    grahamEval = GrahamEvaluation.builder()
                            .hasPositiveMargin(false)
                            .status(STATUS_STALE_FUNDAMENTALS)
                            .build();
                } else if (asset.macroClass() == MacroClass.ACOES_BR) {
                    BigDecimal lpa = pos.lpa();
                    BigDecimal vpa = pos.vpa();
                    BigDecimal price = pos.unitPrice();
                    grahamEval = grahamValuationEngine.evaluate(lpa, vpa, price);
                    if (grahamEval.hasPositiveMargin() && grahamMultiplier.compareTo(BigDecimal.ONE) > 0) {
                        appliedMultiplier = grahamMultiplier.setScale(INTERMEDIATE_SCALE, ROUNDING);
                        bonusApplied = appliedMultiplier.compareTo(BigDecimal.ONE) > 0;
                    }
                } else {
                    grahamEval = GrahamEvaluation.builder()
                            .hasPositiveMargin(false)
                            .build();
                }

                BigDecimal relativeDeficit4 = deficit4.divide(targetValue4, INTERMEDIATE_SCALE, ROUNDING);
                BigDecimal priorityScore4 = relativeDeficit4.multiply(appliedMultiplier).setScale(INTERMEDIATE_SCALE, ROUNDING);

                eligibleCandidates.add(new Candidate(
                        asset,
                        pos,
                        targetValue4,
                        valAtual4,
                        deficit4,
                        folgaDeTeto4,
                        relativeDeficit4,
                        grahamEval,
                        bonusApplied,
                        appliedMultiplier,
                        priorityScore4
                ));
            }
        }

        eligibleCandidates.sort((c1, c2) -> {
            // 1. Maior score de prioridade S desc (escala 4)
            int cmp = c2.priorityScore().compareTo(c1.priorityScore());
            if (cmp != 0) return cmp;

            // 2. Maior nota de qualidade desc
            cmp = Integer.compare(c2.asset().qualityGrade(), c1.asset().qualityGrade());
            if (cmp != 0) return cmp;

            // 3. Maior margem de Graham desc (nulo = menor)
            BigDecimal m1 = c1.grahamEvaluation().marginOfSafetyPct();
            BigDecimal m2 = c2.grahamEvaluation().marginOfSafetyPct();
            if (m1 != null && m2 != null) {
                cmp = m2.compareTo(m1);
                if (cmp != 0) return cmp;
            } else if (m1 != null) {
                return -1;
            } else if (m2 != null) {
                return 1;
            }

            // 4. Maior déficit monetário absoluto desc
            cmp = c2.deficit().compareTo(c1.deficit());
            if (cmp != 0) return cmp;

            // 5. Ordem alfabética do ticker A-Z
            return c1.asset().ticker().compareTo(c2.asset().ticker());
        });

        BigDecimal saldo = amount.setScale(OUTPUT_SCALE, ROUNDING);
        List<ContributionGpsLine> lines = new ArrayList<>();

        for (Candidate candidate : eligibleCandidates) {
            if (saldo.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }

            BigDecimal alocavel = candidate.deficit().setScale(OUTPUT_SCALE, ROUNDING);
            if (candidate.folgaDeTeto() != null) {
                alocavel = alocavel.min(candidate.folgaDeTeto().setScale(OUTPUT_SCALE, ROUNDING));
            }
            alocavel = alocavel.min(saldo);

            if (alocavel.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            boolean quoted = candidate.position().quotedOnExchange();
            BigDecimal unitPrice = candidate.position().unitPrice().setScale(OUTPUT_SCALE, ROUNDING);

            int qty = 0;
            BigDecimal valorAlocado;

            if (quoted) {
                if (unitPrice.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                qty = alocavel.divide(unitPrice, 0, RoundingMode.FLOOR).intValue();
                if (qty <= 0) {
                    continue;
                }
                valorAlocado = unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(OUTPUT_SCALE, ROUNDING);
            } else {
                valorAlocado = alocavel.setScale(OUTPUT_SCALE, ROUNDING);
            }

            saldo = saldo.subtract(valorAlocado);

            BigDecimal valAtual2 = candidate.currentValue().setScale(OUTPUT_SCALE, ROUNDING);
            BigDecimal prePct;
            if (currentPortfolioSum.compareTo(BigDecimal.ZERO) == 0) {
                prePct = ZERO_2;
            } else {
                prePct = valAtual2.multiply(ONE_HUNDRED).divide(currentPortfolioSum, OUTPUT_SCALE, ROUNDING);
            }

            BigDecimal valPos2 = valAtual2.add(valorAlocado);
            BigDecimal postPct = valPos2.multiply(ONE_HUNDRED).divide(pProjected, OUTPUT_SCALE, ROUNDING);

            lines.add(ContributionGpsLine.builder()
                    .ticker(candidate.asset().ticker().trim().toUpperCase(Locale.ROOT))
                    .macroClass(candidate.asset().macroClass())
                    .qualityGrade(candidate.asset().qualityGrade())
                    .qty(qty)
                    .allocatedAmount(valorAlocado)
                    .preContributionPct(prePct)
                    .postContributionPct(postPct)
                    .deficit(candidate.deficit().setScale(OUTPUT_SCALE, ROUNDING))
                    .grahamBonusApplied(candidate.grahamBonusApplied())
                    .grahamMultiplier(candidate.grahamMultiplier().setScale(OUTPUT_SCALE, ROUNDING))
                    .intrinsicValue(candidate.grahamEvaluation().intrinsicValue())
                    .grahamMarginPct(candidate.grahamEvaluation().marginOfSafetyPct())
                    .grahamStatus(candidate.grahamEvaluation().status())
                    .priorityScore(candidate.priorityScore())
                    .effectiveTargetPct(candidate.asset().effectiveTargetPct())
                    .riskCeilingPct(candidate.asset().ceilingApplied() ? candidate.asset().riskCeilingPct() : null)
                    .lpa(candidate.position().lpa())
                    .vpa(candidate.position().vpa())
                    .build());
        }

        BigDecimal totalAllocated = amount.subtract(saldo).setScale(OUTPUT_SCALE, ROUNDING);
        BigDecimal remainingBalance = saldo.setScale(OUTPUT_SCALE, ROUNDING);

        // 1. Saldo protegido por teto de risco
        BigDecimal riskProtected2 = sumRiskProtected.setScale(OUTPUT_SCALE, ROUNDING);
        BigDecimal unallocatedRiskProtectedBalance = remainingBalance.min(riskProtected2);
        remainingBalance = remainingBalance.subtract(unallocatedRiskProtectedBalance);

        // 2. Saldo de classes vazias, só em quarentena ou sem cotação
        BigDecimal sumEmptyClass4 = ZERO_4;
        Map<MacroClass, CerradoMacroClassSummary> macroClasses = cerradoResult.macroClasses();

        if (macroClasses != null) {
            for (Map.Entry<MacroClass, CerradoMacroClassSummary> entry : macroClasses.entrySet()) {
                CerradoMacroClassSummary summary = entry.getValue();
                if (summary == null) continue;

                BigDecimal metaPct = summary.targetPct() != null ? summary.targetPct() : ZERO_2;
                if (metaPct.compareTo(BigDecimal.ZERO) <= 0) continue;

                List<CerradoAssetAllocation> classAssets = summary.assets();
                boolean hasAnyEligibleAsset = false;

                if (classAssets != null && !classAssets.isEmpty()) {
                    for (CerradoAssetAllocation ca : classAssets) {
                        if (ca == null || ca.ticker() == null || ca.ticker().isBlank()) {
                            continue;
                        }
                        boolean isQ = ca.quarantined() || ca.quarantineCorporateEvent();
                        boolean hasT = ca.effectiveTargetPct() != null && ca.effectiveTargetPct().compareTo(BigDecimal.ZERO) > 0;
                        GpsPosition p = positionByTicker.get(ca.ticker().trim().toUpperCase(Locale.ROOT));
                        boolean hasP = p != null && p.unitPrice() != null && p.unitPrice().compareTo(BigDecimal.ZERO) > 0;

                        if (!isQ && hasT && hasP) {
                            hasAnyEligibleAsset = true;
                            break;
                        }
                    }
                }

                if (!hasAnyEligibleAsset) {
                    BigDecimal valorAtualClasse4 = ZERO_4;
                    if (classAssets != null) {
                        for (CerradoAssetAllocation ca : classAssets) {
                            if (ca == null || ca.ticker() == null || ca.ticker().isBlank()) {
                                continue;
                            }
                            GpsPosition p = positionByTicker.get(ca.ticker().trim().toUpperCase(Locale.ROOT));
                            if (p != null && p.currentValue() != null) {
                                valorAtualClasse4 = valorAtualClasse4.add(p.currentValue().setScale(INTERMEDIATE_SCALE, ROUNDING));
                            }
                        }
                    }

                    BigDecimal metaClasse4 = metaPct
                            .multiply(pIntermediate)
                            .divide(ONE_HUNDRED, INTERMEDIATE_SCALE, ROUNDING);

                    BigDecimal deficitClasse4 = metaClasse4.subtract(valorAtualClasse4);
                    if (deficitClasse4.compareTo(BigDecimal.ZERO) > 0) {
                        sumEmptyClass4 = sumEmptyClass4.add(deficitClasse4);
                    }
                }
            }
        }

        BigDecimal emptyClass2 = sumEmptyClass4.setScale(OUTPUT_SCALE, ROUNDING);
        BigDecimal emptyClassUnallocatedBalance = remainingBalance.min(emptyClass2);
        remainingBalance = remainingBalance.subtract(emptyClassUnallocatedBalance);

        // 3. Saldo residual / troco
        BigDecimal residualChangeBalance = remainingBalance.setScale(OUTPUT_SCALE, ROUNDING);

        return ContributionGpsResult.builder()
                .contributionAmount(amount.setScale(OUTPUT_SCALE, ROUNDING))
                .currentPortfolioValue(currentPortfolioSum)
                .projectedPortfolioValue(pProjected)
                .totalAllocatedAmount(totalAllocated)
                .unallocatedRiskProtectedBalance(unallocatedRiskProtectedBalance)
                .emptyClassUnallocatedBalance(emptyClassUnallocatedBalance)
                .residualChangeBalance(residualChangeBalance)
                .lines(lines)
                .build();
    }

    /**
     * Valida o valor do aporte: nao nulo, positivo e com no maximo 2 casas decimais.
     */
    public static void validateAmount(BigDecimal amount) {
        if (amount == null) {
            throw new GpsValidationException("Valor do aporte não pode ser nulo.");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new GpsValidationException("Valor do aporte deve ser maior que zero (recebido: " + amount + ").");
        }
        if (amount.stripTrailingZeros().scale() > OUTPUT_SCALE) {
            throw new GpsValidationException("Valor do aporte deve ter no máximo 2 casas decimais.");
        }
    }

    private void validateInputs(
            BigDecimal amount,
            CerradoAllocationResult cerradoResult,
            List<GpsPosition> positions,
            BigDecimal grahamMultiplier
    ) {
        validateAmount(amount);
        if (cerradoResult == null) {
            throw new GpsValidationException("Resultado do Diagrama do Cerrado não pode ser nulo.");
        }
        if (positions == null) {
            throw new GpsValidationException("Lista de posições não pode ser nula.");
        }
        if (grahamMultiplier == null) {
            throw new GpsValidationException("Multiplicador de Graham não pode ser nulo.");
        }
        if (grahamMultiplier.compareTo(BigDecimal.ONE) < 0) {
            throw new GpsValidationException("Multiplicador de Graham deve ser no mínimo 1.00 (recebido: " + grahamMultiplier + ").");
        }
    }

    private record Candidate(
            CerradoAssetAllocation asset,
            GpsPosition position,
            BigDecimal targetValue,
            BigDecimal currentValue,
            BigDecimal deficit,
            BigDecimal folgaDeTeto,
            BigDecimal relativeDeficit,
            GrahamEvaluation grahamEvaluation,
            boolean grahamBonusApplied,
            BigDecimal grahamMultiplier,
            BigDecimal priorityScore
    ) {
    }
}
