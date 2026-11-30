---
title: 'Interface do Kerno AI: Cartões de Diagnóstico, Feedback 👍/👎 e Fallback Gracioso'
type: 'feature'
created: '2026-11-28'
status: 'done'
baseline_commit: '83480bdc668861328b4e3cb8b7941bed4602f738'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/bmad/implementation-artifacts/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Os serviços de cache/FinOps (5.1), sanitização LGPD pré-payload (5.2) e adaptador Vertex AI Gemini Enterprise ZDR (5.3) estão concluídos, mas `/kerno-ai` é apenas um placeholder estático, sem orquestração REST/Kafka, sem cartões híbridos com valores em R$ locais e narrativa percentual, sem aviso de primeiro uso LGPD (Art. 9º) e sem feedback 👍/👎 (`SM-5`).

**Approach:** Implementar orquestração ponta a ponta: no backend, expor `GET /api/v1/ai/diagnostic` (200 em cache hit / 204 em cache miss), `POST /api/v1/ai/diagnostic` e `POST /api/v1/ai/diagnostic/feedback` em `backend/api`, conectando ao `valuation-service` via Kafka (`ai-diagnostic-requested` e `ai-diagnostic-completed` com broadcast multi-pod, timeout 15s e fallback local) com débito FinOps estritamente pós-sucesso LLM; migrar `tb_ai_diagnostic_cache` (`44-add-feedback-to-ai-cache.yaml`) para persistir feedback com anti-IDOR; no frontend, substituir o placeholder por tela completa com 4 cartões `KernoAiDiagnosticCard`, aviso de primeiro uso via `FlutterSecureStorage`, `PrivacyProvider` em R$, feedback 👍/👎 e degradação graciosa com paywall em timeout ou Free.

## Boundaries & Constraints

**Always:**
- Obter identificador do usuário exclusivamente via `Authentication.getName()` (`users.id` numérico).
- Comunicação desacoplada entre `api` e `valuation-service` exclusivamente via Kafka (`AI_DIAGNOSTIC_REQUESTED_TOPIC` e `AI_DIAGNOSTIC_COMPLETED_TOPIC`).
- Listener de `ai-diagnostic-completed` no `api` configurado em broadcast (`${spring.kafka.consumer.group-id}-${random.uuid}`) para correlação segura de `CompletableFuture` entre pods OKE, com cleanup obrigatório em `whenComplete`.
- Timeout síncrono máximo de 15s no backend. Em timeout, falha ou usuário Free pós-trial, acionar `DeterministicPortfolioFallbackGenerator` local (HTTP 200 com `source: DETERMINISTIC_FALLBACK`, banner não-bloqueante e zero débito FinOps).
- `GET /api/v1/ai/diagnostic`: se houver cache válido (< 24h), retornar HTTP 200 em `< 400ms`; se não, retornar HTTP 204 No Content.
- `POST /api/v1/ai/diagnostic`: verificar limite diário (5 chamadas/dia Pro/Founder) antes do envio; se esgotado, retornar HTTP 429 RFC 7807 com último diagnóstico cacheado; o débito efetivo no contador FinOps só ocorre se o retorno for `source == LLM`.
- `POST /api/v1/ai/diagnostic/feedback`: validar estritamente que `diagnosticId` pertence ao `userId` autenticado (HTTP 404 se não pertencer), persistindo em `tb_ai_diagnostic_cache` (`44-add-feedback-to-ai-cache.yaml`) e logando `[SM-5]`.
- No frontend Flutter, persistir confirmação de primeiro uso LGPD/ZDR via `FlutterSecureStorage` (chave `kerno_ai_first_use_acknowledged`).
- Suportar `PrivacyProvider` em todos os valores monetários locais dos cartões (`R$ ••••••` e `maskedSemanticsLabel`); narrativa do LLM exibe apenas `%`, notas e tickers.
- Botões de feedback 👍/👎 (`SM-5`) com área de toque mínima de `48x48dp`, sem comentários obrigatórios.
- Suportar `textScaler` até `2.0x` com reflow vertical e numerais tabulares, sem `TextOverflow.ellipsis` em cifras ou tickers.
- Na camada Free pós-trial (`isFreeTier: true`), exibir Bloco 1 determinístico e `KernoAiPaywallCard` para blocos 2, 3 e 4 com CTA para Kerno Pro.

