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
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiFreeTierNotAllowedException;
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiRateLimitExceededException;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticCompletedEvent;
import afsdigital.grahamselect.common.ai.domain.events.AiDiagnosticRequestedEvent;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticBlocks;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticCacheEntry;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticResult;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticSource;
import afsdigital.grahamselect.common.ai.domain.model.AiFeedbackRating;
import afsdigital.grahamselect.common.ai.domain.model.AiUsageStatus;
import afsdigital.grahamselect.common.ai.domain.model.SanitizedPortfolioSnapshot;
import afsdigital.grahamselect.common.domain.entities.TopicConstants;
import afsdigital.grahamselect.common.user.domain.entities.CommercialPlan;
import afsdigital.grahamselect.common.user.domain.entities.SubscriptionTier;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Orchestrates the Kerno AI diagnostic flow in {@code api}:
 * <ol>
 *     <li>aggregates the deterministic {@code RawPortfolioSnapshot} and local BRL metrics;</li>
 *     <li>sanitizes it via {@link PiiSanitizer} (zero PII / zero BRL to the LLM);</li>
 *     <li>serves the 24h cache (no FinOps debit) or checks the daily quota before sending;</li>
 *     <li>publishes {@code ai-diagnostic-requested} and awaits the broadcast
 *     {@code ai-diagnostic-completed} reply for at most 15s (pending map cleaned on completion);</li>
 *     <li>debits the FinOps quota strictly after an {@code LLM} result, falling back to the local
 *     {@link DeterministicPortfolioFallbackGenerator} (zero debit) on timeout, failure or FREE tier.</li>
 * </ol>
 */
@Slf4j
@Service
public class AiDiagnosticService {

    public static final Duration DEFAULT_LLM_TIMEOUT = Duration.ofSeconds(15);
    static final String CACHE_MODEL_VERSION = "gemini-2.5-flash";
    static final String CACHE_PROMPT_VERSION = "kerno-ai-v1";

    private final UserRepository userRepository;
    private final SubscriptionTierService subscriptionTierService;
    private final AiPortfolioSnapshotAssembler snapshotAssembler;
    private final PiiSanitizer piiSanitizer;
    private final PortfolioStateHashCalculator hashCalculator;
    private final DeterministicPortfolioFallbackGenerator fallbackGenerator;
    private final AiDiagnosticCacheService cacheService;
    private final AiDiagnosticCachePort cachePort;
    private final AiFinOpsRateLimitService rateLimitService;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Duration llmTimeout;
    private final ExecutorService publishExecutor = Executors.newVirtualThreadPerTaskExecutor();
    private final Map<String, CompletableFuture<AiDiagnosticResult>> pendingRequests = new ConcurrentHashMap<>();
    private final Map<String, Long> pendingRequestOwners = new ConcurrentHashMap<>();

    @Autowired
    public AiDiagnosticService(
            UserRepository userRepository,
            SubscriptionTierService subscriptionTierService,
            AiPortfolioSnapshotAssembler snapshotAssembler,
            PiiSanitizer piiSanitizer,
            PortfolioStateHashCalculator hashCalculator,
            DeterministicPortfolioFallbackGenerator fallbackGenerator,
            AiDiagnosticCacheService cacheService,
            AiDiagnosticCachePort cachePort,
            AiFinOpsRateLimitService rateLimitService,
            KafkaTemplate<String, Object> kafkaTemplate,
            ObjectMapper objectMapper
    ) {
        this(userRepository, subscriptionTierService, snapshotAssembler, piiSanitizer, hashCalculator,
                fallbackGenerator, cacheService, cachePort, rateLimitService, kafkaTemplate, objectMapper,
                Clock.systemUTC(), DEFAULT_LLM_TIMEOUT);
    }

