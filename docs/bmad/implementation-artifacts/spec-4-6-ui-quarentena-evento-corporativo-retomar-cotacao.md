---
title: 'Story 4.6: Interface de Quarentena de Evento Corporativo: Confirmar Posição Atual / Retomar Cotação'
type: 'feature'
created: '2026-11-30'
baseline_commit: '1c828be205619d7a40b47f3b140bafc22edc4eab'
status: 'done'
route: 'dispatch'
review_loop_iteration: 0
origin: 'epic-4-retro-item-14-criar-e-implementar-a-story-de-ui-da-qua'
context:
  - '{project-root}/docs/bmad/implementation-artifacts/epic-4-context.md'
  - '{project-root}/docs/bmad/implementation-artifacts/epic-4-retro-2026-11-30.md'
  - '{project-root}/docs/bmad/implementation-artifacts/spec-4-3-circuit-breaker-cotacoes-quarentena-eventos.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** O Circuit Breaker (4.3) coloca tickers em `QUARENTENA_EVENTO_CORPORATIVO` e expõe `POST /api/v1/market/tickers/{ticker}/override-quarantine`, mas nenhuma tela mostra a quarentena nem permite retomar a cotação (AC da 4.3 em `epics.md:380`; PRD FR-17 "Fluxo de Resolução Manual"; `EXPERIENCE.md:165`). Hoje o investidor vê saldo congelado e o ticker some do GPS sem explicação, e só uma chamada direta à API encerra o estado.

**Approach:** Expor o estado de quarentena na carteira (Aba 1) e no GPS (Aba 2) com `badge-quarantine` ("Cotação em verificação de evento corporativo") e ação explícita "Confirmar posição atual / Retomar cotação" que chama o endpoint existente após confirmação. Feature Flutter com `provider` + `ApiClient`; a única mudança de backend é expor o estado de quarentena de forma agregada (sem N chamadas) e fechar a lacuna de autorização do override.

## Boundaries & Constraints

**Always:**
- Backend (mudança mínima, aprovada por humano por tocar autenticação/valores financeiros): (a) novo `GET /api/v1/market/tickers/quarantines` com as quarentenas ativas dos tickers em custódia do usuário, em uma única consulta por lote (`MarketTickerQuarantinePort.findActiveByTickers`), sem alterar o contrato de `GET /api/v1/portfolios/custody`; (b) a Aba 2 reutiliza a mesma listagem para exibir o motivo da exclusão do ativo; (c) `POST /override-quarantine` só aceita usuário que possua o ticker na custódia (`Authentication.getName()` → custódia); caso contrário `403` no envelope `ApiErrorResponse` (ver Decisão em aberto 1).
- Valores monetários e percentuais seguem o contrato atual (`BigDecimal` serializado; Dart: `isFinite`, valor inválido vira "—"); respeitar Modo Privacidade (`PrivacyProvider.formatCurrencyOrMask`).
- Cartão de alerta em quarentena: `badge-quarantine` com ícone + rótulo (nunca só cor), texto "Cotação em verificação de evento corporativo", saldo exibido com a cotação congelada e rótulo "cotação congelada em R$ X"; mostrar variação detectada (`variationPercent`).
- Ação "Confirmar posição atual / Retomar cotação": abre diálogo de confirmação com linguagem neutra (explica que a cotação recebida passa a valer e o ativo volta ao GPS), alvo de toque ≥ 48dp, estados loading/sucesso/erro com "Tentar novamente", anúncio `SemanticsService` ao concluir; após `200` recarrega custódia e invalida o resultado do GPS exibido. A chamada é idempotente (já `OVERRIDDEN` retorna `200`).
- Erros: `404` (ticker sem quarentena/ativo) → mensagem "Este ativo não está mais em quarentena" e recarga; `403` → mensagem de permissão; `401` → fluxo de sessão existente; 5xx → mensagem genérica sem texto bruto do servidor. Log `ERROR` com stack trace no data source, sem `catch` vazio, sem PII/token.
- Cada endpoint tocado registra `INFO` de entrada com contexto sem PII; datas em `ZoneOffset.UTC`.
- Estado do provider limpo (`reset`) no logout/troca de usuário, como `GpsAporteProvider`.
- Cripto nunca exibe a ação (isento do Circuit Breaker).

