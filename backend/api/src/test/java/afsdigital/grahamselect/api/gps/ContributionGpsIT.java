package afsdigital.grahamselect.api.gps;

import afsdigital.grahamselect.api.valuation.infrastructure.persistence.BaseRepositoryIT;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities.CompanyEntity;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities.IntrinsicValueEntity;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities.MarketTickerQuarantineEntity;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.entities.StockPriceEntity;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository.CompanyJpaRepository;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository.IntrinsicValueJpaRepository;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository.MarketTickerQuarantineJpaRepository;
import afsdigital.grahamselect.api.valuation.infrastructure.persistence.jpa.repository.StockPriceJpaRepository;
import afsdigital.grahamselect.common.portfolio.application.repository.TradePort;
import afsdigital.grahamselect.common.portfolio.domain.entities.Trade;
import afsdigital.grahamselect.common.user.domain.entities.CommercialPlan;
import afsdigital.grahamselect.common.user.domain.entities.SubscriptionTier;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import afsdigital.grahamselect.valuation.domain.model.MarketQuarantineStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class ContributionGpsIT extends BaseRepositoryIT {

    private static final String PREFS_ACOES_100 = """
            { "targetAcoesBr": 100.00, "targetFiis": 0.00, "targetRendaFixa": 0.00,
              "targetInternacional": 0.00, "targetCripto": 0.00 }
            """;

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private TradePort tradePort;
    @Autowired private CompanyJpaRepository companyJpaRepository;
    @Autowired private StockPriceJpaRepository stockPriceJpaRepository;
    @Autowired private IntrinsicValueJpaRepository intrinsicValueJpaRepository;
    @Autowired private MarketTickerQuarantineJpaRepository quarantineJpaRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockitoBean private JwtDecoder jwtDecoder;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM tb_market_ticker_quarantine");
        jdbcTemplate.update("DELETE FROM tb_ai_diagnostic_cache");
        jdbcTemplate.update("DELETE FROM tb_cerrado_asset_grade");
        jdbcTemplate.update("DELETE FROM tb_cerrado_preferences");
        jdbcTemplate.update("DELETE FROM trades");
        jdbcTemplate.update("DELETE FROM stock_price");
        jdbcTemplate.update("DELETE FROM company_intrinsic_value");
        companyJpaRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Premium recebe linhas com explicabilidade completa, saldos e disclaimer CVM")
    void shouldReturnFullExplainabilityForPremium() throws Exception {
        User user = createUser("gps-premium", SubscriptionTier.PREMIUM, CommercialPlan.FOUNDER_LIFETIME);
        mockJwt("gps-premium-token", user);
        seedAsset(user, "PETR4", "30.00", 10, "10.00", "50.00", LocalDate.now(ZoneOffset.UTC));
        seedAsset(user, "VALE3", "50.00", 10, null, null, null);
        savePreferences("gps-premium-token");
        relaxCeilings("gps-premium-token", "PETR4", "VALE3");

        simulate("gps-premium-token", "{\"amount\": 1500.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upgradeRequired").value(false))
                .andExpect(jsonPath("$.lines", not(empty())))
                .andExpect(jsonPath("$.lines[0].ticker").exists())
                .andExpect(jsonPath("$.lines[0].quantity").isNumber())
                .andExpect(jsonPath("$.lines[0].allocatedAmount").isNumber())
                .andExpect(jsonPath("$.lines[0].preContributionPct").isNumber())
                .andExpect(jsonPath("$.lines[0].effectiveTargetPct").isNumber())
                .andExpect(jsonPath("$.lines[0].postContributionPct").isNumber())
                .andExpect(jsonPath("$.lines[0].qualityGrade").isNumber())
                .andExpect(jsonPath("$.macroClassSummary", hasSize(5)))
                .andExpect(jsonPath("$.unallocatedRiskProtectedBalance").isNumber())
                .andExpect(jsonPath("$.unallocatedEmptyClassBalance").isNumber())
                .andExpect(jsonPath("$.residualChangeBalance").isNumber())
                .andExpect(jsonPath("$.cvmDisclaimer", containsString("Simulação matemática automatizada")));
    }

    @Test
    @DisplayName("Usa o valuation mais recente (LPA/VPA) e o saldo total fecha com o aporte")
    void shouldUseLatestValuationAndBalanceTotals() throws Exception {
        User user = createUser("gps-latest", SubscriptionTier.TRIAL, CommercialPlan.PRO_TRIAL);
        mockJwt("gps-latest-token", user);
        seedAsset(user, "PETR4", "30.00", 10, "10.00", "50.00", LocalDate.now(ZoneOffset.UTC));
        String companyId = companyJpaRepository.findByTicker("PETR4").orElseThrow().getId();
        intrinsicValueJpaRepository.save(IntrinsicValueEntity.builder()
                .id(UUID.randomUUID().toString()).companyId(companyId)
                .calculationDate(LocalDate.now(ZoneOffset.UTC).minusDays(3))
                .intrinsicValue(new BigDecimal("1.00")).eps(new BigDecimal("1.00")).bvps(new BigDecimal("2.00")).build());
        savePreferences("gps-latest-token");
        relaxCeilings("gps-latest-token", "PETR4");

        String body = simulate("gps-latest-token", "{\"amount\": 1000.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upgradeRequired").value(false))
                .andExpect(jsonPath("$.lines[0].lpa").value(10.00))
                .andExpect(jsonPath("$.lines[0].vpa").value(50.00))
                .andReturn().getResponse().getContentAsString();

        com.fasterxml.jackson.databind.JsonNode json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body);
        BigDecimal total = json.get("totalAllocatedAmount").decimalValue()
                .add(json.get("unallocatedRiskProtectedBalance").decimalValue())
                .add(json.get("unallocatedEmptyClassBalance").decimalValue())
                .add(json.get("residualChangeBalance").decimalValue());
        assertThat(total).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("Free pós-trial recebe somente agregação por Macro Classe com indicador de upgrade")
    void shouldReturnOnlyMacroClassAggregationForFree() throws Exception {
        User user = createUser("gps-free", SubscriptionTier.FREE, CommercialPlan.FREE);
        mockJwt("gps-free-token", user);
        seedAsset(user, "PETR4", "30.00", 10, null, null, null);
        savePreferences("gps-free-token");

        simulate("gps-free-token", "{\"amount\": 1000.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upgradeRequired").value(true))
                .andExpect(jsonPath("$.lines", hasSize(0)))
                .andExpect(jsonPath("$.macroClassSummary", hasSize(5)))
                .andExpect(jsonPath("$.cvmDisclaimer").isNotEmpty());
    }

    @Test
    @DisplayName("Sem autenticação retorna 401; sem preferências retorna 404; valor inválido retorna 422")
    void shouldHandleAuthAndErrorCases() throws Exception {
        mockMvc.perform(post("/api/v1/gps/simulate").contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 10}"))
                .andExpect(status().isUnauthorized());

        User user = createUser("gps-errors", SubscriptionTier.PREMIUM, CommercialPlan.FOUNDER_LIFETIME);
        mockJwt("gps-errors-token", user);

        simulate("gps-errors-token", "{\"amount\": 100.00}").andExpect(status().isNotFound());

        savePreferences("gps-errors-token");
        simulate("gps-errors-token", "{\"amount\": 0}").andExpect(status().isUnprocessableEntity());
        simulate("gps-errors-token", "{\"amount\": -5.00}").andExpect(status().isUnprocessableEntity());
        simulate("gps-errors-token", "{\"amount\": 10.123}").andExpect(status().isUnprocessableEntity());
        simulate("gps-errors-token", "{}").andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("Custódia vazia retorna 200 com todo o valor em saldo não alocado")
    void shouldHandleEmptyCustody() throws Exception {
        User user = createUser("gps-empty", SubscriptionTier.PREMIUM, CommercialPlan.FOUNDER_LIFETIME);
        mockJwt("gps-empty-token", user);
        savePreferences("gps-empty-token");

        simulate("gps-empty-token", "{\"amount\": 500.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines", hasSize(0)))
                .andExpect(jsonPath("$.totalAllocatedAmount").value(0.00));
    }

    @Test
    @DisplayName("Ativo em quarentena de evento corporativo não recebe aporte")
    void shouldNotAllocateToQuarantinedTicker() throws Exception {
        User user = createUser("gps-quar", SubscriptionTier.PREMIUM, CommercialPlan.FOUNDER_LIFETIME);
        mockJwt("gps-quar-token", user);
        seedAsset(user, "PETR4", "30.00", 10, null, null, null);
        seedAsset(user, "VALE3", "50.00", 10, null, null, null);
        quarantineJpaRepository.save(MarketTickerQuarantineEntity.builder()
                .ticker("PETR4")
                .status(MarketQuarantineStatus.QUARENTENA_EVENTO_CORPORATIVO)
                .frozenPrice(new BigDecimal("40.0000"))
                .anomalousPrice(new BigDecimal("20.0000"))
                .variationPercent(new BigDecimal("50.0000"))
                .createdAt(LocalDateTime.now(ZoneOffset.UTC))
                .updatedAt(LocalDateTime.now(ZoneOffset.UTC))
                .build());
        savePreferences("gps-quar-token");
        relaxCeilings("gps-quar-token", "PETR4", "VALE3");

        simulate("gps-quar-token", "{\"amount\": 2000.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[?(@.ticker=='PETR4')]", empty()))
                .andExpect(jsonPath("$.lines[?(@.ticker=='VALE3')]", not(empty())));
    }

    @Test
    @DisplayName("Carteira de 100 ativos responde com P95 < 1.0s")
    void shouldRespondUnderOneSecondP95ForHundredAssets() throws Exception {
        User user = createUser("gps-perf", SubscriptionTier.PREMIUM, CommercialPlan.FOUNDER_LIFETIME);
        mockJwt("gps-perf-token", user);
        for (int i = 0; i < 100; i++) {
            seedAsset(user, String.format("TST%02d3", i), "20.00", 10 + i, "5.00", "30.00", LocalDate.now(ZoneOffset.UTC));
        }
        savePreferences("gps-perf-token");
        relaxCeilings("gps-perf-token", java.util.stream.IntStream.range(0, 100)
                .mapToObj(i -> String.format("TST%02d3", i)).toArray(String[]::new));

        simulate("gps-perf-token", "{\"amount\": 5000.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines", not(empty()))); // aquecimento + prova de alocação real

        List<Long> durationsMs = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            long start = System.nanoTime();
            simulate("gps-perf-token", "{\"amount\": 5000.00}").andExpect(status().isOk());
            durationsMs.add((System.nanoTime() - start) / 1_000_000);
        }
        Collections.sort(durationsMs);
        long p95 = durationsMs.get((int) Math.ceil(durationsMs.size() * 0.95) - 1);
        assertThat(p95).as("P95 em ms: %s", durationsMs).isLessThan(1000L);
    }

    /** Define teto de risco personalizado de 100% para que o teto padrão (6%) não bloqueie carteiras pequenas. */
    private void relaxCeilings(String token, String... tickers) throws Exception {
        StringBuilder items = new StringBuilder();
        for (String ticker : tickers) {
            if (items.length() > 0) {
                items.append(',');
            }
            items.append("{\"ticker\":\"").append(ticker).append("\",\"macroClass\":\"ACOES_BR\",")
                    .append("\"subClass\":\"EQUITY_DEFENSIVE\",\"qualityGrade\":9,\"customRiskCeiling\":100.00}");
        }
        mockMvc.perform(put("/api/v1/cerrado/grades")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[" + items + "]}"))
                .andExpect(status().isOk());
    }

    private ResultActions simulate(String token, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/gps/simulate")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void savePreferences(String token) throws Exception {
        mockMvc.perform(put("/api/v1/cerrado/preferences")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PREFS_ACOES_100))
                .andExpect(status().isOk());
    }

    private void seedAsset(User user, String ticker, String price, int qty,
                           String eps, String bvps, LocalDate valuationDate) {
        String companyId = UUID.randomUUID().toString();
        companyJpaRepository.save(CompanyEntity.builder()
                .id(companyId).ticker(ticker).name(ticker).assetClass("Ações")
                .createdAt(LocalDateTime.now(ZoneOffset.UTC)).updatedAt(LocalDateTime.now(ZoneOffset.UTC))
                .build());
        stockPriceJpaRepository.save(StockPriceEntity.builder()
                .id(UUID.randomUUID().toString()).companyId(companyId)
                .priceDate(LocalDate.now(ZoneOffset.UTC)).price(new BigDecimal(price)).build());
        if (valuationDate != null) {
            intrinsicValueJpaRepository.save(IntrinsicValueEntity.builder()
                    .id(UUID.randomUUID().toString()).companyId(companyId).calculationDate(valuationDate)
                    .intrinsicValue(new BigDecimal("100.00")).eps(new BigDecimal(eps)).bvps(new BigDecimal(bvps)).build());
        }
        tradePort.save(Trade.builder()
                .id(UUID.randomUUID()).userId(user.getGoogleSub()).ticker(ticker).side("COMPRA")
                .tradeDate(LocalDate.now(ZoneOffset.UTC)).quantity(BigDecimal.valueOf(qty))
                .price(new BigDecimal(price)).broker("Clear").assetClass("Ações")
                .createdAt(LocalDateTime.now(ZoneOffset.UTC)).build());
    }

    private User createUser(String sub, SubscriptionTier tier, CommercialPlan plan) {
        return userRepository.save(User.builder()
                .googleSub(sub).email(sub + "@kerno.test").fullName("GPS IT User")
                .tier(tier).commercialPlan(plan).build());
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
