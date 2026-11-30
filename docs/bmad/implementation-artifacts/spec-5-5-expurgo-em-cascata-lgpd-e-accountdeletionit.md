---
title: 'Story 5.5: Expurgo em Cascata LGPD (Direito ao Esquecimento) e AccountDeletionIT'
type: 'feature'
created: '2026-11-30'
status: 'ready-for-dev'
route: 'dispatch'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** O `UserDataPurgeAdapter` já expurga conta inteira (tabelas legadas, Cerrado, `tb_ai_*`), mas a remoção de um CPF secundário da Holding Familiar é apenas soft-unlink (`active=false`, mantém `trades` e `b3_import_status` do `profile_id`), nada impede que consumers Kafka e requisições de IA em voo regravem dados após o expurgo, e o `AccountDeletionIT` não cobre concorrência nem a ausência de órfãos em todas as tabelas do Ciclo 2.0.

**Approach:** Adicionar expurgo atômico por `profile_id` (hard-delete do vínculo e das posições do CPF, preservando titular e demais membros), um guard de concorrência que impede consumers/IA em voo de regravar dados de usuário/CPF já expurgados e estender o `AccountDeletionIT` (conta + CPF + concorrência + órfãos).

## Boundaries & Constraints

**Always:** Hard-delete em uma única transação; expurgo por `users.id` e `google_sub` (legado); nomes reais de tabela (`users`, `family_profiles`, `trades`; não `tb_user`/`tb_user_cpf`); logs `INFO` sem PII e `ERROR` com stack trace; `ZoneOffset.UTC`; migrations só incrementais e idempotentes; usuário via `Authentication.getName()` em endpoints novos.

**Decisões:** (1) `DELETE /api/v1/family-profiles/{id}` passa a ser hard-delete do vínculo e das posições do CPF (substitui o soft-unlink; ajustar front/testes). (2) Adicionar `maven-failsafe-plugin` ao módulo `api` para rodar os `*IT` no `verify`. (3) Guard por tombstone: tabela `purged_subjects` (só IDs técnicos, migration nova idempotente) consultada pelos consumers Kafka antes de gravar, com TTL de 30 dias limpo pelo `AccountPurgeScheduler`; a tabela é isenta do `UserDataPurgeAdapter` (exceção documentada no `AGENTS.md`). (4) O expurgo por CPF cobre `trades`, `b3_import_status`, `open_finance_connections` e `open_finance_sync_logs` (únicas com `profile_id`); `ingestion_audits` e `dlq_messages` só têm `user_id` e ficam fora do expurgo por CPF (limitação registrada), mas continuam cobertas no expurgo de conta. (5) Front: o botão de desvincular exibe confirmação explícita e irreversível.

**Never:** Alterar migrations já aplicadas; chamadas HTTP síncronas `api` ↔ `valuation-service`; apagar titular ou demais membros no expurgo granular; `catch` vazio.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Exclusão de conta | Conta com dados em todas as tabelas (inclui `tb_ai_*`, Cerrado, `family_profiles`) | Zero registros por `users.id` e `google_sub` em qualquer tabela | Falha aborta e faz rollback de tudo |
| Remoção de CPF secundário | CPF com `trades`/`b3_import_status` e demais membros | Remove vínculo + posições só do `profile_id`; titular e demais intactos | CPF de outro titular → 404, nada removido |
| Job em voo | Mensagem Kafka de trade/upload/IA chega após o expurgo | Descartada com log `INFO`; nada regravado | Sem retry nem DLQ para usuário/CPF expurgado |

</frozen-after-approval>

## Code Map

- `backend/api/.../user/infrastructure/persistence/UserDataPurgeAdapter.java` -- purge de conta já cobre Cerrado e `tb_ai_*`; estender com `purgeProfileData(userId, profileId)`; manter `deleteQuietly`/`nullifyQuietly` (relançam exceção).
- `backend/common/.../user/application/repository/UserDataPurgePort.java` -- adicionar método por perfil.
- `backend/common/.../family/application/usecase/UnlinkFamilyProfileUseCase.java` + `FamilyProfileController.java:82` -- hoje soft-unlink; ponto do expurgo granular.
- `backend/common/.../db/changelog/29-create-family-profiles-and-link-trades.yaml` -- `profile_id CHAR(36)` em `trades` e `b3_import_status`; também checar `ingestion_audits`, `dlq_messages`, `open_finance_*`.
- `backend/api/.../upload/infrastructure/messaging/KafkaTradeExtractedConsumer.java`, `KafkaB3FileUploadedConsumer.java`, `ai/infrastructure/kafka/AiDiagnosticCompletedConsumer.java` -- pontos do guard.
- `backend/api/.../ai/application/AiDiagnosticService.java:89,488` -- `pendingRequests` em memória (cancelar por `userId`); `portfolio/infrastructure/sse/SseNotificationAdapter.java:18` -- emitters por usuário (fechar no expurgo).
- `backend/api/src/test/.../user/AccountDeletionIT.java` -- base a estender (cleanUp nas linhas 58-66).
- Rate limit do Kerno AI é DB-backed (`tb_ai_usage_counter`): não há chave em memória a limpar.

## Tasks & Acceptance

**Execution:**
- [ ] `UserDataPurgePort` + `UserDataPurgeAdapter` -- `purgeProfileData` transacional (trades, b3_import_status, tabelas com `profile_id`, vínculo) -- expurgo granular atômico
- [ ] `UnlinkFamilyProfileUseCase`/`FamilyProfileController` -- endpoint hard-delete no `DELETE` existente, com ownership e logs
- [ ] consumers Kafka + `AiDiagnosticService` + `SseNotificationAdapter` -- guard via tombstone `purged_subjects` (+ migration), cancelar `pendingRequests` e fechar emitters do usuário no expurgo
- [ ] `frontend/lib/src/features/family_holding/presentation/pages/family_profiles_page.dart` + `frontend/test/features/family_holding/` -- diálogo de confirmação irreversível antes de `unlinkProfile` e teste de widget -- `DELETE` passa a apagar dados
- [ ] `AccountPurgeScheduler` + migration `purged_subjects` -- TTL de 30 dias e isenção documentada -- tombstone limitado
- [ ] `AccountDeletionIT` -- cenários: conta completa sem órfãos em todas as tabelas, CPF granular preservando titular/membros, concorrência com worker
- [ ] `backend/api/pom.xml` + `AGENTS.md` -- rodar `mvn test -pl api -Dtest=*IT` antes, adicionar `maven-failsafe-plugin` (módulo `api`) e atualizar a nota de que `verify` pula os ITs -- evitar CI quebrado por ITs preexistentes
- [ ] `AGENTS.md`/`UserDataPurgeAdapter` -- atualizar se novas tabelas com PII; `docs/workspace.dsl` só se houver novo componente

**Acceptance Criteria:**
- Given conta com dados em todas as tabelas, when o purge executa, then nenhum registro permanece por `users.id` ou `google_sub`
- Given CPF secundário removido, when o expurgo conclui, then titular, demais CPFs e suas posições permanecem intactos

## Implementation Notes

## Spec Change Log

## Review Triage Log

## Verification

**Commands:**
- `cd frontend && flutter analyze && flutter test` -- expected: zero erros/warnings
- `cd backend && mvn clean test` -- expected: verde, zero warnings
- `cd backend && mvn test -pl api -Dtest=AccountDeletionIT` -- expected: 100% passando