    AiDiagnosticService(
            UserRepository userRepository,
            SubscriptionTierService subscriptionTierService,
            AiPortfolioSnapshotAssembler snapshotAssembler,
            PiiSanitizer piiSanitizer,
            PortfolioStateHashCalculator hashCalculator,
            DeterministicPortfolioFallbackGenerator fallbackGenerator,
            AiDiagnosticCacheService cacheService,
            AiDiagnosticCachePort cachePort,
            AiFinOpsRateLimitService rateLimitService,
            KafkaTemplate<String, Object> kafkaTemplate,
            ObjectMapper objectMapper,
            Clock clock,
            Duration llmTimeout
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.subscriptionTierService = Objects.requireNonNull(subscriptionTierService);
        this.snapshotAssembler = Objects.requireNonNull(snapshotAssembler);
        this.piiSanitizer = Objects.requireNonNull(piiSanitizer);
        this.hashCalculator = Objects.requireNonNull(hashCalculator);
        this.fallbackGenerator = Objects.requireNonNull(fallbackGenerator);
        this.cacheService = Objects.requireNonNull(cacheService);
        this.cachePort = Objects.requireNonNull(cachePort);
        this.rateLimitService = Objects.requireNonNull(rateLimitService);
        this.kafkaTemplate = Objects.requireNonNull(kafkaTemplate);
        this.objectMapper = Objects.requireNonNull(objectMapper);
        this.clock = Objects.requireNonNull(clock);
        if (llmTimeout == null || llmTimeout.isNegative() || llmTimeout.isZero()
                || llmTimeout.compareTo(DEFAULT_LLM_TIMEOUT) > 0) {
            this.llmTimeout = DEFAULT_LLM_TIMEOUT;
        } else {
            this.llmTimeout = llmTimeout;
        }
    }

    /**
     * Returns the latest valid (&lt; 24h) cached LLM diagnostic without debiting FinOps quota,
     * or empty for cache miss (HTTP 204). Uses a single indexed lookup to stay under 400ms.
     */
    public Optional<AiDiagnosticResponseDto> getCachedDiagnostic(Long userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        User user = findUser(userId);
        if (isFreeTier(user, false)) {
            log.info("Kerno AI cache lookup skipped for FREE tier userId={}", userId);
            return Optional.empty();
        }
        LocalDateTime nowUtc = LocalDateTime.now(clock);
        Optional<AiDiagnosticCacheEntry> latest = cacheService.findLatestDiagnostic(userId)
                .filter(entry -> !entry.isExpired(nowUtc));
        if (latest.isEmpty()) {
            log.info("Kerno AI cache miss userId={}", userId);
            return Optional.empty();
        }
        Optional<AiDiagnosticResponseDto> dto = toCachedResponse(latest.get(), rateLimitService.getUsageStatus(userId));
        log.info("Kerno AI cache lookup userId={} hit={}", userId, dto.isPresent());
        return dto;
    }

