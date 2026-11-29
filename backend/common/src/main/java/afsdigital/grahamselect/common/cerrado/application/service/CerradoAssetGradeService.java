package afsdigital.grahamselect.common.cerrado.application.service;

import afsdigital.grahamselect.common.ai.application.service.AiDiagnosticCacheService;
import afsdigital.grahamselect.common.cerrado.application.repository.CerradoAssetGradePort;
import afsdigital.grahamselect.common.cerrado.application.repository.CerradoPreferencesPort;
import afsdigital.grahamselect.common.cerrado.application.service.exceptions.CerradoPreferencesNotFoundException;
import afsdigital.grahamselect.common.cerrado.application.service.CerradoGradesSnapshot.CerradoGradeItem;
import afsdigital.grahamselect.common.cerrado.domain.exceptions.CerradoValidationException;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAllocationResult;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAssetAllocation;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAssetGrade;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoAssetInput;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoPreferences;
import afsdigital.grahamselect.common.cerrado.domain.model.CerradoSubClass;
import afsdigital.grahamselect.common.cerrado.domain.model.MacroClass;
import afsdigital.grahamselect.common.cerrado.domain.service.CerradoAllocationEngine;
import afsdigital.grahamselect.common.portfolio.application.dto.CustodyPositionDTO;
import afsdigital.grahamselect.common.portfolio.application.usecase.GetCustodyPositionsUseCase;
import afsdigital.grahamselect.common.portfolio.application.usecase.PortfolioTagFilterSupport;
import afsdigital.grahamselect.common.user.domain.entities.User;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import afsdigital.grahamselect.valuation.application.repository.MarketTickerQuarantinePort;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Servico de aplicacao para consulta e atualizacao em lote das notas de qualidade
 * do Diagrama do Cerrado integradas a custodia ativa e ao motor de alocacao.
 */
@Slf4j
public class CerradoAssetGradeService {

    private static final int OUTPUT_SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;
    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(OUTPUT_SCALE, ROUNDING);
    private static final BigDecimal CEILING_HIGH_GRADE = new BigDecimal("10.00");
    private static final BigDecimal CEILING_MID_GRADE = new BigDecimal("6.00");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.00");
    private static final int QUARANTINE_MAX_GRADE = 4;
    private static final int HIGH_GRADE_THRESHOLD = 8;

    private final CerradoAssetGradePort assetGradePort;
    private final CerradoPreferencesPort preferencesPort;
    private final GetCustodyPositionsUseCase getCustodyPositionsUseCase;
    private final UserRepository userRepository;
    private final CerradoAllocationEngine allocationEngine;
    private final AiDiagnosticCacheService aiDiagnosticCacheService;
    private final MarketTickerQuarantinePort marketTickerQuarantinePort;

    public CerradoAssetGradeService(
            CerradoAssetGradePort assetGradePort,
            CerradoPreferencesPort preferencesPort,
            GetCustodyPositionsUseCase getCustodyPositionsUseCase,
            UserRepository userRepository,
            CerradoAllocationEngine allocationEngine,
            AiDiagnosticCacheService aiDiagnosticCacheService
    ) {
        this(
                assetGradePort,
                preferencesPort,
                getCustodyPositionsUseCase,
                userRepository,
                allocationEngine,
                aiDiagnosticCacheService,
                null
        );
    }

    public CerradoAssetGradeService(
            CerradoAssetGradePort assetGradePort,
            CerradoPreferencesPort preferencesPort,
            GetCustodyPositionsUseCase getCustodyPositionsUseCase,
            UserRepository userRepository,
            CerradoAllocationEngine allocationEngine,
            AiDiagnosticCacheService aiDiagnosticCacheService,
            MarketTickerQuarantinePort marketTickerQuarantinePort
    ) {
        this.assetGradePort = Objects.requireNonNull(assetGradePort, "assetGradePort must not be null");
        this.preferencesPort = Objects.requireNonNull(preferencesPort, "preferencesPort must not be null");
        this.getCustodyPositionsUseCase = Objects.requireNonNull(
                getCustodyPositionsUseCase,
                "getCustodyPositionsUseCase must not be null"
        );
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.allocationEngine = Objects.requireNonNull(allocationEngine, "allocationEngine must not be null");
        this.aiDiagnosticCacheService = Objects.requireNonNull(
                aiDiagnosticCacheService,
                "aiDiagnosticCacheService must not be null"
        );
        this.marketTickerQuarantinePort = marketTickerQuarantinePort;
    }