**Never:**
- Fazer chamadas HTTP síncronas entre `backend/api` e `backend/valuation-service`.
- Enviar valores monetários em R$, nomes, e-mails ou CPFs ao modelo externo de linguagem.
- Alterar migrations Liquibase já aplicadas (`01` a `43`).
- Bloquear a interface com erro fatal ou spinner infinito em caso de indisponibilidade de IA; usar degradação graciosa.
- Debitar cota FinOps quando o diagnóstico for entregue por fallback determinístico ou cache.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Consulta com Cache Hit | `GET /api/v1/ai/diagnostic` com cache válido (< 24h) | HTTP 200 com `AiDiagnosticResponseDto`, `source: LLM`, `isCached: true`, `localMetrics` preenchidos | N/A |
| Consulta com Cache Miss | `GET /api/v1/ai/diagnostic` sem cache válido | HTTP 204 No Content | Frontend exibe tela inicial com botão "Gerar Diagnóstico" |
| Nova Geração Válida (Pro/Founder) | `POST /api/v1/ai/diagnostic` sem cache, cota < 5 | Envia snapshot via Kafka, `valuation-service` invoca Vertex AI, debita cota (1/5) após sucesso, salva cache 24h e retorna HTTP 200 | N/A |
| Timeout Vertex AI ou Falha Kafka (> 15s) | `POST /api/v1/ai/diagnostic` excedendo 15s ou erro 503 | Aborta chamada LLM e retorna `DeterministicPortfolioFallbackGenerator` local (`source: DETERMINISTIC_FALLBACK`) com `localMetrics` | HTTP 200 com banner informativo não-bloqueante; zero débito FinOps |
| Camada Free pós-trial | `POST /api/v1/ai/diagnostic` para usuário `FREE` | Retorna diagnóstico determinístico local (0 chamadas LLM); frontend exibe Bloco 1 + `KernoAiPaywallCard` para blocos 2, 3 e 4 | HTTP 200 com `source: DETERMINISTIC_FALLBACK`, `isFreeTier: true` |
| Cota Diária Excedida (5/5) | `POST /api/v1/ai/diagnostic` com 5 chamadas no dia | Retorna HTTP 429 ProblemDetail com `latestDiagnostic`; frontend renderiza último diagnóstico com badge "Cota esgotada" | HTTP 429 tratado com aviso sem quebrar tela |
| Feedback 👍/👎 | `POST /api/v1/ai/diagnostic/feedback` `{ diagnosticId: 10, rating: "USEFUL" }` | HTTP 200, persiste `feedback_rating`, emite log `[SM-5]` e atualiza estado do botão | HTTP 400 se rating inválido; HTTP 404 se id não pertencer ao usuário |
| Modo Privacidade Ativo | `PrivacyProvider.isPrivacyMode == true` | Badges locais mostram `R$ ••••••` com semântica acessível; narrativa em % inalterada | N/A |

</frozen-after-approval>

## Code Map

