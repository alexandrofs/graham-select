package afsdigital.grahamselect.api.valuation.infrastructure.persistence;

import afsdigital.grahamselect.common.portfolio.application.dto.CustodyPositionDTO;
import afsdigital.grahamselect.common.portfolio.application.usecase.GetCustodyPositionsUseCase;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserCustodyTickerAdapterTest {

    @Mock
    private GetCustodyPositionsUseCase getCustodyPositionsUseCase;

    @Mock
    private UserRepository userRepository;

    private UserCustodyTickerAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new UserCustodyTickerAdapter(getCustodyPositionsUseCase, userRepository);
    }

    private static CustodyPositionDTO position(String ticker) {
        return new CustodyPositionDTO(ticker, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.TEN, BigDecimal.ZERO, "LIVE", null, "ACOES_BR");
    }

    @Test
    @DisplayName("Should resolve the user's google_sub and normalize tickers (case and fractional suffix)")
    void shouldNormalizeTickersUsingGoogleSub() {
        User user = User.builder().id(7L).googleSub("sub-7").build();
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(getCustodyPositionsUseCase.execute("sub-7"))
                .thenReturn(List.of(position("petr4f"), position("VALE3"), position(null)));

        assertThat(adapter.findActiveTickersByUserId(7L)).containsExactlyInAnyOrder("PETR4", "VALE3");
    }

    @Test
    @DisplayName("Should return empty set for null id, unknown user and blank google_sub without querying custody")
    void shouldReturnEmptyWhenUserCannotBeResolved() {
        when(userRepository.findById(8L)).thenReturn(Optional.empty());
        when(userRepository.findById(9L)).thenReturn(Optional.of(User.builder().id(9L).googleSub(" ").build()));

        assertThat(adapter.findActiveTickersByUserId(null)).isEmpty();
        assertThat(adapter.findActiveTickersByUserId(8L)).isEmpty();
        assertThat(adapter.findActiveTickersByUserId(9L)).isEmpty();

        verifyNoInteractions(getCustodyPositionsUseCase);
    }
}
