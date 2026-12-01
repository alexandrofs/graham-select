package afsdigital.grahamselect.api.ai.application;

import afsdigital.grahamselect.common.ai.application.dto.AiLocalMetricsDto;
import afsdigital.grahamselect.common.ai.domain.model.RawPortfolioPosition;
import afsdigital.grahamselect.common.ai.domain.model.RawPortfolioSnapshot;
import afsdigital.grahamselect.common.cerrado.application.repository.CerradoPreferencesPort;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoAssetGradeService;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoGradesSnapshot;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoGradesSnapshot.CerradoGradeItem;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoPreferences;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoSubClass;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.portfolio.application.dto.CustodyPositionDTO;
import afsdigital.grahamselect.common.portfolio.application.usecase.GetCustodyPositionsUseCase;
import afsdigital.grahamselect.common.user.domain.entities.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiPortfolioSnapshotAssemblerTest {

    private static final Long USER_ID = 10L;

    private GetCustodyPositionsUseCase custodyUseCase;
    private CerradoAssetGradeService gradeService;
    private CerradoPreferencesPort preferencesPort;
    private AiPortfolioSnapshotAssembler assembler;

    @BeforeEach
    void setUp() {
        custodyUseCase = mock(GetCustodyPositionsUseCase.class);
        gradeService = mock(CerradoAssetGradeService.class);
        preferencesPort = mock(CerradoPreferencesPort.class);
        when(preferencesPort.findByUserId(anyLong())).thenReturn(Optional.empty());
        assembler = new AiPortfolioSnapshotAssembler(custodyUseCase, gradeService, preferencesPort);
    }

    @Test
    void shouldComputeWeightsGradesQuarantineAndMergeDuplicates() {
        List<CustodyPositionDTO> custody = new ArrayList<>(List.of(
                position("BBAS3", "10", "600"),
                position("bbas3 ", "5", "200"),
                position("WEGE3", "1", "100"),
                position("ITUB4", "1", "100"),
                position("COGN3", "1", "100"),
                position("XPTO3", "1", "100"),
                position("  ", "1", "999"),
                position("NEGA3", "1", "-50")
        ));
        custody.add(null);
        when(custodyUseCase.execute("sub-10")).thenReturn(custody);
        when(gradeService.getGrades(USER_ID)).thenReturn(new CerradoGradesSnapshot(true, 6, List.of(
                grade("BBAS3", MacroClass.ACOES_BR, 8, false),
                grade("WEGE3", MacroClass.ACOES_BR, 0, false),
                grade("ITUB4", MacroClass.ACOES_BR, 11, false),
                grade("COGN3", MacroClass.ACOES_BR, 3, true)
        )));

        AiPortfolioSnapshotAssembler.AssembledPortfolio result = assembler.assemble(user("sub-10"));

        RawPortfolioSnapshot raw = result.rawSnapshot();
        assertThat(raw.totalNetWorthBrl()).isEqualByComparingTo("1200");
        Map<String, RawPortfolioPosition> byTicker = raw.positions().stream()
                .collect(Collectors.toMap(RawPortfolioPosition::rawTicker, Function.identity()));
        assertThat(byTicker).containsOnlyKeys("BBAS3", "WEGE3", "ITUB4", "COGN3");

        RawPortfolioPosition bbas3 = byTicker.get("BBAS3");
        assertThat(bbas3.marketValueBrl()).isEqualByComparingTo("800");
        assertThat(bbas3.quantity()).isEqualByComparingTo("15");
        assertThat(bbas3.weightPercent()).isEqualByComparingTo("66.6667");
        assertThat(bbas3.qualityGrade()).isEqualTo(8);
        assertThat(byTicker.get("COGN3").weightPercent()).isEqualByComparingTo("8.3333");
        assertThat(byTicker.get("WEGE3").qualityGrade()).isNull();
        assertThat(byTicker.get("ITUB4").qualityGrade()).isNull();

        AiLocalMetricsDto metrics = result.localMetrics();
        assertThat(metrics.totalNetWorthBrl()).isEqualByComparingTo("1200.00");
        assertThat(metrics.assetCount()).isEqualTo(5);
        // (800 * 8 + 100 * 3) / 900 = 7.444... -> 7.4 (invalid grades 0 and 11 excluded)
        assertThat(metrics.weightedAverageGrade()).isEqualByComparingTo("7.4");
        assertThat(metrics.quarantineValueBrl()).isEqualByComparingTo("100.00");
        assertThat(metrics.zeroSales()).isTrue();
    }

    @Test
    void shouldClampTargetsBetweenZeroAndOneHundred() {
        when(preferencesPort.findByUserId(USER_ID)).thenReturn(Optional.of(new CerradoPreferences(
                1L, USER_ID,
                new BigDecimal("120"), new BigDecimal("-5"), new BigDecimal("30"),
                BigDecimal.ZERO, new BigDecimal("12.5"), null, null, null
        )));
        when(custodyUseCase.execute("sub-10")).thenReturn(List.of(position("BBAS3", "1", "100")));
        when(gradeService.getGrades(USER_ID)).thenReturn(new CerradoGradesSnapshot(true, 6, List.of(
                grade("BBAS3", MacroClass.ACOES_BR, 7, false)
        )));

        Map<MacroClass, BigDecimal> targets = assembler.assemble(user("sub-10")).rawSnapshot().targetAllocationsPercent();

        assertThat(targets.get(MacroClass.ACOES_BR)).isEqualByComparingTo("100");
        assertThat(targets.get(MacroClass.FIIS)).isEqualByComparingTo("0");
        assertThat(targets.get(MacroClass.RENDA_FIXA)).isEqualByComparingTo("30");
        assertThat(targets.get(MacroClass.INTERNACIONAL)).isEqualByComparingTo("0");
        assertThat(targets.get(MacroClass.CRIPTO)).isEqualByComparingTo("12.5");
    }

    @Test
    void shouldReturnEmptySnapshotForNullOrBlankGoogleSub() {
        for (String googleSub : new String[]{null, "  "}) {
            AiPortfolioSnapshotAssembler.AssembledPortfolio result = assembler.assemble(user(googleSub));

            assertThat(result.rawSnapshot().positions()).isEmpty();
            assertThat(result.rawSnapshot().totalNetWorthBrl()).isEqualByComparingTo("0");
            assertThat(result.localMetrics()).isEqualTo(AiLocalMetricsDto.empty());
        }
        verify(custodyUseCase, never()).execute(anyString());
        verify(gradeService, never()).getGrades(any());
    }

    @Test
    void shouldReturnEmptySnapshotWhenTotalNetWorthIsZero() {
        when(custodyUseCase.execute("sub-10")).thenReturn(List.of(
                position("BBAS3", "1", "0"),
                new CustodyPositionDTO("WEGE3", BigDecimal.ONE, null, null, null, null, "LIVE", null, null)
        ));

        AiPortfolioSnapshotAssembler.AssembledPortfolio result = assembler.assemble(user("sub-10"));

        assertThat(result.rawSnapshot().positions()).isEmpty();
        assertThat(result.localMetrics()).isEqualTo(AiLocalMetricsDto.empty());
        verify(gradeService, never()).getGrades(any());
    }

    @Test
    void shouldKeepNetWorthButSkipPositionsWhenNoneIsClassifiedInCerrado() {
        when(custodyUseCase.execute("sub-10")).thenReturn(List.of(
                position("BBAS3", "10", "600"),
                position("WEGE3", "1", "400")
        ));
        when(gradeService.getGrades(USER_ID)).thenReturn(new CerradoGradesSnapshot(true, 0, List.of()));

        AiPortfolioSnapshotAssembler.AssembledPortfolio result = assembler.assemble(user("sub-10"));

        assertThat(result.rawSnapshot().positions()).isEmpty();
        assertThat(result.rawSnapshot().totalNetWorthBrl()).isEqualByComparingTo("1000");
        assertThat(result.localMetrics().totalNetWorthBrl()).isEqualByComparingTo("1000.00");
        assertThat(result.localMetrics().assetCount()).isEqualTo(2);
        assertThat(result.localMetrics().weightedAverageGrade()).isNull();
        assertThat(result.localMetrics().quarantineValueBrl()).isEqualByComparingTo("0.00");
    }

    private static User user(String googleSub) {
        return User.builder().id(USER_ID).googleSub(googleSub).email("u@kerno.test").build();
    }

    private static CustodyPositionDTO position(String ticker, String quantity, String marketValue) {
        return new CustodyPositionDTO(
                ticker, new BigDecimal(quantity), null, null, new BigDecimal(marketValue), null, "LIVE", null, null
        );
    }

    private static CerradoGradeItem grade(String ticker, MacroClass macroClass, int qualityGrade, boolean quarantined) {
        return new CerradoGradeItem(
                ticker, macroClass, CerradoSubClass.OUTROS_MANUAL, qualityGrade,
                null, false, false, quarantined, false, null, null, null
        );
    }
}
