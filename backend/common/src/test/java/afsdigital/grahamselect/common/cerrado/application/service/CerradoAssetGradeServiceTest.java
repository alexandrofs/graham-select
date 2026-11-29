package afsdigital.grahamselect.common.cerrado.application.service;

import afsdigital.grahamselect.common.ai.application.port.AiDiagnosticCachePort;
import afsdigital.grahamselect.common.ai.application.service.AiDiagnosticCacheService;
import afsdigital.grahamselect.common.ai.domain.model.AiFinOpsProperties;
import afsdigital.grahamselect.common.cerrado.application.repository.CerradoAssetGradePort;
import afsdigital.grahamselect.common.cerrado.application.repository.CerradoPreferencesPort;
import afsdigital.grahamselect.common.cerrado.domain.exceptions.CerradoValidationException;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAssetGrade;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoPreferences;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoSubClass;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.cerrado.domain.service.CerradoAllocationEngine;
import afsdigital.grahamselect.common.portfolio.application.dto.CustodyPositionDTO;
import afsdigital.grahamselect.common.portfolio.application.usecase.GetCustodyPositionsUseCase;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CerradoAssetGradeServiceTest {

    @Mock
    private CerradoAssetGradePort assetGradePort;

    @Mock
    private CerradoPreferencesPort preferencesPort;

    @Mock
    private GetCustodyPositionsUseCase getCustodyPositionsUseCase;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AiDiagnosticCachePort aiDiagnosticCachePort;

    @Mock
    private MarketTickerQuarantinePort marketTickerQuarantinePort;

    private CerradoAssetGradeService service;

    @BeforeEach
    void setUp() {
        CerradoAllocationEngine engine = new CerradoAllocationEngine();
        AiDiagnosticCacheService cacheService = new AiDiagnosticCacheService(
                aiDiagnosticCachePort,
                new AiFinOpsProperties(5, 30, 24)
        );
        service = new CerradoAssetGradeService(
                assetGradePort,
                preferencesPort,
                getCustodyPositionsUseCase,
                userRepository,
                engine,
                cacheService,
                marketTickerQuarantinePort
        );
    }

    @Test
    @DisplayName("resolveAllocation should throw when user has no Cerrado preferences")
    void resolveAllocationShouldFailWithoutPreferences() {
        User user = User.builder().id(20L).googleSub("sub-20").email("u20@kerno.test").build();
        when(userRepository.findById(20L)).thenReturn(Optional.of(user));
        when(preferencesPort.findByUserId(20L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolveAllocation(20L))
                .isInstanceOf(afsdigital.grahamselect.common.cerrado.application.service.exceptions.CerradoPreferencesNotFoundException.class);
    }

    @Test
    @DisplayName("resolveAllocation should return empty custody for blank googleSub without querying positions")
    void resolveAllocationShouldHandleBlankGoogleSub() {
        User user = User.builder().id(21L).googleSub(" ").email("u21@kerno.test").build();
        when(userRepository.findById(21L)).thenReturn(Optional.of(user));
        when(preferencesPort.findByUserId(21L)).thenReturn(Optional.of(preferences(21L)));
        when(assetGradePort.findAllByUserId(21L)).thenReturn(List.of());

        CerradoAssetGradeService.CerradoAllocationSnapshot snapshot = service.resolveAllocation(21L);

        assertThat(snapshot.custody()).isEmpty();
        assertThat(snapshot.result().allocations()).isEmpty();
        verify(getCustodyPositionsUseCase, never()).execute(any());
    }

    @Test
    @DisplayName("resolveAllocation should propagate quarantine and custom ceiling to the engine, ordered by ticker")
    void resolveAllocationShouldPropagateQuarantineAndCeiling() {
        User user = User.builder().id(22L).googleSub("sub-22").email("u22@kerno.test").build();
        when(userRepository.findById(22L)).thenReturn(Optional.of(user));
        when(preferencesPort.findByUserId(22L)).thenReturn(Optional.of(preferences(22L)));
        when(getCustodyPositionsUseCase.execute("sub-22")).thenReturn(List.of(
                position("WEGE3", "Ações"),
                position("PETR4", "Ações")
        ));
        when(marketTickerQuarantinePort.isQuarantined("WEGE3")).thenReturn(false);
        when(marketTickerQuarantinePort.isQuarantined("PETR4")).thenReturn(true);
        when(assetGradePort.findAllByUserId(22L)).thenReturn(List.of(
                CerradoAssetGrade.builder()
                        .id(5L).userId(22L).ticker("WEGE3")
                        .macroClass(MacroClass.ACOES_BR).subClass(CerradoSubClass.EQUITY_GROWTH)
                        .qualityGrade(9).customRiskCeiling(new BigDecimal("40.00"))
                        .build()
        ));

        CerradoAssetGradeService.CerradoAllocationSnapshot snapshot = service.resolveAllocation(22L);

        assertThat(snapshot.result().allocations())
                .extracting(a -> a.ticker())
                .containsExactly("PETR4", "WEGE3");
        assertThat(snapshot.result().allocations().get(0).quarantineCorporateEvent()).isTrue();
        assertThat(snapshot.result().allocations().get(1).riskCeilingPct()).isEqualByComparingTo("40.00");
        assertThat(snapshot.custody()).hasSize(2);
    }

    private static CerradoPreferences preferences(Long userId) {
        return CerradoPreferences.builder()
                .userId(userId)
                .targetAcoesBr(new BigDecimal("100.00"))
                .targetFiis(BigDecimal.ZERO)
                .targetRendaFixa(BigDecimal.ZERO)
                .targetInternacional(BigDecimal.ZERO)
                .targetCripto(BigDecimal.ZERO)
                .build();
    }

    @Test
    @DisplayName("getGrades should merge active custody with defaults (grade=6), handle F-suffix broad ETF and TESOURO*, and hide sold assets")
    void shouldMergeCustodyDefaultsAndHideSoldAssets() {
        User user = User.builder().id(10L).googleSub("sub-10").email("u10@kerno.test").build();
        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(preferencesPort.findByUserId(10L)).thenReturn(Optional.empty());
        when(getCustodyPositionsUseCase.execute("sub-10")).thenReturn(List.of(
                position("BOVA11F", "Ações"),
                position("TESOURO IPCA+ 2035", "Renda Fixa"),
                position("WEGE3", "Ações")
        ));
        // SOLD4 exists in DB but is not in custody; WEGE3 has saved grade 3 (quarantine)
        when(assetGradePort.findAllByUserId(10L)).thenReturn(List.of(
                CerradoAssetGrade.builder()
                        .id(1L)
                        .userId(10L)
                        .ticker("SOLD4")
                        .macroClass(MacroClass.ACOES_BR)
                        .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                        .qualityGrade(9)
                        .build(),
                CerradoAssetGrade.builder()
                        .id(2L)
                        .userId(10L)
                        .ticker("WEGE3")
                        .macroClass(MacroClass.ACOES_BR)
                        .subClass(CerradoSubClass.EQUITY_GROWTH)
                        .qualityGrade(3)
                        .build()
        ));

        CerradoGradesSnapshot snapshot = service.getGrades(10L);

        assertThat(snapshot.hasPreferences()).isFalse();
        assertThat(snapshot.defaultNeutralGrade()).isEqualTo(6);
        assertThat(snapshot.items()).hasSize(3);
        assertThat(snapshot.items()).extracting(CerradoGradesSnapshot.CerradoGradeItem::ticker)
                .containsExactly("BOVA11F", "TESOURO IPCA+ 2035", "WEGE3");

        CerradoGradesSnapshot.CerradoGradeItem bova = snapshot.items().get(0);
        assertThat(bova.macroClass()).isEqualTo(MacroClass.ACOES_BR);
        assertThat(bova.qualityGrade()).isEqualTo(6);
        assertThat(bova.ceilingExempt()).isTrue();
        assertThat(bova.riskCeilingPct()).isNull();
        assertThat(bova.effectiveTargetPct()).isNull();

        CerradoGradesSnapshot.CerradoGradeItem tesouro = snapshot.items().get(1);
        assertThat(tesouro.macroClass()).isEqualTo(MacroClass.RENDA_FIXA);
        assertThat(tesouro.subClass()).isEqualTo(CerradoSubClass.TREASURY_IPCA);
        assertThat(tesouro.ceilingExempt()).isTrue();
        assertThat(tesouro.riskCeilingPct()).isNull();

        CerradoGradesSnapshot.CerradoGradeItem wege = snapshot.items().get(2);
        assertThat(wege.qualityGrade()).isEqualTo(3);
        assertThat(wege.quarantined()).isTrue();
        assertThat(wege.ceilingExempt()).isFalse();
        assertThat(wege.riskCeilingPct()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("getGrades should calculate effectiveTargetPct when preferences exist")
    void shouldCalculateEffectiveTargetsWhenPreferencesExist() {
        User user = User.builder().id(11L).googleSub("sub-11").email("u11@kerno.test").build();
        when(userRepository.findById(11L)).thenReturn(Optional.of(user));
        when(preferencesPort.findByUserId(11L)).thenReturn(Optional.of(CerradoPreferences.builder()
                .id(1L)
                .userId(11L)
                .targetAcoesBr(new BigDecimal("40.00"))
                .targetFiis(new BigDecimal("30.00"))
                .targetRendaFixa(new BigDecimal("20.00"))
                .targetInternacional(new BigDecimal("10.00"))
                .targetCripto(new BigDecimal("0.00"))
                .grahamMultiplier(new BigDecimal("1.30"))
                .grahamFilterEnabled(true)
                .build()));
        when(getCustodyPositionsUseCase.execute("sub-11")).thenReturn(List.of(
                position("ITUB4", "Ações"),
                position("HASH11", "Outros")
        ));
        when(assetGradePort.findAllByUserId(11L)).thenReturn(List.of());

        CerradoGradesSnapshot snapshot = service.getGrades(11L);

        assertThat(snapshot.hasPreferences()).isTrue();
        assertThat(snapshot.items()).hasSize(2);
        CerradoGradesSnapshot.CerradoGradeItem hash = snapshot.items().get(0);
        assertThat(hash.macroClass()).isEqualTo(MacroClass.CRIPTO);
        assertThat(hash.ceilingExempt()).isFalse();
        assertThat(hash.riskCeilingPct()).isEqualByComparingTo("6.00");
        assertThat(hash.effectiveTargetPct()).isEqualByComparingTo("0.00");

        CerradoGradesSnapshot.CerradoGradeItem itub = snapshot.items().get(1);
        assertThat(itub.riskCeilingPct()).isEqualByComparingTo("6.00");
        assertThat(itub.effectiveTargetPct()).isEqualByComparingTo("6.00");
        assertThat(itub.ceilingApplied()).isTrue();
    }

    @Test
    @DisplayName("saveGrades should validate all items before saving, upsert preserving optional fields, and invalidate AI cache")
    void shouldUpsertAndPreserveOptionalFields() {
        User user = User.builder().id(12L).googleSub("sub-12").email("u12@kerno.test").build();
        when(userRepository.findById(12L)).thenReturn(Optional.of(user));
        when(preferencesPort.findByUserId(12L)).thenReturn(Optional.empty());
        when(getCustodyPositionsUseCase.execute("sub-12")).thenReturn(List.of(position("ITUB4", "Ações")));

        CerradoAssetGrade existing = CerradoAssetGrade.builder()
                .id(55L)
                .userId(12L)
                .ticker("ITUB4")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(6)
                .customRiskCeiling(new BigDecimal("8.50"))
                .quarantineCorporateEvent(true)
                .updatedAt(LocalDateTime.now(ZoneOffset.UTC).minusDays(1))
                .build();
        when(assetGradePort.findAllByUserId(12L)).thenReturn(List.of(existing));
        when(assetGradePort.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CerradoGradesSnapshot result = service.saveGrades(12L, List.of(
                new CerradoAssetGradeUpdateCommand(" itub4 ", "ACOES_BR", "EQUITY_DEFENSIVE", 9, null, null)
        ));

        ArgumentCaptor<CerradoAssetGrade> captor = ArgumentCaptor.forClass(CerradoAssetGrade.class);
        verify(assetGradePort).save(captor.capture());
        CerradoAssetGrade saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(55L);
        assertThat(saved.getTicker()).isEqualTo("ITUB4");
        assertThat(saved.getQualityGrade()).isEqualTo(9);
        assertThat(saved.getCustomRiskCeiling()).isEqualByComparingTo("8.50");
        assertThat(saved.isQuarantineCorporateEvent()).isTrue();

        verify(aiDiagnosticCachePort).deleteByUserId(12L);
        assertThat(result.items()).hasSize(1);
    }

    @Test
    @DisplayName("saveGrades should reject empty items, duplicate tickers, out-of-range grades, and incompatible subclasses with CerradoValidationException")
    void shouldRejectInvalidCommandsWith422() {
        assertThatThrownBy(() -> service.saveGrades(1L, List.of()))
                .isInstanceOf(CerradoValidationException.class);

        assertThatThrownBy(() -> service.saveGrades(1L, List.of(
                new CerradoAssetGradeUpdateCommand("WEGE3", "ACOES_BR", "EQUITY_GROWTH", 8, null, null),
                new CerradoAssetGradeUpdateCommand("wege3", "ACOES_BR", "EQUITY_GROWTH", 7, null, null)
        ))).isInstanceOf(CerradoValidationException.class)
                .hasMessageContaining("duplicado");

        assertThatThrownBy(() -> service.saveGrades(1L, List.of(
                new CerradoAssetGradeUpdateCommand("WEGE3", "ACOES_BR", "EQUITY_GROWTH", 11, null, null)
        ))).isInstanceOf(CerradoValidationException.class);

        assertThatThrownBy(() -> service.saveGrades(1L, List.of(
                new CerradoAssetGradeUpdateCommand("WEGE3", "FIIS", "EQUITY_GROWTH", 8, null, null)
        ))).isInstanceOf(CerradoValidationException.class);

        verify(assetGradePort, never()).save(any());
        verify(aiDiagnosticCachePort, never()).deleteByUserId(any());
    }

    @Test
    @DisplayName("getGrades should prioritize ceilingExempt and quarantine over customRiskCeiling, and saveGrades should fail before mutating when user is missing")
    void shouldPrioritizeExemptionAndQuarantineAndVerifyUserBeforeSave() {
        User user = User.builder().id(13L).googleSub("sub-13").email("u13@kerno.test").build();
        when(userRepository.findById(13L)).thenReturn(Optional.of(user));
        when(preferencesPort.findByUserId(13L)).thenReturn(Optional.empty());
        when(getCustodyPositionsUseCase.execute("sub-13")).thenReturn(List.of(
                position("WEGE3", "Ações"),
                position("BOVA11", "Ações")
        ));
        when(assetGradePort.findAllByUserId(13L)).thenReturn(List.of(
                CerradoAssetGrade.builder()
                        .id(10L)
                        .userId(13L)
                        .ticker("WEGE3")
                        .macroClass(MacroClass.ACOES_BR)
                        .subClass(CerradoSubClass.EQUITY_GROWTH)
                        .qualityGrade(2)
                        .customRiskCeiling(new BigDecimal("8.00"))
                        .build(),
                CerradoAssetGrade.builder()
                        .id(11L)
                        .userId(13L)
                        .ticker("BOVA11")
                        .macroClass(MacroClass.ACOES_BR)
                        .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                        .qualityGrade(8)
                        .customRiskCeiling(new BigDecimal("9.00"))
                        .build()
        ));

        CerradoGradesSnapshot snapshot = service.getGrades(13L);
        assertThat(snapshot.items().get(0).ticker()).isEqualTo("BOVA11");
        assertThat(snapshot.items().get(0).ceilingExempt()).isTrue();
        assertThat(snapshot.items().get(0).riskCeilingPct()).isNull();
        assertThat(snapshot.items().get(1).ticker()).isEqualTo("WEGE3");
        assertThat(snapshot.items().get(1).quarantined()).isTrue();
        assertThat(snapshot.items().get(1).riskCeilingPct()).isEqualByComparingTo("0.00");

        when(userRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.saveGrades(999L, List.of(
                new CerradoAssetGradeUpdateCommand("WEGE3", "ACOES_BR", "EQUITY_GROWTH", 8, null, null)
        ))).isInstanceOf(IllegalStateException.class);
        verify(assetGradePort, never()).save(any());
    }

    @Test
    @DisplayName("Should mark quarantineCorporateEvent=true when ticker is in active market quarantine even without saved grade")
    void shouldMarkQuarantineCorporateEventTrueWhenInMarketQuarantineWithoutSavedGrade() {
        User user = User.builder().id(20L).googleSub("sub-20").email("u20@test.com").build();
        when(userRepository.findById(20L)).thenReturn(Optional.of(user));
        when(preferencesPort.findByUserId(20L)).thenReturn(Optional.empty());
        when(getCustodyPositionsUseCase.execute("sub-20")).thenReturn(List.of(position("PETR4", "ACOES_BR")));
        when(assetGradePort.findAllByUserId(20L)).thenReturn(List.of());
        when(marketTickerQuarantinePort.isQuarantined("PETR4")).thenReturn(true);

        CerradoGradesSnapshot snapshot = service.getGrades(20L);

        assertThat(snapshot.items()).hasSize(1);
        CerradoGradesSnapshot.CerradoGradeItem item = snapshot.items().get(0);
        assertThat(item.ticker()).isEqualTo("PETR4");
        assertThat(item.quarantineCorporateEvent()).isTrue();
        assertThat(item.quarantined()).isTrue();
        assertThat(item.riskCeilingPct()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("Should mark quarantineCorporateEvent=true when ticker is in active market quarantine even if saved grade had false")
    void shouldMarkQuarantineCorporateEventTrueWhenInMarketQuarantineWithSavedGradeFalse() {
        User user = User.builder().id(21L).googleSub("sub-21").email("u21@test.com").build();
        when(userRepository.findById(21L)).thenReturn(Optional.of(user));
        when(preferencesPort.findByUserId(21L)).thenReturn(Optional.empty());
        when(getCustodyPositionsUseCase.execute("sub-21")).thenReturn(List.of(position("VALE3", "ACOES_BR")));
        when(assetGradePort.findAllByUserId(21L)).thenReturn(List.of(
                CerradoAssetGrade.builder()
                        .userId(21L)
                        .ticker("VALE3")
                        .macroClass(afsdigital.grahamselect.common.cerrado.domain.model.MacroClass.ACOES_BR)
                        .subClass(afsdigital.grahamselect.common.cerrado.domain.model.CerradoSubClass.EQUITY_DEFENSIVE)
                        .qualityGrade(8)
                        .quarantineCorporateEvent(false)
                        .build()
        ));
        when(marketTickerQuarantinePort.isQuarantined("VALE3")).thenReturn(true);

        CerradoGradesSnapshot snapshot = service.getGrades(21L);

        assertThat(snapshot.items()).hasSize(1);
        CerradoGradesSnapshot.CerradoGradeItem item = snapshot.items().get(0);
        assertThat(item.ticker()).isEqualTo("VALE3");
        assertThat(item.quarantineCorporateEvent()).isTrue();
        assertThat(item.quarantined()).isTrue();
        assertThat(item.riskCeilingPct()).isEqualByComparingTo("0.00");
    }

    private CustodyPositionDTO position(String ticker, String assetClass) {
        return new CustodyPositionDTO(
                ticker,
                BigDecimal.TEN,
                BigDecimal.TEN,
                BigDecimal.TEN,
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                "CACHE",
                Instant.now(),
                assetClass
        );
    }
}
