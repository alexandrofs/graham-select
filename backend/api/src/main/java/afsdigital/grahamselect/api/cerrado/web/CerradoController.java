package afsdigital.grahamselect.api.cerrado.web;

import afsdigital.grahamselect.api.auth.infrastructure.security.RequirePremium;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoAssetGradeService;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoAssetGradeUpdateCommand;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoGradesSnapshot;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoPreferencesService;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoPreferences;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@Slf4j
@RestController
@RequestMapping("/api/v1/cerrado")
@RequiredArgsConstructor
public class CerradoController {

    private final CerradoPreferencesService cerradoPreferencesService;
    private final CerradoAssetGradeService cerradoAssetGradeService;

    @GetMapping("/templates")
    public ResponseEntity<CerradoTemplatesResponse> getTemplates(Authentication authentication) {
        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Long userId = userIdOpt.get();
        log.info("Received GET /api/v1/cerrado/templates userId={}", userId);
        CerradoPreferencesService.TemplatesCatalogResult catalog = cerradoPreferencesService.getTemplates();
        List<CerradoTemplateItemResponse> templates = catalog.templates().stream()
                .map(CerradoTemplateItemResponse::from)
                .toList();
        return ResponseEntity.ok(new CerradoTemplatesResponse(
                catalog.defaultNeutralGrade(),
                catalog.cvmDisclaimer(),
                templates
        ));
    }

    @GetMapping("/preferences")
    @Transactional(readOnly = true)
    public ResponseEntity<CerradoPreferencesResponse> getPreferences(Authentication authentication) {
        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Long userId = userIdOpt.get();
        log.info("Received GET /api/v1/cerrado/preferences userId={}", userId);
        CerradoPreferences preferences = cerradoPreferencesService.getPreferences(userId);
        return ResponseEntity.ok(CerradoPreferencesResponse.from(preferences));
    }

    @PutMapping("/preferences")
    @Transactional
    public ResponseEntity<CerradoPreferencesResponse> savePreferences(
            Authentication authentication,
            @RequestBody UpdateCerradoPreferencesRequest request
    ) {
        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Long userId = userIdOpt.get();
        log.info(
                "Received PUT /api/v1/cerrado/preferences userId={}, acoesBr={}, fiis={}, rendaFixa={}, internacional={}, cripto={}, grahamMultiplier={}, grahamFilterEnabled={}",
                userId,
                request.targetAcoesBr(),
                request.targetFiis(),
                request.targetRendaFixa(),
                request.targetInternacional(),
                request.targetCripto(),
                request.grahamMultiplier(),
                request.grahamFilterEnabled()
        );
        CerradoPreferences saved = cerradoPreferencesService.savePreferences(
                userId,
                request.targetAcoesBr(),
                request.targetFiis(),
                request.targetRendaFixa(),
                request.targetInternacional(),
                request.targetCripto(),
                request.grahamMultiplier(),
                request.grahamFilterEnabled()
        );
        log.info(
                "Saved Cerrado preferences userId={}, preferencesId={}, updatedAt={}",
                userId,
                saved.getId(),
                saved.getUpdatedAt()
        );
        return ResponseEntity.ok(CerradoPreferencesResponse.from(saved));
    }

    @GetMapping("/grades")
    @Transactional(readOnly = true)
    public ResponseEntity<CerradoGradesResponse> getGrades(Authentication authentication) {
        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Long userId = userIdOpt.get();
        log.info("Received GET /api/v1/cerrado/grades userId={}", userId);
        CerradoGradesSnapshot snapshot = cerradoAssetGradeService.getGrades(userId);
        return ResponseEntity.ok(CerradoGradesResponse.from(snapshot));
    }

    @PutMapping("/grades")
    @RequirePremium
    @Transactional
    public ResponseEntity<CerradoGradesResponse> saveGrades(
            Authentication authentication,
            @RequestBody(required = false) UpdateCerradoGradesRequest request
    ) {
        Optional<Long> userIdOpt = extractAuthenticatedUserId(authentication);
        if (userIdOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Long userId = userIdOpt.get();
        List<UpdateCerradoGradeItemRequest> requestItems = request != null ? request.items() : null;
        log.info(
                "Received PUT /api/v1/cerrado/grades userId={}, itemCount={}",
                userId,
                requestItems != null ? requestItems.size() : 0
        );

        List<CerradoAssetGradeUpdateCommand> commands = requestItems == null
                ? null
                : requestItems.stream()
                        .map(item -> item == null ? null : new CerradoAssetGradeUpdateCommand(
                                item.ticker(),
                                item.macroClass(),
                                item.subClass(),
                                item.qualityGrade(),
                                item.customRiskCeiling(),
                                item.quarantineCorporateEvent()
                        ))
                        .toList();

        CerradoGradesSnapshot snapshot = cerradoAssetGradeService.saveGrades(userId, commands);
        log.info(
                "Saved Cerrado asset grades userId={}, activeItemsCount={}",
                userId,
                snapshot.items().size()
        );
        return ResponseEntity.ok(CerradoGradesResponse.from(snapshot));
    }

    private Optional<Long> extractAuthenticatedUserId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Long.parseLong(authentication.getName()));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    public record UpdateCerradoPreferencesRequest(
            BigDecimal targetAcoesBr,
            BigDecimal targetFiis,
            BigDecimal targetRendaFixa,
            BigDecimal targetInternacional,
            BigDecimal targetCripto,
            BigDecimal grahamMultiplier,
            Boolean grahamFilterEnabled
    ) {
    }