- `backend/common/src/main/java/afsdigital/grahamselect/common/domain/entities/TopicConstants.java` -- Adicionar `AI_DIAGNOSTIC_REQUESTED_TOPIC` e `AI_DIAGNOSTIC_COMPLETED_TOPIC`.
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/domain/events/` -- Criar `AiDiagnosticRequestedEvent` (requestId, userId, sanitizedSnapshot, timestamp) e `AiDiagnosticCompletedEvent` (requestId, userId, result).
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/application/dto/` -- Criar `AiDiagnosticResponseDto` (diagnosticId, source, isCached, isFreeTier, blocks, localMetrics, usage, feedbackRating, generatedAt) e `AiLocalMetricsDto` (totalNetWorthBrl, assetCount, weightedAverageGrade, quarantineValueBrl, zeroSales).
- `backend/common/src/main/resources/db/changelog/44-add-feedback-to-ai-cache.yaml` e `db.changelog-master.yaml` -- Adicionar `feedback_rating VARCHAR(16)` e `feedback_created_at DATETIME` em `tb_ai_diagnostic_cache` com `preConditions` idempotentes (`not: columnExists`).
- `backend/valuation-service/src/main/java/afsdigital/grahamselect/valuation/infrastructure/kafka/` -- Criar `AiDiagnosticRequestedConsumer.java` que consome pedidos sanitizados, executa `AiPortfolioAnalyzerPort` e devolve `AiDiagnosticCompletedEvent`.
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/` -- Criar `AiController.java` (`GET/POST /api/v1/ai/diagnostic`, `POST /feedback`), `AiDiagnosticService.java` (agrega `RawPortfolioSnapshot`, calcula métricas locais, sanitiza, gerencia cache/FinOps com débito pós-sucesso e orquestra Kafka com timeout de 15s e cleanup de mapa) e `AiDiagnosticCompletedConsumer.java` (listener broadcast).
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/infrastructure/persistence/` -- Atualizar `AiDiagnosticCacheEntity` e `JpaAiDiagnosticCacheAdapter` para suportar leitura e atualização de feedback por `(id, userId)`.
- `frontend/lib/src/features/ai_analysis/` -- Implementar `data/datasources/kerno_ai_remote_data_source.dart`, `data/models/kerno_ai_models.dart`, `domain/entities/kerno_ai_diagnostic.dart`, `presentation/providers/kerno_ai_provider.dart`, `presentation/widgets/kerno_ai_diagnostic_card.dart`, `presentation/widgets/kerno_ai_feedback_bar.dart`, `presentation/widgets/kerno_ai_first_use_dialog.dart`, `presentation/widgets/kerno_ai_paywall_card.dart` e `presentation/pages/kerno_ai_page.dart`.
- `frontend/lib/main.dart` -- Registrar `KernoAiRemoteDataSource`, `KernoAiRepository` e `KernoAiProvider`.
- `docs/workspace.dsl` -- Atualizar conexões Kafka entre `apiApplication` e `dataProcessor` para tópicos de IA.

## Tasks & Acceptance

**Execution:**
- [x] `backend/common/` -- Adicionar constantes de tópicos Kafka (`TopicConstants`), eventos `AiDiagnosticRequestedEvent` / `AiDiagnosticCompletedEvent`, DTOs `AiDiagnosticResponseDto` / `AiLocalMetricsDto` e migration `44-add-feedback-to-ai-cache.yaml` -- Infraestrutura de eventos, DTOs e persistência de feedback.
- [x] `backend/valuation-service/` -- Implementar `AiDiagnosticRequestedConsumer` e testes unitários/integração -- Processamento de IA assíncrono via Kafka no worker.
- [x] `backend/api/` -- Implementar `AiDiagnosticService`, `AiController` (`GET/POST /api/v1/ai/diagnostic`, `POST /feedback` anti-IDOR), `AiDiagnosticCompletedConsumer` (broadcast), atualização do repositório de cache e testes com `MockMvc` -- Orquestração REST, FinOps e fallback determinístico.
- [x] `frontend/lib/src/features/ai_analysis/` -- Implementar modelos, data source (`ApiClient`), repositório, `KernoAiProvider`, widgets dos 4 cartões, banner LGPD Art. 9º (`FlutterSecureStorage`), feedback 👍/👎, `KernoAiPaywallCard` e página `/kerno-ai` -- Interface reativa, acessível e aderente ao design system Kerno.
- [x] `frontend/lib/main.dart` e `frontend/test/features/ai_analysis/` -- Registrar providers no `main.dart` e implementar testes unitários e de widget cobrindo 4 cartões, privacy mode, feedback e degradação graciosa -- Garantir cobertura e paridade de UI.
- [x] `docs/workspace.dsl` -- Atualizar documentação arquitetural C4 com os fluxos Kafka de diagnóstico de IA -- Manter conformidade com AGENTS.md.

### Review Findings

