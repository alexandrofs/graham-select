---
title: 'Story 5.6: Resíduo LGPD — Backfill de CPFs Inativos e Cleanup Multi-Pod de SSE/IA'
type: 'feature'
created: '2026-11-30'
status: 'done'
baseline_commit: '1737b1e6aa7d214e40a49f1b9349fc45765513be'
route: 'dispatch'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Vínculos `family_profiles` com `is_active=false` (soft-unlink anterior à Story 5.5) mantêm `trades`, `b3_import_status` e `open_finance_*`, contrariando o direito ao esquecimento; e o cancelamento de requisições de IA e o fechamento de emitters SSE após o expurgo de conta só ocorrem no pod que executou o expurgo (`UserPurgeSessionCleanup` é evento Spring local).

**Approach:** (1) Job agendado, idempotente, que reusa `purgeProfileData` para cada CPF inativo remanescente. (2) Após o commit do expurgo de conta, publicar `user-data-purged` em Kafka; cada pod consome em broadcast (group-id por pod, como `AiDiagnosticCompletedConsumer`) e executa o cleanup local.

## Boundaries & Constraints

**Always:** hard-delete atômico por CPF (uma transação por `profile_id`); reuso de `UserDataPurgePort.purgeProfileData`; `ZoneOffset.UTC`; log `INFO` sem PII/tokens na entrada do job e do consumer, `ERROR` com stack trace, nunca `catch` vazio; comunicação entre pods só via Kafka; consumer idempotente (o pod publicador também recebe o evento); o job roda em todos os pods sem lock distribuído (DELETEs idempotentes e `PurgedSubjectJdbcAdapter` tolera `DuplicateKeyException`); cleanup local do pod publicador continua rodando mesmo se a publicação Kafka falhar; sem nova variável de ambiente (paridade Helm/CI não se aplica).

**Never:** alterar migrations já aplicadas; migration Liquibase para o backfill (rodaria também no `valuation-service`); apagar titular ou CPFs ativos; chamadas HTTP síncronas entre módulos; PII (CPF, nome, googleSub em log) no payload ou nos logs — o evento carrega só IDs técnicos já presentes no tombstone.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Backfill com inativos | `family_profiles.is_active=false` com trades/b3_import_status/open_finance | Remove vínculo e dados de cada `profile_id`; titular e ativos intactos; tombstone do perfil | Falha em um perfil: `ERROR` + rollback só dele, demais seguem |
| Reexecução | Nenhum inativo remanescente | 0 removidos, sem efeito colateral | N/A |
| Reativação concorrente | Perfil volta a `is_active=true` entre listagem e purge | Perfil ativo não é removido nem tem trades apagados | Guard `SELECT id FROM family_profiles WHERE id=? AND is_active=false FOR UPDATE` antes de qualquer DELETE; sem linha, pula o perfil |
| Expurgo multi-pod | Expurgo de conta no pod A; emitters/pendências no pod B | Pod B cancela IA e fecha SSE do usuário ao consumir `user-data-purged` | Falha de publicação: `ERROR`, cleanup local no pod A mantido |
| Evento inválido/sem userId | Payload nulo ou sem identificadores | Descartado com `WARN` | Sem retry nem DLQ |

</frozen-after-approval>

## Code Map