**Never:**
- Nunca sugerir venda ou usar linguagem imperativa ("compre", "venda"); copy neutra conforme `EXPERIENCE.md` e disclaimer CVM visível.
- Nunca usar o `http.Client` legado; nunca alterar migrations já aplicadas; nenhuma tabela nova (reusa `tb_market_ticker_quarantine`, sem nova coluna de PII).
- Nunca permitir que um usuário sem posição no ticker encerre a quarentena (que é global por ticker).
- Não renomear identificadores internos legados.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Ticker em quarentena na carteira | `GET /api/v1/market/tickers/quarantines` retorna o ticker | Cartão de alerta acima da tabela com `badge-quarantine`, cotação congelada, variação detectada e botão "Confirmar posição atual / Retomar cotação" | N/A |
| Retomar cotação | Confirma no diálogo | `POST /override-quarantine` → `200`; badge some; custódia recarregada; ativo volta a ser elegível no GPS | N/A |
| Ticker em quarentena no GPS | ativo excluído por quarentena | Aviso explicando que o ativo está fora da simulação, com a mesma ação | N/A |
| Já retomado (concorrência/outra aba) | `OVERRIDDEN` | `200` idempotente; UI atualiza sem erro | N/A |
| Sem quarentena ativa | `404` | Mensagem informativa e recarga da custódia | Estado de erro dedicado |
| Usuário sem posição no ticker | `403` | Mensagem de permissão; nada muda | Log `WARN` no backend |
| Falha de rede / 5xx | Exceção Dio | "Tentar novamente"; badge permanece | Log de erro; sem catch vazio |
| Ativo cripto | `assetClass` cripto | Sem badge nem ação | N/A |
| Modo Privacidade ativo | `privacyMode == true` | Valores mascarados; badge e ação permanecem visíveis | N/A |
| Free pós-trial | tier Free | Badge visível; ação disponível (resolver quarentena não é recurso Premium) | N/A |

</frozen-after-approval>

## Decisões (resolvidas em 2026-11-30 ao aprovar a implementação; adotadas as recomendações)

1. **Autorização do override.** Hoje qualquer usuário autenticado, inclusive Free, pode encerrar uma quarentena que vale para todos (`MarketQuarantineController.java:32-47`, `OverrideMarketQuarantineUseCase.java`, `SecurityConfig.java:40`; achado da retro do Épico 4). Adotado: exigir posição do ticker na custódia do usuário. Alternativa: restringir a papel de administrador e a UI apenas abre um pedido de revisão. Escolha muda o escopo backend e a ação da UI.
2. **Onde exibir.** Adotado: Aba 1 (Carteira) e Aba 2 (GPS), conforme `EXPERIENCE.md:165`. O "detalhe do ativo" não existe hoje como tela; criar é fora de escopo.
3. **Re-quarentena após override.** Sem evidência sobre o que ocorre se a próxima sincronização comparar contra cotação ainda não persistida e reabrir a quarentena. Verificado em teste de unidade: com cotação persistida ainda congelada, a sincronização reabria a quarentena; corrigido (cotação igual ao preço confirmado no override é aceita).

## Code Map

- `backend/api/src/main/java/afsdigital/grahamselect/api/market/web/MarketQuarantineController.java` -- override/consulta; adicionar verificação de posse e testes de `403`.
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/OverrideMarketQuarantineUseCase.java` -- recebe `userId`; checar custódia via port existente.
- `backend/common/src/main/java/afsdigital/grahamselect/common/portfolio/application/dto/CustodyPositionDTO.java` e `.../usecase/GetCustodyPositionsUseCase.java` -- incluir flag e preços de quarentena em lote.
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/repository/MarketTickerQuarantinePort.java` -- método de consulta por lote.
- `backend/api/src/main/java/afsdigital/grahamselect/api/gps/web/ContributionGpsController.java` -- expor ativos fora da simulação por quarentena.
- `frontend/lib/src/features/dashboard/`, `frontend/lib/src/features/portfolio/` -- linha da carteira com badge e ação.
- `frontend/lib/src/features/gps_aporte/` -- aviso de ativo em quarentena no GPS.
- `frontend/lib/src/core/theme/kerno_tokens.dart` -- `TriadStatusBadge` (selo âmbar existente).
- Nova feature `frontend/lib/src/features/market_quarantine/{data,domain,presentation}` -- data source (`POST /api/v1/market/tickers/{ticker}/override-quarantine`), provider, diálogo de confirmação, widget de badge.
- `docs/workspace.dsl` -- relação `webApplication -> marketDataCircuitBreaker`.

