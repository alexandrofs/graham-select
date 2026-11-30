package afsdigital.grahamselect.valuation.application.usecase;

import afsdigital.grahamselect.common.ai.application.service.AiDiagnosticCacheService;
import afsdigital.grahamselect.common.cerrado.application.repository.CerradoAssetGradePort;
import afsdigital.grahamselect.common.domain.entities.FinancialDataEvent;
import afsdigital.grahamselect.common.domain.repository.CompanyRepository;
import afsdigital.grahamselect.valuation.application.repository.MarketDataEventPublisherPort;
import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import afsdigital.grahamselect.valuation.application.repository.UserCustodyTickerPort;
import afsdigital.grahamselect.valuation.application.usecase.exceptions.MarketQuarantineAccessDeniedException;
import afsdigital.grahamselect.valuation.application.usecase.exceptions.MarketQuarantineNotFoundException;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Set;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OverrideMarketQuarantineUseCaseTest {

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private MarketTickerQuarantinePort marketTickerQuarantinePort;

    @Mock
    private CerradoAssetGradePort cerradoAssetGradePort;

    @Mock
    private MarketDataEventPublisherPort marketDataEventPublisherPort;

    @Mock
    private AiDiagnosticCacheService aiDiagnosticCacheService;

    @Mock
    private UserCustodyTickerPort userCustodyTickerPort;

    private OverrideMarketQuarantineUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new OverrideMarketQuarantineUseCase(
                companyRepository,
                marketTickerQuarantinePort,
                cerradoAssetGradePort,
                marketDataEventPublisherPort,
                aiDiagnosticCacheService,
                userCustodyTickerPort
        );
        lenient().when(userCustodyTickerPort.findActiveTickersByUserId(any())).thenReturn(Set.of("PETR4", "VALE3"));
    }

    @Test
    @DisplayName("Should override quarantine successfully, update Cerrado, publish Kafka event, and invalidate AI cache")
    void shouldOverrideQuarantineSuccessfully() {
        when(companyRepository.existsByTicker("PETR4")).thenReturn(true);

        MarketTickerQuarantine active = MarketTickerQuarantine.builder()
                .id(1L)
                .ticker("PETR4")
                .status(MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO)
                .frozenPrice(new BigDecimal("40.00"))
                .anomalousPrice(new BigDecimal("20.00"))
                .variationPercent(new BigDecimal("50.00"))
                .createdAt(LocalDateTime.now().minusHours(2))
                .updatedAt(LocalDateTime.now().minusHours(2))
                .build();
        when(marketTickerQuarantinePort.findByTicker("PETR4")).thenReturn(Optional.of(active));
        when(marketTickerQuarantinePort.save(any(MarketTickerQuarantine.class))).thenAnswer(i -> i.getArgument(0));

        MarketTickerQuarantine result = useCase.execute(" petr4f ", 42L);

        assertThat(result.getStatus()).isEqualTo(MarketQuarantineStatus.OVERRIDDEN);
        assertThat(result.getOverriddenByUserId()).isEqualTo(42L);
        assertThat(result.getOverriddenAt()).isNotNull();

        verify(cerradoAssetGradePort).updateCorporateQuarantineByTicker("PETR4", false);

        ArgumentCaptor<FinancialDataEvent> eventCaptor = ArgumentCaptor.forClass(FinancialDataEvent.class);
        verify(marketDataEventPublisherPort).publish(eventCaptor.capture());
        FinancialDataEvent publishedEvent = eventCaptor.getValue();
        assertThat(publishedEvent.getTicker()).isEqualTo("PETR4");
        assertThat(publishedEvent.getPrice()).isEqualTo(20.00);

        verify(aiDiagnosticCacheService).invalidateByUserId(42L);
    }

    @Test
    @DisplayName("Should return existing OVERRIDDEN quarantine idempotently on repeated calls without duplicate publish")
    void shouldBeIdempotentWhenAlreadyOverridden() {
        when(companyRepository.existsByTicker("PETR4")).thenReturn(true);

        MarketTickerQuarantine overridden = MarketTickerQuarantine.builder()
                .id(1L)
                .ticker("PETR4")
                .status(MarketQuarantineStatus.OVERRIDDEN)
                .frozenPrice(new BigDecimal("40.00"))
                .anomalousPrice(new BigDecimal("20.00"))
                .variationPercent(new BigDecimal("50.00"))
                .overriddenByUserId(42L)
                .overriddenAt(LocalDateTime.now().minusHours(1))
                .build();
        when(marketTickerQuarantinePort.findByTicker("PETR4")).thenReturn(Optional.of(overridden));

        MarketTickerQuarantine result = useCase.execute("PETR4", 42L);

        assertThat(result.getStatus()).isEqualTo(MarketQuarantineStatus.OVERRIDDEN);
        verify(marketTickerQuarantinePort, never()).save(any());
        verify(marketDataEventPublisherPort, never()).publish(any());
        verify(aiDiagnosticCacheService, never()).invalidateByUserId(any());
    }

    @Test
    @DisplayName("Should throw MarketQuarantineNotFoundException when quarantine record has status other than QUARENTENA or OVERRIDDEN")
    void shouldThrowNotFoundWhenStatusNotQuarantineOrOverridden() {
        when(companyRepository.existsByTicker("VALE3")).thenReturn(true);
        MarketTickerQuarantine normal = MarketTickerQuarantine.builder()
                .ticker("VALE3")
                .status(MarketQuarantineStatus.NORMAL)
                .build();
        when(marketTickerQuarantinePort.findByTicker("VALE3")).thenReturn(Optional.of(normal));

        assertThatThrownBy(() -> useCase.execute("VALE3", 42L))
                .isInstanceOf(MarketQuarantineNotFoundException.class)
                .hasMessageContaining("nao esta em quarentena de evento corporativo");
    }

    @Test
    @DisplayName("Should throw MarketQuarantineNotFoundException when ticker does not exist in master company repository")
    void shouldThrowNotFoundWhenTickerNotInCompanyRepository() {
        when(companyRepository.existsByTicker("INVALID99")).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute("INVALID99", 42L))
                .isInstanceOf(MarketQuarantineNotFoundException.class)
                .hasMessageContaining("cadastro mestre");
    }

    @Test
    @DisplayName("Should throw MarketQuarantineNotFoundException when ticker has no quarantine record")
    void shouldThrowNotFoundWhenQuarantineRecordNotFound() {
        when(companyRepository.existsByTicker("VALE3")).thenReturn(true);
        when(marketTickerQuarantinePort.findByTicker("VALE3")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute("VALE3", 42L))
                .isInstanceOf(MarketQuarantineNotFoundException.class)
                .hasMessageContaining("nao possui registro");
    }

    @Test
    @DisplayName("Should return null or quarantine status in getQuarantineStatus")
    void shouldReturnQuarantineStatusCorrectly() {
        when(companyRepository.existsByTicker("ITUB4")).thenReturn(true);
        when(marketTickerQuarantinePort.findByTicker("ITUB4")).thenReturn(Optional.empty());

        MarketTickerQuarantine notQuarantined = useCase.getQuarantineStatus("itub4f");
        assertThat(notQuarantined).isNull();

        when(companyRepository.existsByTicker("UNKNOWN")).thenReturn(false);
        assertThatThrownBy(() -> useCase.getQuarantineStatus("UNKNOWN"))
                .isInstanceOf(MarketQuarantineNotFoundException.class);
    }

    @Test
    @DisplayName("Should deny override when the user has no active position in the ticker")
    void shouldDenyOverrideWhenUserHasNoPosition() {
        when(companyRepository.existsByTicker("PETR4")).thenReturn(true);
        when(userCustodyTickerPort.findActiveTickersByUserId(99L)).thenReturn(Set.of("VALE3"));

        assertThatThrownBy(() -> useCase.execute("PETR4", 99L))
                .isInstanceOf(MarketQuarantineAccessDeniedException.class);

        verify(marketTickerQuarantinePort, never()).save(any());
        verifyNoInteractions(marketDataEventPublisherPort, cerradoAssetGradePort, aiDiagnosticCacheService);
    }

    @Test
    @DisplayName("Should deny override when the user id is null")
    void shouldDenyOverrideWhenUserIdIsNull() {
        when(companyRepository.existsByTicker("PETR4")).thenReturn(true);

        assertThatThrownBy(() -> useCase.execute("PETR4", null))
                .isInstanceOf(MarketQuarantineAccessDeniedException.class);

        verify(marketTickerQuarantinePort, never()).save(any());
    }
}
