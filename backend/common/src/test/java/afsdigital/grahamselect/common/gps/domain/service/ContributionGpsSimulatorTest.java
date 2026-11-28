package afsdigital.grahamselect.common.gps.domain.service;

import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAllocationResult;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAssetAllocation;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoMacroClassSummary;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoSubClass;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.gps.domain.exceptions.GpsValidationException;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsLine;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsResult;
import afsdigital.grahamselect.common.gps.domain.model.GpsPosition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContributionGpsSimulatorTest {

    private final ContributionGpsSimulator simulator = new ContributionGpsSimulator();

    @Test
    @DisplayName("Cenário 1: Aporte simples - Cotas inteiras por defasagem relativa desc e troco transborda para o 2º ativo")
    void shouldSimulateSimpleContributionWithSpillover() {
        // P_atual: PETR4=300 (cotação 30), VALE3=200 (cotação 50). Total = 500. Aporte X = 1000. P_projetado = 1500.
        // PETR4: meta 40% -> alvo 600, déficit 300. Defasagem = 300 / 600 = 0.5000.
        // VALE3: meta 60% -> alvo 900, déficit 700. Defasagem = 700 / 900 = 0.7778.
        // VALE3 tem maior defasagem -> aloca primeiro.
        // VALE3: déficit 700, cotação 50 -> 14 cotas = 700. Saldo restante = 300.
        // PETR4: déficit 300, cotação 30, saldo 300 -> 10 cotas = 300. Saldo restante = 0.
        CerradoAssetAllocation petr4 = CerradoAssetAllocation.builder()
                .ticker("PETR4")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(8)
                .effectiveTargetPct(new BigDecimal("40.00"))
                .build();

        CerradoAssetAllocation vale3 = CerradoAssetAllocation.builder()
                .ticker("VALE3")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(8)
                .effectiveTargetPct(new BigDecimal("60.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(petr4, vale3)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("PETR4").currentValue(new BigDecimal("300.00")).unitPrice(new BigDecimal("30.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("VALE3").currentValue(new BigDecimal("200.00")).unitPrice(new BigDecimal("50.00")).quotedOnExchange(true).build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("1000.00"), cerrado, positions);

        assertThat(result.currentPortfolioValue()).isEqualByComparingTo("500.00");
        assertThat(result.projectedPortfolioValue()).isEqualByComparingTo("1500.00");
        assertThat(result.totalAllocatedAmount()).isEqualByComparingTo("1000.00");
        assertThat(result.residualChangeBalance()).isEqualByComparingTo("0.00");
        assertThat(result.lines()).hasSize(2);

        // Ordem por defasagem relativa desc: VALE3 (0.7778) antes de PETR4 (0.5000)
        ContributionGpsLine line0 = result.lines().get(0);
        assertThat(line0.ticker()).isEqualTo("VALE3");
        assertThat(line0.macroClass()).isEqualTo(MacroClass.ACOES_BR);
        assertThat(line0.qualityGrade()).isEqualTo(8);
        assertThat(line0.qty()).isEqualTo(14);
        assertThat(line0.allocatedAmount()).isEqualByComparingTo("700.00");
        assertThat(line0.deficit()).isEqualByComparingTo("700.00");
        assertThat(line0.preContributionPct()).isEqualByComparingTo("40.00");
        assertThat(line0.postContributionPct()).isEqualByComparingTo("60.00");

        ContributionGpsLine line1 = result.lines().get(1);
        assertThat(line1.ticker()).isEqualTo("PETR4");
        assertThat(line1.macroClass()).isEqualTo(MacroClass.ACOES_BR);
        assertThat(line1.qualityGrade()).isEqualTo(8);
        assertThat(line1.qty()).isEqualTo(10);
        assertThat(line1.allocatedAmount()).isEqualByComparingTo("300.00");
        assertThat(line1.deficit()).isEqualByComparingTo("300.00");
        assertThat(line1.preContributionPct()).isEqualByComparingTo("60.00");
        assertThat(line1.postContributionPct()).isEqualByComparingTo("40.00");

        assertBalancesSumExact(result, new BigDecimal("1000.00"));
    }

    @Test
    @DisplayName("Cenário 1b: Spillover com troco fracionário de cotas transbordando ao próximo ativo")
    void shouldSpilloverFractionalRemainderToNextAsset() {
        // Aporte X = 500. P_atual = 0. P_proj = 500.
        // A1: alvo 300, cotação 70 -> alocável 300 -> floor(300 / 70) = 4 cotas = 280. Troco = 20 transborda.
        // A2: alvo 200, cotação 15 -> alocável min(200, 500 - 280 = 220) = 200 -> floor(200 / 15) = 13 cotas = 195. Troco = 25.
        // Saldo residual final = 500 - 280 - 195 = 25.
        CerradoAssetAllocation a1 = CerradoAssetAllocation.builder()
                .ticker("A1")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_GROWTH)
                .qualityGrade(9)
                .effectiveTargetPct(new BigDecimal("60.00"))
                .build();
        CerradoAssetAllocation a2 = CerradoAssetAllocation.builder()
                .ticker("A2")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_GROWTH)
                .qualityGrade(8)
                .effectiveTargetPct(new BigDecimal("40.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(a1, a2)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("A1").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("70.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("A2").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("15.00")).quotedOnExchange(true).build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("500.00"), cerrado, positions);

        assertThat(result.totalAllocatedAmount()).isEqualByComparingTo("475.00");
        assertThat(result.residualChangeBalance()).isEqualByComparingTo("25.00");
        assertThat(result.unallocatedRiskProtectedBalance()).isEqualByComparingTo("0.00");
        assertThat(result.emptyClassUnallocatedBalance()).isEqualByComparingTo("0.00");

        assertThat(result.lines()).hasSize(2);
        assertThat(result.lines().get(0).ticker()).isEqualTo("A1");
        assertThat(result.lines().get(0).qty()).isEqualTo(4);
        assertThat(result.lines().get(0).allocatedAmount()).isEqualByComparingTo("280.00");

        assertThat(result.lines().get(1).ticker()).isEqualTo("A2");
        assertThat(result.lines().get(1).qty()).isEqualTo(13);
        assertThat(result.lines().get(1).allocatedAmount()).isEqualByComparingTo("195.00");

        assertBalancesSumExact(result, new BigDecimal("500.00"));
    }

    @Test
    @DisplayName("Cenário 2: Desempate determinístico rigoroso (Nota -> Margem Graham -> Déficit -> Ticker A-Z)")
    void shouldBreakTiesStrictlyInOrder() {
        // Todos com mesma defasagem relativa (1.0000: currentValue=0)
        // Ativos para testar cada nível do desempate:
        // C1: Nota 10, margem null
        // C2: Nota 9, margem 25.00, déficit 100
        // C3: Nota 9, margem 15.00, déficit 100
        // C4: Nota 9, margem null, déficit 200
        // C5: Nota 9, margem null, déficit 100, ticker "BBB"
        // C6: Nota 9, margem null, déficit 100, ticker "CCC"
        CerradoAssetAllocation c1 = asset("C1", 10, new BigDecimal("10.00"));
        CerradoAssetAllocation c2 = asset("C2", 9, new BigDecimal("10.00"));
        CerradoAssetAllocation c3 = asset("C3", 9, new BigDecimal("10.00"));
        CerradoAssetAllocation c4 = asset("C4", 9, new BigDecimal("20.00"));
        CerradoAssetAllocation c5 = asset("BBB", 9, new BigDecimal("10.00"));
        CerradoAssetAllocation c6 = asset("CCC", 9, new BigDecimal("10.00"));

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(c1, c2, c3, c4, c5, c6)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("70.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("C1").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("C2").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).lpa(new BigDecimal("2.00")).vpa(new BigDecimal("5.00")).build(),
                GpsPosition.builder().ticker("C3").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).lpa(new BigDecimal("2.00")).vpa(new BigDecimal("4.00")).build(),
                GpsPosition.builder().ticker("C4").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("BBB").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("CCC").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("1000.00"), cerrado, positions, new BigDecimal("1.00"));

        // Ordem esperada:
        // 1. C1 (maior nota: 10 vs 9)
        // 2. C2 (nota 9, maior margem: 25.00 vs 15.00 e null)
        // 3. C3 (nota 9, margem: 15.00 vs null)
        // 4. C4 (nota 9, margem null, maior déficit: 200 vs 100)
        // 5. BBB (nota 9, margem null, déficit 100, ticker "BBB" < "CCC")
        // 6. CCC (nota 9, margem null, déficit 100, ticker "CCC")
        assertThat(result.lines()).extracting(ContributionGpsLine::ticker)
                .containsExactly("C1", "C2", "C3", "C4", "BBB", "CCC");

        assertBalancesSumExact(result, new BigDecimal("1000.00"));
    }

    @Test
    @DisplayName("Cenário 3: Teto saturado - Folga < déficit aloca até a folga e o restante vai para unallocatedRiskProtectedBalance")
    void shouldCapAllocationAtRiskCeilingAndRecordRiskProtectedBalance() {
        // P_atual = 0, aporte X = 1000, P_projetado = 1000.
        // Ativo com meta 20% -> alvo = 200, déficit = 200.
        // Teto de risco aplicado = 10% -> teto = 100. Folga de teto = 100.
        // Cotação = 25. Alocável = min(déficit 200, folga 100, saldo 1000) = 100.
        // Qty = 100 / 25 = 4 cotas = 100 alocado.
        // Restante do déficit bloqueado por teto = max(0, 200 - 100) = 100.
        // Saldo não alocado = 900.
        // unallocatedRiskProtectedBalance = min(900, 100) = 100.
        // residualChangeBalance = 800.
        CerradoAssetAllocation cappedAsset = CerradoAssetAllocation.builder()
                .ticker("CAPPED3")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(10)
                .ceilingApplied(true)
                .riskCeilingPct(new BigDecimal("10.00"))
                .effectiveTargetPct(new BigDecimal("20.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(cappedAsset)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("20.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("CAPPED3").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("25.00")).quotedOnExchange(true).build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("1000.00"), cerrado, positions);

        assertThat(result.totalAllocatedAmount()).isEqualByComparingTo("100.00");
        assertThat(result.unallocatedRiskProtectedBalance()).isEqualByComparingTo("100.00");
        assertThat(result.emptyClassUnallocatedBalance()).isEqualByComparingTo("0.00");
        assertThat(result.residualChangeBalance()).isEqualByComparingTo("800.00");

        assertThat(result.lines()).hasSize(1);
        assertThat(result.lines().get(0).ticker()).isEqualTo("CAPPED3");
        assertThat(result.lines().get(0).qty()).isEqualTo(4);
        assertThat(result.lines().get(0).allocatedAmount()).isEqualByComparingTo("100.00");

        assertBalancesSumExact(result, new BigDecimal("1000.00"));
    }

    @Test
    @DisplayName("Cenário 4: Macro Classe vazia, só em quarentena ou sem cotação vai para emptyClassUnallocatedBalance")
    void shouldCategorizeUnallocatedToEmptyClassBalance() {
        // P_atual = 50.00 (FIIQ11 em custódia com 50.00). Aporte X = 950.00. P_projetado = 1000.00.
        // Macro Classes:
        // ACOES_BR: meta 30% -> vazia (nenhum ativo). Déficit da classe = 300.00 - 0 = 300.00.
        // FIIS: meta 20% -> 1 ativo FIIQ11 em quarentena, valorAtualClasse = 50.00 > 0. Déficit da classe = 200.00 - 50.00 = 150.00.
        // RENDA_FIXA: meta 20% -> 1 ativo sem cotação (unitPrice null). Déficit da classe = 200.00 - 0 = 200.00.
        // INTERNACIONAL: meta 30% -> 1 ativo IVVB11 elegível, cotação 100, alvo 300.
        // IVVB11 recebe 3 cotas = 300.00. Saldo restante = 650.00.
        // emptyClassUnallocatedBalance = 300.00 (Ações) + 150.00 (FIIs com valorAtualClasse > 0) + 200.00 (RF) = 650.00.
        // residualChangeBalance = 0.
        CerradoAssetAllocation fiiQ = CerradoAssetAllocation.builder()
                .ticker("FIIQ11")
                .macroClass(MacroClass.FIIS)
                .subClass(CerradoSubClass.FII_PAPER)
                .qualityGrade(3)
                .quarantined(true)
                .effectiveTargetPct(new BigDecimal("20.00"))
                .build();

        CerradoAssetAllocation rfNoPrice = CerradoAssetAllocation.builder()
                .ticker("TESOURO_IPCA")
                .macroClass(MacroClass.RENDA_FIXA)
                .subClass(CerradoSubClass.TREASURY_IPCA)
                .qualityGrade(8)
                .effectiveTargetPct(new BigDecimal("20.00"))
                .build();

        CerradoAssetAllocation ivvb11 = CerradoAssetAllocation.builder()
                .ticker("IVVB11")
                .macroClass(MacroClass.INTERNACIONAL)
                .subClass(CerradoSubClass.INTERNATIONAL_ETF)
                .qualityGrade(9)
                .effectiveTargetPct(new BigDecimal("30.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(
                        MacroClass.ACOES_BR, List.of(),
                        MacroClass.FIIS, List.of(fiiQ),
                        MacroClass.RENDA_FIXA, List.of(rfNoPrice),
                        MacroClass.INTERNACIONAL, List.of(ivvb11)
                ),
                Map.of(
                        MacroClass.ACOES_BR, new BigDecimal("30.00"),
                        MacroClass.FIIS, new BigDecimal("20.00"),
                        MacroClass.RENDA_FIXA, new BigDecimal("20.00"),
                        MacroClass.INTERNACIONAL, new BigDecimal("30.00")
                )
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("FIIQ11").currentValue(new BigDecimal("50.00")).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("TESOURO_IPCA").currentValue(BigDecimal.ZERO).unitPrice(null).quotedOnExchange(false).build(),
                GpsPosition.builder().ticker("IVVB11").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("100.00")).quotedOnExchange(true).build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("950.00"), cerrado, positions);

        assertThat(result.currentPortfolioValue()).isEqualByComparingTo("50.00");
        assertThat(result.projectedPortfolioValue()).isEqualByComparingTo("1000.00");
        assertThat(result.totalAllocatedAmount()).isEqualByComparingTo("300.00");
        assertThat(result.emptyClassUnallocatedBalance()).isEqualByComparingTo("650.00");
        assertThat(result.unallocatedRiskProtectedBalance()).isEqualByComparingTo("0.00");
        assertThat(result.residualChangeBalance()).isEqualByComparingTo("0.00");

        assertThat(result.lines()).hasSize(1);
        assertThat(result.lines().get(0).ticker()).isEqualTo("IVVB11");
        assertThat(result.lines().get(0).qty()).isEqualTo(3);

        assertBalancesSumExact(result, new BigDecimal("950.00"));
    }

    @Test
    @DisplayName("Cenário 5: Cota cara (cotação > saldo) gera Qty 0, sem linha e saldo vai para residualChangeBalance")
    void shouldHandleExpensiveShareWithoutGeneratingLine() {
        // Aporte X = 150. Cotação do único ativo elegível = 200.
        // Qty = floor(150 / 200) = 0.
        // Nenhuma linha gerada. Saldo = 150 em residualChangeBalance.
        CerradoAssetAllocation caro = CerradoAssetAllocation.builder()
                .ticker("EXPENSIVE3")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_GROWTH)
                .qualityGrade(10)
                .effectiveTargetPct(new BigDecimal("100.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(caro)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("EXPENSIVE3").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("200.00")).quotedOnExchange(true).build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("150.00"), cerrado, positions);

        assertThat(result.lines()).isEmpty();
        assertThat(result.totalAllocatedAmount()).isEqualByComparingTo("0.00");
        assertThat(result.unallocatedRiskProtectedBalance()).isEqualByComparingTo("0.00");
        assertThat(result.emptyClassUnallocatedBalance()).isEqualByComparingTo("0.00");
        assertThat(result.residualChangeBalance()).isEqualByComparingTo("150.00");

        assertBalancesSumExact(result, new BigDecimal("150.00"));
    }

    @Test
    @DisplayName("Cenário 6: Ativos em quarentena ou overweight não recebem aporte e posição é preservada (sem venda)")
    void shouldNotAllocateToQuarantinedOrOverweightAssets() {
        // P_atual = 600 (WEGE3=500, OIBR3=100). Aporte X = 400. P_projetado = 1000.
        // WEGE3: meta 40% -> alvo 400, valor atual 500 (overweight, déficit = 0).
        // OIBR3: em quarentena (nota 3).
        // ITUB4: meta 60% -> alvo 600, valor atual 0, cotação 30 -> déficit 600.
        // Alocação deve ir integralmente para ITUB4: floor(400 / 30) = 13 cotas = 390. Troco = 10.
        CerradoAssetAllocation wege3 = CerradoAssetAllocation.builder()
                .ticker("WEGE3")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_GROWTH)
                .qualityGrade(10)
                .effectiveTargetPct(new BigDecimal("40.00"))
                .build();

        CerradoAssetAllocation oibr3 = CerradoAssetAllocation.builder()
                .ticker("OIBR3")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_GROWTH)
                .qualityGrade(3)
                .quarantined(true)
                .effectiveTargetPct(new BigDecimal("0.00"))
                .build();

        CerradoAssetAllocation itub4 = CerradoAssetAllocation.builder()
                .ticker("ITUB4")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(9)
                .effectiveTargetPct(new BigDecimal("60.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(wege3, oibr3, itub4)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("WEGE3").currentValue(new BigDecimal("500.00")).unitPrice(new BigDecimal("40.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("OIBR3").currentValue(new BigDecimal("100.00")).unitPrice(new BigDecimal("2.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("ITUB4").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("30.00")).quotedOnExchange(true).build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("400.00"), cerrado, positions);

        assertThat(result.lines()).hasSize(1);
        assertThat(result.lines().get(0).ticker()).isEqualTo("ITUB4");
        assertThat(result.lines().get(0).qty()).isEqualTo(13);
        assertThat(result.lines().get(0).allocatedAmount()).isEqualByComparingTo("390.00");
        assertThat(result.residualChangeBalance()).isEqualByComparingTo("10.00");

        // WEGE3 e OIBR3 nunca aparecem com redução de posição nem recebem aporte
        assertThat(result.lines()).extracting(ContributionGpsLine::ticker).doesNotContain("WEGE3", "OIBR3");

        assertBalancesSumExact(result, new BigDecimal("400.00"));
    }

    @Test
    @DisplayName("Cenário 7: Rejeitar entradas inválidas com GpsValidationException")
    void shouldRejectInvalidInputs() {
        CerradoAllocationResult validCerrado = buildCerradoResult(Map.of(), Map.of());
        List<GpsPosition> validPositions = List.of();

        // Aporte nulo
        assertThatThrownBy(() -> simulator.simulate(null, validCerrado, validPositions))
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("nulo");

        // Aporte zero ou negativo
        assertThatThrownBy(() -> simulator.simulate(BigDecimal.ZERO, validCerrado, validPositions))
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("maior que zero");

        assertThatThrownBy(() -> simulator.simulate(new BigDecimal("-100.00"), validCerrado, validPositions))
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("maior que zero");

        // Aporte com mais de 2 casas decimais
        assertThatThrownBy(() -> simulator.simulate(new BigDecimal("100.555"), validCerrado, validPositions))
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("2 casas decimais");

        // Cerrado nulo
        assertThatThrownBy(() -> simulator.simulate(new BigDecimal("100.00"), null, validPositions))
                .isInstanceOf(GpsValidationException.class);

        // Lista de posições nula
        assertThatThrownBy(() -> simulator.simulate(new BigDecimal("100.00"), validCerrado, null))
                .isInstanceOf(GpsValidationException.class);

        // Posição com elemento nulo
        List<GpsPosition> withNullElement = new ArrayList<>();
        withNullElement.add(null);
        assertThatThrownBy(() -> simulator.simulate(new BigDecimal("100.00"), validCerrado, withNullElement))
                .isInstanceOf(GpsValidationException.class);

        // Ticker duplicado na custódia
        List<GpsPosition> dupes = List.of(
                GpsPosition.builder().ticker("PETR4").currentValue(new BigDecimal("100.00")).unitPrice(new BigDecimal("30.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("petr4").currentValue(new BigDecimal("200.00")).unitPrice(new BigDecimal("30.00")).quotedOnExchange(true).build()
        );
        assertThatThrownBy(() -> simulator.simulate(new BigDecimal("100.00"), validCerrado, dupes))
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("duplicado");

        // Cotação negativa
        assertThatThrownBy(() -> GpsPosition.builder().ticker("PETR4").unitPrice(new BigDecimal("-1.00")).build())
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("negativa");

        // Valor atual negativo
        assertThatThrownBy(() -> GpsPosition.builder().ticker("PETR4").currentValue(new BigDecimal("-10.00")).build())
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("negativo");

        // Ticker nulo ou vazio
        assertThatThrownBy(() -> GpsPosition.builder().ticker("  ").build())
                .isInstanceOf(GpsValidationException.class);
    }

    @Test
    @DisplayName("Cenário 8: Ativos não cotados (Renda Fixa/Cripto manual) alocam valor exato em escala 2 sem cotas inteiras")
    void shouldAllocateExactAmountForNonQuotedAssets() {
        // P_atual = 0, Aporte X = 500.55. P_proj = 500.55.
        // Renda Fixa (não cotado): meta 100% -> alvo 500.55.
        // Deve alocar exatamente 500.55, com qty = 0 e residual = 0.
        CerradoAssetAllocation cdb = CerradoAssetAllocation.builder()
                .ticker("CDB_DI_BANCO")
                .macroClass(MacroClass.RENDA_FIXA)
                .subClass(CerradoSubClass.FIXED_INCOME_PRIVATE)
                .qualityGrade(8)
                .effectiveTargetPct(new BigDecimal("100.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.RENDA_FIXA, List.of(cdb)),
                Map.of(MacroClass.RENDA_FIXA, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder()
                        .ticker("CDB_DI_BANCO")
                        .currentValue(BigDecimal.ZERO)
                        .unitPrice(new BigDecimal("1.00"))
                        .quotedOnExchange(false)
                        .build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("500.55"), cerrado, positions);

        assertThat(result.totalAllocatedAmount()).isEqualByComparingTo("500.55");
        assertThat(result.residualChangeBalance()).isEqualByComparingTo("0.00");
        assertThat(result.lines()).hasSize(1);

        ContributionGpsLine line = result.lines().get(0);
        assertThat(line.ticker()).isEqualTo("CDB_DI_BANCO");
        assertThat(line.qty()).isZero();
        assertThat(line.allocatedAmount()).isEqualByComparingTo("500.55");
        assertThat(line.postContributionPct()).isEqualByComparingTo("100.00");

        assertBalancesSumExact(result, new BigDecimal("500.55"));
    }

    @Test
    @DisplayName("Cenário 9: Determinismo estrito - mesma entrada produz saída idêntica repetidas vezes")
    void shouldBeDeterministicAcrossMultipleRuns() {
        CerradoAssetAllocation a = asset("PETR4", 9, new BigDecimal("50.00"));
        CerradoAssetAllocation b = asset("VALE3", 9, new BigDecimal("50.00"));

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(a, b)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("PETR4").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("30.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("VALE3").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("60.00")).quotedOnExchange(true).build()
        );

        BigDecimal x = new BigDecimal("1000.00");
        ContributionGpsResult r1 = simulator.simulate(x, cerrado, positions);
        ContributionGpsResult r2 = simulator.simulate(x, cerrado, positions);

        assertThat(r1).isEqualTo(r2);
    }

    @Test
    @DisplayName("Cenário 10: Posições na custódia sem correspondente no Cerrado entram em P mas não recebem aporte")
    void shouldIncludeUnmappedCustodyPositionsInPWithoutAllocating() {
        // Posição não mapeada "UNKNOWN" = 500.
        // Aporte X = 500. P_projetado = 1000.
        // Ativo mapeado WEGE3: meta 50% -> alvo 500.
        // WEGE3 recebe todo o aporte X = 500. "UNKNOWN" nunca recebe nada.
        CerradoAssetAllocation wege3 = asset("WEGE3", 10, new BigDecimal("50.00"));

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(wege3)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("50.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("UNKNOWN").currentValue(new BigDecimal("500.00")).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).build(),
                GpsPosition.builder().ticker("WEGE3").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("50.00")).quotedOnExchange(true).build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("500.00"), cerrado, positions);

        assertThat(result.currentPortfolioValue()).isEqualByComparingTo("500.00");
        assertThat(result.projectedPortfolioValue()).isEqualByComparingTo("1000.00");
        assertThat(result.totalAllocatedAmount()).isEqualByComparingTo("500.00");
        assertThat(result.lines()).extracting(ContributionGpsLine::ticker).containsExactly("WEGE3");

        assertBalancesSumExact(result, new BigDecimal("500.00"));
    }

    @Test
    @DisplayName("Cenário 11: Ação BR elegível com margem positiva recebe bônus Graham (1.30x) e explicabilidade completa")
    void shouldApplyGrahamBonusForEligibleStockWithPositiveMargin() {
        // LPA=6, VPA=40 -> VI=73.48. Preço=45 -> Margem = 38.76% (positiva).
        // Alvo 1000, atual 500 -> déficit 500. Defasagem = 500 / 1000 = 0.5000.
        // Score S = 0.5000 * 1.30 = 0.6500.
        CerradoAssetAllocation bbas3 = CerradoAssetAllocation.builder()
                .ticker("BBAS3")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(9)
                .effectiveTargetPct(new BigDecimal("100.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(bbas3)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder()
                        .ticker("BBAS3")
                        .currentValue(new BigDecimal("500.00"))
                        .unitPrice(new BigDecimal("45.00"))
                        .quotedOnExchange(true)
                        .lpa(new BigDecimal("6.00"))
                        .vpa(new BigDecimal("40.00"))
                        .build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("500.00"), cerrado, positions);

        assertThat(result.lines()).hasSize(1);
        ContributionGpsLine line = result.lines().get(0);
        assertThat(line.ticker()).isEqualTo("BBAS3");
        assertThat(line.grahamBonusApplied()).isTrue();
        assertThat(line.grahamMultiplier()).isEqualByComparingTo("1.30");
        assertThat(line.intrinsicValue()).isEqualByComparingTo("73.48");
        assertThat(line.grahamMarginPct()).isEqualByComparingTo("38.76");
        assertThat(line.grahamStatus()).isNull();
        assertThat(line.priorityScore()).isEqualByComparingTo("0.6500");
    }

    @Test
    @DisplayName("Cenário 12: Inversão por bônus - Ação com menor defasagem mas com bônus Graham supera ação com maior defasagem sem bônus")
    void shouldInvertPriorityOrderByGrahamBonus() {
        // P_atual = 550 (A: 250, B: 300). Aporte X = 450. P_projetado = 1000.
        // Ativo A: meta 50% -> alvo 500, déficit 250. Defasagem = 250 / 500 = 0.5000. Sem bônus -> S = 0.5000.
        // Ativo B: meta 50% -> alvo 500, déficit 200. Defasagem = 200 / 500 = 0.4000. Com bônus 1.30x -> S = 0.4000 * 1.30 = 0.5200.
        // B (S=0.5200) supera A (S=0.5000) e deve ser alocado primeiro!
        CerradoAssetAllocation assetA = asset("ASSET_A", 8, new BigDecimal("50.00"));
        CerradoAssetAllocation assetB = asset("ASSET_B", 8, new BigDecimal("50.00"));

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(assetA, assetB)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder()
                        .ticker("ASSET_A")
                        .currentValue(new BigDecimal("250.00"))
                        .unitPrice(new BigDecimal("25.00"))
                        .quotedOnExchange(true)
                        .lpa(null) // sem Graham -> S = 0.5000
                        .vpa(null)
                        .build(),
                GpsPosition.builder()
                        .ticker("ASSET_B")
                        .currentValue(new BigDecimal("300.00"))
                        .unitPrice(new BigDecimal("45.00"))
                        .quotedOnExchange(true)
                        .lpa(new BigDecimal("6.00")) // VI=73.48, preço 45 -> margem positiva 38.76% -> S = 0.5200
                        .vpa(new BigDecimal("40.00"))
                        .build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("450.00"), cerrado, positions);

        assertThat(result.lines()).hasSize(2);
        // B vem antes de A devido ao bônus
        assertThat(result.lines().get(0).ticker()).isEqualTo("ASSET_B");
        assertThat(result.lines().get(0).priorityScore()).isEqualByComparingTo("0.5200");
        assertThat(result.lines().get(0).grahamBonusApplied()).isTrue();

        assertThat(result.lines().get(1).ticker()).isEqualTo("ASSET_A");
        assertThat(result.lines().get(1).priorityScore()).isEqualByComparingTo("0.5000");
        assertThat(result.lines().get(1).grahamBonusApplied()).isFalse();

        assertBalancesSumExact(result, new BigDecimal("450.00"));
    }

    @Test
    @DisplayName("Cenário 13: Teto Máximo de Risco saturado com bônus de Graham nunca é violado e excedente transborda")
    void shouldCapAllocationAtRiskCeilingEvenWithGrahamBonus() {
        // P_atual = 0, aporte X = 1000, P_projetado = 1000.
        // Ativo com meta 20% -> alvo = 200, déficit = 200.
        // Teto de risco = 10% -> teto = 100. Folga = 100.
        // Margem positiva (LPA=6, VPA=40, Preço=25) -> Bônus aplicado.
        // Alocação máxima = folga de teto = 100 (4 cotas de 25).
        // Restante do déficit bloqueado (100) vai para unallocatedRiskProtectedBalance.
        CerradoAssetAllocation cappedStock = CerradoAssetAllocation.builder()
                .ticker("CAPPED_GRAHAM")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(10)
                .ceilingApplied(true)
                .riskCeilingPct(new BigDecimal("10.00"))
                .effectiveTargetPct(new BigDecimal("20.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(cappedStock)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("20.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder()
                        .ticker("CAPPED_GRAHAM")
                        .currentValue(BigDecimal.ZERO)
                        .unitPrice(new BigDecimal("25.00"))
                        .quotedOnExchange(true)
                        .lpa(new BigDecimal("6.00"))
                        .vpa(new BigDecimal("40.00"))
                        .build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("1000.00"), cerrado, positions);

        assertThat(result.lines()).hasSize(1);
        ContributionGpsLine line = result.lines().get(0);
        assertThat(line.grahamBonusApplied()).isTrue();
        assertThat(line.allocatedAmount()).isEqualByComparingTo("100.00");
        assertThat(result.unallocatedRiskProtectedBalance()).isEqualByComparingTo("100.00");
        assertThat(result.residualChangeBalance()).isEqualByComparingTo("800.00");

        assertBalancesSumExact(result, new BigDecimal("1000.00"));
    }

    @Test
    @DisplayName("Cenário 14: LPA ou VPA <= 0 registra status N/A (LPA/VPA <= 0), sem bônus (1.00x) e prioriza só pelo Cerrado")
    void shouldRecordNaStatusAndNoBonusWhenLpaOrVpaIsNonPositive() {
        CerradoAssetAllocation negStock = asset("LOSS3", 8, new BigDecimal("100.00"));

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(negStock)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder()
                        .ticker("LOSS3")
                        .currentValue(BigDecimal.ZERO)
                        .unitPrice(new BigDecimal("20.00"))
                        .quotedOnExchange(true)
                        .lpa(new BigDecimal("-1.50")) // Prejuízo
                        .vpa(new BigDecimal("10.00"))
                        .build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("200.00"), cerrado, positions);

        assertThat(result.lines()).hasSize(1);
        ContributionGpsLine line = result.lines().get(0);
        assertThat(line.grahamBonusApplied()).isFalse();
        assertThat(line.grahamMultiplier()).isEqualByComparingTo("1.00");
        assertThat(line.grahamStatus()).isEqualTo("N/A (LPA/VPA <= 0)");
        assertThat(line.intrinsicValue()).isNull();
        assertThat(line.grahamMarginPct()).isNull();
        assertThat(line.priorityScore()).isEqualByComparingTo("1.0000"); // defasagem 1.0000 * 1.00
    }

    @Test
    @DisplayName("Cenário 15: Fora de Ações BR (FII com LPA/VPA válidos) não recebe bônus de Graham (1.00x)")
    void shouldNotApplyGrahamBonusToNonAcoesBr() {
        CerradoAssetAllocation fii = CerradoAssetAllocation.builder()
                .ticker("HGLG11")
                .macroClass(MacroClass.FIIS)
                .subClass(CerradoSubClass.FII_BRICK)
                .qualityGrade(9)
                .effectiveTargetPct(new BigDecimal("100.00"))
                .build();

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.FIIS, List.of(fii)),
                Map.of(MacroClass.FIIS, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder()
                        .ticker("HGLG11")
                        .currentValue(BigDecimal.ZERO)
                        .unitPrice(new BigDecimal("45.00"))
                        .quotedOnExchange(true)
                        .lpa(new BigDecimal("6.00"))
                        .vpa(new BigDecimal("40.00"))
                        .build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("500.00"), cerrado, positions);

        assertThat(result.lines()).hasSize(1);
        ContributionGpsLine line = result.lines().get(0);
        assertThat(line.grahamBonusApplied()).isFalse();
        assertThat(line.grahamMultiplier()).isEqualByComparingTo("1.00");
        assertThat(line.intrinsicValue()).isNull();
        assertThat(line.grahamMarginPct()).isNull();
    }

    @Test
    @DisplayName("Cenário 16: Preço >= VI resulta em margem negativa/zero e sem bônus Graham (1.00x)")
    void shouldNotApplyBonusWhenPriceExceedsIntrinsicValue() {
        // LPA=1.5, VPA=4 -> VI=11.62. Preço=50 -> Margem negativa
        CerradoAssetAllocation expStock = asset("EXP3", 8, new BigDecimal("100.00"));

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(expStock)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder()
                        .ticker("EXP3")
                        .currentValue(BigDecimal.ZERO)
                        .unitPrice(new BigDecimal("50.00"))
                        .quotedOnExchange(true)
                        .lpa(new BigDecimal("1.50"))
                        .vpa(new BigDecimal("4.00"))
                        .build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("500.00"), cerrado, positions);

        assertThat(result.lines()).hasSize(1);
        ContributionGpsLine line = result.lines().get(0);
        assertThat(line.grahamBonusApplied()).isFalse();
        assertThat(line.grahamMultiplier()).isEqualByComparingTo("1.00");
        assertThat(line.intrinsicValue()).isEqualByComparingTo("11.62");
        assertThat(line.grahamMarginPct()).isLessThan(BigDecimal.ZERO);
        assertThat(line.grahamStatus()).isNull();
    }

    @Test
    @DisplayName("Cenário 17: Multiplicador parametrizável - 1.00 desativa o bônus e valores customizados (1.50x) são aceitos")
    void shouldSupportCustomMultiplierAndDisableWhenOne() {
        CerradoAssetAllocation stock = asset("VALE3", 9, new BigDecimal("100.00"));
        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(stock)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );
        List<GpsPosition> positions = List.of(
                GpsPosition.builder()
                        .ticker("VALE3")
                        .currentValue(BigDecimal.ZERO)
                        .unitPrice(new BigDecimal("45.00"))
                        .quotedOnExchange(true)
                        .lpa(new BigDecimal("6.00"))
                        .vpa(new BigDecimal("40.00"))
                        .build()
        );

        // Com multiplicador 1.00 -> desativa bônus
        ContributionGpsResult res1 = simulator.simulate(new BigDecimal("500.00"), cerrado, positions, new BigDecimal("1.00"));
        assertThat(res1.lines().get(0).grahamBonusApplied()).isFalse();
        assertThat(res1.lines().get(0).grahamMultiplier()).isEqualByComparingTo("1.00");
        assertThat(res1.lines().get(0).priorityScore()).isEqualByComparingTo("1.0000");

        // Com multiplicador customizado 1.50 -> aplica 1.50x
        ContributionGpsResult res15 = simulator.simulate(new BigDecimal("500.00"), cerrado, positions, new BigDecimal("1.50"));
        assertThat(res15.lines().get(0).grahamBonusApplied()).isTrue();
        assertThat(res15.lines().get(0).grahamMultiplier()).isEqualByComparingTo("1.50");
        assertThat(res15.lines().get(0).priorityScore()).isEqualByComparingTo("1.5000");
    }

    @Test
    @DisplayName("Cenário 18: Rejeitar multiplicador de Graham inválido (nulo ou < 1.00) com GpsValidationException")
    void shouldRejectInvalidGrahamMultiplier() {
        CerradoAllocationResult validCerrado = buildCerradoResult(Map.of(), Map.of());
        List<GpsPosition> validPositions = List.of();

        assertThatThrownBy(() -> simulator.simulate(new BigDecimal("100.00"), validCerrado, validPositions, null))
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("nulo");

        assertThatThrownBy(() -> simulator.simulate(new BigDecimal("100.00"), validCerrado, validPositions, new BigDecimal("0.99")))
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("no mínimo 1.00");

        assertThatThrownBy(() -> simulator.simulate(new BigDecimal("100.00"), validCerrado, validPositions, new BigDecimal("-1.30")))
                .isInstanceOf(GpsValidationException.class)
                .hasMessageContaining("no mínimo 1.00");
    }

    @Test
    @DisplayName("Cenário 19: Desempate determinístico com bônus de Graham ativo (scores iguais -> Nota -> Margem -> Déficit -> Ticker)")
    void shouldBreakTiesStrictlyWhenGrahamBonusApplied() {
        // Dois ativos com mesma defasagem 1.0000 e ambos com bônus Graham 1.30x (Score S = 1.3000):
        // S1: Nota 9, Margem maior (LPA=2, VPA=5 -> Margem 33.33%)
        // S2: Nota 9, Margem menor (LPA=2, VPA=4 -> Margem 25.48%)
        CerradoAssetAllocation s1 = asset("S1", 9, new BigDecimal("50.00"));
        CerradoAssetAllocation s2 = asset("S2", 9, new BigDecimal("50.00"));

        CerradoAllocationResult cerrado = buildCerradoResult(
                Map.of(MacroClass.ACOES_BR, List.of(s1, s2)),
                Map.of(MacroClass.ACOES_BR, new BigDecimal("100.00"))
        );

        List<GpsPosition> positions = List.of(
                GpsPosition.builder().ticker("S1").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).lpa(new BigDecimal("2.00")).vpa(new BigDecimal("5.00")).build(),
                GpsPosition.builder().ticker("S2").currentValue(BigDecimal.ZERO).unitPrice(new BigDecimal("10.00")).quotedOnExchange(true).lpa(new BigDecimal("2.00")).vpa(new BigDecimal("4.00")).build()
        );

        ContributionGpsResult result = simulator.simulate(new BigDecimal("500.00"), cerrado, positions);

        assertThat(result.lines()).extracting(ContributionGpsLine::ticker).containsExactly("S1", "S2");
    }

    private static void assertBalancesSumExact(ContributionGpsResult result, BigDecimal expectedAmount) {
        BigDecimal sum = result.totalAllocatedAmount()
                .add(result.unallocatedRiskProtectedBalance())
                .add(result.emptyClassUnallocatedBalance())
                .add(result.residualChangeBalance());
        assertThat(sum).isEqualByComparingTo(expectedAmount);
    }

    private static CerradoAssetAllocation asset(String ticker, int grade, BigDecimal targetPct) {
        return CerradoAssetAllocation.builder()
                .ticker(ticker)
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(grade)
                .effectiveTargetPct(targetPct)
                .build();
    }

    private static CerradoAllocationResult buildCerradoResult(
            Map<MacroClass, List<CerradoAssetAllocation>> assetsByClass,
            Map<MacroClass, BigDecimal> targetsByClass
    ) {
        Map<MacroClass, CerradoMacroClassSummary> summaries = new EnumMap<>(MacroClass.class);
        List<CerradoAssetAllocation> allAllocations = new ArrayList<>();

        for (MacroClass mc : MacroClass.values()) {
            List<CerradoAssetAllocation> assets = assetsByClass.getOrDefault(mc, List.of());
            BigDecimal target = targetsByClass.getOrDefault(mc, BigDecimal.ZERO);
            allAllocations.addAll(assets);
            summaries.put(mc, CerradoMacroClassSummary.builder()
                    .macroClass(mc)
                    .targetPct(target)
                    .allocatedPct(target)
                    .unallocatedResidualPct(BigDecimal.ZERO)
                    .totalAssets(assets.size())
                    .eligibleAssets(assets.size())
                    .quarantinedAssets(0)
                    .assets(assets)
                    .build());
        }

        return CerradoAllocationResult.builder()
                .grahamMultiplier(new BigDecimal("1.30"))
                .grahamFilterEnabled(true)
                .macroClasses(summaries)
                .allocations(allAllocations)
                .totalAllocatedPct(new BigDecimal("100.00"))
                .totalUnallocatedResidualPct(BigDecimal.ZERO)
                .build();
    }
}
