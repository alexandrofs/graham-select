# Deferred Work

Este arquivo registra itens de dívida técnica ou melhorias adiadas durante as revisões de código e sprints do projeto.

## Deferred from: code review of 4-1-market-data-indicator-integration (2026-06-06)

(Nenhum item pendente)

## Deferred from: code review of 4-2-premium-allocation-strategy-config.md (2026-06-08)

(Nenhum item pendente)

## Deferred from: code review of 4-3-graham-valuation-engine.md (2026-06-12)

- [RESOLVIDO em 2026-11-27] Quebra de ISP na GrahamRecommendationPort [backend/common/src/main/java/afsdigital/grahamselect/valuation/application/repository/GrahamRecommendationPort.java] — Segregada em `GrahamRecommendationReadPort` e `GrahamRecommendationWritePort`; `GrahamRecommendationReadAdapter` implementa apenas `GrahamRecommendationReadPort` sem lançar `UnsupportedOperationException`.
- [RESOLVIDO em 2026-11-27] Uso de Strings Mágicas em Filtros de Regra de Negócio [backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/GenerateGrahamRecommendationsUseCase.java] — Substituído pelo enum `AllocationGoalType` (`TICKER`, `ASSET_CLASS`).
- [RESOLVIDO em 2026-11-28] Mapeamento de Datas como String em Eventos [backend/common/src/main/java/afsdigital/grahamselect/common/domain/entities/TopicConstants.java:1] — Convertidos `requestedAt`, `completedAt` e `failedAt` em `ValuationRequestedEvent`, `ValuationCompletedEvent` e `ValuationFailedEvent` para `OffsetDateTime` (serialização ISO-8601 UTC via Jackson, compatível com SSE e consumidores existentes), atualizando `GrahamRecommendationsController`, `ValuationRequestedConsumerService`, `ValuationCompletedConsumerTest` e `ValuationRequestedConsumerServiceTest`.

## Deferred from: code review of 4-4-explainable-ai-reasoning-box.md (2026-06-13)

- [RESOLVIDO em 2026-11-27] Risco de Quebra em Tempo de Execução na Desserialização do JSON [frontend/lib/src/features/ranking/data/models/graham_recommendation_model.dart] — Conversão robusta via _parseDouble / _parseNullableDouble suportando num, int, double e String com testes unitários em graham_recommendation_model_test.dart.
- [RESOLVIDO em 2026-11-27] Rolagem Conflitante no Bottom Sheet [frontend/lib/src/features/ranking/presentation/pages/graham_recommendations_page.dart:350] — Definido `enableDrag: false` no `showModalBottomSheet` para evitar competição de gesto com o `DraggableScrollableSheet` interno.

## Deferred from: code review of 5-1-wealth-income-goal-setup.md (2026-06-13)

(Nenhum item pendente)

## Deferred from: code review of 6-1-admin-observability-dashboard.md (2026-10-25)

- [RESOLVIDO em 2026-11-27] Validação de `sub` e `email` nulos na conversão OAuth2 [backend/api/src/main/java/afsdigital/grahamselect/api/auth/infrastructure/security/OAuth2UserProvisioningConverter.java] — Adicionada validação explícita de `sub` nulo/vazio lançando `BadCredentialsException` (com cobertura em `OAuth2UserProvisioningConverterTest.java`), além da validação pré-existente de `email`.
- [RESOLVIDO em 2026-11-27] Recuperação de concorrência dentro da mesma transação em `OAuth2UserProvisioningConverter.convert()` [backend/api/src/main/java/afsdigital/grahamselect/api/auth/infrastructure/security/OAuth2UserProvisioningConverter.java] — `convert()` utiliza `TransactionTemplate(PROPAGATION_REQUIRES_NEW)` isolado sem `@Transactional` externo.

## Deferred from: code review of 7-1-vinculo-de-novo-cpf-a-conta-matriz (2026-11-13)
- [RESOLVIDO em 2026-11-27] Implementar `Persistable<UUID>` em `FamilyProfileEntity` (`backend/api/src/main/java/afsdigital/grahamselect/api/family/infrastructure/persistence/jpa/entities/FamilyProfileEntity.java`) para evitar `SELECT` prévio antes de `INSERT` em `FamilyProfileJpaAdapter.save()`. Coberto com testes unitários em `FamilyProfileEntityTest.java`.