- [x] [Review][Patch] Tratamento de fallback e resiliência em shutdown no AiDiagnosticService [backend/api/src/main/java/afsdigital/grahamselect/api/ai/application/AiDiagnosticService.java:362-380,461-466]
- [x] [Review][Patch] Resiliência a NPE e RuntimeException no débito FinOps pós-sucesso LLM [backend/api/src/main/java/afsdigital/grahamselect/api/ai/application/AiDiagnosticService.java:414-422]
- [x] [Review][Patch] Proteção contra retorno nulo do analisador no worker de diagnóstico [backend/valuation-service/src/main/java/afsdigital/grahamselect/valuation/infrastructure/kafka/AiDiagnosticRequestedConsumer.java:88-96]
- [x] [Review][Patch] Configuração explícita de auto.offset.reset=latest no listener de broadcast [backend/api/src/main/java/afsdigital/grahamselect/api/ai/infrastructure/kafka/AiDiagnosticCompletedConsumer.java:27-30]
- [x] [Review][Defer] Sincronização OpenAPI para endpoints do Kerno AI [backend/api/src/main/resources/openapi.yaml] — deferred: Atualização em lote do contrato OpenAPI é realizada em rotina dedicada da sprint/CI, consistente com histórias anteriores.
- [x] [Review][Defer] Alinhamento de busca de custódia por ID numérico quando googleSub ausente [backend/api/src/main/java/afsdigital/grahamselect/api/ai/application/AiPortfolioSnapshotAssembler.java:54] — deferred: Restrição arquitetural legada de GetCustodyPositionsUseCase atrelado a googleSub; evolução planejada no backlog de arquitetura.
- [x] [Review][Patch] Continuidade de uso na camada Free para re-geração determinística [frontend/lib/src/features/ai_analysis/presentation/pages/kerno_ai_page.dart:180-200]
- [x] [Review][Patch] Guarda de estado inicial vazio e mensagem precisa de banner de cota [frontend/lib/src/features/ai_analysis/presentation/pages/kerno_ai_page.dart:100-116,65-75]
- [x] [Review][Patch] Exaustão de cota mensal em KernoAiUsage e reset no logout em main.dart [frontend/lib/src/features/ai_analysis/domain/entities/kerno_ai_diagnostic.dart:515-530, frontend/lib/main.dart:565-575]
- [x] [Review][Patch] Cobertura de testes de widget e provedor para lacunas de verificação [frontend/test/features/ai_analysis/kerno_ai_page_test.dart, frontend/test/features/ai_analysis/kerno_ai_provider_test.dart]
- [x] [Review][Defer] CancelToken para abortar requisições ativas de IA em background [frontend/lib/src/features/ai_analysis/data/datasources/kerno_ai_remote_data_source.dart] — deferred: Adição de CancelToken afeta contratos de port/repository; mitigado por timeout de 25s do Dio.

#### Rejected
- BH-1: Unclassified Cerrado positions in snapshot total net worth — false: re-normalizar pesos distorceria a proporção real do patrimônio líquido total do investidor; explicitamente documentado no triage log da spec.
- BH-3: Hardcoded zeroSales: true — false: reflete a premissa fundamental da metodologia Kerno/Graham de Buy & Hold / Aporte Inteligente sem giro ou venda de ativos.
- BH-6: Não envio de notificação de stale event pelo worker — false: se o evento passou mais de 15s na fila, o pod da API já encerrou a espera por timeout e entregou o fallback determinístico; notificar causaria processamento inútil.
- BH-7: Ausência de DLQ em falha de publicação de completed no worker — low: mitigado pelo timeout síncrono de 15s na API com fallback determinístico local.
- BH-8: Precondição Liquibase onFail: MARK_RAN em 45-add-feedback-to-ai-cache.yaml — false: padrão adotado em todos os 45 changesets do repositório para evitar travamento de pods concorrentes.
- BH-10: completePendingRequest compara apenas requestId — false: requestId é um UUID aleatório de 128 bits gerado a cada requisição, eliminando risco de colisão entre usuários.
- BH-11: Thread hop com publishExecutor em publishAsync — false: desacoplamento intencional da chamada inicial de envio do thread do chamador.
- BH-13: Quota debitada com diagnosticId: null em falha de persistência de cache — false: fail-safe intencional para não derrubar a entrega de diagnóstico já gerado pelo LLM ao usuário; coberto por testes.

**Acceptance Criteria:**
- Given a tela `/kerno-ai` (Aba 3), when o diagnóstico é renderizado, then exibe os 4 cartões `KernoAiDiagnosticCard` (*Resumo Executivo*, *Pontos Fortes*, *Alertas de Risco e Concentração*, *Racional do Plano de Aporte*), combinando badges locais determinísticos em R$ com a narrativa percentual gerada pela IA, respeitando o Modo Privacidade (`R$ ••••••`).
- Given a primeira utilização do Kerno AI pelo usuário, when acessa a tela, then exibe aviso transparente informando que a estrutura percentual anonimizada é processada por IA corporativa sob contrato de proteção e ZDR (Art. 9º LGPD), com opção de confirmação persistida via `FlutterSecureStorage`.
- Given um diagnóstico exibido, when o usuário clica em 👍 ou 👎, then registra a métrica de satisfação do usuário (`SM-5`) via `POST /api/v1/ai/diagnostic/feedback` validando a titularidade (anti-IDOR) sem exigir comentários obrigatórios e atualiza o estado do botão na tela.
- Given situação de timeout da IA externa (> 15s) ou conta na camada Free pós-trial, when solicitado o diagnóstico, then renderiza o painel determinístico local com mensagem informativa não-bloqueante, garantindo continuidade de uso e zero débito de cota.

