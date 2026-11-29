package afsdigital.grahamselect.common.portfolio.application.usecase;

import afsdigital.grahamselect.common.domain.entities.Company;
import afsdigital.grahamselect.common.portfolio.application.dto.CustodyPositionDTO;
import afsdigital.grahamselect.common.portfolio.application.repository.TradePort;
import afsdigital.grahamselect.common.portfolio.domain.entities.Trade;
import afsdigital.grahamselect.common.portfolio.domain.entities.TradeSide;
import afsdigital.grahamselect.common.domain.repository.CompanyRepository;
import afsdigital.grahamselect.common.domain.repository.StockPricePort;
import afsdigital.grahamselect.common.domain.entities.StockPrice;
import afsdigital.grahamselect.common.tags.application.repository.AssetTagPort;
import afsdigital.grahamselect.common.tags.application.repository.PortfolioTagPort;
import afsdigital.grahamselect.common.tags.application.service.exceptions.TagNotFoundException;
import afsdigital.grahamselect.common.tags.domain.entities.AssetTag;
import afsdigital.grahamselect.common.tags.domain.entities.PortfolioTag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GetCustodyPositionsUseCaseTest {

    @Mock
    private TradePort tradePort;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private StockPricePort stockPricePort;

    @Mock
    private PortfolioTagPort portfolioTagPort;

    @Mock
    private AssetTagPort assetTagPort;

    private GetCustodyPositionsUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new GetCustodyPositionsUseCase(tradePort, companyRepository, stockPricePort);
        // A custodia busca empresas em lote; o mock delega ao stub individual por ticker.
        when(companyRepository.findAllByTickerIn(any())).thenAnswer(inv -> {
            java.util.Collection<String> tickers = inv.getArgument(0);
            return tickers.stream()
                    .map(companyRepository::findByTicker)
                    .filter(java.util.Objects::nonNull)
                    .toList();
        });
    }

    @Test
    void shouldCalculateCustodyPositionsCorrectly() {
        String userId = "user-1";
        String ticker = "PETR4";
        String companyId = "comp-1";

        // Trade 1: COMPRA de 10 PETR4 a R$ 30.00
        Trade trade1 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("30.00"))
                .build();

        // Trade 2: COMPRA de 5 PETR4 a R$ 33.00
        // Preço médio deve ser: (10 * 30 + 5 * 33) / 15 = 495 / 15 = R$ 33.00 (espera, na verdade: (300 + 165) / 15 = 465 / 15 = R$ 31.00)
        Trade trade2 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("5"))
                .price(new BigDecimal("33.00"))
                .build();

        // Trade 3: VENDA de 3 PETR4 a R$ 35.00 (quantidade final: 12)
        Trade trade3 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.VENDA.name())
                .quantity(new BigDecimal("3"))
                .price(new BigDecimal("35.00"))
                .build();

        // Trade 4: DIVIDENDO de PETR4 R$ 1.50 (não afeta posição)
        Trade trade4 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.DIVIDENDO.name())
                .quantity(new BigDecimal("12"))
                .price(new BigDecimal("1.50"))
                .build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(trade1, trade2, trade3, trade4));

        Company company = new Company(companyId, ticker);
        when(companyRepository.findByTicker(ticker)).thenReturn(company);

        // Preço atual = R$ 34.10, data de hoje em UTC (LIVE)
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        StockPrice stockPrice = StockPrice.builder()
                .companyId(companyId)
                .price(new BigDecimal("34.10"))
                .date(today)
                .build();
        when(stockPricePort.findLatestByCompanyIds(List.of(companyId))).thenReturn(Map.of(companyId, stockPrice));

        List<CustodyPositionDTO> result = useCase.execute(userId);

        assertEquals(1, result.size());
        CustodyPositionDTO pos = result.get(0);

        assertEquals(ticker, pos.ticker());
        assertEquals(new BigDecimal("12.00"), pos.quantity());
        assertEquals(new BigDecimal("31.00"), pos.averagePrice());
        assertEquals(new BigDecimal("34.10"), pos.currentPrice());
        assertEquals(new BigDecimal("409.20"), pos.marketValue()); // 12 * 34.10 = 409.20
        assertEquals(new BigDecimal("10.00"), pos.gainLossPercentage()); // ((34.10 - 31.00) / 31.00) * 100 = 10%
        assertEquals("LIVE", pos.priceSource());
        assertEquals(today.atStartOfDay(ZoneOffset.UTC).toInstant(), pos.priceUpdatedAt());
        assertEquals("Ações", pos.assetClass());
    }

    @Test
    void shouldExcludeZeroOrNegativePositions() {
        String userId = "user-1";
        String ticker = "VALE3";

        // Trade 1: COMPRA de 10 VALE3
        Trade trade1 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("80.00"))
                .build();

        // Trade 2: VENDA de 10 VALE3 (zerando a posição)
        Trade trade2 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.VENDA.name())
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("85.00"))
                .build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(trade1, trade2));

        List<CustodyPositionDTO> result = useCase.execute(userId);

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldFallbackToCacheAndAveragePriceWhenStockPriceNotFound() {
        String userId = "user-1";
        String ticker = "ITUB4";
        String companyId = "comp-2";

        Trade trade1 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("28.50"))
                .build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(trade1));

        Company company = new Company(companyId, ticker);
        when(companyRepository.findByTicker(ticker)).thenReturn(company);
        
        // Stock Price não encontrada no map retornado
        when(stockPricePort.findLatestByCompanyIds(List.of(companyId))).thenReturn(Collections.emptyMap());

        List<CustodyPositionDTO> result = useCase.execute(userId);

        assertEquals(1, result.size());
        CustodyPositionDTO pos = result.get(0);

        assertEquals(ticker, pos.ticker());
        assertEquals(new BigDecimal("10.00"), pos.quantity());
        assertEquals(new BigDecimal("28.50"), pos.averagePrice());
        assertEquals(new BigDecimal("28.50"), pos.currentPrice()); // fallback para averagePrice
        assertEquals(new BigDecimal("285.00"), pos.marketValue()); // 10 * 28.50
        assertEquals(new BigDecimal("0.00"), pos.gainLossPercentage());
        assertEquals("CACHE", pos.priceSource());
        assertNull(pos.priceUpdatedAt());
        assertTrue(pos.priceFallback());
    }

    @Test
    void shouldMarkAsCacheIfStockPriceIsOld() {
        String userId = "user-1";
        String ticker = "ITUB4";
        String companyId = "comp-2";

        Trade trade1 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("28.50"))
                .build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(trade1));

        Company company = new Company(companyId, ticker);
        when(companyRepository.findByTicker(ticker)).thenReturn(company);

        // Preço antigo (ontem ou anterior) em UTC (CACHE)
        LocalDate yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        StockPrice stockPrice = StockPrice.builder()
                .companyId(companyId)
                .price(new BigDecimal("30.00"))
                .date(yesterday)
                .build();
        when(stockPricePort.findLatestByCompanyIds(List.of(companyId))).thenReturn(Map.of(companyId, stockPrice));

        List<CustodyPositionDTO> result = useCase.execute(userId);

        assertEquals(1, result.size());
        CustodyPositionDTO pos = result.get(0);
        assertEquals("CACHE", pos.priceSource());
        assertEquals(yesterday.atStartOfDay(ZoneOffset.UTC).toInstant(), pos.priceUpdatedAt());
    }

    @Test
    void shouldResetAveragePriceWhenPositionIsZeroedAndReboughtAndRespectChronologicalOrder() {
        String userId = "user-1";
        String ticker = "PETR4";
        String companyId = "comp-1";

        // Adicionados FORA de ordem cronologica para testar a ordenacao automatica do UseCase
        // Trade 3: Recompra cronologicamente em data posterior (30/05)
        Trade trade3 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("5"))
                .price(new BigDecimal("35.00"))
                .tradeDate(LocalDate.of(2026, 5, 30))
                .build();

        // Trade 1: Primeira compra cronologicamente (10/05)
        Trade trade1 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("30.00"))
                .tradeDate(LocalDate.of(2026, 5, 10))
                .build();

        // Trade 2: Venda cronologicamente que zera a posicao (20/05)
        Trade trade2 = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.VENDA.name())
                .quantity(new BigDecimal("10"))
                .price(new BigDecimal("32.00"))
                .tradeDate(LocalDate.of(2026, 5, 20))
                .build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(trade3, trade1, trade2));

        Company company = new Company(companyId, ticker);
        when(companyRepository.findByTicker(ticker)).thenReturn(company);

        LocalDate today = LocalDate.of(2026, 5, 30);
        StockPrice stockPrice = StockPrice.builder()
                .companyId(companyId)
                .price(new BigDecimal("40.00"))
                .date(today)
                .build();
        when(stockPricePort.findLatestByCompanyIds(List.of(companyId))).thenReturn(Map.of(companyId, stockPrice));

        List<CustodyPositionDTO> result = useCase.execute(userId);

        assertEquals(1, result.size());
        CustodyPositionDTO pos = result.get(0);

        assertEquals(ticker, pos.ticker());
        // A quantidade deve ser 5 (da recompra posterior)
        assertEquals(new BigDecimal("5.00"), pos.quantity());
        // O preco medio deve ser R$ 35.00 (apenas o preco da recompra, porque as anteriores foram liquidadas!)
        assertEquals(new BigDecimal("35.00"), pos.averagePrice());
        assertEquals(new BigDecimal("40.00"), pos.currentPrice());
        assertEquals(new BigDecimal("200.00"), pos.marketValue()); // 5 * 40 = 200
        assertEquals(new BigDecimal("14.29"), pos.gainLossPercentage()); // ((40 - 35) / 35) * 100 = 14.2857% -> 14.29%
    }

    @Test
    void shouldInferAssetClassForFractionalTickersCorrectly() {
        String userId = "user-1";
        
        // Trades com diferentes ativos fracionários
        Trade t1 = Trade.builder().userId(userId).ticker("ITUB4F").side(TradeSide.COMPRA.name()).quantity(BigDecimal.ONE).price(BigDecimal.TEN).build();
        Trade t2 = Trade.builder().userId(userId).ticker("MXRF11F").side(TradeSide.COMPRA.name()).quantity(BigDecimal.ONE).price(BigDecimal.TEN).build();
        Trade t3 = Trade.builder().userId(userId).ticker("AAPL34F").side(TradeSide.COMPRA.name()).quantity(BigDecimal.ONE).price(BigDecimal.TEN).build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(t1, t2, t3));

        // Mock das empresas correspondentes
        Company c1 = new Company("comp-1", "ITUB4F");
        Company c2 = new Company("comp-2", "MXRF11F");
        Company c3 = new Company("comp-3", "AAPL34F");

        when(companyRepository.findByTicker("ITUB4F")).thenReturn(c1);
        when(companyRepository.findByTicker("MXRF11F")).thenReturn(c2);
        when(companyRepository.findByTicker("AAPL34F")).thenReturn(c3);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        when(stockPricePort.findLatestByCompanyIds(anyList())).thenReturn(Map.of(
            "comp-1", StockPrice.builder().companyId("comp-1").price(BigDecimal.TEN).date(today).build(),
            "comp-2", StockPrice.builder().companyId("comp-2").price(BigDecimal.TEN).date(today).build(),
            "comp-3", StockPrice.builder().companyId("comp-3").price(BigDecimal.TEN).date(today).build()
        ));

        List<CustodyPositionDTO> result = useCase.execute(userId);

        assertEquals(3, result.size());
        Map<String, String> inferredClasses = result.stream()
                .collect(Collectors.toMap(CustodyPositionDTO::ticker, CustodyPositionDTO::assetClass));

        assertEquals("Ações", inferredClasses.get("ITUB4F"));
        assertEquals("FIIs", inferredClasses.get("MXRF11F"));
        assertEquals("BDRs", inferredClasses.get("AAPL34F"));
    }

    @Test
    void shouldInferAssetClassForAllCategoriesCorrectly() {
        String userId = "user-1";
        
        // Trades para cada tipo de ativo
        Trade t1 = Trade.builder().userId(userId).ticker("VALE3").side(TradeSide.COMPRA.name()).quantity(BigDecimal.ONE).price(BigDecimal.TEN).build();
        Trade t2 = Trade.builder().userId(userId).ticker("HGLG11").side(TradeSide.COMPRA.name()).quantity(BigDecimal.ONE).price(BigDecimal.TEN).build();
        Trade t3 = Trade.builder().userId(userId).ticker("AAPL34").side(TradeSide.COMPRA.name()).quantity(BigDecimal.ONE).price(BigDecimal.TEN).build();
        Trade t4 = Trade.builder().userId(userId).ticker("CDB_PRE_12").side(TradeSide.COMPRA.name()).quantity(BigDecimal.ONE).price(BigDecimal.TEN).build();
        Trade t5 = Trade.builder().userId(userId).ticker("TESOURO_IPCA").side(TradeSide.COMPRA.name()).quantity(BigDecimal.ONE).price(BigDecimal.TEN).build();
        Trade t6 = Trade.builder().userId(userId).ticker("OUTRO_ATIVO").side(TradeSide.COMPRA.name()).quantity(BigDecimal.ONE).price(BigDecimal.TEN).build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(t1, t2, t3, t4, t5, t6));

        // Mock Companies
        Company c1 = new Company("id-vale", "VALE3");
        Company c2 = new Company("id-hglg", "HGLG11");
        Company c3 = new Company("id-aapl", "AAPL34");
        Company c4 = new Company("id-cdb", "CDB_PRE_12");
        Company c5 = new Company("id-tes", "TESOURO_IPCA");
        Company c6 = new Company("id-out", "OUTRO_ATIVO");

        when(companyRepository.findByTicker("VALE3")).thenReturn(c1);
        when(companyRepository.findByTicker("HGLG11")).thenReturn(c2);
        when(companyRepository.findByTicker("AAPL34")).thenReturn(c3);
        when(companyRepository.findByTicker("CDB_PRE_12")).thenReturn(c4);
        when(companyRepository.findByTicker("TESOURO_IPCA")).thenReturn(c5);
        when(companyRepository.findByTicker("OUTRO_ATIVO")).thenReturn(c6);

        // Mock Stock Prices
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        when(stockPricePort.findLatestByCompanyIds(anyList())).thenReturn(Map.of(
            "id-vale", StockPrice.builder().companyId("id-vale").price(BigDecimal.TEN).date(today).build(),
            "id-hglg", StockPrice.builder().companyId("id-hglg").price(BigDecimal.TEN).date(today).build(),
            "id-aapl", StockPrice.builder().companyId("id-aapl").price(BigDecimal.TEN).date(today).build(),
            "id-cdb", StockPrice.builder().companyId("id-cdb").price(BigDecimal.TEN).date(today).build(),
            "id-tes", StockPrice.builder().companyId("id-tes").price(BigDecimal.TEN).date(today).build(),
            "id-out", StockPrice.builder().companyId("id-out").price(BigDecimal.TEN).date(today).build()
        ));

        List<CustodyPositionDTO> result = useCase.execute(userId);

        Map<String, String> inferredClasses = result.stream()
                .collect(Collectors.toMap(CustodyPositionDTO::ticker, CustodyPositionDTO::assetClass));

        assertEquals(6, result.size());
        assertEquals("Ações", inferredClasses.get("VALE3"));
        assertEquals("FIIs", inferredClasses.get("HGLG11"));
        assertEquals("BDRs", inferredClasses.get("AAPL34"));
        assertEquals("Renda Fixa", inferredClasses.get("CDB_PRE_12"));
        assertEquals("Renda Fixa", inferredClasses.get("TESOURO_IPCA"));
        assertEquals("Outros", inferredClasses.get("OUTRO_ATIVO"));
    }

    @Test
    void shouldUseMasterDataAssetClassWhenDefinedOverridingInference() {
        String userId = "user-etf";
        String ticker = "BOVA11";
        Trade trade = Trade.builder()
                .userId(userId)
                .ticker(ticker)
                .side(TradeSide.COMPRA.name())
                .quantity(BigDecimal.TEN)
                .price(new BigDecimal("100.00"))
                .build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(trade));

        Company company = Company.builder()
                .id("id-bova")
                .ticker(ticker)
                .name("iShares Ibovespa")
                .assetClass("ETFs")
                .build();
        when(companyRepository.findByTicker(ticker)).thenReturn(company);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        when(stockPricePort.findLatestByCompanyIds(anyList())).thenReturn(Map.of(
                "id-bova", StockPrice.builder().companyId("id-bova").price(new BigDecimal("105.00")).date(today).build()
        ));

        List<CustodyPositionDTO> result = useCase.execute(userId);

        assertEquals(1, result.size());
        assertEquals("BOVA11", result.get(0).ticker());
        assertEquals("ETFs", result.get(0).assetClass());
    }

    @Test
    void shouldFallbackToBaseTickerForFractionalMasterDataAssetClass() {
        String userId = "user-frac";
        Trade trade = Trade.builder()
                .userId(userId)
                .ticker("BOVA11F")
                .side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("5"))
                .price(new BigDecimal("100.00"))
                .build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(trade));

        Company baseCompany = Company.builder()
                .id("id-bova")
                .ticker("BOVA11")
                .name("iShares Ibovespa")
                .assetClass("ETFs")
                .build();
        when(companyRepository.findByTicker("BOVA11F")).thenReturn(null);
        when(companyRepository.findByTicker("BOVA11")).thenReturn(baseCompany);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        when(stockPricePort.findLatestByCompanyIds(anyList())).thenReturn(Map.of(
                "id-bova", StockPrice.builder().companyId("id-bova").price(new BigDecimal("110.00")).date(today).build()
        ));

        List<CustodyPositionDTO> result = useCase.execute(userId);

        assertEquals(1, result.size());
        assertEquals("BOVA11F", result.get(0).ticker());
        assertEquals("ETFs", result.get(0).assetClass());
        assertEquals(new BigDecimal("110.00"), result.get(0).currentPrice());
    }

    @Test
    void shouldFilterCustodyPositionsByTagAndReportGlobalUntaggedTickers() {
        String userId = "user-tag-custody";
        UUID tagId = UUID.randomUUID();
        GetCustodyPositionsUseCase tagAware = new GetCustodyPositionsUseCase(
                tradePort, companyRepository, stockPricePort, portfolioTagPort, assetTagPort
        );

        when(portfolioTagPort.findByIdAndUserId(tagId, userId))
                .thenReturn(Optional.of(PortfolioTag.builder().id(tagId).userId(userId).name("Longo Prazo").build()));
        when(assetTagPort.findAllByUserIdAndTagId(userId, tagId))
                .thenReturn(List.of(AssetTag.builder().tagId(tagId).userId(userId).ticker("PETR4").build()));
        when(assetTagPort.findAllByUserId(userId))
                .thenReturn(List.of(AssetTag.builder().tagId(tagId).userId(userId).ticker("PETR4").build()));

        Trade petrBuy = Trade.builder().userId(userId).ticker("PETR4").side(TradeSide.COMPRA.name())
                .quantity(BigDecimal.TEN).price(new BigDecimal("30.00")).tradeDate(LocalDate.now(ZoneOffset.UTC)).build();
        Trade petrFracBuy = Trade.builder().userId(userId).ticker("PETR4F").side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("2")).price(new BigDecimal("31.00")).tradeDate(LocalDate.now(ZoneOffset.UTC)).build();
        Trade valeBuy = Trade.builder().userId(userId).ticker("VALE3").side(TradeSide.COMPRA.name())
                .quantity(new BigDecimal("5")).price(new BigDecimal("60.00")).tradeDate(LocalDate.now(ZoneOffset.UTC)).build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(petrBuy, petrFracBuy, valeBuy));
        when(companyRepository.findByTicker("PETR4")).thenReturn(new Company("id-petr", "PETR4"));
        when(companyRepository.findByTicker("PETR4F")).thenReturn(null);
        when(stockPricePort.findLatestByCompanyIds(anyList())).thenReturn(Map.of(
                "id-petr", StockPrice.builder().companyId("id-petr").price(new BigDecimal("36.00"))
                        .date(LocalDate.now(ZoneOffset.UTC)).build()
        ));

        GetCustodyPositionsUseCase.CustodyPositionsResult result = tagAware.executeWithMetadata(userId, tagId);

        assertEquals(2, result.positions().size());
        assertTrue(result.positions().stream().allMatch(p -> p.ticker().startsWith("PETR4")));
        assertEquals(List.of("VALE3"), result.untaggedTickers());
    }

    @Test
    void shouldReturnEmptyPositionsWhenTagHasNoAssetsWhilePreservingGlobalUntaggedTickers() {
        String userId = "user-empty-tag";
        UUID emptyTagId = UUID.randomUUID();
        UUID otherTagId = UUID.randomUUID();
        GetCustodyPositionsUseCase tagAware = new GetCustodyPositionsUseCase(
                tradePort, companyRepository, stockPricePort, portfolioTagPort, assetTagPort
        );

        when(portfolioTagPort.findByIdAndUserId(emptyTagId, userId))
                .thenReturn(Optional.of(PortfolioTag.builder().id(emptyTagId).userId(userId).name("Reserva").build()));
        when(assetTagPort.findAllByUserIdAndTagId(userId, emptyTagId)).thenReturn(List.of());
        when(assetTagPort.findAllByUserId(userId))
                .thenReturn(List.of(AssetTag.builder().tagId(otherTagId).userId(userId).ticker("PETR4").build()));

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(
                Trade.builder().userId(userId).ticker("PETR4").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("30.00")).build(),
                Trade.builder().userId(userId).ticker("WEGE3").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("40.00")).build()
        ));

        GetCustodyPositionsUseCase.CustodyPositionsResult result = tagAware.executeWithMetadata(userId, emptyTagId);

        assertTrue(result.positions().isEmpty());
        assertEquals(List.of("WEGE3"), result.untaggedTickers());
    }

    @Test
    void shouldThrowTagNotFoundWhenCustodyRequestedForForeignTag() {
        String userId = "user-1";
        UUID foreignTagId = UUID.randomUUID();
        GetCustodyPositionsUseCase tagAware = new GetCustodyPositionsUseCase(
                tradePort, companyRepository, stockPricePort, portfolioTagPort, assetTagPort
        );

        when(portfolioTagPort.findByIdAndUserId(foreignTagId, userId)).thenReturn(Optional.empty());

        assertThrows(TagNotFoundException.class, () -> tagAware.executeWithMetadata(userId, foreignTagId));
    }

    @Test
    void shouldClassifyEtfsEndingIn11AndInternationalAndCryptoCorrectly() {
        String userId = "user-1";
        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(
                Trade.builder().userId(userId).ticker("IVVB11").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("300.00")).build(),
                Trade.builder().userId(userId).ticker("HASH11").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("50.00")).build(),
                Trade.builder().userId(userId).ticker("BTC").side(TradeSide.COMPRA.name())
                        .quantity(new BigDecimal("0.10")).price(new BigDecimal("350000.00")).build(),
                Trade.builder().userId(userId).ticker("AAPL").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("1000.00")).build()
        ));
        when(stockPricePort.findLatestByCompanyIds(anyList())).thenReturn(Collections.emptyMap());

        Map<String, String> classes = useCase.execute(userId).stream()
                .collect(Collectors.toMap(CustodyPositionDTO::ticker, CustodyPositionDTO::assetClass));

        assertEquals("Internacional", classes.get("IVVB11"));
        assertEquals("Criptoativos", classes.get("HASH11"));
        assertEquals("Criptoativos", classes.get("BTC"));
        assertEquals("Internacional", classes.get("AAPL"));
    }

    @Test
    void shouldPrioritizeTradeAssetClassOverCompanyAndInference() {
        String userId = "user-1";
        Company company = Company.builder()
                .id("comp-1")
                .ticker("HGLG11")
                .assetClass("FIIs")
                .build();

        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(
                Trade.builder().userId(userId).ticker("HGLG11").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("160.00"))
                        .assetClass("Internacional").build()
        ));
        when(companyRepository.findByTicker("HGLG11")).thenReturn(company);
        when(stockPricePort.findLatestByCompanyIds(anyList())).thenReturn(Collections.emptyMap());

        List<CustodyPositionDTO> result = useCase.execute(userId);

        assertEquals(1, result.size());
        assertEquals("Internacional", result.get(0).assetClass());
    }

    @Test
    void shouldClassifyBrazilianEquityAndFixedIncomeEtfsEndingIn11OutsideFiis() {
        String userId = "user-1";
        when(tradePort.findAllByUserId(userId)).thenReturn(List.of(
                Trade.builder().userId(userId).ticker("BOVA11").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("120.00")).build(),
                Trade.builder().userId(userId).ticker("SMAL11").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("100.00")).build(),
                Trade.builder().userId(userId).ticker("IMAB11").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("95.00")).build(),
                Trade.builder().userId(userId).ticker("MXRF11").side(TradeSide.COMPRA.name())
                        .quantity(BigDecimal.TEN).price(new BigDecimal("10.00")).build()
        ));
        when(stockPricePort.findLatestByCompanyIds(anyList())).thenReturn(Collections.emptyMap());

        Map<String, String> classes = useCase.execute(userId).stream()
                .collect(Collectors.toMap(CustodyPositionDTO::ticker, CustodyPositionDTO::assetClass));

        assertEquals("Ações", classes.get("BOVA11"));
        assertEquals("Ações", classes.get("SMAL11"));
        assertEquals("Renda Fixa", classes.get("IMAB11"));
        assertEquals("FIIs", classes.get("MXRF11"));
    }
}