## Deferred from: code review of 9-2-web-crawler-de-proventos-e-fatos-relevantes.md (2026-11-15)

- Endpoints Ideais e Protocolo Rad/ENET da CVM [backend/api/src/main/java/afsdigital/grahamselect/api/dividends/infrastructure/crawler/CvmOfficialCrawlerAdapter.java:467] — A extração avançada de formulários e autenticação na sessão do sistema CVM Rad/ENET requer engenharia reversa de protocolo governamental além do escopo da história 9.2, onde Brapi opera como fonte primária robusta.
- [RESOLVIDO em 2026-11-28] Consulta de Agenda com Expressão COALESCE Sem Índice Funcional e Sem Paginação [backend/api/src/main/java/afsdigital/grahamselect/api/dividends/infrastructure/persistence/jpa/repositories/DividendAnnouncementJpaRepository.java] — Reescrita cláusula de data sem `COALESCE` no `WHERE` para uso de índices B-Tree, adicionada migration `42-add-dividend-schedule-indexes.yaml` e paginação limitada (`PageRequest.of(0, 500)`) em `DividendAnnouncementJpaAdapter` com cobertura em `DividendAnnouncementJpaAdapterTest.java`.

## Deferred from: code review of 9-3-conector-open-finance.md (2026-11-17)

- Integração com Agregador Real de Produção vs Mock Sandbox [backend/api/src/main/java/afsdigital/grahamselect/api/openfinance/infrastructure/connector/OpenFinanceConnectorAdapter.java:180] — A integração com agregadores reais (Pluggy, Celcoin ou APIs Bacen FAPI) em modo não-mock requer credenciamento formal e contratação de parceiro de Open Finance, mantendo-se o MockOpenFinanceConnectorAdapter como driver ativo de testes/sandbox.
- Reconciliação direta de custódia vs derivação por transações de trades [backend/common/src/main/java/afsdigital/grahamselect/common/openfinance/application/usecase/SyncOpenFinanceConnectionUseCase.java:88] — No Graham-Select a custódia consolidada é derivada reativamente do razão de transações de compra/venda pelo valuation-service. A reconciliação forçada de saldo estático fica diferida como evolução de auditoria de custódia.
- [RESOLVIDO em 2026-11-28] Processamento sequencial em thread única de conexões ativas no Scheduler em alta escala [backend/api/src/main/java/afsdigital/grahamselect/api/openfinance/infrastructure/spring/OpenFinanceSyncScheduler.java] — Processamento concorrente com pool limitado (`MAX_CONCURRENT_SYNCS = 4`), `CompletableFuture.allOf` e contadores atômicos, coberto em `OpenFinanceSyncSchedulerTest.java`.

## Deferred from: code review of 10-1-relatorio-de-bens-e-direitos-informe-anual.md (2026-11-19)

- [RESOLVIDO em 2026-11-28] Redesenho de navegação inferior móvel com mais de 5 destinos [frontend/lib/src/core/widgets/main_layout.dart] — `_BottomNavBar` consolidado para 4 destinos principais (5 com feature flag de Gastos) via `StatefulNavigationShell` na Story 2.3.
- [RESOLVIDO em 2026-11-27] Otimização de consulta em lote para CNPJs de empresas no relatório de IRPF [backend/common/src/main/java/afsdigital/grahamselect/common/tax/application/usecase/GetTaxAssetDeclarationReportUseCase.java] — Adicionado `CompanyRepository.findAllByTickerIn` (implementado em `CompanyJpaAdapter` e `CompanyRepositoryImpl`) e consulta em lote única antes do loop.

## Deferred from: code review of 11-2-web-push-para-zona-de-compra-graham.md (2026-11-20)