## Implementation Notes

- **Migration renumerada para `45-add-feedback-to-ai-cache.yaml`:** o número `44` já estava ocupado por `44-create-market-ticker-quarantine-table.yaml` (Story 4.3). A nova migration é incremental e idempotente (`preConditions` com `tableExists` + `not: columnExists`, `onFail: MARK_RAN`) e foi registrada no fim de `db.changelog-master.yaml`; nenhuma migration existente (01–44) foi alterada.
- **Cache-key:** `CACHE_MODEL_VERSION = gemini-2.5-flash` e `CACHE_PROMPT_VERSION = kerno-ai-v1` (constantes no `AiDiagnosticService`); nenhuma nova propriedade/env var foi criada, portanto Helm/`deploy.yml` não mudaram.
- **GET < 400ms:** usa apenas `findLatestByUserId` + checagem de TTL (sem recomputar snapshot/custódia); a invalidação por mudança de carteira já é feita por `CerradoAssetGradeService` (5.1). `localMetrics` são gravados no `json_payload` junto dos blocos no momento da geração.
- **Apenas resultados `LLM` são cacheados**; fallbacks (timeout, falha Kafka, rejeição CVM/ancoragem no worker, Free) não são persistidos, não debitam cota e retornam `diagnosticId: null` (feedback oculto na UI).
- **Cota:** verificada antes do envio (`getUsageStatus`); débito `consumeQuotaOrThrow` só após `source == LLM`. 429 tratado por `@ExceptionHandler` local do `AiController`, devolvendo `latestDiagnostic` já no formato `AiDiagnosticResponseDto`.
- **Kafka:** publicação em virtual thread (evita bloqueio de `max.block.ms` além dos 15s); `CompletableFuture.orTimeout(15s)` + `whenComplete` remove o `requestId` do mapa. O listener `ai-diagnostic-completed` usa `${spring.kafka.consumer.group-id}-${random.uuid}` e aceita payload `String`/objeto (o `api` usa `StringDeserializer`). O worker descarta pedidos com mais de 15s sem chamar o LLM.
- **Free pós-trial:** resolvido via `SubscriptionTierService.resolveEffectiveTier`; resposta com somente `resumoExecutivo` preenchido e `usage: null`.
- **Frontend:** aviso de primeiro uso renderizado inline (não modal) em `KernoAiFirstUseDialog`; geração bloqueada até a confirmação (`kerno_ai_first_use_acknowledged`). `KernoAiPage` tolera ausência de `KernoAiProvider`/`PrivacyProvider` na árvore (card introdutório estático). CTA de upgrade navega para `/profile`.

### File List

