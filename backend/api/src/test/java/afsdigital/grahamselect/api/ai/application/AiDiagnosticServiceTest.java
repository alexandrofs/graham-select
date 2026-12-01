package afsdigital.grahamselect.api.ai.application;

import afsdigital.grahamselect.api.user.service.SubscriptionTierService;
import afsdigital.grahamselect.common.ai.application.dto.AiDiagnosticResponseDto;
import afsdigital.grahamselect.common.ai.application.dto.AiLocalMetricsDto;
import afsdigital.grahamselect.common.ai.application.port.AiDiagnosticCachePort;
import afsdigital.grahamselect.common.ai.application.service.AiDiagnosticCacheService;
import afsdigital.grahamselect.common.ai.application.service.AiFinOpsRateLimitService;
import afsdigital.grahamselect.common.ai.application.service.DeterministicPortfolioFallbackGenerator;
import afsdigital.grahamselect.common.ai.application.service.PiiSanitizer;
import afsdigital.grahamselect.common.ai.application.service.PortfolioStateHashCalculator;
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiDiagnosticNotFoundException;
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiRateLimitExceededException;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticCompletedEvent;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticRequestedEvent;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticBlocks;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticCacheEntry;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticResult;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticSource;
import afsdigital.grahamselect.common.ai.domain.model.AiFeedbackRating;
import afsdigital.grahamselect.common.ai.domain.model.AiUsageStatus;
import afsdigital.grahamselect.common.ai.domain.model.RawPortfolioPosition;
import afsdigital.grahamselect.common.ai.domain.model.RawPortfolioSnapshot;
import afsdigital.grahamselect.common.ai.domain.service.TickerAllowlistCatalog;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import afsdigital.grahamselect.common.user.domain.entities.CommercialPlan;
import afsdigital.grahamselect.common.user.domain.entities.SubscriptionTier;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiDiagnosticServiceTest {

    private static final Long USER_ID = 10L;
    private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");

    private UserRepository userRepository;
    private SubscriptionTierService subscriptionTierService;
    private AiPortfolioSnapshotAssembler assembler;
    private AiDiagnosticCacheService cacheService;
    private AiDiagnosticCachePort cachePort;
    private AiFinOpsRateLimitService rateLimitService;
    private KafkaTemplate<String, Object> kafkaTemplate;
    private ObjectMapper objectMapper;
    private AiDiagnosticService service;
    private User user;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        userRepository = mock(UserRepository.class);
        subscriptionTierService = mock(SubscriptionTierService.class);
        assembler = mock(AiPortfolioSnapshotAssembler.class);
        cacheService = mock(AiDiagnosticCacheService.class);
        cachePort = mock(AiDiagnosticCachePort.class);
        rateLimitService = mock(AiFinOpsRateLimitService.class);
        kafkaTemplate = mock(KafkaTemplate.class);
        objectMapper = JsonMapper.builder().findAndAddModules().build();

        TickerAllowlistCatalog catalog = new TickerAllowlistCatalog();
        service = new AiDiagnosticService(
                userRepository,
                subscriptionTierService,
                assembler,
                new PiiSanitizer(catalog),
                new PortfolioStateHashCalculator(catalog),
                new DeterministicPortfolioFallbackGenerator(),
                cacheService,
                cachePort,
                rateLimitService,
                kafkaTemplate,
                objectMapper,
                Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofMillis(300)
        );

        user = User.builder()
                .id(USER_ID)
                .googleSub("sub-10")
                .email("pro@kerno.test")
                .tier(SubscriptionTier.PREMIUM)
                .commercialPlan(CommercialPlan.FOUNDER_LIFETIME)
                .build();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(subscriptionTierService.resolveEffectiveTier(eq(user), anyBoolean())).thenReturn(SubscriptionTier.PREMIUM);
        when(assembler.assemble(user)).thenReturn(assembledPortfolio());
        when(rateLimitService.getUsageStatus(USER_ID)).thenReturn(usage(1));
        when(cacheService.findValidDiagnostic(eq(USER_ID), anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        service.shutdown();
    }

    @Test
    void shouldReturnEmptyOnCacheMissForGet() {
        when(cacheService.findLatestDiagnostic(USER_ID)).thenReturn(Optional.empty());

        assertThat(service.getCachedDiagnostic(USER_ID)).isEmpty();
    }

    @Test
    void shouldReturnCachedDiagnosticWithLocalMetricsAndFeedbackOnGet() throws Exception {
        AiDiagnosticCacheEntry entry = cachedEntry(42L, AiFeedbackRating.USEFUL);
        when(cacheService.findLatestDiagnostic(USER_ID)).thenReturn(Optional.of(entry));

        AiDiagnosticResponseDto dto = service.getCachedDiagnostic(USER_ID).orElseThrow();

        assertThat(dto.diagnosticId()).isEqualTo(42L);
        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.LLM);
        assertThat(dto.isCached()).isTrue();
        assertThat(dto.isFreeTier()).isFalse();
        assertThat(dto.feedbackRating()).isEqualTo(AiFeedbackRating.USEFUL);
        assertThat(dto.localMetrics().totalNetWorthBrl()).isEqualByComparingTo("420000.00");
        assertThat(dto.usage().dailyCallsUsed()).isEqualTo(1);
    }

    @Test
    void shouldTreatExpiredCacheAsMissOnGet() throws Exception {
        AiDiagnosticCacheEntry expired = new AiDiagnosticCacheEntry(
                7L, USER_ID, "hash", "gemini-2.5-flash", "kerno-ai-v1", cachedPayloadJson(),
                LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).minusHours(25),
                LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).minusHours(1)
        );
        when(cacheService.findLatestDiagnostic(USER_ID)).thenReturn(Optional.of(expired));

        assertThat(service.getCachedDiagnostic(USER_ID)).isEmpty();
    }

    @Test
    void shouldReturnEmptyOnGetForFreeTier() {
        when(subscriptionTierService.resolveEffectiveTier(eq(user), anyBoolean())).thenReturn(SubscriptionTier.FREE);

        assertThat(service.getCachedDiagnostic(USER_ID)).isEmpty();
        verify(cacheService, never()).findLatestDiagnostic(any());
    }

    @Test
    void shouldDeliverDeterministicBlockOneOnlyForFreeTierWithoutLlmOrDebit() {
        when(subscriptionTierService.resolveEffectiveTier(eq(user), anyBoolean())).thenReturn(SubscriptionTier.FREE);

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.DETERMINISTIC_FALLBACK);
        assertThat(dto.isFreeTier()).isTrue();
        assertThat(dto.blocks().resumoExecutivo()).isNotBlank();
        assertThat(dto.blocks().pontosFortes()).isNull();
        assertThat(dto.blocks().alertasDeRiscoEConcentracao()).isNull();
        assertThat(dto.blocks().racionalDoPlanoDeAporte()).isNull();
        assertThat(dto.localMetrics().assetCount()).isEqualTo(2);
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any());
        verify(rateLimitService, never()).consumeQuotaOrThrow(any(), any());
    }

    @Test
    void shouldServeValidCacheOnPostWithoutDebit() throws Exception {
        AiDiagnosticCacheEntry entry = cachedEntry(55L, null);
        when(cacheService.findValidDiagnostic(eq(USER_ID), anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(entry));

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.isCached()).isTrue();
        assertThat(dto.diagnosticId()).isEqualTo(55L);
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any());
        verify(rateLimitService, never()).consumeQuotaOrThrow(any(), any());
    }

    @Test
    void shouldThrow429WithLatestDiagnosticWhenDailyQuotaExhaustedBeforeDispatch() throws Exception {
        when(rateLimitService.getUsageStatus(USER_ID)).thenReturn(usage(5));
        AiDiagnosticCacheEntry latest = cachedEntry(99L, null);
        when(cacheService.findLatestDiagnostic(USER_ID)).thenReturn(Optional.of(latest));

        assertThatThrownBy(() -> service.generateDiagnostic(USER_ID))
                .isInstanceOf(AiRateLimitExceededException.class)
                .satisfies(ex -> {
                    AiRateLimitExceededException rle = (AiRateLimitExceededException) ex;
                    assertThat(rle.getLatestDiagnostic().id()).isEqualTo(99L);
                    assertThat(rle.getDailyCallsUsed()).isEqualTo(5);
                });
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any());
        verify(rateLimitService, never()).consumeQuotaOrThrow(any(), any());
    }

    @Test
    void shouldDebitQuotaOnlyAfterLlmSuccessAndPersistCache() {
        when(kafkaTemplate.send(eq(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC), anyString(), any()))
                .thenAnswer(invocation -> {
                    AiDiagnosticRequestedEvent event = invocation.getArgument(2);
                    assertThat(event.userId()).isEqualTo(USER_ID);
                    assertThat(objectMapper.writeValueAsString(event.sanitizedSnapshot()))
                            .doesNotContain("R$")
                            .doesNotContain("420000")
                            .doesNotContain("pro@kerno.test");
                    service.completePendingRequest(new AiDiagnosticCompletedEvent(
                            event.requestId(),
                            USER_ID,
                            AiDiagnosticResult.fromLlm(llmBlocks(), "gemini-2.5-flash")
                    ));
                    return CompletableFuture.completedFuture(mock(SendResult.class));
                });
        when(rateLimitService.consumeQuotaOrThrow(USER_ID, CommercialPlan.FOUNDER_LIFETIME)).thenReturn(usage(2));
        when(cacheService.saveDiagnostic(eq(USER_ID), anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> new AiDiagnosticCacheEntry(
                        123L, USER_ID, invocation.getArgument(1), invocation.getArgument(2),
                        invocation.getArgument(3), invocation.getArgument(4),
                        LocalDateTime.ofInstant(NOW, ZoneOffset.UTC),
                        LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).plusHours(24)
                ));

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.LLM);
        assertThat(dto.diagnosticId()).isEqualTo(123L);
        assertThat(dto.isCached()).isFalse();
        assertThat(dto.usage().dailyCallsUsed()).isEqualTo(2);
        assertThat(dto.blocks().pontosFortes()).isEqualTo("Pontos fortes LLM.");
        verify(rateLimitService).consumeQuotaOrThrow(USER_ID, CommercialPlan.FOUNDER_LIFETIME);
        assertThat(service.pendingRequestCount()).isZero();
    }

    @Test
    void shouldCancelInFlightRequestWhenUserIsPurgedAndPersistNothing() {
        when(kafkaTemplate.send(eq(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC), anyString(), any()))
                .thenAnswer(invocation -> {
                    assertThat(service.cancelPendingRequestsForUser(USER_ID)).isEqualTo(1);
                    return CompletableFuture.completedFuture(mock(SendResult.class));
                });

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isNotEqualTo(AiDiagnosticSource.LLM);
        verify(cacheService, never()).saveDiagnostic(any(), anyString(), anyString(), anyString(), anyString());
        verify(rateLimitService, never()).consumeQuotaOrThrow(any(), any());
        assertThat(service.pendingRequestCount()).isZero();
        assertThat(service.cancelPendingRequestsForUser(USER_ID)).isZero();
    }

    @Test
    void shouldStillDeliverLlmResultWithUsageBeforeWhenPostSuccessDebitRaces() {
        stubWorkerRepliesWithLlm();
        when(rateLimitService.consumeQuotaOrThrow(USER_ID, CommercialPlan.FOUNDER_LIFETIME))
                .thenThrow(new AiRateLimitExceededException("race", null, 5, 5, 5, 30));
        when(cacheService.saveDiagnostic(eq(USER_ID), anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> new AiDiagnosticCacheEntry(
                        321L, USER_ID, invocation.getArgument(1), invocation.getArgument(2),
                        invocation.getArgument(3), invocation.getArgument(4),
                        LocalDateTime.ofInstant(NOW, ZoneOffset.UTC),
                        LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).plusHours(24)
                ));

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.LLM);
        assertThat(dto.usage()).isEqualTo(usage(1));
        assertThat(dto.diagnosticId()).isEqualTo(321L);
    }

    @Test
    void shouldStillDeliverLlmResultWithNullIdWhenCachePersistenceFails() {
        stubWorkerRepliesWithLlm();
        when(rateLimitService.consumeQuotaOrThrow(USER_ID, CommercialPlan.FOUNDER_LIFETIME)).thenReturn(usage(2));
        when(cacheService.saveDiagnostic(eq(USER_ID), anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new IllegalStateException("db down"));

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.LLM);
        assertThat(dto.diagnosticId()).isNull();
        assertThat(dto.usage().dailyCallsUsed()).isEqualTo(2);
    }

    private void stubWorkerRepliesWithLlm() {
        when(kafkaTemplate.send(eq(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC), anyString(), any()))
                .thenAnswer(invocation -> {
                    AiDiagnosticRequestedEvent event = invocation.getArgument(2);
                    service.completePendingRequest(new AiDiagnosticCompletedEvent(
                            event.requestId(),
                            USER_ID,
                            AiDiagnosticResult.fromLlm(llmBlocks(), "gemini-2.5-flash")
                    ));
                    return CompletableFuture.completedFuture(mock(SendResult.class));
                });
    }

    @Test
    void shouldFallbackWithoutDebitOnTimeoutAndCleanPendingMap() {
        when(kafkaTemplate.send(eq(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.DETERMINISTIC_FALLBACK);
        assertThat(dto.isFreeTier()).isFalse();
        assertThat(dto.diagnosticId()).isNull();
        assertThat(dto.blocks().hasAllNonBlankBlocks()).isTrue();
        assertThat(dto.localMetrics().totalNetWorthBrl()).isEqualByComparingTo("420000.00");
        verify(rateLimitService, never()).consumeQuotaOrThrow(any(), any());
        verify(cacheService, never()).saveDiagnostic(any(), any(), any(), any(), any());
        assertThat(service.pendingRequestCount()).isZero();
    }

    @Test
    void shouldFallbackWithNonBlankBlocksWhenPortfolioHasNetWorthButNoClassifiedPositions() {
        RawPortfolioSnapshot unclassified = RawPortfolioSnapshot.builder()
                .userId(USER_ID)
                .totalNetWorthBrl(new BigDecimal("1000.00"))
                .positions(List.of())
                .targetAllocationsPercent(Map.of())
                .build();
        AiLocalMetricsDto metrics = new AiLocalMetricsDto(
                new BigDecimal("1000.00"), 2, null, new BigDecimal("0.00"), true);
        when(assembler.assemble(user))
                .thenReturn(new AiPortfolioSnapshotAssembler.AssembledPortfolio(unclassified, metrics));
        when(kafkaTemplate.send(eq(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.DETERMINISTIC_FALLBACK);
        assertThat(dto.blocks().hasAllNonBlankBlocks()).isTrue();
        assertThat(dto.localMetrics().totalNetWorthBrl()).isEqualByComparingTo("1000.00");
        verify(rateLimitService, never()).consumeQuotaOrThrow(any(), any());
        assertThat(service.pendingRequestCount()).isZero();
    }

    @Test
    void shouldFallbackWithoutDebitWhenKafkaSendFails() {
        when(kafkaTemplate.send(eq(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.DETERMINISTIC_FALLBACK);
        verify(rateLimitService, never()).consumeQuotaOrThrow(any(), any());
        assertThat(service.pendingRequestCount()).isZero();
    }

    @Test
    void shouldNotDebitWhenWorkerRepliesWithDeterministicFallback() {
        when(kafkaTemplate.send(eq(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC), anyString(), any()))
                .thenAnswer(invocation -> {
                    AiDiagnosticRequestedEvent event = invocation.getArgument(2);
                    service.completePendingRequest(new AiDiagnosticCompletedEvent(
                            event.requestId(),
                            USER_ID,
                            AiDiagnosticResult.fromFallback(llmBlocks(), "CVM_REGULATORY_VIOLATION")
                    ));
                    return CompletableFuture.completedFuture(mock(SendResult.class));
                });

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.DETERMINISTIC_FALLBACK);
        verify(rateLimitService, never()).consumeQuotaOrThrow(any(), any());
        verify(cacheService, never()).saveDiagnostic(any(), any(), any(), any(), any());
    }

    @Test
    void shouldResolveDefaultCommercialPlanWhenUserCommercialPlanIsNull() {
        stubWorkerRepliesWithLlm();
        user.setCommercialPlan(null);
        when(subscriptionTierService.resolveEffectiveTier(user, false)).thenReturn(SubscriptionTier.TRIAL);
        when(rateLimitService.consumeQuotaOrThrow(USER_ID, CommercialPlan.PRO_TRIAL)).thenReturn(usage(2));

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.LLM);
        verify(rateLimitService).consumeQuotaOrThrow(USER_ID, CommercialPlan.PRO_TRIAL);
    }

    @Test
    void shouldSurviveUnexpectedRuntimeExceptionDuringFinOpsDebit() {
        stubWorkerRepliesWithLlm();
        when(rateLimitService.consumeQuotaOrThrow(USER_ID, CommercialPlan.FOUNDER_LIFETIME))
                .thenThrow(new RuntimeException("Transient DB deadlock"));

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.LLM);
        assertThat(dto.usage().dailyCallsUsed()).isEqualTo(1); // falls back to usageBefore
    }

    @Test
    void shouldHandleCancellationGracefullyWithFallback() {
        when(kafkaTemplate.send(eq(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC), anyString(), any()))
                .thenAnswer(invocation -> {
                    service.shutdown();
                    return CompletableFuture.completedFuture(mock(SendResult.class));
                });

        AiDiagnosticResponseDto dto = service.generateDiagnostic(USER_ID);

        assertThat(dto.source()).isEqualTo(AiDiagnosticSource.DETERMINISTIC_FALLBACK);
        verify(rateLimitService, never()).consumeQuotaOrThrow(any(), any());
    }

    @Test
    void shouldIgnoreCompletionForUnknownRequestId() {
        boolean completed = service.completePendingRequest(new AiDiagnosticCompletedEvent(
                "unknown", USER_ID, AiDiagnosticResult.fromLlm(llmBlocks(), "gemini-2.5-flash")
        ));

        assertThat(completed).isFalse();
        assertThat(service.completePendingRequest(null)).isFalse();
    }

    @Test
    void shouldPersistFeedbackForOwnedDiagnostic() {
        when(cachePort.updateFeedback(eq(10L), eq(USER_ID), eq(AiFeedbackRating.USEFUL), any())).thenReturn(true);

        service.submitFeedback(USER_ID, 10L, AiFeedbackRating.USEFUL);

        verify(cachePort).updateFeedback(eq(10L), eq(USER_ID), eq(AiFeedbackRating.USEFUL),
                eq(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC)));
    }

    @Test
    void shouldRejectFeedbackForDiagnosticNotOwned() {
        when(cachePort.updateFeedback(eq(10L), eq(USER_ID), any(), any())).thenReturn(false);

        assertThatThrownBy(() -> service.submitFeedback(USER_ID, 10L, AiFeedbackRating.NOT_USEFUL))
                .isInstanceOf(AiDiagnosticNotFoundException.class);
    }

    private AiDiagnosticCacheEntry cachedEntry(Long id, AiFeedbackRating rating) throws Exception {
        LocalDateTime now = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);
        return new AiDiagnosticCacheEntry(
                id, USER_ID, "hash", "gemini-2.5-flash", "kerno-ai-v1", cachedPayloadJson(),
                now.minusHours(1), now.plusHours(23), rating, rating != null ? now : null
        );
    }

    private String cachedPayloadJson() throws Exception {
        return objectMapper.writeValueAsString(new AiDiagnosticService.CachedDiagnosticPayload(
                llmBlocks(),
                "gemini-2.5-flash",
                NOW.atOffset(ZoneOffset.UTC),
                metrics()
        ));
    }

    private static AiDiagnosticBlocks llmBlocks() {
        return new AiDiagnosticBlocks(
                "Resumo LLM.", "Pontos fortes LLM.", "Alertas LLM.", "Racional LLM."
        );
    }

    private static AiLocalMetricsDto metrics() {
        return new AiLocalMetricsDto(
                new BigDecimal("420000.00"), 2, new BigDecimal("8.1"), new BigDecimal("46200.00"), true
        );
    }

    private static AiUsageStatus usage(int dailyUsed) {
        return new AiUsageStatus(dailyUsed, 5, dailyUsed, 30, LocalDate.of(2026, 11, 29));
    }

    private static AiPortfolioSnapshotAssembler.AssembledPortfolio assembledPortfolio() {
        RawPortfolioSnapshot raw = RawPortfolioSnapshot.builder()
                .userId(USER_ID)
                .ownerName("Mariana")
                .email("pro@kerno.test")
                .totalNetWorthBrl(new BigDecimal("420000.00"))
                .positions(List.of(
                        RawPortfolioPosition.builder()
                                .rawTicker("BBAS3")
                                .macroClass(MacroClass.ACOES_BR)
                                .quantity(new BigDecimal("100"))
                                .weightPercent(new BigDecimal("60.00"))
                                .marketValueBrl(new BigDecimal("252000.00"))
                                .qualityGrade(9)
                                .build(),
                        RawPortfolioPosition.builder()
                                .rawTicker("CDB Banco X")
                                .macroClass(MacroClass.RENDA_FIXA)
                                .quantity(new BigDecimal("1"))
                                .weightPercent(new BigDecimal("40.00"))
                                .marketValueBrl(new BigDecimal("168000.00"))
                                .qualityGrade(4)
                                .build()
                ))
                .targetAllocationsPercent(Map.of(
                        MacroClass.ACOES_BR, new BigDecimal("50"),
                        MacroClass.RENDA_FIXA, new BigDecimal("50")
                ))
                .build();
        return new AiPortfolioSnapshotAssembler.AssembledPortfolio(raw, metrics());
    }
}
