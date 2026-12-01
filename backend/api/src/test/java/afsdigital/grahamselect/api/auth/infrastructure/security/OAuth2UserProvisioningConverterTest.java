package afsdigital.grahamselect.api.auth.infrastructure.security;

import afsdigital.grahamselect.common.founders.application.service.FounderQuotaService;
import afsdigital.grahamselect.common.user.application.repository.PurgedSubjectPort;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuth2UserProvisioningConverterTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private FounderQuotaService founderQuotaService;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private PurgedSubjectPort purgedSubjectPort;

    @Test
    void shouldRejectJwtWithMissingOrBlankSubClaim() {
        OAuth2UserProvisioningConverter converter = new OAuth2UserProvisioningConverter(
                userRepository, founderQuotaService, transactionManager, purgedSubjectPort
        );

        Jwt jwtMissingSub = new Jwt(
                "token-value",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of("email", "user@example.com")
        );

        assertThatThrownBy(() -> converter.convert(jwtMissingSub))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("sub");
        verifyNoInteractions(userRepository);
    }

    @Test
    void shouldClearUserTombstoneWhenNewUserIsProvisionedAfterPurge() {
        OAuth2UserProvisioningConverter converter = new OAuth2UserProvisioningConverter(
                userRepository, founderQuotaService, transactionManager, purgedSubjectPort
        );
        when(userRepository.findByGoogleSub("sub-1")).thenReturn(java.util.Optional.empty());
        when(founderQuotaService.tryClaimFounderSlot()).thenReturn(false);
        when(founderQuotaService.calculateProTrialExpiration(any())).thenReturn(java.time.LocalDateTime.now().plusDays(7));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });
        Jwt jwt = new Jwt("t", Instant.now(), Instant.now().plusSeconds(300), Map.of("alg", "RS256"),
                Map.of("sub", "sub-1", "email", "u@example.com", "name", "U"));

        converter.convert(jwt);

        verify(purgedSubjectPort).clearUserTombstone("sub-1");
    }
}