- `backend/common/src/main/java/afsdigital/grahamselect/common/domain/entities/TopicConstants.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/domain/events/AiDiagnosticRequestedEvent.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/domain/events/AiDiagnosticCompletedEvent.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/domain/model/AiFeedbackRating.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/domain/model/AiDiagnosticCacheEntry.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/application/dto/AiDiagnosticResponseDto.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/application/dto/AiLocalMetricsDto.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/application/port/AiDiagnosticCachePort.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/ai/application/service/exceptions/AiDiagnosticNotFoundException.java`
- `backend/common/src/main/resources/db/changelog/45-add-feedback-to-ai-cache.yaml`
- `backend/common/src/main/resources/db/changelog/db.changelog-master.yaml`
- `backend/common/src/test/java/afsdigital/grahamselect/common/ai/domain/model/AiFeedbackRatingTest.java`
- `backend/valuation-service/src/main/java/afsdigital/grahamselect/valuation/infrastructure/kafka/AiDiagnosticRequestedConsumer.java`
- `backend/valuation-service/src/test/java/afsdigital/grahamselect/valuation/infrastructure/kafka/AiDiagnosticRequestedConsumerTest.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/application/AiDiagnosticService.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/application/AiPortfolioSnapshotAssembler.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/web/AiController.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/infrastructure/kafka/AiDiagnosticCompletedConsumer.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/infrastructure/spring/AiConfiguration.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/infrastructure/persistence/JpaAiDiagnosticCacheAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/infrastructure/persistence/jpa/entities/AiDiagnosticCacheEntity.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/infrastructure/persistence/jpa/repository/AiDiagnosticCacheJpaRepository.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/ai/application/AiDiagnosticServiceTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/ai/application/AiPortfolioSnapshotAssemblerTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/ai/web/AiControllerTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/ai/infrastructure/kafka/AiDiagnosticCompletedConsumerTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/ai/AiDiagnosticFeedbackIT.java`
- `frontend/lib/main.dart`
- `frontend/lib/src/features/ai_analysis/domain/entities/kerno_ai_diagnostic.dart`
- `frontend/lib/src/features/ai_analysis/domain/repositories/kerno_ai_repository.dart`
- `frontend/lib/src/features/ai_analysis/data/models/kerno_ai_models.dart`
- `frontend/lib/src/features/ai_analysis/data/datasources/kerno_ai_remote_data_source.dart`
- `frontend/lib/src/features/ai_analysis/data/repositories/kerno_ai_repository_impl.dart`
- `frontend/lib/src/features/ai_analysis/presentation/providers/kerno_ai_provider.dart`
- `frontend/lib/src/features/ai_analysis/presentation/widgets/kerno_ai_diagnostic_card.dart`
- `frontend/lib/src/features/ai_analysis/presentation/widgets/kerno_ai_feedback_bar.dart`
- `frontend/lib/src/features/ai_analysis/presentation/widgets/kerno_ai_first_use_dialog.dart`
- `frontend/lib/src/features/ai_analysis/presentation/widgets/kerno_ai_paywall_card.dart`
- `frontend/lib/src/features/ai_analysis/presentation/pages/kerno_ai_page.dart`
- `frontend/test/features/ai_analysis/kerno_ai_test_fixtures.dart`
- `frontend/test/features/ai_analysis/kerno_ai_remote_data_source_test.dart`
- `frontend/test/features/ai_analysis/kerno_ai_provider_test.dart`
- `frontend/test/features/ai_analysis/kerno_ai_page_test.dart`
- `docs/workspace.dsl`

## Spec Change Log

## Review Triage Log