    public CerradoGradesSnapshot getGrades(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Usuario nao encontrado para userId=" + userId));

        Optional<CerradoPreferences> preferencesOpt = preferencesPort.findByUserId(userId);
        boolean hasPreferences = preferencesOpt.isPresent();

        String googleSub = user.getGoogleSub();
        List<CustodyPositionDTO> custodyPositions = (googleSub == null || googleSub.isBlank())
                ? List.of()
                : getCustodyPositionsUseCase.execute(googleSub);

        if (custodyPositions == null || custodyPositions.isEmpty()) {
            return new CerradoGradesSnapshot(
                    hasPreferences,
                    CerradoAssetGrade.DEFAULT_QUALITY_GRADE,
                    List.of()
            );
        }

        Map<String, ResolvedCustodyAsset> activeAssetsByTicker = resolveActiveAssets(userId, custodyPositions);
        if (activeAssetsByTicker.isEmpty()) {
            return new CerradoGradesSnapshot(
                    hasPreferences,
                    CerradoAssetGrade.DEFAULT_QUALITY_GRADE,
                    List.of()
            );
        }

        List<ResolvedCustodyAsset> sortedAssets = activeAssetsByTicker.values().stream()
                .sorted(Comparator.comparing(ResolvedCustodyAsset::ticker))
                .toList();

        Map<String, CerradoAssetAllocation> allocationByTicker = new HashMap<>();
        if (preferencesOpt.isPresent()) {
            List<CerradoAssetInput> inputs = sortedAssets.stream()
                    .map(asset -> new CerradoAssetInput(
                            asset.ticker(),
                            asset.macroClass(),
                            asset.subClass(),
                            asset.qualityGrade(),
                            asset.customRiskCeiling(),
                            asset.quarantineCorporateEvent(),
                            asset.isBroadEtf()
                    ))
                    .toList();
            CerradoAllocationResult result = allocationEngine.calculate(preferencesOpt.get(), inputs);
            for (CerradoAssetAllocation allocation : result.allocations()) {
                allocationByTicker.put(allocation.ticker(), allocation);
            }
        }

        List<CerradoGradeItem> items = new ArrayList<>(sortedAssets.size());
        for (ResolvedCustodyAsset asset : sortedAssets) {
            CerradoAssetAllocation allocation = allocationByTicker.get(asset.ticker());
            boolean quarantined = allocation != null
                    ? allocation.quarantined()
                    : (asset.qualityGrade() <= QUARANTINE_MAX_GRADE || asset.quarantineCorporateEvent());
            boolean ceilingExempt = allocation != null
                    ? allocation.ceilingExempt()
                    : (asset.subClass().isSovereignTreasury() || asset.isBroadEtf());
            boolean ceilingApplied = allocation != null && allocation.ceilingApplied();
            BigDecimal riskCeilingPct = resolveRestRiskCeiling(asset, quarantined, ceilingExempt);

            items.add(new CerradoGradeItem(
                    asset.ticker(),
                    asset.macroClass(),
                    asset.subClass(),
                    asset.qualityGrade(),
                    riskCeilingPct,
                    ceilingExempt,
                    ceilingApplied,
                    quarantined,
                    asset.quarantineCorporateEvent(),
                    allocation != null ? allocation.grossTargetPct() : null,
                    allocation != null ? allocation.effectiveTargetPct() : null,
                    asset.updatedAt()
            ));
        }

        return new CerradoGradesSnapshot(
                hasPreferences,
                CerradoAssetGrade.DEFAULT_QUALITY_GRADE,
                items
        );
    }

    /**
     * Calcula a alocacao efetiva do Cerrado para o usuario, reutilizando custodia, notas e quarentena.
     *
     * @throws CerradoPreferencesNotFoundException quando o usuario nao possui preferencias
     */
    public CerradoAllocationSnapshot resolveAllocation(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Usuario nao encontrado para userId=" + userId));
        CerradoPreferences preferences = preferencesPort.findByUserId(userId)
                .orElseThrow(() -> new CerradoPreferencesNotFoundException(
                        "Preferencias do Diagrama do Cerrado nao encontradas para userId=" + userId));

        String googleSub = user.getGoogleSub();
        List<CustodyPositionDTO> custody = (googleSub == null || googleSub.isBlank())
                ? List.of()
                : getCustodyPositionsUseCase.execute(googleSub);
        if (custody == null) {
            custody = List.of();
        }

        List<CerradoAssetInput> inputs = resolveActiveAssets(userId, custody).values().stream()
                .sorted(Comparator.comparing(ResolvedCustodyAsset::ticker))
                .map(asset -> new CerradoAssetInput(
                        asset.ticker(),
                        asset.macroClass(),
                        asset.subClass(),
                        asset.qualityGrade(),
                        asset.customRiskCeiling(),
                        asset.quarantineCorporateEvent(),
                        asset.isBroadEtf()
                ))
                .toList();
        CerradoAllocationResult result = allocationEngine.calculate(preferences, inputs);
        return new CerradoAllocationSnapshot(preferences, custody, result);
    }

