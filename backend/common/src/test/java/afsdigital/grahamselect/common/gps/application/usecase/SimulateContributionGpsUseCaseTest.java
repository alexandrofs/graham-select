package afsdigital.grahamselect.common.gps.application.usecase;

import afsdigital.grahamselect.common.cerrado.application.service.CerradoAssetGradeService;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoAssetGradeService.CerradoAllocationSnapshot;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAllocationResult;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAssetAllocation;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoMacroClassSummary;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoPreferences;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoSubClass;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.gps.application.dto.ContributionGpsOutput;
import afsdigital.grahamselect.common.gps.application.repository.GpsFundamentalsPort;
import afsdigital.grahamselect.common.gps.application.repository.GpsFundamentalsPort.GpsFundamentals;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsLine;
import afsdigital.grahamselect.common.gps.domain.service.ContributionGpsSimulator;
import afsdigital.grahamselect.common.portfolio.application.dto.CustodyPositionDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SimulateContributionGpsUseCaseTest {

    private final CerradoAssetGradeService cerradoService = mock(CerradoAssetGradeService.class);
    private final GpsFundamentalsPort fundamentalsPort = mock(GpsFundamentalsPort.class);
    private final SimulateContributionGpsUseCase useCase =
            new SimulateContributionGpsUseCase(cerradoService, fundamentalsPort, new ContributionGpsSimulator());

    private static CerradoAssetAllocation asset(String ticker, String target) {
        return CerradoAssetAllocation.builder()
                .ticker(ticker)
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(8)
                .effectiveTargetPct(new BigDecimal(target))
                .build();
    }

    private static CustodyPositionDTO custody(String ticker, String value, String price, boolean fallback) {
        return new CustodyPositionDTO(ticker, BigDecimal.TEN, new BigDecimal(price), new BigDecimal(price),
                new BigDecimal(value), BigDecimal.ZERO, fallback ? "CACHE" : "LIVE", Instant.now(), "Ações", fallback);
    }

    private void stubSnapshot(List<CerradoAssetAllocation> assets, List<CustodyPositionDTO> custody) {
        CerradoAllocationResult result = CerradoAllocationResult.builder()
                .macroClasses(Map.of(MacroClass.ACOES_BR, CerradoMacroClassSummary.builder()
                        .macroClass(MacroClass.ACOES_BR)
                        .targetPct(new BigDecimal("100.00"))
                        .assets(assets)
                        .build()))
                .allocations(assets)
                .build();
        CerradoPreferences prefs = CerradoPreferences.builder()
                .userId(1L)
                .targetAcoesBr(new BigDecimal("100"))
                .targetFiis(BigDecimal.ZERO)
                .targetRendaFixa(BigDecimal.ZERO)
                .targetInternacional(BigDecimal.ZERO)
                .targetCripto(BigDecimal.ZERO)
                .build();
        when(cerradoService.resolveAllocation(1L)).thenReturn(new CerradoAllocationSnapshot(prefs, custody, result));
    }

    @Test
    @DisplayName("Ativo com cotação de fallback fica fora da alocação e o valor permanece não alocado")
    void shouldExcludeFallbackPricedAssets() {
        stubSnapshot(
                List.of(asset("PETR4", "50.00"), asset("VALE3", "50.00")),
                List.of(custody("PETR4", "300.00", "30.00", false), custody("VALE3", "200.00", "50.00", true)));
        when(fundamentalsPort.findLatestByTickers(any())).thenReturn(Map.of());

        ContributionGpsOutput out = useCase.execute(1L, new BigDecimal("1000.00"));

        assertThat(out.result().lines()).extracting(ContributionGpsLine::ticker).containsOnly("PETR4");
        ContributionGpsResultAssert.assertBalanced(out, "1000.00");
        assertThat(out.cvmDisclaimer()).isEqualTo(ContributionGpsOutput.GPS_CVM_DISCLAIMER);
    }

    @Test
    @DisplayName("Fundamentos defasados não geram bônus e sinalizam status")
    void shouldIgnoreStaleFundamentals() {
        stubSnapshot(List.of(asset("PETR4", "100.00")), List.of(custody("PETR4", "300.00", "30.00", false)));
        when(fundamentalsPort.findLatestByTickers(any())).thenReturn(Map.of("PETR4",
                new GpsFundamentals("PETR4", new BigDecimal("10"), new BigDecimal("50"),
                        LocalDate.now(ZoneOffset.UTC).minusDays(30))));

        ContributionGpsLine line = useCase.execute(1L, new BigDecimal("1000.00")).result().lines().get(0);

        assertThat(line.grahamBonusApplied()).isFalse();
        assertThat(line.grahamStatus()).isEqualTo(ContributionGpsSimulator.STATUS_STALE_FUNDAMENTALS);
    }

    @Test
    @DisplayName("Fundamentos recentes com margem positiva aplicam bônus e expõem LPA/VPA/meta")
    void shouldApplyBonusWithFreshFundamentalsAndExposeExplainability() {
        stubSnapshot(List.of(asset("PETR4", "100.00")), List.of(custody("PETR4", "300.00", "30.00", false)));
        when(fundamentalsPort.findLatestByTickers(any())).thenReturn(Map.of("PETR4",
                new GpsFundamentals("PETR4", new BigDecimal("10"), new BigDecimal("50"),
                        LocalDate.now(ZoneOffset.UTC))));

        ContributionGpsOutput out = useCase.execute(1L, new BigDecimal("1000.00"));
        ContributionGpsLine line = out.result().lines().get(0);

        assertThat(line.grahamBonusApplied()).isTrue();
        assertThat(line.lpa()).isEqualByComparingTo("10");
        assertThat(line.vpa()).isEqualByComparingTo("50");
        assertThat(line.effectiveTargetPct()).isEqualByComparingTo("100.00");
        assertThat(out.macroClasses()).hasSize(MacroClass.values().length);
        assertThat(out.macroClasses().stream().filter(m -> m.macroClass() == MacroClass.ACOES_BR).findFirst().orElseThrow()
                .postContributionPct()).isEqualByComparingTo("99.23"); // 33 cotas inteiras (990) + troco 10
    }

    @Test
    @DisplayName("Ação sem LPA/VPA gera linha sem bônus de Graham")
    void shouldNotApplyBonusWithoutFundamentals() {
        stubSnapshot(List.of(asset("PETR4", "100.00")), List.of(custody("PETR4", "300.00", "30.00", false)));
        when(fundamentalsPort.findLatestByTickers(any())).thenReturn(Map.of());

        ContributionGpsLine line = useCase.execute(1L, new BigDecimal("1000.00")).result().lines().get(0);

        assertThat(line.grahamBonusApplied()).isFalse();
        assertThat(line.lpa()).isNull();
        assertThat(line.vpa()).isNull();
    }

    @Test
    @DisplayName("Fracionário PETR4F usa LPA/VPA do ticker-base e aplica bônus")
    void shouldResolveFundamentalsForFractionalTicker() {
        stubSnapshot(List.of(asset("PETR4F", "100.00")), List.of(custody("PETR4F", "300.00", "30.00", false)));
        when(fundamentalsPort.findLatestByTickers(any())).thenReturn(Map.of("PETR4",
                new GpsFundamentals("PETR4", new BigDecimal("10"), new BigDecimal("50"),
                        LocalDate.now(ZoneOffset.UTC))));

        ContributionGpsLine line = useCase.execute(1L, new BigDecimal("1000.00")).result().lines().get(0);

        assertThat(line.grahamBonusApplied()).isTrue();
    }

    @Test
    @DisplayName("Renda Fixa sem cotação de mercado (fallback) continua elegível e aloca valor fracionário")
    void shouldKeepNonQuotedAssetsEligibleWhenCustodyPriceIsFallback() {
        CerradoAssetAllocation rf = CerradoAssetAllocation.builder()
                .ticker("TESOURO SELIC 2029").macroClass(MacroClass.RENDA_FIXA)
                .subClass(CerradoSubClass.TREASURY_POST_FIXED).qualityGrade(8)
                .effectiveTargetPct(new BigDecimal("100.00")).build();
        CerradoAllocationResult result = CerradoAllocationResult.builder()
                .macroClasses(Map.of(MacroClass.RENDA_FIXA, CerradoMacroClassSummary.builder()
                        .macroClass(MacroClass.RENDA_FIXA).targetPct(new BigDecimal("100.00")).assets(List.of(rf)).build()))
                .allocations(List.of(rf)).build();
        CerradoPreferences prefs = CerradoPreferences.builder().userId(1L)
                .targetAcoesBr(BigDecimal.ZERO).targetFiis(BigDecimal.ZERO).targetRendaFixa(new BigDecimal("100"))
                .targetInternacional(BigDecimal.ZERO).targetCripto(BigDecimal.ZERO).build();
        when(cerradoService.resolveAllocation(1L)).thenReturn(new CerradoAllocationSnapshot(prefs,
                List.of(custody("TESOURO SELIC 2029", "300.00", "30.00", true)), result));
        when(fundamentalsPort.findLatestByTickers(any())).thenReturn(Map.of());

        ContributionGpsOutput out = useCase.execute(1L, new BigDecimal("1000.00"));

        assertThat(out.result().lines()).hasSize(1);
        assertThat(out.result().lines().get(0).allocatedAmount()).isPositive();
    }

    @Test
    @DisplayName("Teto de risco aparece na linha quando aplicado e fica nulo quando não aplicado")
    void shouldExposeRiskCeilingOnlyWhenApplied() {
        CerradoAssetAllocation capped = CerradoAssetAllocation.builder()
                .ticker("PETR4").macroClass(MacroClass.ACOES_BR).subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(8).effectiveTargetPct(new BigDecimal("50.00"))
                .ceilingApplied(true).riskCeilingPct(new BigDecimal("40.00")).build();
        CerradoAssetAllocation free = asset("VALE3", "50.00");
        stubSnapshot(List.of(capped, free), List.of(
                custody("PETR4", "100.00", "10.00", false), custody("VALE3", "100.00", "10.00", false)));
        when(fundamentalsPort.findLatestByTickers(any())).thenReturn(Map.of());

        List<ContributionGpsLine> lines = useCase.execute(1L, new BigDecimal("1000.00")).result().lines();

        assertThat(lines.stream().filter(l -> l.ticker().equals("PETR4")).findFirst().orElseThrow().riskCeilingPct())
                .isEqualByComparingTo("40.00");
        assertThat(lines.stream().filter(l -> l.ticker().equals("VALE3")).findFirst().orElseThrow().riskCeilingPct())
                .isNull();
    }

    /** Invariante: alocado + saldos não alocados = valor do aporte. */
    static final class ContributionGpsResultAssert {
        static void assertBalanced(ContributionGpsOutput out, String amount) {
            var r = out.result();
            assertThat(r.totalAllocatedAmount().add(r.unallocatedTotal())).isEqualByComparingTo(amount);
        }
    }
}