- [RESOLVIDO em 2026-11-28] Processamento assíncrono desacoplado para disparo em massa de Web Push na avaliação diária [backend/common/src/main/java/afsdigital/grahamselect/common/notifications/application/usecase/EvaluateGrahamBuyZoneAlertsUseCase.java] — Avaliação e disparo por usuário desacoplados em pool limitado (`MAX_CONCURRENT_DISPATCHES = 4`) via `CompletableFuture.allOf` com isolamento de falhas por usuário, coberto em `EvaluateGrahamBuyZoneAlertsUseCaseTest.java`.
- [RESOLVIDO em 2026-11-27] Caching de token JWT VAPID assinado por origin [backend/api/src/main/java/afsdigital/grahamselect/api/notifications/infrastructure/gateway/VapidWebPushGatewayAdapter.java] — Implementado cache em `ConcurrentHashMap` por origin com expiração de 12h (margem de renovação de 5 min), coberto em `VapidWebPushGatewayAdapterTest.java`.
- [RESOLVIDO em 2026-11-27] Validação antecipada do par de chaves VAPID no startup do adapter [backend/api/src/main/java/afsdigital/grahamselect/api/notifications/infrastructure/gateway/VapidWebPushGatewayAdapter.java] — Validação criptográfica ECDSA P-256 entre `publicKey` e `privateKey` no construtor, coberta em `VapidWebPushGatewayAdapterTest.java`.
- [RESOLVIDO em 2026-11-27] Desativação de assinatura por endpoint físico em caso de troca de usuário no mesmo browser compartilhado [backend/common/src/main/java/afsdigital/grahamselect/common/notifications/application/usecase/RegisterWebPushSubscriptionUseCase.java] — Desativação automática de assinaturas ativas de outros usuários para o mesmo `endpoint`, coberta em `RegisterWebPushSubscriptionUseCaseTest.java`.
- [RESOLVIDO em 2026-11-27] Suporte a atributo tag para agrupamento no Service Worker push-sw.js [frontend/web/push-sw.js] — Adicionado `tag` por `data.tag` / `data.ticker` com `renotify: true`.

## Deferred from: code review of 10-2-calculo-de-lucro-realizado-e-isencao.md (2026-11-20)

- [RESOLVIDO em 2026-11-28] Mecanismo de download de arquivos CSV no Flutter Web via launchUrl(dataURI) [frontend/lib/src/features/tax/presentation/providers/tax_provider.dart] — Extraído `csv_downloader.dart` com implementação Web nativa via `Blob` + `<a download="...">` (`csv_downloader_web.dart` com `dart:js_interop` e BOM UTF-8) e fallback `csv_downloader_stub.dart`, coberto em `tax_provider_test.dart`.
- [RESOLVIDO em 2026-11-27] Calendário dinâmico de feriados bancários móveis para vencimento de DARF [backend/common/src/main/java/afsdigital/grahamselect/common/tax/domain/utils/DarfDueDateCalculator.java] — Calculados dinamicamente via algoritmo de Páscoa (Segunda/Terça de Carnaval, Sexta-feira Santa e Corpus Christi), coberto em `DarfDueDateCalculatorTest.java`.

## Deferred from: retrospective of Epic 5 (2026-11-20)

- [RESOLVIDO em 2026-11-28] Debounce do formulário de metas financeiras [frontend/lib/src/features/goals/presentation/pages/goals_page.dart] — Adicionado debounce de 300ms (`_formDebounceTimer`) nos campos do formulário de metas com cancelamento em `dispose()`.

## Deferred from: code review of spec-1-1-identidade-visual-institucional-kerno (2026-11-23)

- source_spec: `docs/bmad/implementation-artifacts/spec-1-1-identidade-visual-institucional-kerno.md`
  summary: [RESOLVIDO em 2026-11-27] Isolar `app.upload.storage-path` em diretório temporário nos testes (`application-test.yml`) e adicionar `uploads/` ao `.gitignore`.
  evidence: `BrokerageNoteUploadControllerTest` isolado com `app.upload.storage-path: ./target/test-uploads` em `application-test.yml` e `uploads/`, `test-uploads/` adicionados a `.gitignore`.
- source_spec: `docs/bmad/implementation-artifacts/spec-1-1-identidade-visual-institucional-kerno.md`
  summary: [RESOLVIDO em 2026-11-28] Exibir marca e logotipo Kerno na barra superior (`_TopBar`) em viewports mobile (`< 900px`) em `frontend/lib/src/core/widgets/main_layout.dart`.
  evidence: `_TopBar` exibe `topbar_mobile_brand` com `assets/images/logo.png` e texto `Kerno` quando `isCompact` é verdadeiro, coberto em `frontend/test/core/widgets/main_layout_test.dart`.
