package afsdigital.grahamselect.api.market;

import afsdigital.grahamselect.api.cerrado.infrastructure.persistence.jpa.entities.CerradoAssetGradeEntity;
import afsdigital.grahamselect.api.cerrado.infrastructure.persistence.jpa.repository.CerradoAssetGradeJpaRepository;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.BaseRepositoryIT;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities.CompanyEntity;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities.MarketTickerQuarantineEntity;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository.CompanyJpaRepository;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository.MarketTickerQuarantineJpaRepository;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoSubClass;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.domain.entities.FinancialDataEvent;
import afsdigital.grahamselect.common.portfolio.application.repository.TradePort;
import afsdigital.grahamselect.common.portfolio.domain.entities.Trade;
import afsdigital.grahamselect.common.user.domain.entities.CommercialPlan;
import afsdigital.grahamselect.common.user.domain.entities.SubscriptionTier;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import afsdigital.grahamselect.valuation.application.repository.MarketDataEventPublisherPort;
import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class MarketQuarantineIT extends BaseRepositoryIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CompanyJpaRepository companyJpaRepository;

    @Autowired
    private MarketTickerQuarantineJpaRepository quarantineJpaRepository;

    @Autowired
    private MarketTickerQuarantinePort marketTickerQuarantinePort;

    @Autowired
    private CerradoAssetGradeJpaRepository cerradoAssetGradeJpaRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TradePort tradePort;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private MarketDataEventPublisherPort marketDataEventPublisherPort;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM trades");
        jdbcTemplate.update("DELETE FROM tb_ai_diagnostic_cache");
        jdbcTemplate.update("DELETE FROM tb_cerrado_asset_grade");
        jdbcTemplate.update("DELETE FROM tb_cerrado_preferences");
        jdbcTemplate.update("DELETE FROM tb_market_ticker_quarantine");
        jdbcTemplate.update("DELETE FROM stock_price");
        jdbcTemplate.update("DELETE FROM company_intrinsic_value");
        companyJpaRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("GET /api/v1/market/tickers/{ticker}/quarantine should return quarantined: true for active quarantine")
    void shouldReturnQuarantinedDetailsWhenActive() throws Exception {
        User user = createUser("user-quar-1", "user1@kerno.test");
        String token = "mock-token-1";
        mockJwt(token, user);

        createCompany("PETR4", "Petrobras", "ACOES_BR");

        quarantineJpaRepository.save(MarketTickerQuarantineEntity.builder()
                .ticker("PETR4")
                .status(MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO)
                .frozenPrice(new BigDecimal("40.0000"))
                .anomalousPrice(new BigDecimal("20.0000"))
                .variationPercent(new BigDecimal("50.0000"))
                .createdAt(LocalDateTime.now(ZoneOffset.UTC))
                .updatedAt(LocalDateTime.now(ZoneOffset.UTC))
                .build());

        assertThat(marketTickerQuarantinePort.isQuarantined("PETR4")).isTrue();

        mockMvc.perform(get("/api/v1/market/tickers/PETR4/quarantine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("PETR4"))
                .andExpect(jsonPath("$.status").value("QUARENTENA_EVENTO_CORPORATIVO"))
                .andExpect(jsonPath("$.frozenPrice").value(40.00))
                .andExpect(jsonPath("$.anomalousPrice").value(20.00))
                .andExpect(jsonPath("$.variationPercent").value(50.00))
                .andExpect(jsonPath("$.quarantined").value(true));
    }

    @Test
    @DisplayName("GET /api/v1/market/tickers/{ticker}/quarantine should return status NORMAL and quarantined: false for non-quarantined ticker")
    void shouldReturnNormalForNonQuarantinedTicker() throws Exception {
        User user = createUser("user-quar-2", "user2@kerno.test");
        String token = "mock-token-2";
        mockJwt(token, user);

        createCompany("ITUB4", "Itau Unibanco", "ACOES_BR");

        mockMvc.perform(get("/api/v1/market/tickers/ITUB4/quarantine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("ITUB4"))
                .andExpect(jsonPath("$.status").value("NORMAL"))
                .andExpect(jsonPath("$.quarantined").value(false));
    }

    @Test
    @DisplayName("GET /api/v1/market/tickers/{ticker}/quarantine should return 404 ProblemDetail when ticker is not in master registry")
    void shouldReturn404WhenConsultingNonExistentTicker() throws Exception {
        User user = createUser("user-quar-3", "user3@kerno.test");
        String token = "mock-token-3";
        mockJwt(token, user);

        mockMvc.perform(get("/api/v1/market/tickers/INVALID99/quarantine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Market Quarantine Not Found"))
                .andExpect(jsonPath("$.detail").value("Ticker nao encontrado no cadastro mestre de ativos: INVALID99"));
    }

    @Test
    @DisplayName("POST /api/v1/market/tickers/{ticker}/override-quarantine without authentication should return 401 Unauthorized")
    void shouldReturn401WhenOverrideWithoutAuth() throws Exception {
        mockMvc.perform(post("/api/v1/market/tickers/PETR4/override-quarantine"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/v1/market/tickers/{ticker}/override-quarantine for non-existent ticker should return 404 ProblemDetail")
    void shouldReturn404WhenOverridingNonExistentTicker() throws Exception {
        User user = createUser("user-quar-4", "user4@kerno.test");
        String token = "mock-token-4";
        mockJwt(token, user);

        mockMvc.perform(post("/api/v1/market/tickers/INVALID99/override-quarantine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Market Quarantine Not Found"));
    }

    @Test
    @DisplayName("POST /api/v1/market/tickers/{ticker}/override-quarantine should update quarantine to OVERRIDDEN, reset Cerrado, and publish Kafka event")
    void shouldOverrideQuarantineSuccessfullyAndResetCerrado() throws Exception {
        User user = createUser("user-quar-5", "user5@kerno.test");
        String token = "mock-token-5";
        mockJwt(token, user);

        createCompany("PETR4", "Petrobras", "ACOES_BR");
        seedPosition(user, "PETR4");

        quarantineJpaRepository.save(MarketTickerQuarantineEntity.builder()
                .ticker("PETR4")
                .status(MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO)
                .frozenPrice(new BigDecimal("40.0000"))
                .anomalousPrice(new BigDecimal("20.0000"))
                .variationPercent(new BigDecimal("50.0000"))
                .createdAt(LocalDateTime.now(ZoneOffset.UTC))
                .updatedAt(LocalDateTime.now(ZoneOffset.UTC))
                .build());

        assertThat(marketTickerQuarantinePort.isQuarantined("PETR4")).isTrue();

        cerradoAssetGradeJpaRepository.save(CerradoAssetGradeEntity.builder()
                .userId(user.getId())
                .ticker("PETR4")
                .macroClass(MacroClass.ACOES_BR)
                .subClass(CerradoSubClass.EQUITY_DEFENSIVE)
                .qualityGrade(8)
                .quarantineCorporateEvent(true)
                .updatedAt(LocalDateTime.now(ZoneOffset.UTC))
                .build());

        mockMvc.perform(post("/api/v1/market/tickers/petr4f/override-quarantine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("PETR4"))
                .andExpect(jsonPath("$.status").value("OVERRIDDEN"))
                .andExpect(jsonPath("$.frozenPrice").value(40.00))
                .andExpect(jsonPath("$.anomalousPrice").value(20.00))
                .andExpect(jsonPath("$.variationPercent").value(50.00))
                .andExpect(jsonPath("$.quarantined").value(false));

        Optional<MarketTickerQuarantineEntity> updatedQuarantine = quarantineJpaRepository.findByTickerIgnoreCase("PETR4");
        assertThat(updatedQuarantine).isPresent();
        assertThat(updatedQuarantine.get().getStatus()).isEqualTo(MarketQuarantineStatus.OVERRIDDEN);
        assertThat(updatedQuarantine.get().getOverriddenByUserId()).isEqualTo(user.getId());
        assertThat(updatedQuarantine.get().getOverriddenAt()).isNotNull();

        assertThat(marketTickerQuarantinePort.isQuarantined("PETR4")).isFalse();

        Optional<CerradoAssetGradeEntity> updatedCerrado = cerradoAssetGradeJpaRepository.findByUserIdAndTicker(user.getId(), "PETR4");
        assertThat(updatedCerrado).isPresent();
        assertThat(updatedCerrado.get().isQuarantineCorporateEvent()).isFalse();

        ArgumentCaptor<FinancialDataEvent> captor = ArgumentCaptor.forClass(FinancialDataEvent.class);
        verify(marketDataEventPublisherPort, times(1)).publish(captor.capture());
        assertThat(captor.getValue().getTicker()).isEqualTo("PETR4");
        assertThat(captor.getValue().getPrice()).isEqualTo(20.00);

        // Repeated call (idempotency)
        mockMvc.perform(post("/api/v1/market/tickers/PETR4/override-quarantine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OVERRIDDEN"));

        // verify no second event was published
        verify(marketDataEventPublisherPort, times(1)).publish(any(FinancialDataEvent.class));
    }

    @Test
    @DisplayName("POST override-quarantine by a user without position in the ticker should return 403 and keep the quarantine")
    void shouldReturn403WhenUserHasNoPositionInTicker() throws Exception {
        User owner = createUser("user-quar-6", "user6@kerno.test");
        User stranger = createUser("user-quar-7", "user7@kerno.test");
        String token = "mock-token-7";
        mockJwt(token, stranger);

        createCompany("PETR4", "Petrobras", "ACOES_BR");
        seedPosition(owner, "PETR4");
        saveActiveQuarantine("PETR4");

        mockMvc.perform(post("/api/v1/market/tickers/PETR4/override-quarantine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Market Quarantine Access Denied"));

        assertThat(marketTickerQuarantinePort.isQuarantined("PETR4")).isTrue();
        verify(marketDataEventPublisherPort, never()).publish(any(FinancialDataEvent.class));
    }

    @Test
    @DisplayName("GET /api/v1/market/tickers/quarantines should list only active quarantines of the user's custody")
    void shouldListOnlyActiveQuarantinesOfUserCustody() throws Exception {
        User user = createUser("user-quar-8", "user8@kerno.test");
        User other = createUser("user-quar-9", "user9@kerno.test");
        String token = "mock-token-8";
        mockJwt(token, user);

        createCompany("PETR4", "Petrobras", "ACOES_BR");
        createCompany("VALE3", "Vale", "ACOES_BR");
        createCompany("ITUB4", "Itau", "ACOES_BR");
        seedPosition(user, "PETR4");
        seedPosition(user, "ITUB4");
        seedPosition(other, "VALE3");
        saveActiveQuarantine("PETR4");
        saveActiveQuarantine("VALE3");

        mockMvc.perform(get("/api/v1/market/tickers/quarantines")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].ticker").value("PETR4"))
                .andExpect(jsonPath("$[0].status").value("QUARENTENA_EVENTO_CORPORATIVO"))
                .andExpect(jsonPath("$[0].frozenPrice").value(40.00))
                .andExpect(jsonPath("$[0].variationPercent").value(50.00))
                .andExpect(jsonPath("$[0].quarantined").value(true));
    }

    @Test
    @DisplayName("GET /api/v1/market/tickers/quarantines without authentication should return 401")
    void shouldReturn401WhenListingWithoutAuth() throws Exception {
        mockMvc.perform(get("/api/v1/market/tickers/quarantines"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST override-quarantine should return 403 when the user already sold the entire position")
    void shouldReturn403WhenPositionWasFullySold() throws Exception {
        User user = createUser("user-quar-10", "user10@kerno.test");
        String token = "mock-token-10";
        mockJwt(token, user);

        createCompany("PETR4", "Petrobras", "ACOES_BR");
        seedTrade(user, "PETR4", "COMPRA", BigDecimal.TEN, LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5));
        seedTrade(user, "PETR4", "VENDA", BigDecimal.TEN, LocalDateTime.now(ZoneOffset.UTC));
        saveActiveQuarantine("PETR4");

        mockMvc.perform(post("/api/v1/market/tickers/PETR4/override-quarantine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        assertThat(marketTickerQuarantinePort.isQuarantined("PETR4")).isTrue();
    }

    @Test
    @DisplayName("POST override-quarantine should accept a holder of the fractional ticker (PETR4F)")
    void shouldAcceptHolderOfFractionalTicker() throws Exception {
        User user = createUser("user-quar-11", "user11@kerno.test");
        String token = "mock-token-11";
        mockJwt(token, user);

        createCompany("PETR4", "Petrobras", "ACOES_BR");
        seedPosition(user, "PETR4F");
        saveActiveQuarantine("PETR4");

        mockMvc.perform(post("/api/v1/market/tickers/PETR4/override-quarantine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OVERRIDDEN"));
    }

    @Test
    @DisplayName("GET /api/v1/market/tickers/quarantines should not list quarantines already overridden")
    void shouldNotListOverriddenQuarantines() throws Exception {
        User user = createUser("user-quar-12", "user12@kerno.test");
        String token = "mock-token-12";
        mockJwt(token, user);

        createCompany("PETR4", "Petrobras", "ACOES_BR");
        seedPosition(user, "PETR4");
        quarantineJpaRepository.save(MarketTickerQuarantineEntity.builder()
                .ticker("PETR4")
                .status(MarketQuarantineStatus.OVERRIDDEN)
                .frozenPrice(new BigDecimal("40.0000"))
                .anomalousPrice(new BigDecimal("20.0000"))
                .variationPercent(new BigDecimal("50.0000"))
                .createdAt(LocalDateTime.now(ZoneOffset.UTC))
                .updatedAt(LocalDateTime.now(ZoneOffset.UTC))
                .build());

        mockMvc.perform(get("/api/v1/market/tickers/quarantines")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private void saveActiveQuarantine(String ticker) {
        quarantineJpaRepository.save(MarketTickerQuarantineEntity.builder()
                .ticker(ticker)
                .status(MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO)
                .frozenPrice(new BigDecimal("40.0000"))
                .anomalousPrice(new BigDecimal("20.0000"))
                .variationPercent(new BigDecimal("50.0000"))
                .createdAt(LocalDateTime.now(ZoneOffset.UTC))
                .updatedAt(LocalDateTime.now(ZoneOffset.UTC))
                .build());
    }

    private void seedPosition(User user, String ticker) {
        seedTrade(user, ticker, "COMPRA", BigDecimal.TEN, LocalDateTime.now(ZoneOffset.UTC));
    }

    private void seedTrade(User user, String ticker, String side, BigDecimal quantity, LocalDateTime createdAt) {
        tradePort.save(Trade.builder()
                .id(UUID.randomUUID()).userId(user.getGoogleSub()).ticker(ticker).side(side)
                .tradeDate(java.time.LocalDate.now(ZoneOffset.UTC)).quantity(quantity)
                .price(new BigDecimal("40.00")).broker("Clear").assetClass("Ações")
                .createdAt(createdAt).build());
    }

    private User createUser(String sub, String email) {
        User user = User.builder()
                .googleSub(sub)
                .email(email)
                .fullName("Test User")
                .tier(SubscriptionTier.PREMIUM)
                .commercialPlan(CommercialPlan.FOUNDER_LIFETIME)
                .build();
        return userRepository.save(user);
    }

    private void createCompany(String ticker, String name, String assetClass) {
        companyJpaRepository.save(CompanyEntity.builder()
                .id(UUID.randomUUID().toString())
                .ticker(ticker)
                .name(name)
                .assetClass(assetClass)
                .createdAt(LocalDateTime.now(ZoneOffset.UTC))
                .updatedAt(LocalDateTime.now(ZoneOffset.UTC))
                .build());
    }

    private void mockJwt(String token, User user) {
        Jwt jwt = Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .claim("sub", user.getGoogleSub())
                .claim("email", user.getEmail())
                .claim("name", user.getId().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        when(jwtDecoder.decode(token)).thenReturn(jwt);
    }
}
