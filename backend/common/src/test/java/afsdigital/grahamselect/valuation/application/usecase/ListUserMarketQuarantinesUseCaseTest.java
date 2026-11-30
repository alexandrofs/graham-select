package afsdigital.grahamselect.valuation.application.usecase;

import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import afsdigital.grahamselect.valuation.application.repository.UserCustodyTickerPort;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import afsdigital.grahamselect.valuation.domain.model.MarketTickerQuarantine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ListUserMarketQuarantinesUseCaseTest {

    @Mock
    private UserCustodyTickerPort userCustodyTickerPort;

    @Mock
    private MarketTickerQuarantinePort marketTickerQuarantinePort;

    private ListUserMarketQuarantinesUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new ListUserMarketQuarantinesUseCase(userCustodyTickerPort, marketTickerQuarantinePort);
    }

    @Test
    @DisplayName("Should return active quarantines of the user's custody tickers with a single batch query")
    void shouldReturnActiveQuarantinesInSingleBatchQuery() {
        Set<String> tickers = Set.of("PETR4", "VALE3");
        MarketTickerQuarantine petr = MarketTickerQuarantine.builder()
                .ticker("PETR4").status(MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO).build();
        when(userCustodyTickerPort.findActiveTickersByUserId(7L)).thenReturn(tickers);
        when(marketTickerQuarantinePort.findActiveByTickers(tickers)).thenReturn(List.of(petr));

        assertThat(useCase.execute(7L)).containsExactly(petr);

        verify(marketTickerQuarantinePort, times(1)).findActiveByTickers(tickers);
        verifyNoMoreInteractions(marketTickerQuarantinePort);
    }

    @Test
    @DisplayName("Should return empty list without querying quarantines when the user has no custody")
    void shouldReturnEmptyWhenNoCustody() {
        when(userCustodyTickerPort.findActiveTickersByUserId(7L)).thenReturn(Set.of());

        assertThat(useCase.execute(7L)).isEmpty();

        verifyNoInteractions(marketTickerQuarantinePort);
    }
}