| Finding | Layer | Verdict | Route | Evidence |
|---------|-------|---------|-------|----------|
| Risco de débito de cota em timeout/falha no FinOps | domain-logic | high | patch | Confirmado; débito de cota diária movido para após a confirmação de sucesso do LLM. |
| Orquestração Kafka request-reply em multi-pod OKE | architecture | high | patch | Confirmado; listener broadcast e cleanup com `whenComplete` para evitar timeouts espúrios e memory leak. |
| Dependência `shared_preferences` inexistente no Flutter | platform | medium | patch | Confirmado em `frontend/pubspec.yaml`; substituído por `FlutterSecureStorage`. |
| Ausência de DTOs REST e métricas locais para Badges em R$ | contract | medium | patch | Confirmado; definidos `AiDiagnosticResponseDto` e `AiLocalMetricsDto`. |
| Comportamento de `GET /api/v1/ai/diagnostic` em Cache Miss | contract | medium | patch | Confirmado; padronizado retorno HTTP 204 No Content. |
| Anti-IDOR no endpoint de feedback 👍/👎 | security | low | patch | Confirmado; validação de titularidade `(id, userId)` adicionada ao endpoint e repositório. |
| Widget de Paywall para camada Free pós-trial no Flutter | ui-ux | low | patch | Confirmado no mockup UX; adicionado `KernoAiPaywallCard` no Code Map e tarefas. |
| Revisão de código: `send` assíncrono do worker para `ai-diagnostic-completed` sem tratamento de falha | edge-case | medium | patch | Confirmado em `AiDiagnosticRequestedConsumer`; adicionado `whenComplete` com log ERROR e teste `shouldNotThrowWhenAsyncPublishFails`. |
| Revisão de código: `AiPortfolioSnapshotAssembler` sem teste que execute `assemble()` | verification-gap | medium | patch | Confirmado; criado `AiPortfolioSnapshotAssemblerTest` (pesos, merge de tickers, classificação ausente, notas 0/11, quarentena, alvos, carteira vazia). |
| Revisão de código: caminhos pós-LLM (falha no débito de cota / falha ao salvar cache) sem teste | verification-gap | medium | patch | Confirmado; dois casos adicionados em `AiDiagnosticServiceTest`. |
| Revisão de código: carteira sem nenhuma posição classificada gera snapshot vazio com patrimônio > 0 | edge-case | medium | defer | Não verificado se validador/fallback tolera; registrado em `deferred-work.md`. |
| Revisão de código: tópicos Kafka sem provisionamento/teste E2E; ITs fora do `mvn test`; 5 classes de IT com erros prováveis pré-existentes | verification-gap | medium | defer | Dependem de configuração do broker e de CI; registrado em `deferred-work.md`. |
| Revisão de código: débito/persistência pós-LLM engolem exceções (cota subcontada, `diagnosticId` nulo) | edge-case | low | rejected | Comportamento deliberado e logado em ERROR; agora coberto por teste; sem mudança. |
| Revisão de código: duas POST simultâneas do mesmo usuário geram LLM extra | edge-case | low | rejected | Custo limitado a 1 chamada extra; frontend bloqueia via `isBusy`; fix exigiria lock por usuário. |
| Revisão de código: `AiFreeTierNotAllowedException` vira 500 | edge-case | false | rejected | `GlobalExceptionHandler` já mapeia a exceção e `getUsageStatus` não a lança. |
| Revisão de código: GET serve diagnóstico de carteira antiga | edge-case | false | rejected | `CerradoAssetGradeService`/`CerradoPreferencesService` chamam `invalidateByUserId`; documentado nas Implementation Notes. |
| Revisão de código: novas colunas/BRL fora do expurgo LGPD | blind | false | rejected | A tabela `tb_ai_diagnostic_cache` já é coberta por `UserDataPurgeAdapter`; colunas novas ficam na mesma linha. |
| Revisão de código: respostas com `userId` divergente aceitas | edge-case | false | rejected | `requestId` é UUID gerado no servidor e só existe no pod dono; sem vetor demonstrado. |
| Revisão de código: logs ERROR em 4xx no `AiController` | blind | false | rejected | Segue a regra do `AGENTS.md` (exceção lançada/capturada registrada em ERROR com stack trace). |
| Revisão de código: grupo consumer aleatório por pod / `auto.offset.reset` | blind | low | rejected | Desenho exigido pela spec (broadcast multi-pod); `api` usa o padrão `latest`, sem replay; grupos órfãos expiram no broker. |
| Revisão de código: feedback aceito em linha expirada e re-avaliação sobrescreve timestamp | edge-case | low | rejected | UI bloqueia após envio; ganho pequeno frente à complexidade. |
| Revisão de código: aviso LGPD guardado por dispositivo, não por usuário | blind | low | rejected | Chave de storage prescrita pela spec; sinalizado ao humano na apresentação. |
| Revisão de código: retry do `_ErrorCard` chama `load`; `load` sem guarda durante `generate`; `dailyLimit` default 0; mensagens cruas do servidor; nomenclatura "Dialog" | edge-case | low | rejected | Impacto cosmético ou improvável; o fluxo cai no estado vazio com botão Gerar. |
| Revisão de código: spec cita migration 44 enquanto o arquivo é 45; status da spec vs `sprint-status.yaml` | blind | low | rejected | Fix editaria o bloco congelado da spec; renumeração já registrada nas Implementation Notes. |
| Revisão de código: staleness/timeout de 15s sem margem, worker não rechecha após `analyze`, custo LLM pago após fallback | edge-case | low | rejected | Consequência prevista pelo desenho (débito só pós-sucesso); sem correção barata. |

## Verification

**Commands:**
- `cd backend && mvn clean test` -- expected: 0 erros e 100% dos testes passando.
- `cd backend && mvn test -pl api -Dtest=*IT` -- expected: suíte de integração do backend passando.
- `cd frontend && flutter analyze` -- expected: 0 issues encontradas.
- `cd frontend && flutter test test/features/ai_analysis/` -- expected: todos os testes de widget e provider passando.