    /**
     * Generates (or serves from cache) a Kerno AI diagnostic for the authenticated user.
     *
     * @throws AiRateLimitExceededException when the Pro/Founder daily/monthly quota is exhausted (HTTP 429)
     */
    public AiDiagnosticResponseDto generateDiagnostic(Long userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        User user = findUser(userId);
        AiPortfolioSnapshotAssembler.AssembledPortfolio assembled = snapshotAssembler.assemble(user);
        SanitizedPortfolioSnapshot sanitized = piiSanitizer.sanitize(assembled.rawSnapshot());
        AiLocalMetricsDto localMetrics = assembled.localMetrics();

        if (isFreeTier(user, true)) {
            AiDiagnosticResult freeResult = fallbackGenerator.generate(sanitized, "FREE_TIER");
            log.info("Kerno AI deterministic diagnostic delivered for FREE tier userId={} llmCalls=0", userId);
            return new AiDiagnosticResponseDto(
                    null,
                    AiDiagnosticSource.DETERMINISTIC_FALLBACK,
                    false,
                    true,
                    new AiDiagnosticBlocks(freeResult.blocks().resumoExecutivo(), null, null, null),
                    localMetrics,
                    null,
                    null,
                    freeResult.generatedAt()
            );
        }

        String portfolioStateHash = hashCalculator.calculate(assembled.rawSnapshot());
        Optional<AiDiagnosticCacheEntry> cached = cacheService.findValidDiagnostic(
                userId, portfolioStateHash, CACHE_MODEL_VERSION, CACHE_PROMPT_VERSION
        );
        if (cached.isPresent()) {
            Optional<AiDiagnosticResponseDto> cachedDto =
                    toCachedResponse(cached.get(), rateLimitService.getUsageStatus(userId));
            if (cachedDto.isPresent()) {
                log.info("Kerno AI diagnostic served from cache userId={} diagnosticId={} finOpsDebit=0",
                        userId, cached.get().id());
                return cachedDto.get();
            }
        }

        AiUsageStatus usageBefore = rateLimitService.getUsageStatus(userId);
        if (usageBefore.dailyRemaining() <= 0 || usageBefore.monthlyRemaining() <= 0) {
            AiDiagnosticCacheEntry latest = cacheService.findLatestDiagnostic(userId).orElse(null);
            AiRateLimitExceededException exception = new AiRateLimitExceededException(
                    String.format(
                            "Limite de análises de IA atingido (%d/%d diário, %d/%d mensal).",
                            usageBefore.dailyCallsUsed(),
                            usageBefore.dailyLimit(),
                            usageBefore.monthlyCallsUsed(),
                            usageBefore.monthlyLimit()
                    ),
                    latest,
                    usageBefore.dailyCallsUsed(),
                    usageBefore.dailyLimit(),
                    usageBefore.monthlyCallsUsed(),
                    usageBefore.monthlyLimit()
            );
            log.error("Kerno AI quota exhausted before dispatch userId={} daily={}/{} monthly={}/{}",
                    userId, usageBefore.dailyCallsUsed(), usageBefore.dailyLimit(),
                    usageBefore.monthlyCallsUsed(), usageBefore.monthlyLimit(), exception);
            throw exception;
        }

        AiDiagnosticResult result = requestRemoteDiagnostic(userId, sanitized);

        if (result.source() != AiDiagnosticSource.LLM) {
            log.info("Kerno AI deterministic fallback delivered userId={} reason={} finOpsDebit=0",
                    userId, result.fallbackReason());
            return new AiDiagnosticResponseDto(
                    null,
                    AiDiagnosticSource.DETERMINISTIC_FALLBACK,
                    false,
                    false,
                    result.blocks(),
                    localMetrics,
                    usageBefore,
                    null,
                    result.generatedAt()
            );
        }

        AiUsageStatus usageAfter = debitAfterLlmSuccess(user, usageBefore);
        Long diagnosticId = persistLlmResult(userId, portfolioStateHash, result, localMetrics);
        log.info("Kerno AI LLM diagnostic delivered userId={} diagnosticId={} dailyUsed={}/{}",
                userId, diagnosticId, usageAfter.dailyCallsUsed(), usageAfter.dailyLimit());
        return new AiDiagnosticResponseDto(
                diagnosticId,
                AiDiagnosticSource.LLM,
                false,
                false,
                result.blocks(),
                localMetrics,
                usageAfter,
                null,
                result.generatedAt()
        );
    }

    /**
     * Persists SM-5 feedback strictly for a diagnostic owned by {@code userId} (anti-IDOR).
     *
     * @throws AiDiagnosticNotFoundException when the diagnostic does not exist or belongs to another user
     */
    public void submitFeedback(Long userId, Long diagnosticId, AiFeedbackRating rating) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(diagnosticId, "diagnosticId must not be null");
        Objects.requireNonNull(rating, "rating must not be null");

