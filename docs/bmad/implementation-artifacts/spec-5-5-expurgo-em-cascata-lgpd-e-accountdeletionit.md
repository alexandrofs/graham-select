---
title: 'Story 5.5: Expurgo em Cascata LGPD (Direito ao Esquecimento) e AccountDeletionIT'
type: 'feature'
created: '2026-11-30'
status: 'done'
baseline_commit: 'f6e9d291f405001de3a4444bf05fed1c938a8d95'
route: 'dispatch'
review_loop_iteration: 1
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
- [x] `UserDataPurgePort` + `UserDataPurgeAdapter` -- `purgeProfileData` transacional (trades, b3_import_status, tabelas com `profile_id`, vínculo) -- expurgo granular atômico
- [x] `UnlinkFamilyProfileUseCase`/`FamilyProfileController` -- endpoint hard-delete no `DELETE` existente, com ownership e logs
- [x] consumers Kafka + `AiDiagnosticService` + `SseNotificationAdapter` -- guard via tombstone `purged_subjects` (+ migration), cancelar `pendingRequests` e fechar emitters do usuário no expurgo
- [x] `frontend/lib/src/features/family_holding/presentation/pages/family_profiles_page.dart` + `frontend/test/features/family_holding/` -- diálogo de confirmação irreversível antes de `unlinkProfile` e teste de widget -- `DELETE` passa a apagar dados
- [x] `AccountPurgeScheduler` + migration `purged_subjects` -- TTL de 30 dias e isenção documentada -- tombstone limitado
- [x] `AccountDeletionIT` -- cenários: conta completa sem órfãos em todas as tabelas, CPF granular preservando titular/membros, concorrência com worker
- [x] `backend/api/pom.xml` + `AGENTS.md` -- rodar `mvn test -pl api -Dtest=*IT` antes, adicionar `maven-failsafe-plugin` (módulo `api`) e atualizar a nota de que `verify` pula os ITs -- evitar CI quebrado por ITs preexistentes
- [x] `AGENTS.md`/`UserDataPurgeAdapter` -- atualizar se novas tabelas com PII; `docs/workspace.dsl` só se houver novo componente

**Acceptance Criteria:**
- Given conta com dados em todas as tabelas, when o purge executa, then nenhum registro permanece por `users.id` ou `google_sub`
- Given CPF secundário removido, when o expurgo conclui, then titular, demais CPFs e suas posições permanecem intactos

## Implementation Notes

- `open_finance_sync_logs` NÃO tem `profile_id` (apenas `connection_id`/`user_id`): o expurgo por CPF remove os logs via `connection_id IN (SELECT id FROM open_finance_connections WHERE profile_id = ?)`. Desvio da decisão (4) do spec, que citava `profile_id` nas duas tabelas.
- Tombstone em `purged_subjects` (migration 46), porta `PurgedSubjectPort` (common) + `PurgedSubjectJdbcAdapter` (api); gravado na mesma transação do expurgo (conta: `users.id` e `google_sub`; CPF: `profile_id`). Limpeza de 30 dias em `AccountPurgeScheduler.cleanExpiredTombstones`.
- Sessões em memória: `UserDataPurgedEvent` publicado pelo adapter e tratado `AFTER_COMMIT` por `UserPurgeSessionCleanup` (cancela `pendingRequests` da IA por `userId` e fecha emitters SSE por `users.id`/`google_sub`).
- Guard nos consumers `KafkaTradeExtractedConsumer`, `KafkaB3FileUploadedConsumer` (descarta também o arquivo bruto) e `AiDiagnosticCompletedConsumer`. Janela residual: checagem e gravação não são atômicas entre si (mensagem já em processamento durante o commit do expurgo).
- Limitação: perfis já soft-unlinked (`active=false`) antes desta história não são alcançáveis pelo `DELETE` (lookup só de ativos) e mantêm suas posições; `ingestion_audits`/`dlq_messages` ficam fora do expurgo por CPF.
- `maven-failsafe-plugin` adicionado só ao módulo `api`; baseline `mvn test -pl api -Dtest=*IT` rodou 160 testes verdes antes das mudanças.

## Spec Change Log

## Review Triage Log