- source_spec: `docs/bmad/implementation-artifacts/spec-1-1-identidade-visual-institucional-kerno.md`
  summary: [RESOLVIDO em 2026-11-28] Adicionar `mipmap-anydpi-v26/ic_launcher.xml` adaptativo para Android 8+ e `badge` monocromático transparente para Web Push em `frontend/web/push-sw.js:17`.
  evidence: Criados `frontend/android/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`, `values/ic_launcher_background.xml` e `frontend/web/icons/badge-monochrome.png` referenciado em `push-sw.js` e validado em `privacy_root_wiring_test.dart`.
- source_spec: `docs/bmad/implementation-artifacts/spec-1-1-identidade-visual-institucional-kerno.md`
  summary: [RESOLVIDO em 2026-11-27] Auditar a permissão incondicional de `http://localhost:*`, `http://127.0.0.1:*` e `http://10.0.2.2:*` em `SecurityConfig.corsConfigurationSource` sob profile `prod`.
  evidence: `SecurityConfig.java` ajustado para utilizar exclusivamente `${app.security.cors.allowed-origins}`, removendo padrões genéricos de loopback hardcoded em runtime.
- source_spec: `docs/bmad/implementation-artifacts/spec-1-1-identidade-visual-institucional-kerno.md`
  summary: [RESOLVIDO em 2026-11-25] Espelhar `CRAWLER_USER_AGENT` no chart Helm e remover a string padrão duplicada de `@Value` em `CorporateEventsConfiguration.java:31`.
  evidence: Declarado em `helm/graham-select/values.yaml:46` e `helm/graham-select/templates/configmap.yaml:42`.
- source_spec: `docs/bmad/implementation-artifacts/spec-1-1-identidade-visual-institucional-kerno.md`
  summary: [RESOLVIDO em 2026-11-27] Substituir o placeholder `Icons.account_circle` por `assets/icons/google_logo.png` em `login_screen.dart` e tornar o email do rodapé de `home_page.dart` selecionável ou link `mailto:`.
  evidence: `login_screen.dart` atualizado para exibir `assets/icons/google_logo.png` e coberto por teste em `login_screen_test.dart`.
- source_spec: `docs/bmad/implementation-artifacts/spec-1-1-identidade-visual-institucional-kerno.md`
  summary: [RESOLVIDO em 2026-11-28] Atualizar ou desativar o workflow legado `.github/workflows/frontend-ci.yml` (`vars.API_BASE_URL` e `RENDER_FRONTEND_DEPLOY_HOOK`).
  evidence: Job legado `build-web` (Pack + `RENDER_FRONTEND_DEPLOY_HOOK`) removido de `.github/workflows/frontend-ci.yml`, mantendo apenas validação `flutter analyze` e `flutter test --coverage`.
- source_spec: `docs/bmad/implementation-artifacts/spec-1-1-identidade-visual-institucional-kerno.md`
  summary: [RESOLVIDO em 2026-11-28] Executar `helm lint helm/graham-select` e `helm template test-graham helm/graham-select --debug` em ambiente Linux/CI com `helm` instalado.
  evidence: Configurado e executado automaticamente no job `validate` de `.github/workflows/deploy.yml:58-63`.

- source_spec: `docs/bmad/implementation-artifacts/spec-1-2-infraestrutura-de-controle-transacional-do-lote-de-membros-founders.md`
  summary: [RESOLVIDO em 2026-11-28] Configurar execução automática dos testes de integração H2 (`*IT.java`) no pipeline de CI (`.github/workflows/deploy.yml`).
  evidence: Configurado e executado automaticamente no job `validate` de `.github/workflows/deploy.yml:40` (`mvn test -pl api "-Dtest=*IT"`).

- source_spec: `docs/bmad/implementation-artifacts/spec-1-3-landing-page-publica-alta-conversao-programa-founders.md`
  summary: [RESOLVIDO em 2026-11-28] Add automated DOM/browser test for `landing.html` `/api/v1/founders/slots` state transitions and error fallback.
  evidence: Criado `tests/landing-founders-dom.test.mjs` (`node --test`) exercitando o `<script>` real de `landing.html` em VM Node com mock de DOM/fetch para lote ativo, esgotado, inativo, HTTP 500, erro de rede e payload inválido; integrado em `.github/workflows/frontend-ci.yml` e `.github/workflows/deploy.yml`.
