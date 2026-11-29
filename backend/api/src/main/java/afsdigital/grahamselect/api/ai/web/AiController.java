package afsdigital.grahamselect.api.ai.web;

import afsdigital.grahamselect.api.ai.application.AiDiagnosticService;
import afsdigital.grahamselect.common.ai.application.dto.AiDiagnosticResponseDto;
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiDiagnosticNotFoundException;
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiRateLimitExceededException;
import afsdigital.grahamselect.common.ai.domain.model.AiFeedbackRating;
import afsdigital.grahamselect.common.ai.domain.model.AiUsageStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * Kerno AI diagnostic endpoints (Aba 3 {@code /kerno-ai}).
 * <ul>
 *     <li>{@code GET /api/v1/ai/diagnostic}: 200 on valid cache (&lt; 24h), 204 on cache miss;</li>
 *     <li>{@code POST /api/v1/ai/diagnostic}: generates (LLM via Kafka or deterministic fallback), 429 on quota;</li>
 *     <li>{@code POST /api/v1/ai/diagnostic/feedback}: SM-5 rating with ownership validation (anti-IDOR).</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/ai/diagnostic")
@RequiredArgsConstructor
public class AiController {

    private final AiDiagnosticService aiDiagnosticService;

    @GetMapping
    public ResponseEntity<AiDiagnosticResponseDto> getDiagnostic(Authentication authentication) {
        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Long userId = userIdOpt.get();
        log.info("Received GET /api/v1/ai/diagnostic userId={}", userId);
        return aiDiagnosticService.getCachedDiagnostic(userId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping
    public ResponseEntity<AiDiagnosticResponseDto> generateDiagnostic(Authentication authentication) {
        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Long userId = userIdOpt.get();
        log.info("Received POST /api/v1/ai/diagnostic userId={}", userId);
        AiDiagnosticResponseDto response = aiDiagnosticService.generateDiagnostic(userId);
        log.info("Completed POST /api/v1/ai/diagnostic userId={} source={} isCached={} isFreeTier={}",
                userId, response.source(), response.isCached(), response.isFreeTier());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/feedback")
    public ResponseEntity<Object> submitFeedback(
            Authentication authentication,
            @RequestBody(required = false) AiFeedbackRequest request
    ) {
        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Long userId = userIdOpt.get();
        log.info("Received POST /api/v1/ai/diagnostic/feedback userId={} diagnosticId={}",
                userId, request != null ? request.diagnosticId() : null);

        if (request == null || request.diagnosticId() == null || request.diagnosticId() <= 0) {
            return badRequest("diagnosticId é obrigatório e deve ser positivo.");
        }
        Optional<AiFeedbackRating> rating = AiFeedbackRating.parse(request.rating());
        if (rating.isEmpty()) {
            return badRequest("rating inválido. Valores aceitos: USEFUL, NOT_USEFUL.");
        }

        aiDiagnosticService.submitFeedback(userId, request.diagnosticId(), rating.get());
        return ResponseEntity.ok(new AiFeedbackResponse(request.diagnosticId(), rating.get()));
    }

    @ExceptionHandler(AiRateLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handleRateLimitExceeded(AiRateLimitExceededException ex) {
        log.error("Kerno AI rate limit exceeded: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
        problem.setTitle("AI Rate Limit Exceeded");
        AiUsageStatus usage = new AiUsageStatus(
                ex.getDailyCallsUsed(),
                ex.getDailyLimit(),
                ex.getMonthlyCallsUsed(),
                ex.getMonthlyLimit(),
                LocalDate.now(ZoneOffset.UTC)
        );
        problem.setProperty(
                "latestDiagnostic",
                aiDiagnosticService.toCachedResponse(ex.getLatestDiagnostic(), usage).orElse(null)
        );
        problem.setProperty("dailyCallsUsed", ex.getDailyCallsUsed());
        problem.setProperty("dailyLimit", ex.getDailyLimit());
        problem.setProperty("monthlyCallsUsed", ex.getMonthlyCallsUsed());
        problem.setProperty("monthlyLimit", ex.getMonthlyLimit());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(problem);
    }

    @ExceptionHandler(AiDiagnosticNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(AiDiagnosticNotFoundException ex) {
        log.error("Kerno AI diagnostic not found: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("AI Diagnostic Not Found");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    private ResponseEntity<Object> badRequest(String detail) {
        IllegalArgumentException validationError = new IllegalArgumentException(detail);
        log.error("Kerno AI feedback validation failed: {}", detail, validationError);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problem.setTitle("Invalid AI Feedback");
        return ResponseEntity.badRequest().body(problem);
    }

    private Optional<Long> extractAuthenticatedUserId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Long.parseLong(authentication.getName()));
        } catch (NumberFormatException ex) {
            log.error("Kerno AI request with non-numeric authenticated principal", ex);
            return Optional.empty();
        }
    }

    public record AiFeedbackRequest(Long diagnosticId, String rating) {
    }

    public record AiFeedbackResponse(Long diagnosticId, AiFeedbackRating feedbackRating) {
    }
}
