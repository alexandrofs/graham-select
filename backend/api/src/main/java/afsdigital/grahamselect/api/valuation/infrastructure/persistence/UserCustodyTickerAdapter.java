package afsdigital.grahamselect.api.valuation.infrastructure.persistence;

import afsdigital.grahamselect.common.portfolio.application.dto.CustodyPositionDTO;
import afsdigital.grahamselect.common.portfolio.application.usecase.GetCustodyPositionsUseCase;
import afsdigital.grahamselect.common.portfolio.application.usecase.PortfolioTagFilterSupport;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import afsdigital.grahamselect.valuation.application.repository.UserCustodyTickerPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class UserCustodyTickerAdapter implements UserCustodyTickerPort {

    private final GetCustodyPositionsUseCase getCustodyPositionsUseCase;
    private final UserRepository userRepository;

    @Override
    public Set<String> findActiveTickersByUserId(Long userId) {
        if (userId == null) {
            return Set.of();
        }
        // A custódia é indexada pelo google_sub (legado), não por users.id.
        String googleSub = userRepository.findById(userId)
                .map(user -> user.getGoogleSub())
                .orElse(null);
        if (googleSub == null || googleSub.isBlank()) {
            return Set.of();
        }
        return getCustodyPositionsUseCase.execute(googleSub).stream()
                .map(CustodyPositionDTO::ticker)
                .filter(Objects::nonNull)
                .map(t -> PortfolioTagFilterSupport.stripFractionalSuffix(t).trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }
}