- source_spec: `docs/bmad/implementation-artifacts/spec-1-3-landing-page-publica-alta-conversao-programa-founders.md`
  summary: [RESOLVIDO em 2026-11-28] Validate `frontend/nginx.conf` syntax (`nginx -t`) and live HTTP status/X-Robots-Tag headers in Docker/CI.
  evidence: Adicionado step `Validate Nginx Config & Headers` em `.github/workflows/deploy.yml` executando `nginx:alpine` (`nginx -t` e `curl` validando `X-Robots-Tag`, `/healthz` e `/robots.txt`).

- source_spec: `docs/bmad/implementation-artifacts/spec-1-4-onboarding-google-oauth2-termos-camada-comercial.md`
  summary: [RESOLVIDO em 2026-11-25] Resetar `ProfileProvider` em logout ou troca de usuário no `MultiProvider` raiz (`frontend/lib/main.dart`) para evitar exibição momentânea de perfil anterior.
  evidence: `ProfileProvider.reset()` integrado no listener `authStateChanges` em `frontend/lib/main.dart:289-296`.

- source_spec: `docs/bmad/implementation-artifacts/spec-2-1-fundacao-design-system-intergeracional.md`
  summary: [RESOLVIDO em 2026-11-27] Adicionar teste unitário cobrindo KernoThemeData.lerp entre tema Light e Dark e fallback não-KernoThemeData.
  evidence: Teste implementado em `frontend/test/core/theme/kerno_design_system_test.dart` validando interpolação em t=0, t=1, t=0.5 e fallback para nulo/não-KernoThemeData.

- source_spec: `docs/bmad/implementation-artifacts/spec-2-4-dashboard-patrimonial-com-modo-privacidade-e-protecao-de-snapshot.md`
  summary: [RESOLVIDO em 2026-11-27] Aplicar PrivacyProvider (máscara R$ •••••• e Semantics) nas demais rotas autenticadas fora do Dashboard/Portfólio (goals, tax).
  evidence: `PrivacyProvider` integrado em `goal_summary_card.dart`, `what_if_simulator_card.dart`, `tax_declaration_page.dart`, `tax_item_card.dart`, `tax_summary_card.dart` e `monthly_summary_card.dart`, com teste em `goal_summary_card_test.dart`.
- source_spec: `docs/bmad/implementation-artifacts/spec-2-4-dashboard-patrimonial-com-modo-privacidade-e-protecao-de-snapshot.md`
  summary: [RESOLVIDO em 2026-11-28] Adicionar teste E2E/integrado validando wiring raiz de PrivacyProvider.load() em GrahamSelectApp autenticado e preload antes do primeiro frame.
  evidence: Coberto em `frontend/test/core/security/privacy_root_wiring_test.dart` validando `GrahamSelectApp` com `FlutterSecureStorage` pré-populado.

- source_spec: `docs/bmad/implementation-artifacts/spec-2-5-adaptacao-visual-ingestao-b3-crud-multi-classe-holding-familiar.md`
  summary: [RESOLVIDO em 2026-11-28] Implementar filtro global Multi-CPF (`MultiCpfSelector` na `_TopBar`, `profileId` nos endpoints `/api/v1/portfolios/*`), badge `"Pausado no Free — Upgrade Pro"` e consentimento de representação legal para dependentes menores (LGPD Art. 14) em `FamilyProfilesPage` e `FamilyProfileController`, além de validação de expurgo Multi-CPF em `AccountDeletionIT`.
  evidence: Implementado na Story `spec-epic-2-multi-cpf-lgpd-art14.md` com migration `43-add-lgpd-minor-consent-to-family-profiles.yaml`, `profileId` em `PortfolioController` + use cases, `MultiCpfSelector` na `_TopBar`, badge `"Pausado no Free — Upgrade Pro"`, checkbox LGPD Art. 14 em `FamilyProfilesPage`, e cobertura em `FamilyProfileUseCasesTest`, `FamilyProfileControllerIT`, `PortfolioControllerIT`, `AccountDeletionIT` e `family_profiles_page_test.dart`.

