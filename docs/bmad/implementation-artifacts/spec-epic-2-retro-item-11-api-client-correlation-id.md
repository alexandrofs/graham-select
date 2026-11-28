---
title: 'epic-2-retro-item-11: Interceptor X-Correlation-ID no ApiClient e migração do PortfolioRemoteDataSource'
type: 'refactor'
created: '2026-11-28'
status: 'done'
route: 'oneshot'
review_loop_iteration: 0
context:
  - '{project-root}/AGENTS.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** O `ApiClient` (`frontend/lib/src/core/api/api_client.dart`) não envia o header `X-Correlation-ID` esperado pelo `CorrelationIdFilter` do backend, e o `PortfolioRemoteDataSource` ainda usa `http.Client` legado em vez de `ApiClient` (`Dio`).

**Approach:** Adicionar um interceptor no `ApiClient` que gera e anexa `X-Correlation-ID` (formato compatível com `^[A-Za-z0-9._-]{1,64}$`, ex.: UUID v4) em toda requisição (com teste unitário dedicado) e migrar `PortfolioRemoteDataSource` (e seu wiring em `main.dart` e testes) para usar `ApiClient`.

</frozen-after-approval>

## Implementation Notes

- `frontend/lib/src/core/api/api_client.dart`: adicionado gerador UUID v4 via `Random.secure()` e propagação/normalização case-insensitive de `X-Correlation-ID` no interceptor `onRequest`, validando contra `^[A-Za-z0-9._-]{1,64}$`.
- `frontend/lib/src/features/portfolio/data/datasources/portfolio_remote_data_source.dart`: migrado de `http.Client` para `ApiClient` (`Dio`) usando paths `/api/v1/...`, tratamento de `DioException` (incluindo fallback `e.type.name` quando `e.response == null`) e leitura segura de `data`/`meta`/`priceUpdatedAt`.
- `frontend/lib/main.dart`: atualizado wiring de `PortfolioRemoteDataSource(apiClient: effectiveApiClient)`.
- `frontend/test/core/api/api_client_test.dart`: criado com testes unitários para UUID v4, normalização case-insensitive, substituição de IDs inválidos/vazios e injeção de `Authorization`.
- `frontend/test/features/portfolio/data/datasources/portfolio_remote_data_source_test.dart` e `frontend/test/features/portfolio/data/repositories/portfolio_repository_impl_test.dart`: migrados para `ApiClient` com `HttpClientAdapter` em memória.

## Review Triage Log

- **Case-sensitive e não validado `X-Correlation-ID` (`api_client.dart`)** — `medium` (`patch` aplicado): normalizada busca case-insensitive de `x-correlation-id` para `X-Correlation-ID` e validado formato `^[A-Za-z0-9._-]{1,64}$`.
- **Casts e mensagens `null` em `DioException` (`portfolio_remote_data_source.dart`)** — `medium` (`patch` aplicado): adicionados `_asList(body['data'])`, `_asMap(body['meta'])`, `DateTime.tryParse` com guarda `is String` e fallback `e.type.name` quando `e.response == null`.
- **Lacunas de cobertura em `api_client_test.dart` e `portfolio_remote_data_source_test.dart`** — `low` (`patch` aplicado): adicionados testes para regex UUID v4, `x-correlation-id` minúsculo, ID inválido/vazio, `createManualTrade` 409, `deleteManualTrade` 404 e `DioException` sem response.
- **Parâmetro `token` não utilizado em `PortfolioRemoteDataSource`** — `low` (`defer`): mantido opcional para preservar o contrato testado de `PortfolioRepositoryImpl`; registrado em `deferred-work.md`.
- **Falta de `Options?`/`CancelToken?` e timeouts em `ApiClient`** — `low` (`defer`): pré-existente; alterar assinatura de `ApiClient.get` quebra `MockApiClient` gerado por `mockito`; registrado em `deferred-work.md`.
- **Token vazio/whitespace em `ApiClient`** — `low` (rejeitado): pré-existente e `TokenProvider` retorna `null` quando não autenticado.
- **Datasources restantes com `http.Client` em `main.dart`** — `medium` (`defer`): `UploadRemoteDataSource`, `RankingRemoteDataSource` e `GrahamRecommendationRemoteDataSource` estão fora do escopo do item 11; registrado em `deferred-work.md`.