- `backend/api/.../user/infrastructure/persistence/UserDataPurgeAdapter.java` -- `purgeProfileData` já cobre trades, b3_import_status, open_finance e vínculo; ganha `purgeInactiveProfiles()` (lista `is_active=false` via JDBC, 1 transação por perfil, guard `FOR UPDATE` com `is_active=false` antes de qualquer DELETE).
- `backend/common/.../user/application/repository/UserDataPurgePort.java` -- adicionar `int purgeInactiveProfiles()`.
- `backend/api/.../user/infrastructure/spring/AccountPurgeScheduler.java` -- adicionar `@Scheduled` diário chamando o backfill (mesmo padrão de `cleanExpiredTombstones`).
- `backend/api/.../user/infrastructure/spring/UserPurgeSessionCleanup.java` -- AFTER_COMMIT: executar cleanup local (extrair para método reutilizável) e publicar `UserDataPurgedMessage` via `KafkaTemplate<String, Object>`; falha de envio apenas loga.
- `backend/api/.../user/infrastructure/kafka/UserDataPurgedConsumer.java` (novo) -- listener broadcast `groupId="${spring.kafka.consumer.group-id}-${random.uuid}"`, `auto.offset.reset=latest`; chama o cleanup local.
- `backend/common/.../domain/entities/TopicConstants.java` -- `USER_DATA_PURGED_TOPIC = "user-data-purged"`.
- `backend/common/.../user/domain/events/UserDataPurgedMessage.java` (novo) -- record `(Long userId, Set<String> userIdentifiers)`.
- `helm/kafka/templates/deployment.yaml` -- só comentário de tópicos (auto-criação já ativa).
- `docs/workspace.dsl` -- componente do consumer broadcast e relação com `kafka`.
- `backend/api/src/test/.../user/AccountDeletionIT.java` -- cenários de backfill; `UserPurgeSessionCleanupTest` -- publicação e fallback; novo `UserDataPurgedConsumerTest`.
- `AGENTS.md` -- atualizar a nota de LGPD (backfill coberto; tópico `user-data-purged`).
- Não alterar: `UserDataPurgeAdapter.purgeAllUserData`, `PurgedSubjectPort`, `FamilyProfilePort`.

## Tasks & Acceptance

**Execution:**
- [x] `TopicConstants` + `UserDataPurgedMessage` -- tópico e payload só com IDs técnicos -- contrato do broadcast
- [x] `UserDataPurgePort` + `UserDataPurgeAdapter` -- `purgeInactiveProfiles()` transacional por perfil, com guard `FOR UPDATE` de `is_active=false` -- backfill seguro
- [x] `AccountPurgeScheduler` -- agendamento diário do backfill com log e `ERROR` em falha -- execução recorrente sem nova propriedade
- [x] `UserPurgeSessionCleanup` + `UserDataPurgedConsumer` -- publica após commit, mantém cleanup local, consome em broadcast -- cleanup multi-pod
- [x] testes unitários (`UserPurgeSessionCleanupTest`, `UserDataPurgedConsumerTest`, scheduler) -- borda: payload nulo, falha de envio, idempotência
- [x] `AccountDeletionIT` (H2, sem broker; o fluxo Kafka é coberto só por testes unitários) -- inativo com trades/b3/open_finance removido, ativo e titular preservados, reexecução sem efeito, perfil reativado preservado
- [x] `docs/workspace.dsl`, `helm/kafka/templates/deployment.yaml`, `AGENTS.md` -- documentação e paridade

**Acceptance Criteria:**
- Given CPFs inativos legados, when o backfill roda, then não restam registros por esses `profile_id` em `trades`, `b3_import_status`, `open_finance_connections`, `open_finance_sync_logs` nem `family_profiles`
- Given expurgo de conta em um pod, when `user-data-purged` é consumido por outro pod, then pendências de IA e emitters SSE do usuário são encerrados nele
- Given falha ao publicar no Kafka, when o expurgo conclui, then o cleanup local ainda ocorre e o erro é logado em `ERROR`

## Implementation Notes

- Publicação de `user-data-purged` roda em executor de threads virtuais (padrão do `AiDiagnosticService`): com broker indisponível, `KafkaTemplate.send` bloquearia até `max.block.ms` (60 s) na thread do expurgo e estourou o timeout do IT de concorrência.
- `UserDataPurgeAdapter` passou a ter construtor explícito (`TransactionTemplate` com `@Qualifier("transactionManager")`) para o backfill transacional por perfil.
- Decisão: `userIdentifiers` mantém o `google_sub` no tópico. O usuário já foi removido de `users` quando o consumer roda, então o `google_sub` não pode ser resolvido localmente; o tombstone guarda o mesmo ID.