- source_spec: `docs/bmad/implementation-artifacts/spec-2-5-adaptacao-visual-ingestao-b3-crud-multi-classe-holding-familiar.md`
  summary: [RESOLVIDO em 2026-11-27] Classificar ETFs de ações brasileiras terminados em `11` (ex.: `BOVA11`, `SMAL11`) fora de `FIIs` em `GetCustodyPositionsUseCase.inferAssetClass`.
  evidence: Adicionados `BRAZILIAN_EQUITY_ETF_TICKERS` (`Ações`) e `FIXED_INCOME_ETF_TICKERS` (`Renda Fixa`) antes da regra `t.endsWith("11") -> "FIIs"`, coberto em `GetCustodyPositionsUseCaseTest.java`.
- source_spec: `docs/bmad/implementation-artifacts/spec-2-5-adaptacao-visual-ingestao-b3-crud-multi-classe-holding-familiar.md`
  summary: [RESOLVIDO em 2026-11-27] Substituir `@SneakyThrows` e publicação de `ValuationRequestedEvent` dentro de `@Transactional` por logging `ERROR` explícito e outbox/after-commit nos use cases de trade manual.
  evidence: Extraído `ManualTradeUseCaseSupport` com logging `ERROR` explícito em falha de serialização e `TransactionSynchronization.afterCommit()` nos use cases `CreateManualTradeUseCase`, `UpdateManualTradeUseCase` e `DeleteManualTradeUseCase`.

- source_spec: none
  summary: [RESOLVIDO em 2026-11-28] Adicionar interceptor X-Correlation-ID no ApiClient (`frontend/lib/src/core/api/api_client.dart`) com teste unitário e alinhar `PortfolioRemoteDataSource` ao `ApiClient`.
  evidence: Implementado no commit `2f911e0` (`spec-epic-2-retro-item-11-api-client-correlation-id.md`) com cobertura em `api_client_test.dart` e `portfolio_remote_data_source_test.dart`.
- source_spec: `docs/bmad/implementation-artifacts/spec-epic-2-multi-cpf-lgpd-art14.md`
  summary: [RESOLVIDO em 2026-11-28] Criar história dedicada para os itens Multi-CPF fatiados da Story 2.5 (`MultiCpfSelector`, badge Free/Pro, LGPD Art. 14 e `AccountDeletionIT`).
  evidence: Criada `docs/bmad/implementation-artifacts/spec-epic-2-multi-cpf-lgpd-art14.md` cobrindo o escopo completo e `File List`.
- source_spec: none
  summary: Executar smoke test em build Android e iOS validando `local_auth`, `FLAG_SECURE`, overlay de `SceneDelegate` e latência P95.
  evidence: Fatiado da execução dos itens de ação do Épico 2 (`epic-2-retro-item-13`) por exigir validação em hardware/emuladores Android e iOS fora do ambiente Windows atual.
- source_spec: `docs/bmad/implementation-artifacts/spec-epic-2-retro-item-10-kafkab3workerit-dlq.md`
  summary: [RESOLVIDO em 2026-11-28] Tratar `broker == null` no `KafkaTradeExtractedConsumer` (ou tornar `trades.broker` nullable/com default) para evitar `SQL Error 23502` capturado como duplicata (`addDuplicate`).
  evidence: Normalizado `broker` (padrão `"B3"` quando nulo/vazio) e `side` (padrão `"COMPRA"`) em `KafkaTradeExtractedConsumer.java`, preservando `uq_trade_deduplication`, com cobertura em `KafkaTradeExtractedConsumerTest.java` e `KafkaTradeExtractedConsumerIT.java`.

- source_spec: `docs/bmad/implementation-artifacts/spec-epic-2-retro-item-11-api-client-correlation-id.md`
  summary: [RESOLVIDO em 2026-11-28] Migrar os datasources restantes em `main.dart` (`UploadRemoteDataSource`, `RankingRemoteDataSource`, `GrahamRecommendationRemoteDataSource`) de `http.Client` para `ApiClient` e remover o `httpClient` não fechado em `dispose()`.
  evidence: Todos os três datasources migrados para `ApiClient` (`Dio`), `httpClient` e `package:http` removidos de `frontend/lib/main.dart`, com testes atualizados em `graham_recommendation_remote_data_source_test.dart` e `upload_repository_impl_test.mocks.dart`.
