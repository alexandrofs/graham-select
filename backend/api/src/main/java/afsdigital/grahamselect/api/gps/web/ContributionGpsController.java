package afsdigital.grahamselect.api.gps.web;

import afsdigital.grahamselect.api.user.service.SubscriptionTierService;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.gps.application.dto.ContributionGpsOutput;
import afsdigital.grahamselect.common.gps.application.dto.ContributionGpsOutput.MacroClassAggregate;
import afsdigital.grahamselect.common.gps.application.usecase.SimulateContributionGpsUseCase;
import afsdigital.grahamselect.common.gps.domain.exceptions.GpsValidationException;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsLine;
import afsdigital.grahamselect.common.gps.domain.model.ContributionGpsResult;
import afsdigital.grahamselect.common.gps.domain.service.ContributionGpsSimulator;
import afsdigital.grahamselect.common.user.domain.entities.SubscriptionTier;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/gps")
@RequiredArgsConstructor
public class ContributionGpsController {

    private final SimulateContributionGpsUseCase simulateContributionGpsUseCase;
    private final UserRepository userRepository;
    private final SubscriptionTierService subscriptionTierService;

    @PostMapping("/simulate")
    public ResponseEntity<GpsSimulationResponse> simulate(
            Authentication authentication,
            @RequestBody(required = false) GpsSimulationRequest request
    ) {
        Long userId = extractUserId(authentication);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        log.info("Received POST /api/v1/gps/simulate userId={}", userId);

        BigDecimal amount = request != null ? request.amount() : null;
        ContributionGpsSimulator.validateAmount(amount);

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        SubscriptionTier tier = subscriptionTierService.resolveEffectiveTier(user, false);
        // fail-closed: somente PREMIUM/TRIAL recebem detalhe por ativo
        boolean aggregateOnly = tier != SubscriptionTier.PREMIUM && tier != SubscriptionTier.TRIAL;

        ContributionGpsOutput output = simulateContributionGpsUseCase.execute(userId, amount);
        log.info("GPS simulation completed userId={}, tier={}, lines={}", userId, tier, output.result().lines().size());
        return ResponseEntity.ok(GpsSimulationResponse.from(output, aggregateOnly));
    }

    private Long extractUserId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(authentication.getName());
        } catch (NumberFormatException ex) {
            log.warn("GPS: identificador de usuario nao numerico na autenticacao");
            return null;
        }
    }

    public record GpsSimulationRequest(BigDecimal amount) {
    }

    public record GpsSimulationResponse(
            BigDecimal contributionAmount,
            BigDecimal currentPortfolioValue,
            BigDecimal projectedPortfolioValue,
            BigDecimal totalAllocatedAmount,
            BigDecimal unallocatedRiskProtectedBalance,
            BigDecimal unallocatedEmptyClassBalance,
            BigDecimal residualChangeBalance,
            List<GpsLineResponse> lines,
            List<GpsMacroClassResponse> macroClassSummary,
            boolean upgradeRequired,
            String cvmDisclaimer
    ) {
        static GpsSimulationResponse from(ContributionGpsOutput output, boolean aggregateOnly) {
            ContributionGpsResult r = output.result();
            List<GpsLineResponse> lines = aggregateOnly
                    ? List.of()
                    : r.lines().stream().map(GpsLineResponse::from).toList();
            return new GpsSimulationResponse(
                    r.contributionAmount(),
                    r.currentPortfolioValue(),
                    r.projectedPortfolioValue(),
                    r.totalAllocatedAmount(),
                    r.unallocatedRiskProtectedBalance(),
                    r.emptyClassUnallocatedBalance(),
                    r.residualChangeBalance(),
                    lines,
                    output.macroClasses().stream().map(GpsMacroClassResponse::from).toList(),
                    aggregateOnly,
                    output.cvmDisclaimer()
            );
        }
    }

    public record GpsLineResponse(
            String ticker,
            MacroClass macroClass,
            int qualityGrade,
            int quantity,
            BigDecimal allocatedAmount,
            BigDecimal preContributionPct,
            BigDecimal effectiveTargetPct,
            BigDecimal postContributionPct,
            BigDecimal riskCeilingPct,
            BigDecimal lpa,
            BigDecimal vpa,
            BigDecimal intrinsicValue,
            BigDecimal grahamMarginPct,
            String grahamStatus,
            boolean grahamBonusApplied,
            BigDecimal grahamMultiplier
    ) {
        static GpsLineResponse from(ContributionGpsLine l) {
            return new GpsLineResponse(
                    l.ticker(), l.macroClass(), l.qualityGrade(), l.qty(), l.allocatedAmount(),
                    l.preContributionPct(), l.effectiveTargetPct(), l.postContributionPct(),
                    l.riskCeilingPct(), l.lpa(), l.vpa(), l.intrinsicValue(), l.grahamMarginPct(),
                    l.grahamStatus(), l.grahamBonusApplied(), l.grahamMultiplier()
            );
        }
    }

    public record GpsMacroClassResponse(
            MacroClass macroClass,
            BigDecimal targetPct,
            BigDecimal currentValue,
            BigDecimal allocatedAmount,
            BigDecimal preContributionPct,
            BigDecimal postContributionPct
    ) {
        static GpsMacroClassResponse from(MacroClassAggregate a) {
            return new GpsMacroClassResponse(
                    a.macroClass(), a.targetPct(), a.currentValue(), a.allocatedAmount(),
                    a.preContributionPct(), a.postContributionPct()
            );
        }
    }
}