| # | Achado | Veredito | Rota | Evidência |
|---|--------|----------|------|-----------|
| 1 | Re-cadastro com o mesmo `google_sub` em até 30 dias tem uploads/trades/IA descartados pelo guard | high | intent_gap (resolvido: limpar tombstone no recadastro) | `B3UploadController` usa `jwt.getSubject()` (google_sub) como `userId`; o tombstone grava `google_sub`; o spec (decisão 3) não define a limpeza do tombstone no re-provisionamento (`OAuth2UserProvisioningConverter`) |
| 2 | Sem teste do guard em `KafkaB3FileUploadedConsumer` (descarte + remoção do arquivo) | medium | patch (aplicado) | grep nos testes: zero referências ao consumer |
| 3 | `UserPurgeSessionCleanup`/`UserDataPurgedEvent` sem teste de wiring (AFTER_COMMIT) | medium | patch (aplicado) | nenhum teste referencia o listener |
| 4 | `PurgedSubjectJdbcAdapter.record` faz check-then-insert; purgas concorrentes podem violar a unique | low | patch (aplicado) | `exists()` seguido de `INSERT` sem tratar `DuplicateKeyException` |
| 5 | Janela não atômica check→write nos consumers; IT de concorrência roda workers após `purge.get()` | medium | defer | limitação já registrada no spec; fechar exige lock/re-check pós-gravação |
| 6 | Cleanup de sessões (SSE/IA) só na instância que executou o expurgo (multi-pod) | medium | defer | `UserPurgeSessionCleanup` é evento local Spring; broadcast via Kafka fora do escopo |
| 7 | CPFs já soft-unlinked (`active=false`) não são alcançados pelo novo DELETE | medium | defer | `findActiveByIdAndMasterUserId`; já listado nos riscos |
| 8 | `ingestion_audits`/`dlq_messages` fora do expurgo por CPF | low | rejeitado | decisão 4 do spec (frozen) |
| 9 | TTL de 30 dias / google_sub no tombstone como PII | false | rejeitado | decisão 3 do spec; apenas IDs técnicos |
| 10 | NPE em `pendingRequestOwners.put` com userId nulo; `Set.copyOf` com null; try/catch único no cleanup; `deleteProfileLink`=0; scheduler sem lock; `count(*)` por trade; nomenclatura "unlink"; OpenAPI; AGENTS.md; workspace.dsl; logs warn | low/false | rejeitado | `userId` vem do usuário autenticado; `userIdentifiers` só adiciona `googleSub` não nulo (linha 46); ownership já checado no use case; demais são cosméticos ou fora do intent |

## Verification

**Commands:**
- `cd frontend && flutter analyze && flutter test` -- expected: zero erros/warnings
- `cd backend && mvn clean test` -- expected: verde, zero warnings
- `cd backend && mvn test -pl api -Dtest=AccountDeletionIT` -- expected: 100% passando

## File List

- `AGENTS.md`
- `backend/api/pom.xml`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/application/AiDiagnosticService.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/ai/infrastructure/kafka/AiDiagnosticCompletedConsumer.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/auth/infrastructure/security/OAuth2UserProvisioningConverter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/family/infrastructure/spring/FamilyProfileConfiguration.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/family/web/FamilyProfileController.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/portfolio/infrastructure/sse/SseNotificationAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/upload/infrastructure/messaging/KafkaB3FileUploadedConsumer.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/upload/infrastructure/messaging/KafkaTradeExtractedConsumer.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/user/infrastructure/persistence/UserDataPurgeAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/user/infrastructure/spring/AccountPurgeScheduler.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/ai/application/AiDiagnosticServiceTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/ai/infrastructure/kafka/AiDiagnosticCompletedConsumerTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/auth/infrastructure/security/OAuth2UserProvisioningConverterTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/upload/infrastructure/messaging/KafkaTradeExtractedConsumerTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/user/AccountDeletionIT.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/family/application/usecase/UnlinkFamilyProfileUseCase.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/user/application/repository/UserDataPurgePort.java`
- `backend/common/src/main/resources/db/changelog/db.changelog-master.yaml`
- `backend/common/src/test/java/afsdigital/grahamselect/common/family/application/usecase/FamilyProfileUseCasesTest.java`
- `docs/bmad/implementation-artifacts/deferred-work.md`
- `docs/bmad/implementation-artifacts/sprint-status.yaml`
- `frontend/lib/src/features/family_holding/presentation/pages/family_profiles_page.dart`
- `frontend/test/features/family_holding/family_profiles_page_test.dart`
- `backend/api/src/main/java/afsdigital/grahamselect/api/user/domain/events/UserDataPurgedEvent.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/user/infrastructure/persistence/PurgedSubjectJdbcAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/user/infrastructure/spring/UserPurgeSessionCleanup.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/portfolio/infrastructure/sse/SseNotificationAdapterTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/upload/infrastructure/messaging/KafkaB3FileUploadedConsumerTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/user/infrastructure/persistence/PurgedSubjectJdbcAdapterTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/user/infrastructure/spring/UserPurgeSessionCleanupTest.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/user/application/repository/PurgedSubjectPort.java`
- `backend/common/src/main/resources/db/changelog/46-create-purged-subjects-table.yaml`