**File List:**
- `backend/common/.../domain/entities/TopicConstants.java`, `backend/common/.../user/domain/events/UserDataPurgedMessage.java`, `backend/common/.../user/application/repository/UserDataPurgePort.java`
- `backend/api/.../user/infrastructure/persistence/UserDataPurgeAdapter.java`, `.../spring/AccountPurgeScheduler.java`, `.../spring/UserPurgeSessionCleanup.java`, `.../kafka/UserDataPurgedConsumer.java`
- Testes: `AccountDeletionIT`, `UserPurgeSessionCleanupTest`, `UserDataPurgedConsumerTest`, `UserDataPurgeAdapterBackfillTest`, `AccountPurgeSchedulerBackfillTest`
- `docs/workspace.dsl`, `helm/kafka/templates/deployment.yaml`, `AGENTS.md`, `docs/bmad/planning-artifacts/epics.md`, `docs/bmad/implementation-artifacts/sprint-status.yaml`

## Spec Change Log

## Review Triage Log

Revisão com 4 camadas (Blind Hunter, Edge Case Hunter, Verification Gap, Acceptance Auditor).

| Achado | Veredito | Evidência / disposição |
|---|---|---|
| Teste de reativação não exercitava o guard `FOR UPDATE` | high | Corrigido: `UserDataPurgeAdapterBackfillTest.shouldSkipProfileReactivatedBetweenListingAndLock` |
| Sem teste de isolamento de falha por perfil e do `catch` do scheduler | medium | Corrigido: `shouldContinueWithRemainingProfilesWhenOneFails`, `AccountPurgeSchedulerBackfillTest` |
| Sem teste do `groupId` broadcast/`latest` | medium | Corrigido: `shouldUseBroadcastConsumerGroupPerPod` |
| Linha com `id`/`master_user_id` nulo viraria a string "null" | medium | Corrigido: guard + contagem de falhas no log final |
| `@PreDestroy` não aguardava publicações | low | Corrigido: `awaitTermination(5s)` |
| Backfill disparava no startup de todos os pods | low | Corrigido: `initialDelay` de 5 min |
| Re-execução não afirmava retorno 0 e tombstone | low | Corrigido no IT via `UserDataPurgePort` |
| `workspace.dsl` atribuía o backfill ao componente errado | low | Corrigido: componente `inactiveProfileBackfill` |
| Grace period / semântica de `is_active=false` | false | Nenhum código atual grava `is_active=false` em `family_profiles`; só o soft-unlink legado |
| Desserialização do consumer (trusted packages) | false | Value deserializer é `StringDeserializer`; o caminho `String` JSON é coberto |
| Sem lock distribuído entre pods | defer | `DELETE`s idempotentes, `FOR UPDATE` e tombstone tolerante a duplicata; custo é só trabalho repetido |
| Sem `LIMIT`/paginação na listagem de inativos | defer | Backlog legado esperado pequeno; revisitar se o log `candidatos=` for alto |
| Sem outbox/retry no broadcast; grupos órfãos por `random.uuid` | defer | Mesmo padrão do `AiDiagnosticCompletedConsumer`; falha é logada em `ERROR`, sessões expiram naturalmente |
| IT com Kafka real no fluxo de broadcast | defer | Decisão da opção A (unitário apenas); coberto pelo item 18 da retro (E2E em staging) |
| `userIdentifiers` leva `google_sub` no tópico (retenção padrão 7 dias) | decisão humana | O consumer precisa dele para fechar SSE; o tombstone já guarda o mesmo ID. Alternativa: enviar só `users.id` e resolver o `google_sub` localmente |

## Verification

**Commands:**
- `mvn clean test` (em `backend/`) -- expected: BUILD SUCCESS
- `mvn test -pl api -Dtest=AccountDeletionIT` -- expected: todos os cenários verdes