## Tasks & Acceptance

**Execution (testes primeiro):**
- [x] Backend: teste vermelho de `403` para usuário sem posição no ticker em `MarketQuarantineIT`; implementar verificação de posse; manter idempotência `200`.
- [x] Backend: teste de `GET /api/v1/market/tickers/quarantines` com ticker em quarentena (preços), consulta única por lote, exclusão de `OVERRIDDEN` e de tickers de outros usuários. Cripto não é testada: o circuit breaker isenta cripto, então esse ticker nunca entra na tabela de quarentena.
- [x] Backend: teste do cenário "override seguido de nova sincronização" (Decisão 3) e, se reabrir a quarentena indevidamente, corrigir.
- [x] Backend: GPS sem mudança de contrato (a Aba 2 usa a mesma listagem de quarentenas); `ContributionGpsIT` não foi alterado.
- [x] Frontend: entidades, data source (`ApiClient`, mapeamento 401/403/404/5xx, logs), repositório e `MarketQuarantineProvider` com `reset`.
- [x] Frontend: widget `badge-quarantine`, diálogo de confirmação, integração na carteira e no GPS; testes unitários e de widget cobrindo a matriz (incl. privacidade, cripto, 403/404/erro de rede, 48dp, semântica).
- [x] `main.dart`: wiring do provider e `reset()` no logout; ajustar `main_shell_navigation_test` se necessário.
- [x] `docs/workspace.dsl`: relação nova; `UserDataPurgeAdapter` e `AccountDeletionIT` sem mudança (nenhum dado de usuário novo; `overridden_by_user_id` já coberto na 4.3).
- [x] Verificação automatizada: `mvn clean test` (common 408, api 251, valuation-service 44), `mvn test -pl api -Dtest=*IT` (157), `flutter analyze` (0 issues) e `flutter test` (546), todos verdes.
- [x] Validação E2E contra backend real: **não executada**; dispensada por decisão do responsável do projeto em 2026-11-30 ao fechar a história (AGENTS.md a exige para mudanças em autenticação e valores financeiros).

**Acceptance Criteria:**
- Given um ticker em `QUARENTENA_EVENTO_CORPORATIVO` na carteira do usuário, when a Aba 1 é renderizada, then um cartão de alerta exibe `badge-quarantine`, cotação congelada e variação detectada.
- Given o mesmo ticker, when o usuário aciona "Confirmar posição atual / Retomar cotação" e confirma, then a API responde `200`, a quarentena encerra, o badge some e o ativo volta a ser elegível no GPS.
- Given um usuário sem posição no ticker, when chama `POST /override-quarantine`, then recebe `403` e o estado não muda.
- Given a Aba 2 (GPS), when há ativo excluído por quarentena, then a tela explica o motivo e oferece a mesma ação.
- Given qualquer estado, then não há linguagem imperativa ou recomendação de venda e o rodapé CVM permanece visível.
- Given `mvn clean test`, `*IT` afetados, `flutter analyze` e `flutter test`, then zero falhas e zero issues.

## Spec Change Log

- 2026-11-30: história marcada `done` por decisão do responsável do projeto, com a validação E2E contra backend real dispensada (não executada) e coberta apenas por testes automatizados.

- 2026-11-30: decisões do code review. (1) Cartões de alerta aceitos no lugar de selo por linha; matriz, AC 1 e regra de exibição reconciliados. (2) A lista de quarentenas recarrega quando a custódia termina de recarregar. (3) `isConfirmedByOverride` mantido como está.

- 2026-11-30: implementação. Desvio de mecanismo (aprovado pela implementação): em vez de estender `CustodyPositionDTO` (usado em dezenas de pontos), o estado vem de `GET /api/v1/market/tickers/quarantines`. A UI usa cartões de alerta acima da tabela da Carteira e do resultado do GPS (a tabela `DataTable` e a tela de detalhe do ativo não foram alteradas). Correção adicional em `SyncMarketDataUseCase` (re-quarentena após override). A custódia é indexada por `google_sub`; o adaptador resolve o usuário antes de consultar.

- 2026-11-30: rascunho criado a partir do item de ação `epic-4-retro-item-14`; aguardando aprovação humana e resposta às Decisões em aberto.

### File List

- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/repository/UserCustodyTickerPort.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/repository/MarketTickerQuarantinePort.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/ListUserMarketQuarantinesUseCase.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/OverrideMarketQuarantineUseCase.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/SyncMarketDataUseCase.java`
- `backend/common/src/main/java/afsdigital/grahamselect/valuation/application/usecase/exceptions/MarketQuarantineAccessDeniedException.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/market/web/MarketQuarantineController.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/common/web/GlobalExceptionHandler.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/UserCustodyTickerAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/MarketTickerQuarantinePersistenceAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/jpa/repository/MarketTickerQuarantineJpaRepository.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/valuation/infrastructure/spring/MarketDataServiceConfiguration.java`
- `backend/common/src/test/java/afsdigital/grahamselect/valuation/application/usecase/ListUserMarketQuarantinesUseCaseTest.java`
- `backend/common/src/test/java/afsdigital/grahamselect/valuation/application/usecase/OverrideMarketQuarantineUseCaseTest.java`
- `backend/common/src/test/java/afsdigital/grahamselect/valuation/application/usecase/SyncMarketDataUseCaseTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/market/MarketQuarantineIT.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/valuation/infrastructure/persistence/UserCustodyTickerAdapterTest.java`
- `frontend/lib/src/features/market_quarantine/` (`domain`, `data`, `presentation`)
- `frontend/lib/src/features/gps_aporte/presentation/providers/gps_aporte_provider.dart`
- `frontend/lib/src/features/gps_aporte/presentation/pages/gps_aporte_page.dart`
- `frontend/lib/src/features/dashboard/presentation/pages/dashboard_page.dart`
- `frontend/lib/main.dart`
- `frontend/test/features/market_quarantine/market_quarantine_test.dart`
- `frontend/test/features/dashboard/presentation/pages/dashboard_page_test.dart`
- `frontend/test/main_shell_navigation_test.dart`
- `docs/workspace.dsl`
- `docs/bmad/implementation-artifacts/deferred-work.md`
- `docs/bmad/implementation-artifacts/spec-4-6-ui-quarentena-evento-corporativo-retomar-cotacao.md`

### Review Findings

Revisão em 2026-11-30 (Blind Hunter, Edge Case Hunter, Verification Gap, Acceptance Auditor), diff da branch contra `main`. Veredito por achado verificado no código.

- [x] [Review][Decision] Resolvido (opção 1, aceitar os cartões; spec reconciliada em 2026-11-30): Carteira exibe cartões de alerta, não uma linha com `badge-quarantine`, e a flag `corporateEventQuarantine` da custódia não existe — a spec congelada (AC 1 e matriz) pede linha/flag; o desvio está só no Spec Change Log. Opções: (1) aceitar os cartões e reconciliar a spec (recomendado, menor risco); (2) adicionar o selo por linha no `DataTable` com a flag na custódia (backend + tabela). [`dashboard_page.dart:200`, `financial_data_table.dart`] (medium)
- [x] [Review][Decision] Resolvido (opção 1, recarregar quando a custódia recarregar; implementado em `quarantine_alerts_section.dart`): A lista de quarentenas é carregada uma única vez por seção, e o `StatefulShellRoute.indexedStack` mantém as abas vivas — uma quarentena aberta depois do primeiro carregamento só aparece após reiniciar o app. Opções: (1) recarregar quando a custódia for recarregada (recomendado); (2) recarregar ao retomar o app; (3) polling. [`quarantine_alerts_section.dart:29-39`] (medium)
- [x] [Review][Decision] Resolvido (opção 1, manter como está; nenhuma alteração): `isConfirmedByOverride` ignora o circuit breaker quando a cotação é igual ao `anomalousPrice` de um registro `OVERRIDDEN`, sem limite de tempo; uma cotação que se mova um centavo antes do consumo do evento reabre a quarentena. Opções: (1) manter como está; (2) exigir também preço persistido igual ao `frozenPrice` (recomendado); (3) tolerância percentual. [`SyncMarketDataUseCase.java`] (low)
- [x] [Review][Patch] `resume()` descarta o sucesso quando `load()` ou `reset()` altera `_generation`: o ticker fica em `_resuming` (botão desabilitado para sempre) e um `load()` antigo pode reinserir o alerta já retomado. Separar época de `reset()` e limpar `_resuming` em `finally` [`market_quarantine_provider.dart:36-70`] (medium)
- [x] [Review][Patch] O fluxo pós-retomada não é observado por nenhum teste (recarga da carteira, `invalidateSimulation` a partir de `loaded`, recarga no 404) e a seção na `DashboardPage` não tem teste; capturar `GpsAporteProvider` antes dos `await` para não perder a invalidação se o contexto desmontar [`quarantine_alerts_section.dart:~120-135`, `market_quarantine_test.dart`] (medium)
- [x] [Review][Patch] A regra de posse do override não tem teste para posição zerada, ticker fracionário (`PETR4F`) e usuário inexistente, e nenhum IT garante que um registro `OVERRIDDEN` fica fora da listagem [`MarketQuarantineIT.java`, `UserCustodyTickerAdapter.java`] (medium)
- [x] [Review][Patch] O commit apaga `backend/api/test-uploads-dedup/dedup-test.xlsx`, arquivo alheio à história (efeito de rodar `TradeDeduplicationIT`); restaurar a partir da `main` [`backend/api/test-uploads-dedup/dedup-test.xlsx`] (medium)
- [x] [Review][Patch] Acessibilidade: a seção anuncia mensagem antiga ao montar (`_lastAnnouncement` começa em 0) e anuncia duas vezes quando Carteira e GPS estão vivos; o banner de falha não é região viva [`quarantine_alerts_section.dart:41-52,~220`] (low)
- [x] [Review][Patch] O diálogo de confirmação não mostra a cotação recebida (`anomalousPrice`) que o usuário aceitará [`quarantine_alerts_section.dart:~95`] (low)
- [x] [Review][Patch] O comentário de `reset()` ("Limpa todo o estado…") ficou acima de `invalidateSimulation()` [`gps_aporte_provider.dart:110-123`] (low)
- [x] [Review][Patch] Spec sem `File List` (exigida pelo AGENTS.md) e com tarefas marcadas que não correspondem ao diff (`ContributionGpsIT`, cripto); ajustar apenas Tasks/File List/Change Log, não o bloco congelado [este arquivo] (low)
- [x] [Review][Defer] Qualquer titular, mesmo com posição mínima, encerra a quarentena global de um ticker para todos os usuários; só há `overridden_by_user_id` como trilha — deferred: risco residual aceito na Decisão 1 da spec; avaliar piso de posição, auditoria ou papel administrativo [`OverrideMarketQuarantineUseCase.java`]
- [x] [Review][Defer] `TradeDeduplicationIT` grava em `./test-uploads-dedup` (caminho versionado) e apaga o arquivo da `main` a cada execução — deferred: pré-existente; usar diretório temporário ou `.gitignore` [`TradeDeduplicationIT.java:37`]

#### Rejected

- `false` — `load()` só captura `MarketQuarantineException`: o data source converte toda falha nesse tipo (`market_quarantine_remote_data_source.dart`), então o status não fica preso em `loading`.
- `false` — 401 vira falha genérica: o interceptor do `ApiClient` trata 401 de forma central (`api_client.dart:76`), que é o "fluxo de sessão existente".
- `false` — 403 deveria usar `ApiErrorResponse`: esse tipo não existe no backend; os handlers vizinhos usam `ProblemDetail`.
- `false` — posições zeradas entram na listagem: `GetCustodyPositionsUseCase` filtra `quantity > 0` antes de montar a custódia (os testes ausentes seguem no patch de posse).
- `false` — `findByTickerInAndStatus` perde tickers em minúsculas: o adaptador normaliza para maiúsculas ao gravar.
- `false` — o texto "fica fora da simulação" não é verificado: a quarentena zera a meta do ativo no Cerrado (`updateCorporateQuarantineByTicker`), logo ele sai do GPS.
- `low` — cripto sem teste/código: o circuit breaker isenta cripto (`cryptoExempt`), então esse ticker nunca entra na tabela de quarentena; adicionar guarda só criaria ramificação.
- `low` — 404 do ticker antes de 403 permite enumerar tickers: o cadastro mestre de ativos de bolsa não é sensível.
- `low` — Free pós-trial sem teste, banner de falha sem botão "Tentar novamente" próprio (o botão de retomar permanece), carga duplicada por duas seções (guardada por `loading`), duplo WARN, nomes totalmente qualificados no handler, ordem de imports, IN sem limite: improváveis no uso normal ou cosméticos.
- Rejeitado por regra — "bloco congelado cita Decisão em aberto 1" e "Change Log fora de ordem": a correção seria editar a spec congelada.