    public record CerradoTemplatesResponse(
            int defaultNeutralGrade,
            String cvmDisclaimer,
            List<CerradoTemplateItemResponse> templates
    ) {
    }

    public record CerradoTemplateItemResponse(
            String code,
            String name,
            String description,
            BigDecimal targetAcoesBr,
            BigDecimal targetFiis,
            BigDecimal targetRendaFixa,
            BigDecimal targetInternacional,
            BigDecimal targetCripto
    ) {
        public static CerradoTemplateItemResponse from(CerradoTemplate template) {
            return new CerradoTemplateItemResponse(
                    template.code(),
                    template.name(),
                    template.description(),
                    template.targetAcoesBr(),
                    template.targetFiis(),
                    template.targetRendaFixa(),
                    template.targetInternacional(),
                    template.targetCripto()
            );
        }
    }

    public record CerradoPreferencesResponse(
            Long id,
            Long userId,
            BigDecimal targetAcoesBr,
            BigDecimal targetFiis,
            BigDecimal targetRendaFixa,
            BigDecimal targetInternacional,
            BigDecimal targetCripto,
            BigDecimal grahamMultiplier,
            boolean grahamFilterEnabled,
            OffsetDateTime updatedAt
    ) {
        public static CerradoPreferencesResponse from(CerradoPreferences preferences) {
            OffsetDateTime updatedAtUtc = preferences.getUpdatedAt() != null
                    ? preferences.getUpdatedAt().atOffset(ZoneOffset.UTC)
                    : null;
            return new CerradoPreferencesResponse(
                    preferences.getId(),
                    preferences.getUserId(),
                    preferences.getTargetAcoesBr(),
                    preferences.getTargetFiis(),
                    preferences.getTargetRendaFixa(),
                    preferences.getTargetInternacional(),
                    preferences.getTargetCripto(),
                    preferences.getGrahamMultiplier(),
                    preferences.isGrahamFilterEnabled(),
                    updatedAtUtc
            );
        }
    }

    public record UpdateCerradoGradesRequest(
            List<UpdateCerradoGradeItemRequest> items
    ) {
    }

    public record UpdateCerradoGradeItemRequest(
            String ticker,
            String macroClass,
            String subClass,
            Integer qualityGrade,
            BigDecimal customRiskCeiling,
            Boolean quarantineCorporateEvent
    ) {
    }

    public record CerradoGradesResponse(
            boolean hasPreferences,
            int defaultNeutralGrade,
            List<CerradoGradeItemResponse> items
    ) {
        public static CerradoGradesResponse from(CerradoGradesSnapshot snapshot) {
            List<CerradoGradeItemResponse> itemResponses = snapshot.items().stream()
                    .map(CerradoGradeItemResponse::from)
                    .toList();
            return new CerradoGradesResponse(
                    snapshot.hasPreferences(),
                    snapshot.defaultNeutralGrade(),
                    itemResponses
            );
        }
    }

    public record CerradoGradeItemResponse(
            String ticker,
            String macroClass,
            String subClass,
            int qualityGrade,
            BigDecimal riskCeilingPct,
            boolean ceilingExempt,
            boolean ceilingApplied,
            boolean quarantined,
            boolean quarantineCorporateEvent,
            BigDecimal grossTargetPct,
            BigDecimal effectiveTargetPct,
            OffsetDateTime updatedAt
    ) {
        public static CerradoGradeItemResponse from(CerradoGradesSnapshot.CerradoGradeItem item) {
            OffsetDateTime updatedAtUtc = item.updatedAt() != null
                    ? item.updatedAt().atOffset(ZoneOffset.UTC)
                    : null;
            return new CerradoGradeItemResponse(
                    item.ticker(),
                    item.macroClass().name(),
                    item.subClass().name(),
                    item.qualityGrade(),
                    item.riskCeilingPct(),
                    item.ceilingExempt(),
                    item.ceilingApplied(),
                    item.quarantined(),
                    item.quarantineCorporateEvent(),
                    item.grossTargetPct(),
                    item.effectiveTargetPct(),
                    updatedAtUtc
            );
        }
    }
}