    public record CerradoAllocationSnapshot(
            CerradoPreferences preferences,
            List<CustodyPositionDTO> custody,
            CerradoAllocationResult result
    ) {
    }

    /**
     * Resolve os ativos em custodia (notas salvas ou classificacao padrao) ordenados por ticker.
     */
    private Map<String, ResolvedCustodyAsset> resolveActiveAssets(Long userId, List<CustodyPositionDTO> custodyPositions) {
        Map<String, CerradoAssetGrade> savedByTicker = new HashMap<>();
        for (CerradoAssetGrade grade : assetGradePort.findAllByUserId(userId)) {
            if (grade != null && grade.getTicker() != null) {
                savedByTicker.put(normalizeTicker(grade.getTicker()), grade);
            }
        }

        Map<String, ResolvedCustodyAsset> activeAssetsByTicker = new HashMap<>();
        for (CustodyPositionDTO position : custodyPositions) {
            if (position == null || position.ticker() == null || position.ticker().isBlank()) {
                continue;
            }
            String normalizedTicker = normalizeTicker(position.ticker());
            if (activeAssetsByTicker.containsKey(normalizedTicker)) {
                continue;
            }
            CerradoAssetGrade saved = savedByTicker.get(normalizedTicker);
            ResolvedCustodyAsset resolved = resolveCustodyAsset(normalizedTicker, position.assetClass(), saved);
            activeAssetsByTicker.put(normalizedTicker, resolved);
        }

        return activeAssetsByTicker;
    }

    public CerradoGradesSnapshot saveGrades(Long userId, List<CerradoAssetGradeUpdateCommand> commands) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (commands == null || commands.isEmpty()) {
            throw new CerradoValidationException("Lista de notas (items) nao pode ser nula ou vazia.");
        }

        List<ValidatedUpdateItem> validated = validateCommands(commands);

        userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Usuario nao encontrado para userId=" + userId));

        Map<String, CerradoAssetGrade> existingByTicker = new HashMap<>();
        for (CerradoAssetGrade existing : assetGradePort.findAllByUserId(userId)) {
            if (existing != null && existing.getTicker() != null) {
                existingByTicker.put(normalizeTicker(existing.getTicker()), existing);
            }
        }

        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        for (ValidatedUpdateItem item : validated) {
            CerradoAssetGrade existing = existingByTicker.get(item.ticker());
            BigDecimal effectiveCustomCeiling = item.customRiskCeiling() != null
                    ? item.customRiskCeiling()
                    : (existing != null ? existing.getCustomRiskCeiling() : null);
            boolean effectiveQuarantineCorporateEvent = item.quarantineCorporateEvent() != null
                    ? item.quarantineCorporateEvent()
                    : (existing != null && existing.isQuarantineCorporateEvent());

            CerradoAssetGrade gradeToSave = CerradoAssetGrade.builder()
                    .id(existing != null ? existing.getId() : null)
                    .userId(userId)
                    .ticker(item.ticker())
                    .macroClass(item.macroClass())
                    .subClass(item.subClass())
                    .qualityGrade(item.qualityGrade())
                    .customRiskCeiling(effectiveCustomCeiling)
                    .quarantineCorporateEvent(effectiveQuarantineCorporateEvent)
                    .updatedAt(nowUtc)
                    .build();

            assetGradePort.save(gradeToSave);
        }

        aiDiagnosticCacheService.invalidateByUserId(userId);
        log.info("Saved {} Cerrado asset grades for userId={}", validated.size(), userId);

