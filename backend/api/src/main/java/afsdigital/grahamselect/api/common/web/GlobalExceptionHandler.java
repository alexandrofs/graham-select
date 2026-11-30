package afsdigital.grahamselect.api.common.web;

import afsdigital.grahamselect.common.ai.application.service.exceptions.AiFreeTierNotAllowedException;
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiRateLimitExceededException;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticCacheEntry;
import afsdigital.grahamselect.common.cerrado.application.service.exceptions.CerradoPreferencesNotFoundException;
import afsdigital.grahamselect.common.cerrado.domain.exceptions.CerradoValidationException;
import afsdigital.grahamselect.common.family.application.service.exceptions.DuplicateFamilyProfileException;
import afsdigital.grahamselect.common.family.application.service.exceptions.FamilyProfileNotFoundException;
import afsdigital.grahamselect.common.family.application.service.exceptions.InvalidCpfException;
import afsdigital.grahamselect.common.notifications.application.exceptions.WebPushSubscriptionNotFoundException;
import afsdigital.grahamselect.common.tags.application.service.exceptions.DuplicateTagException;
import afsdigital.grahamselect.common.tags.application.service.exceptions.TagNotFoundException;
import afsdigital.grahamselect.common.user.application.service.exceptions.DeletionAlreadyPendingException;
import afsdigital.grahamselect.common.user.application.service.exceptions.DeletionNotFoundException;
import afsdigital.grahamselect.api.upload.web.B3UploadValidationException;
import afsdigital.grahamselect.goals.application.service.exceptions.FinancialGoalNotFoundException;
import afsdigital.grahamselect.valuation.application.usecase.exceptions.AllocationGoalValidationException;
import afsdigital.grahamselect.valuation.application.usecase.exceptions.MarketQuarantineNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Global exception handler providing RFC 7807 ProblemDetail responses.
 */