- source_spec: `docs/bmad/implementation-artifacts/spec-epic-2-retro-item-11-api-client-correlation-id.md`
  summary: [RESOLVIDO em 2026-11-28] Remover o parâmetro obsoleto `token` de `PortfolioRemoteDataSource` e as chamadas redundantes de `authRepository.getPersistedToken()` em `PortfolioRepositoryImpl` (e atualizar `portfolio_repository_impl_test.dart`).
  evidence: Parâmetro `token` removido de `PortfolioRemoteDataSource`, `AuthRepository` e `getPersistedToken()` removidos de `PortfolioRepositoryImpl` e `main.dart`, com `portfolio_repository_impl_test.dart` e `portfolio_remote_data_source_test.dart` atualizados.
- source_spec: `docs/bmad/implementation-artifacts/spec-epic-2-retro-item-11-api-client-correlation-id.md`
  summary: [RESOLVIDO em 2026-11-28] Avaliar adição de `Options?` / `CancelToken?` nos atalhos de `ApiClient` (`get`/`post`/`put`/`patch`/`delete`) com regeneração dos mocks `mockito` e timeouts padrão em `BaseOptions`.
  evidence: Adicionados `queryParameters`, `Options?` e `CancelToken?` em `get`/`post`/`patch`/`put`/`delete`, timeouts padrão (`connectTimeout: 15s`, `receiveTimeout: 60s`, `sendTimeout: 60s`) em `BaseOptions`, mocks `mockito` regenerados via `build_runner` e teste adicionado em `api_client_test.dart`.

- source_spec: `docs/bmad/implementation-artifacts/spec-5-4-interface-do-kerno-ai-cartoes-de-diagnostico-feedback-e-fallback.md`
  summary: [RESOLVIDO em 2026-12-01] Tópicos `ai-diagnostic-requested` e `ai-diagnostic-completed` dependem de auto-criação do broker e não há partições/retenção definidas nem teste ponta a ponta api -> valuation-service -> api com Kafka real.
  evidence: Dependência de auto-criação documentada em `helm/kafka/templates/deployment.yaml:54` (commit `0c54d1b`, item 19 da retro do Épico 5). A validação E2E com broker e Vertex reais segue rastreada no item 18 (open). Histórico: nenhum `NewTopic` nem config em `helm/kafka` (consistente com os tópicos existentes); se a auto-criação estiver desativada no OKE, todo pedido cai em fallback após 15s (severidade média, não verificada). Confirmar a configuração do broker e rodar validação E2E com broker e Vertex reais antes do merge.
- source_spec: `docs/bmad/implementation-artifacts/spec-5-4-interface-do-kerno-ai-cartoes-de-diagnostico-feedback-e-fallback.md`
  summary: [RESOLVIDO em 2026-12-01] `AiPortfolioSnapshotAssembler` pode enviar snapshot com `positions` vazio e patrimônio > 0 quando nenhuma posição tem classificação Cerrado.
  evidence: Coberto no commit `e4b57d2` (item 24 da retro do Épico 5). Histórico: posições sem classificação são puladas (log WARN) mas contam em `totalNetWorth`; não foi verificado se o validador/fallback tolera snapshot sem posições (severidade média, não verificada). Testar com carteira totalmente não classificada.
- source_spec: `docs/bmad/implementation-artifacts/spec-5-4-interface-do-kerno-ai-cartoes-de-diagnostico-feedback-e-fallback.md`
  summary: [RESOLVIDO em 2026-12-01] `mvn clean test`/`verify` pulam os `*IT`, então o anti-IDOR do feedback (`AND c.userId = :userId`) só é verificado se `AiDiagnosticFeedbackIT` rodar explicitamente; 5 classes de IT (ApiAutomationIT, MarketQuarantineIT, KafkaBrokerageNoteUploadIT, TradeDeduplicationIT, RankedCompanyIT) falham com 10 erros, provavelmente pré-existentes.
  evidence: Triagem das 5 classes de IT concluída (item 27 da retro do Épico 5, commit `98052fc`). Histórico: relatado pelo subagente de implementação; a baseline não pôde ser reexecutada em worktree. Rodar `mvn test -pl api -Dtest=AiDiagnosticFeedbackIT` antes do merge e confirmar na `main` que as 5 classes já falhavam.

## Deferred from: code review of spec-5-4-interface-do-kerno-ai-cartoes-de-diagnostico-feedback-e-fallback.md (2026-11-29)