        boolean updated = cachePort.updateFeedback(diagnosticId, userId, rating, LocalDateTime.now(clock));
        if (!updated) {
            AiDiagnosticNotFoundException exception = new AiDiagnosticNotFoundException(
                    "Diagnóstico do Kerno AI não encontrado para o usuário autenticado."
            );
            log.error("[SM-5] Kerno AI feedback rejected (not found or not owned) userId={} diagnosticId={}",
                    userId, diagnosticId, exception);
            throw exception;
        }
        log.info("[SM-5] Kerno AI feedback recorded userId={} diagnosticId={} rating={}",
                userId, diagnosticId, rating);
    }

    /**
     * Completes a pending request awaiting a broadcast {@code ai-diagnostic-completed} reply.
     * Replies for requests owned by other pods (or already timed out) are ignored.
     *
     * @return true when a local pending request was completed
     */
    public boolean completePendingRequest(AiDiagnosticCompletedEvent event) {
        if (event == null || event.requestId() == null || event.result() == null) {
            return false;
        }
        CompletableFuture<AiDiagnosticResult> future = pendingRequests.get(event.requestId());
        if (future == null) {
            return false;
        }
        return future.complete(event.result());
    }

    /**
     * Cancels every in-flight Kerno AI request of a purged user (LGPD), so no result is persisted afterwards.
     *
     * @return number of cancelled requests
     */
    public int cancelPendingRequestsForUser(Long userId) {
        if (userId == null) {
            return 0;
        }
        int cancelled = 0;
        for (Map.Entry<String, Long> owner : pendingRequestOwners.entrySet()) {
            if (userId.equals(owner.getValue())) {
                CompletableFuture<AiDiagnosticResult> future = pendingRequests.get(owner.getKey());
                if (future != null && future.cancel(true)) {
                    cancelled++;
                }
                pendingRequestOwners.remove(owner.getKey());
            }
        }
        log.info("Kerno AI pending requests cancelled for purged userId={} count={}", userId, cancelled);
        return cancelled;
    }

    int pendingRequestCount() {
        return pendingRequests.size();
    }

    /**
     * Converts a cache entry into the REST DTO (used for 200 cache hits and 429 latestDiagnostic).
     */
    public Optional<AiDiagnosticResponseDto> toCachedResponse(AiDiagnosticCacheEntry entry, AiUsageStatus usage) {
        if (entry == null || entry.jsonPayload() == null) {
            return Optional.empty();
        }
        try {
            CachedDiagnosticPayload payload = objectMapper.readValue(entry.jsonPayload(), CachedDiagnosticPayload.class);
            if (payload.blocks() == null || !payload.blocks().hasAllNonBlankBlocks()) {
                log.warn("Kerno AI cache entry diagnosticId={} has incomplete blocks; ignoring", entry.id());
                return Optional.empty();
            }
            OffsetDateTime generatedAt = payload.generatedAt() != null
                    ? payload.generatedAt()
                    : (entry.createdAt() != null ? entry.createdAt().atOffset(ZoneOffset.UTC) : null);
            return Optional.of(new AiDiagnosticResponseDto(
                    entry.id(),
                    AiDiagnosticSource.LLM,
                    true,
                    false,
                    payload.blocks(),
                    payload.localMetrics() != null ? payload.localMetrics() : AiLocalMetricsDto.empty(),
                    usage,
                    entry.feedbackRating(),
                    generatedAt
            ));
        } catch (JsonProcessingException ex) {
            log.error("Failed to deserialize Kerno AI cache payload diagnosticId={}", entry.id(), ex);
            return Optional.empty();
        }
    }

    private AiDiagnosticResult requestRemoteDiagnostic(Long userId, SanitizedPortfolioSnapshot sanitized) {
        String requestId = UUID.randomUUID().toString();
        AiDiagnosticRequestedEvent event = new AiDiagnosticRequestedEvent(
                requestId,
                userId,
                sanitized,
                OffsetDateTime.now(clock.withZone(ZoneOffset.UTC))
        );

        CompletableFuture<AiDiagnosticResult> future = new CompletableFuture<>();
        pendingRequests.put(requestId, future);
        pendingRequestOwners.put(requestId, userId);
        CompletableFuture<AiDiagnosticResult> guarded = future
                .orTimeout(llmTimeout.toMillis(), TimeUnit.MILLISECONDS)
                .whenComplete((ignored, error) -> {
                    pendingRequests.remove(requestId);
                    pendingRequestOwners.remove(requestId);
                });

        publishAsync(requestId, userId, event, future);

        try {
            return guarded.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.error("Kerno AI request interrupted requestId={} userId={}", requestId, userId, ex);
            future.cancel(true);
            return fallbackGenerator.generate(sanitized, "AI_REQUEST_INTERRUPTED");
        } catch (CancellationException ex) {
            log.warn("Kerno AI request cancelled (shutdown) requestId={} userId={}", requestId, userId);
            return fallbackGenerator.generate(sanitized, "AI_REQUEST_CANCELLED");
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            if (cause instanceof TimeoutException) {
                log.error("Kerno AI request timed out after {}ms requestId={} userId={}; using local deterministic fallback",
                        llmTimeout.toMillis(), requestId, userId, cause);
                return fallbackGenerator.generate(sanitized, "AI_TIMEOUT");
            }
            log.error("Kerno AI request failed requestId={} userId={}; using local deterministic fallback",
                    requestId, userId, cause);
            return fallbackGenerator.generate(sanitized, "AI_DISPATCH_FAILED");
        } finally {
            pendingRequests.remove(requestId);
            pendingRequestOwners.remove(requestId);
        }
    }

    private void publishAsync(
            String requestId,
            Long userId,
            AiDiagnosticRequestedEvent event,
            CompletableFuture<AiDiagnosticResult> future
    ) {
        try {
            publishExecutor.execute(() -> {
                try {
                    log.info("Publishing {} requestId={} userId={} positions={}",
                            TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC, requestId, userId,
                            event.sanitizedSnapshot().positions().size());
                    kafkaTemplate.send(TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC, String.valueOf(userId), event)
                            .whenComplete((sendResult, sendError) -> {
                                if (sendError != null) {
                                    log.error("Kafka send failed for {} requestId={}",
                                            TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC, requestId, sendError);
                                    future.completeExceptionally(sendError);
                                }
                            });
                } catch (RuntimeException ex) {
                    log.error("Kafka publish threw for {} requestId={}",
                            TopicConstants.AI_DIAGNOSTIC_REQUESTED_TOPIC, requestId, ex);
                    future.completeExceptionally(ex);
                }
            });
        } catch (RuntimeException ex) {
            log.error("Failed to schedule Kafka publish requestId={}", requestId, ex);
            future.completeExceptionally(ex);
        }
    }

    private AiUsageStatus debitAfterLlmSuccess(User user, AiUsageStatus usageBefore) {
        try {
            CommercialPlan plan = user.getCommercialPlan();
            if (plan == null) {
                SubscriptionTier tier = subscriptionTierService.resolveEffectiveTier(user, false);
                plan = tier == SubscriptionTier.PREMIUM ? CommercialPlan.FOUNDER_LIFETIME
                        : tier == SubscriptionTier.FREE ? CommercialPlan.FREE
                        : CommercialPlan.PRO_TRIAL;
            }
            return rateLimitService.consumeQuotaOrThrow(user.getId(), plan);
        } catch (AiRateLimitExceededException | AiFreeTierNotAllowedException ex) {
            log.error("Kerno AI FinOps debit after LLM success failed (concurrent quota race) userId={}",
                    user.getId(), ex);
            return usageBefore;
        } catch (RuntimeException ex) {
            log.error("Kerno AI FinOps debit after LLM success threw unexpected error userId={}",
                    user.getId(), ex);
            return usageBefore;
        }
    }

    private Long persistLlmResult(
            Long userId,
            String portfolioStateHash,
            AiDiagnosticResult result,
            AiLocalMetricsDto localMetrics
    ) {
        try {
            String json = objectMapper.writeValueAsString(new CachedDiagnosticPayload(
                    result.blocks(),
                    result.modelName(),
                    result.generatedAt(),
                    localMetrics
            ));
            AiDiagnosticCacheEntry saved = cacheService.saveDiagnostic(
                    userId, portfolioStateHash, CACHE_MODEL_VERSION, CACHE_PROMPT_VERSION, json
            );
            return saved.id();
        } catch (JsonProcessingException | RuntimeException ex) {
            log.error("Failed to persist Kerno AI diagnostic cache userId={}", userId, ex);
            return null;
        }
    }

    private boolean isFreeTier(User user, boolean persistLazyDowngrade) {
        return subscriptionTierService.resolveEffectiveTier(user, persistLazyDowngrade) == SubscriptionTier.FREE;
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> {
                    AiDiagnosticNotFoundException exception =
                            new AiDiagnosticNotFoundException("Usuário autenticado não encontrado.");
                    log.error("Kerno AI user not found userId={}", userId, exception);
                    return exception;
                });
    }

    @PreDestroy
    void shutdown() {
        publishExecutor.shutdown();
        try {
            if (!publishExecutor.awaitTermination(2, TimeUnit.SECONDS)) {
                publishExecutor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            publishExecutor.shutdownNow();
        }
        pendingRequests.values().forEach(pending -> pending.cancel(true));
        pendingRequests.clear();
    }

    /**
     * JSON payload persisted in {@code tb_ai_diagnostic_cache.json_payload}.
     */
    record CachedDiagnosticPayload(
            AiDiagnosticBlocks blocks,
            String modelName,
            OffsetDateTime generatedAt,
            AiLocalMetricsDto localMetrics
    ) {
    }
}