@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AllocationGoalValidationException.class)
    public ProblemDetail handleAllocationGoalValidation(AllocationGoalValidationException ex) {
        log.error("Allocation goal validation failed: {}", ex.getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Allocation Goal Validation Error");
        return problem;
    }

    @ExceptionHandler(CerradoValidationException.class)
    public ProblemDetail handleCerradoValidation(CerradoValidationException ex) {
        log.error("Cerrado validation failed: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle("Cerrado Validation Error");
        return problem;
    }

    @ExceptionHandler(CerradoPreferencesNotFoundException.class)
    public ProblemDetail handleCerradoPreferencesNotFound(CerradoPreferencesNotFoundException ex) {
        log.error("Cerrado preferences not found: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Cerrado Preferences Not Found");
        return problem;
    }

    @ExceptionHandler(afsdigital.grahamselect.common.gps.domain.exceptions.GpsValidationException.class)
    public ProblemDetail handleGpsValidation(afsdigital.grahamselect.common.gps.domain.exceptions.GpsValidationException ex) {
        log.warn("GPS validation failed: {}", ex.getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle("Invalid GPS Simulation Request");
        return problem;
    }

    @ExceptionHandler(MarketQuarantineNotFoundException.class)
    public ProblemDetail handleMarketQuarantineNotFound(MarketQuarantineNotFoundException ex) {
        log.error("Market quarantine not found: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Market Quarantine Not Found");
        return problem;
    }

    @ExceptionHandler(afsdigital.grahamselect.valuation.application.usecase.exceptions.MarketQuarantineAccessDeniedException.class)
    public ProblemDetail handleMarketQuarantineAccessDenied(afsdigital.grahamselect.valuation.application.usecase.exceptions.MarketQuarantineAccessDeniedException ex) {
        log.warn("Market quarantine access denied: {}", ex.getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setTitle("Market Quarantine Access Denied");
        return problem;
    }

    @ExceptionHandler(B3UploadValidationException.class)
    public ProblemDetail handleB3UploadValidation(B3UploadValidationException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("B3 Upload Validation Error");
        return problem;
    }

    @ExceptionHandler(DeletionAlreadyPendingException.class)
    public ProblemDetail handleDeletionAlreadyPending(DeletionAlreadyPendingException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Deletion Already Pending");
        return problem;
    }

    @ExceptionHandler(DeletionNotFoundException.class)
    public ProblemDetail handleDeletionNotFound(DeletionNotFoundException ex) {
        log.error("Deletion not found: {}", ex.getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Deletion Not Found");
        return problem;
    }

    @ExceptionHandler(afsdigital.grahamselect.api.dlq.application.service.exceptions.DlqMessageNotFoundException.class)
    public ProblemDetail handleDlqMessageNotFound(afsdigital.grahamselect.api.dlq.application.service.exceptions.DlqMessageNotFoundException ex) {
        log.error("DLQ message not found: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("DLQ Message Not Found");
        return problem;
    }

    @ExceptionHandler(FinancialGoalNotFoundException.class)
    public ProblemDetail handleFinancialGoalNotFound(FinancialGoalNotFoundException ex) {
        log.error("Financial goal not found or access denied: {}", ex.getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setTitle("Financial Goal Not Found");
        return problem;
    }

    @ExceptionHandler(afsdigital.grahamselect.api.admin.application.service.exceptions.DuplicateResourceException.class)
    public ProblemDetail handleDuplicateResource(afsdigital.grahamselect.api.admin.application.service.exceptions.DuplicateResourceException ex) {
        log.error("Duplicate resource error: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Duplicate Resource");
        return problem;
    }

    @ExceptionHandler(afsdigital.grahamselect.api.admin.application.service.exceptions.ResourceNotFoundException.class)
    public ProblemDetail handleResourceNotFound(afsdigital.grahamselect.api.admin.application.service.exceptions.ResourceNotFoundException ex) {
        log.error("Resource not found error: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Resource Not Found");
        return problem;
    }

    @ExceptionHandler(InvalidCpfException.class)
    public ProblemDetail handleInvalidCpf(InvalidCpfException ex) {
        log.error("Invalid CPF provided: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid CPF");
        return problem;
    }

    @ExceptionHandler(DuplicateFamilyProfileException.class)
    public ProblemDetail handleDuplicateFamilyProfile(DuplicateFamilyProfileException ex) {
        log.error("Duplicate family profile: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Duplicate Family Profile");
        return problem;
    }

    @ExceptionHandler(FamilyProfileNotFoundException.class)
    public ProblemDetail handleFamilyProfileNotFound(FamilyProfileNotFoundException ex) {
        log.error("Family profile not found: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Family Profile Not Found");
        return problem;
    }

    @ExceptionHandler(DuplicateTagException.class)
    public ProblemDetail handleDuplicateTag(DuplicateTagException ex) {
        log.error("Duplicate tag: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Duplicate Tag");
        return problem;
    }

    @ExceptionHandler(TagNotFoundException.class)
    public ProblemDetail handleTagNotFound(TagNotFoundException ex) {
        log.error("Tag not found: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Tag Not Found");
        return problem;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException ex) {
        log.error("Invalid parameter '{}': {}", ex.getName(), ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Parâmetro inválido: " + ex.getName()
        );
        problem.setTitle("Invalid Parameter");
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
        log.error("Malformed JSON request: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Corpo da requisição JSON inválido ou malformado."
        );
        problem.setTitle("Malformed JSON Request");
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        log.error("Invalid argument or business rule violation: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Bad Request");
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        if (detail.isBlank()) {
            detail = "Dados de entrada inválidos.";
        }
        log.error("Request validation failed: {}", detail, ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problem.setTitle("Validation Error");
        return problem;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        log.error("Database integrity violation: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                "Operação bloqueada por conflito ou vínculo de integridade referencial."
        );
        problem.setTitle("Data Integrity Violation");
        return problem;
    }

    @ExceptionHandler(WebPushSubscriptionNotFoundException.class)
    public ProblemDetail handleWebPushSubscriptionNotFound(WebPushSubscriptionNotFoundException ex) {
        log.error("WebPush subscription not found: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Web Push Subscription Not Found");
        return problem;
    }

    @ExceptionHandler(AiRateLimitExceededException.class)
    public ProblemDetail handleAiRateLimitExceeded(AiRateLimitExceededException ex) {
        log.error("AI FinOps rate limit exceeded: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
        problem.setTitle("AI Rate Limit Exceeded");
        problem.setProperty("latestDiagnostic", sanitizeDiagnostic(ex.getLatestDiagnostic()));
        problem.setProperty("dailyCallsUsed", ex.getDailyCallsUsed());
        problem.setProperty("dailyLimit", ex.getDailyLimit());
        problem.setProperty("monthlyCallsUsed", ex.getMonthlyCallsUsed());
        problem.setProperty("monthlyLimit", ex.getMonthlyLimit());
        return problem;
    }

    @ExceptionHandler(AiFreeTierNotAllowedException.class)
    public ProblemDetail handleAiFreeTierNotAllowed(AiFreeTierNotAllowedException ex) {
        log.error("AI LLM access denied for FREE tier: {}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setTitle("AI Free Tier Not Allowed");
        return problem;
    }

    private static Map<String, Object> sanitizeDiagnostic(AiDiagnosticCacheEntry entry) {
        if (entry == null) {
            return null;
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        sanitized.put("id", entry.id());
        sanitized.put("portfolioStateHash", entry.portfolioStateHash());
        sanitized.put("modelVersion", entry.modelVersion());
        sanitized.put("promptVersion", entry.promptVersion());
        sanitized.put("jsonPayload", entry.jsonPayload());
        sanitized.put("createdAt", entry.createdAt());
        sanitized.put("expiresAt", entry.expiresAt());
        return sanitized;
    }
}