        return getGrades(userId);
    }

    private List<ValidatedUpdateItem> validateCommands(List<CerradoAssetGradeUpdateCommand> commands) {
        List<ValidatedUpdateItem> validated = new ArrayList<>(commands.size());
        Set<String> seenTickers = new HashSet<>();

        for (CerradoAssetGradeUpdateCommand cmd : commands) {
            if (cmd == null) {
                throw new CerradoValidationException("Elemento de nota nao pode ser nulo.");
            }
            if (cmd.ticker() == null || cmd.ticker().isBlank()) {
                throw new CerradoValidationException("Ticker do ativo nao pode ser vazio ou em branco.");
            }

            String ticker = normalizeTicker(cmd.ticker());
            if (!seenTickers.add(ticker)) {
                throw new CerradoValidationException("Ticker duplicado na requisicao: " + ticker);
            }

            MacroClass macroClass = parseMacroClass(cmd.macroClass(), ticker);
            CerradoSubClass subClass = parseSubClass(cmd.subClass(), ticker);
            if (!subClass.belongsTo(macroClass)) {
                throw new CerradoValidationException(
                        "Subclasse " + subClass + " nao pertence a MacroClass " + macroClass + " para o ativo " + ticker
                );
            }

            if (cmd.qualityGrade() == null
                    || cmd.qualityGrade() < CerradoAssetGrade.MIN_QUALITY_GRADE
                    || cmd.qualityGrade() > CerradoAssetGrade.MAX_QUALITY_GRADE) {
                throw new CerradoValidationException(
                        "qualityGrade deve estar entre 1 e 10 para o ativo " + ticker
                );
            }

            BigDecimal customCeiling = cmd.customRiskCeiling();
            if (customCeiling != null) {
                if (customCeiling.compareTo(BigDecimal.ZERO) <= 0 || customCeiling.compareTo(ONE_HUNDRED) > 0) {
                    throw new CerradoValidationException(
                            "customRiskCeiling deve estar no intervalo (0.00, 100.00] para o ativo " + ticker
                    );
                }
                if (customCeiling.stripTrailingZeros().scale() > OUTPUT_SCALE) {
                    throw new CerradoValidationException(
                            "customRiskCeiling deve ter no maximo 2 casas decimais para o ativo " + ticker
                    );
                }
                customCeiling = customCeiling.setScale(OUTPUT_SCALE, ROUNDING);
            }

            validated.add(new ValidatedUpdateItem(
                    ticker,
                    macroClass,
                    subClass,
                    cmd.qualityGrade(),
                    customCeiling,
                    cmd.quarantineCorporateEvent()
            ));
        }

        return validated;
    }

    private MacroClass parseMacroClass(String raw, String ticker) {
        if (raw == null || raw.isBlank()) {
            throw new CerradoValidationException("MacroClass nao pode ser nula ou vazia para o ativo " + ticker);
        }
        try {
            return MacroClass.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new CerradoValidationException("MacroClass invalida '" + raw + "' para o ativo " + ticker);
        }
    }

    private CerradoSubClass parseSubClass(String raw, String ticker) {
        if (raw == null || raw.isBlank()) {
            throw new CerradoValidationException("CerradoSubClass nao pode ser nula ou vazia para o ativo " + ticker);
        }
        try {
            return CerradoSubClass.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new CerradoValidationException("CerradoSubClass invalida '" + raw + "' para o ativo " + ticker);
        }
    }

    private ResolvedCustodyAsset resolveCustodyAsset(
            String normalizedTicker,
            String assetClass,
            CerradoAssetGrade saved
    ) {
        boolean isBroadEtf = GetCustodyPositionsUseCase.isDiversifiedBroadEtf(normalizedTicker);
        boolean isQuarantinedInMarket = marketTickerQuarantinePort != null && marketTickerQuarantinePort.isQuarantined(normalizedTicker);

        if (saved != null) {
            boolean effectiveQuarantine = isQuarantinedInMarket || saved.isQuarantineCorporateEvent();
            return new ResolvedCustodyAsset(
                    normalizedTicker,
                    saved.getMacroClass(),
                    saved.getSubClass(),
                    saved.getQualityGrade(),
                    saved.getCustomRiskCeiling(),
                    effectiveQuarantine,
                    isBroadEtf,
                    saved.getUpdatedAt()
            );
        }

        DefaultClassification classification = classifyByTickerAndAssetClass(normalizedTicker, assetClass);
        return new ResolvedCustodyAsset(
                normalizedTicker,
                classification.macroClass(),
                classification.subClass(),
                CerradoAssetGrade.DEFAULT_QUALITY_GRADE,
                null,
                isQuarantinedInMarket,
                isBroadEtf,
                null
        );
    }

    private DefaultClassification classifyByTickerAndAssetClass(String ticker, String assetClass) {
        String baseTicker = PortfolioTagFilterSupport.stripFractionalSuffix(ticker);

        if (GetCustodyPositionsUseCase.isCryptoTicker(baseTicker)) {
            return new DefaultClassification(MacroClass.CRIPTO, CerradoSubClass.CRYPTO_MAJOR);
        }
        if (GetCustodyPositionsUseCase.isInternationalEtfTicker(baseTicker)) {
            return new DefaultClassification(MacroClass.INTERNACIONAL, CerradoSubClass.INTERNATIONAL_ETF);
        }
        if (GetCustodyPositionsUseCase.isBrazilianEquityEtfTicker(baseTicker)) {
            return new DefaultClassification(MacroClass.ACOES_BR, CerradoSubClass.EQUITY_DEFENSIVE);
        }
        if (GetCustodyPositionsUseCase.isFixedIncomeEtfTicker(baseTicker)) {
            return new DefaultClassification(MacroClass.RENDA_FIXA, CerradoSubClass.FIXED_INCOME_PRIVATE);
        }
        if (baseTicker.startsWith("TESOURO")) {
            if (baseTicker.contains("IPCA")) {
                return new DefaultClassification(MacroClass.RENDA_FIXA, CerradoSubClass.TREASURY_IPCA);
            }
            if (baseTicker.contains("PREFIX")) {
                return new DefaultClassification(MacroClass.RENDA_FIXA, CerradoSubClass.TREASURY_PREFIXED);
            }
            return new DefaultClassification(MacroClass.RENDA_FIXA, CerradoSubClass.TREASURY_POST_FIXED);
        }

        String normalizedAssetClass = assetClass == null ? "" : assetClass.trim().toUpperCase(Locale.ROOT);
        return switch (normalizedAssetClass) {
            case "FIIS", "FII" -> new DefaultClassification(MacroClass.FIIS, CerradoSubClass.FII_BRICK);
            case "BDRS", "BDR", "AÇÕES", "ACOES", "AÇÃO", "ACAO" ->
                    new DefaultClassification(MacroClass.ACOES_BR, CerradoSubClass.EQUITY_DEFENSIVE);
            case "INTERNACIONAL" ->
                    new DefaultClassification(MacroClass.INTERNACIONAL, CerradoSubClass.INTERNATIONAL_EQUITY);
            case "RENDA FIXA", "RENDA_FIXA" ->
                    new DefaultClassification(MacroClass.RENDA_FIXA, CerradoSubClass.FIXED_INCOME_PRIVATE);
            case "CRIPTOATIVOS", "CRIPTO" ->
                    new DefaultClassification(MacroClass.CRIPTO, CerradoSubClass.CRYPTO_MAJOR);
            default -> new DefaultClassification(MacroClass.ACOES_BR, CerradoSubClass.OUTROS_MANUAL);
        };
    }

    private BigDecimal resolveRestRiskCeiling(
            ResolvedCustodyAsset asset,
            boolean quarantined,
            boolean ceilingExempt
    ) {
        if (ceilingExempt) {
            return null;
        }
        if (quarantined) {
            return ZERO_2;
        }
        if (asset.customRiskCeiling() != null) {
            return asset.customRiskCeiling().setScale(OUTPUT_SCALE, ROUNDING);
        }
        return asset.qualityGrade() >= HIGH_GRADE_THRESHOLD ? CEILING_HIGH_GRADE : CEILING_MID_GRADE;
    }

    private static String normalizeTicker(String ticker) {
        return ticker.trim().toUpperCase(Locale.ROOT);
    }

    private record DefaultClassification(MacroClass macroClass, CerradoSubClass subClass) {
    }

    private record ResolvedCustodyAsset(
            String ticker,
            MacroClass macroClass,
            CerradoSubClass subClass,
            int qualityGrade,
            BigDecimal customRiskCeiling,
            boolean quarantineCorporateEvent,
            boolean isBroadEtf,
            LocalDateTime updatedAt
    ) {
    }

    private record ValidatedUpdateItem(
            String ticker,
            MacroClass macroClass,
            CerradoSubClass subClass,
            int qualityGrade,
            BigDecimal customRiskCeiling,
            Boolean quarantineCorporateEvent
    ) {
    }
}
