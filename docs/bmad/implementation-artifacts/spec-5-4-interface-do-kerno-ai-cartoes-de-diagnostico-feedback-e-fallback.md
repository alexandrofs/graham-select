---
title: 'Interface do Kerno AI: Cartões de Diagnóstico, Feedback 👍/👎 e Fallback Gracioso'
type: 'feature'
created: '2026-11-28'
status: 'ready-for-dev'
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
- [ ] `backend/common/` -- Adicionar constantes de tópicos Kafka (`TopicConstants`), eventos `AiDiagnosticRequestedEvent` / `AiDiagnosticCompletedEvent`, DTOs `AiDiagnosticResponseDto` / `AiLocalMetricsDto` e migration `44-add-feedback-to-ai-cache.yaml` -- Infraestrutura de eventos, DTOs e persistência de feedback.
- [ ] `backend/valuation-service/` -- Implementar `AiDiagnosticRequestedConsumer` e testes unitários/integração -- Processamento de IA assíncrono via Kafka no worker.
- [ ] `backend/api/` -- Implementar `AiDiagnosticService`, `AiController` (`GET/POST /api/v1/ai/diagnostic`, `POST /feedback` anti-IDOR), `AiDiagnosticCompletedConsumer` (broadcast), atualização do repositório de cache e testes com `MockMvc` -- Orquestração REST, FinOps e fallback determinístico.
- [ ] `frontend/lib/src/features/ai_analysis/` -- Implementar modelos, data source (`ApiClient`), repositório, `KernoAiProvider`, widgets dos 4 cartões, banner LGPD Art. 9º (`FlutterSecureStorage`), feedback 👍/👎, `KernoAiPaywallCard` e página `/kerno-ai` -- Interface reativa, acessível e aderente ao design system Kerno.
- [ ] `frontend/lib/main.dart` e `frontend/test/features/ai_analysis/` -- Registrar providers no `main.dart` e implementar testes unitários e de widget cobrindo 4 cartões, privacy mode, feedback e degradação graciosa -- Garantir cobertura e paridade de UI.
- [ ] `docs/workspace.dsl` -- Atualizar documentação arquitetural C4 com os fluxos Kafka de diagnóstico de IA -- Manter conformidade com AGENTS.md.

**Acceptance Criteria:**
- Given a tela `/kerno-ai` (Aba 3), when o diagnóstico é renderizado, then exibe os 4 cartões `KernoAiDiagnosticCard` (*Resumo Executivo*, *Pontos Fortes*, *Alertas de Risco e Concentração*, *Racional do Plano de Aporte*), combinando badges locais determinísticos em R$ com a narrativa percentual gerada pela IA, respeitando o Modo Privacidade (`R$ ••••••`).
- Given a primeira utilização do Kerno AI pelo usuário, when acessa a tela, then exibe aviso transparente informando que a estrutura percentual anonimizada é processada por IA corporativa sob contrato de proteção e ZDR (Art. 9º LGPD), com opção de confirmação persistida via `FlutterSecureStorage`.
- Given um diagnóstico exibido, when o usuário clica em 👍 ou 👎, then registra a métrica de satisfação do usuário (`SM-5`) via `POST /api/v1/ai/diagnostic/feedback` validando a titularidade (anti-IDOR) sem exigir comentários obrigatórios e atualiza o estado do botão na tela.
- Given situação de timeout da IA externa (> 15s) ou conta na camada Free pós-trial, when solicitado o diagnóstico, then renderiza o painel determinístico local com mensagem informativa não-bloqueante, garantindo continuidade de uso e zero débito de cota.

## Implementation Notes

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

## Verification

**Commands:**
- `cd backend && mvn clean test` -- expected: 0 erros e 100% dos testes passando.
- `cd backend && mvn test -pl api -Dtest=*IT` -- expected: suíte de integração do backend passando.
- `cd frontend && flutter analyze` -- expected: 0 issues encontradas.
- `cd frontend && flutter test test/features/ai_analysis/` -- expected: todos os testes de widget e provider passando.