- [RESOLVIDO em 2026-12-01] Sincronização OpenAPI para endpoints do Kerno AI [backend/api/src/main/resources/openapi.yaml] — Atualização em lote do contrato OpenAPI é realizada em rotina dedicada da sprint/CI, consistente com as histórias anteriores dos épicos 4 e 5. Endpoints `/ai/` documentados no commit `0db030b` (item 23 da retro do Épico 5).
- Alinhamento de busca de custódia por ID numérico quando googleSub ausente [backend/api/src/main/java/afsdigital/grahamselect/api/ai/application/AiPortfolioSnapshotAssembler.java:54] — Restrição arquitetural legada do GetCustodyPositionsUseCase atrelado a googleSub; evolução de custódia planejada no backlog de arquitetura.
- CancelToken para abortar requisições ativas de IA em background [frontend/lib/src/features/ai_analysis/data/datasources/kerno_ai_remote_data_source.dart] — Adição de CancelToken afeta contratos de port/repository; mitigado por timeout de 25s do Dio.

## Deferred from: code review of spec-4-6-ui-quarentena-evento-corporativo-retomar-cotacao.md (2026-11-30)

- Qualquer titular, mesmo com posição mínima, encerra a quarentena global de um ticker para todos os usuários [backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/OverrideMarketQuarantineUseCase.java] — risco residual aceito na Decisão 1 da spec 4.6; avaliar piso de posição, trilha de auditoria ou papel administrativo.
- [RESOLVIDO em 2026-12-02: IT passou a gravar em `./target/test-uploads-dedup` (limpo por `mvn clean`, fora do versionamento)] `TradeDeduplicationIT` grava em `./test-uploads-dedup`, caminho versionado, e apaga `dedup-test.xlsx` a cada execução [backend/api/src/test/java/afsdigital/grahamselect/api/upload/infrastructure/messaging/TradeDeduplicationIT.java:37] — pré-existente; usar diretório temporário ou `.gitignore`.

- source_spec: `docs/bmad/implementation-artifacts/spec-5-5-expurgo-em-cascata-lgpd-e-accountdeletionit.md`
  summary: [RESOLVIDO em 2026-12-01] Janela não atômica entre a checagem do tombstone e a gravação nos consumers Kafka pode recriar dados de usuário/CPF expurgado.
  evidence: Fechado no commit `0c54d1b` (remove trade gravado após expurgo concorrente; item 21 da retro do Épico 5). Histórico: `isUserPurged`/`isProfilePurged` e `saveTradeUseCase` não compartilham transação; o IT de concorrência roda os workers só após o `purge.get()`. Fechar exige re-checagem pós-gravação ou lock.
- source_spec: `docs/bmad/implementation-artifacts/spec-5-5-expurgo-em-cascata-lgpd-e-accountdeletionit.md`
  summary: [RESOLVIDO em 2026-12-01] Cancelamento de requisições de IA e fechamento de emitters SSE ocorre só no pod que executou o expurgo.
  evidence: Resolvido na Story 5.6 (commit `2d5b707`): broadcast pelo tópico Kafka `user-data-purged`. Histórico: `UserPurgeSessionCleanup` é evento Spring local; em multi-pod, pendências/emitters de outros pods permanecem (verificar broadcast via Kafka).
- source_spec: `docs/bmad/implementation-artifacts/spec-5-5-expurgo-em-cascata-lgpd-e-accountdeletionit.md`
  summary: [RESOLVIDO em 2026-12-01] CPFs desvinculados (`active=false`) antes da 5.5 mantêm trades e dados e não são alcançados pelo novo DELETE.
  evidence: Resolvido na Story 5.6 (commit `2d5b707`): backfill diário `AccountPurgeScheduler.purgeInactiveFamilyProfiles`. Histórico: `findActiveByIdAndMasterUserId` ignora inativos; exige migration/job de backfill para completar o direito ao esquecimento.

- source_spec: `docs/bmad/implementation-artifacts/spec-kerno-tokens-dashboard.md`
  summary: Cobrir com widget tests (claro/escuro) o card populado do relógio de metas, `dashboard_page` e `analytical_lens_tabs` contra `KernoThemeData`.
  evidence: Revisão cega apontou que só o estado vazio do relógio é testado; mudança de cores sem asserção de tema nas demais telas.
