# Validação — Rubric Walker

- **Alvo:** `ARCHITECTURE-SPINE.md` (Kerno — Gestão Operacional de Carteiras, altitude feature, brownfield)
- **Data:** 2026-12-06
- **Lente:** checklist de 8 itens (pontos de divergência; Rules verificáveis; Deferred; tecnologia; ratificação do brownfield; cobertura F1–F8/NFR-1..7; ADs herdados; envelope operacional)
- **Insumos lidos:** spine, `.memlog.md`, spine pai (2026-11-21, com o diff não commitado da AD-2), PRD + addendum, `EXPERIENCE.md`, changelogs Liquibase 01–46, amostras de `backend/` e `frontend/`. A pasta `reviews/` não foi lida.

## Veredito

O núcleo da spine é sólido: livro único, um só caminho de mutação, pendência durável no banco e dono por origem. Mesmo assim, ela ainda não está pronta para virar épicos. Há 1 achado crítico e 7 altos: chaves de evento que colapsam proventos legítimos, exclusão/edição de automáticos que o replay desfaz, titular sem CPF de origem, mapa brownfield incompleto, teto por nota incompatível com a FR-3.6 e granularidade da projeção incompatível com a série de cotas.

| Severidade | Quantidade |
| --- | --- |
| Crítico | 1 |
| Alto | 7 |
| Médio | 11 |
| Baixo | 6 |

## Resultado por item da rubrica

| # | Item | Resultado |
| --- | --- | --- |
| 1 | Fixa os pontos reais de divergência | Parcial. Faltam: identidade de ativo, granularidade de `wallet_positions`, titular, tabela canônica de preço, dono de cada coluna de `user_ledger_state` (achados 7, 8, 9, 16, 18). |
| 2 | Rule aplicável e impede o Prevents | Parcial. AD-11 e AD-14 deixam passar a duplicata em automático editado ou excluído (3). AD-20 não impede vários pushes por evento (10). |
| 3 | Deferred não permite divergência | Parcial. "Esquema físico fica com as histórias" e "TWR por CPF/tag quando a UX exigir" permitem divergência (19). |
| 4 | Tecnologia verificada-atual | Só sinalizado (22). Há uma contradição de notação no pin de `firebase_core`. |
| 5 | Ratifica o brownfield | Parcial. `ApiErrorResponse` não existe; `ListManualTradeUseCase` e `users.last_active_at` estão errados ou faltando; consumidores de `trades` fora do mapa (5, 14, 23). |
| 6 | Cobre F1–F8 e NFR-1..7 | Quase. Lacunas: SM-3/NFR-5 nos pagamentos do dia (11), FR-2.5 declaração (20), FR-7.3 (19). |
| 7 | Não enfraquece AD herdado | AD-16 enfraquece o pai AD-2 por emenda upstream ainda não commitada; restos no pai (25). A convivência do teto com a nota 10 não foi resolvida (6). Divergências AD-4/AD-6 × UX foram empurradas "para fora" sem dono (13). |
| 8 | Envelope operacional decidido | Parcial. Deploy, infra e alertas estão decididos. Faltam rollback/backup da troca `trades` → livro e do upgrade do broker, e observabilidade técnica (15, 21, 24). |

## Achados

### 1. Chaves de evento com índice único colapsam proventos legítimos distintos — **Crítico**

- **Local:** AD-14 (`event_key`, `payment_key`); AD-9.
- **Evidência:** a spine define `event_key = ativo + tipo + data-com + carteira + CPF + corretora` e `payment_key = ativo + tipo + data de pagamento + …`, "cada uma com índice único". O próprio brownfield admite vários anúncios com mesmo ticker + data-com + tipo: `backend/common/src/main/resources/db/changelog/32-create-dividend-announcements-and-relevant-facts.yaml:76-78` usa a unicidade `ticker, com_date, type, rate`.
- **Por que importa:** é comum haver dois JCP do mesmo ativo com a mesma data-com e valores diferentes (complementar), ou com a mesma data de pagamento e datas-com diferentes (ex.: bancos que pagam JCP mensal + complementar no mesmo dia). Pelo `event_key`, o upsert do motor funde os dois automáticos num só. Pelo `payment_key`, o segundo provento importado do Kinvo viola o índice único: a importação falha ou a linha some. Os dois casos dão renda recebida errada, ferindo a NFR-3 e o SM-2 (que só proíbe duplicatas e não detecta perdas).
- **Correção sugerida:** incluir um discriminador na chave do automático (id do anúncio em `dividend_announcements` ou `rate`). Para importados, contar por multiplicidade, como já faz a FR-1.14 (ordinal na chave ou índice não único + regra de pareamento no replay). Levar ao PRD a emenda da FR-4.9. Cobrir com teste Testcontainers dos dois casos.
- **Disposição:** discutir (toca o PRD).

### 2. `ex_date` no livro × "data-com" na chave — **Alto**

- **Local:** AD-9 (colunas) × AD-14 (`event_key`).
- **Evidência:** AD-9 lista "datas (`trade_date`, `payment_date`, `ex_date`)", mas AD-14 e a FR-4.9 usam **data-com**. O brownfield tem as duas colunas distintas (`com_date` NOT NULL, `ex_date` nullable em `dividend_announcements`, changelog 32).
- **Por que importa:** data-com e data-ex são dias diferentes, e a FR-4.3 usa "posição no fim da data-com". Uma história gravará `com_date` em `ex_date`, outra gravará a data-ex de fato. A chave e o direito ao provento divergem um dia.
- **Correção sugerida:** renomear para `com_date` no livro (e manter `ex_date` só se houver uso).
- **Disposição:** autofix.

### 3. Exclusão ou edição de AUTOMÁTICO é desfeita pelo replay — **Alto**

- **Local:** AD-11, AD-14 ("identidade estável", "nunca cria automático para chave com linha travada").
- **Evidência:** a regra só protege a chave que **tem** linha travada. Pela FR-6.3, o usuário pode (a) **excluir** um automático ou (b) mudar carteira, CPF, data ou corretora de um automático. Como `event_key` é coluna gerada dos valores atuais, a linha editada passa a ter outra chave.
- **Por que importa:** em (a), o próximo replay não acha linha para a chave e recria o automático, desfazendo a exclusão ("o usuário tem a última palavra"). Em (b), a chave original fica livre, o replay recria o automático e surge a duplicata, contra o SM-2 e a FR-4.8.
- **Correção sugerida:** guardar a chave de origem imutável (`source_event_key`) separada dos valores editáveis, e usá-la no índice único e na trava. Representar a exclusão de automático/importado como lápide travada (`deleted_by_user = true`, oculta nas leituras), que o motor respeita. Fazer o mesmo para importado excluído após o corte (FR-4.7).
- **Disposição:** discutir.

### 4. Desfazer importação como comando do motor viola o dono por origem — **Alto**

- **Local:** AD-18 × AD-11.
- **Evidência:** AD-18 diz que "Desfazer é um comando no `ledger` (…), que reavalia as sessões posteriores a partir de `import_session_rows`". Já AD-11 diz que "O `api` é o único escritor de linhas `MANUAL` e `IMPORTADO`".
- **Por que importa:** se o motor (consumidor do `ledger`) executar o desfazer, ele apaga e reinsere `IMPORTADO`, o que contradiz AD-11. Uma história implementa no motor, outra no `api`.
- **Correção sugerida:** o `api` executa o desfazer de forma síncrona (apaga linhas da sessão, reinsere as linhas antes ignoradas por duplicata a partir de `import_session_rows`, recalcula `profile_migration_cutoff`) na mesma transação que grava a pendência. O comando `ledger` serve só para o replay, como já acontece com `CpfExpurgado` na AD-21.
- **Disposição:** autofix.

### 5. Mapa de consumidores de `trades` incompleto — **Alto**

- **Local:** AD-9 (tabela "Hoje → Passa a").
- **Evidência:** ficaram de fora consumidores diretos de `JpaTradeRepository`/`trades`:
  - `backend/api/.../valuation/infrastructure/persistence/CustodyTickerRepositoryImpl.java:20` (`findDistinctTickers`): define os tickers que o `MarketDataScheduler` atualiza;
  - `backend/api/.../admin/application/service/AdminTickerService.java:150` (`existsByTickerIgnoreCase`);
  - `manual_trade_audits` / `ManualTradeAudit*` (changelogs 15 e 28);
  - `b3_import_status` (changelog 12), que se sobrepõe a `import_sessions` com fonte `B3`;
  - `SendPortfolioUpdateNotificationUseCase`;
  - metas financeiras (`goals/EvaluateGoalHealthUseCase`, `SimulateGoalProjectionUseCase` via `GetPortfolioSummaryUseCase`), sem escopo definido (usuário inteiro ou carteira).
- **Por que importa:** depois da "remoção das escritas em `trades`", o `MarketDataScheduler` deixa de cotar ativos novos, a auditoria manual fica órfã e cada história decide sozinha o destino de `b3_import_status` e das metas financeiras.
- **Correção sugerida:** acrescentar essas linhas ao mapa. Cada uma ganha um destino: tickers custodiados vêm do livro ou da projeção; `manual_trade_audits` é substituída pelo `version`/histórico do livro ou aposentada; `b3_import_status` vira `import_sessions` ou só estado do pipeline; metas financeiras leem o patrimônio total, somando as carteiras.
- **Disposição:** autofix (mapa) + discutir (escopo das metas financeiras).

### 6. Teto por nota do pai AD-2 × nota padrão 10 por carteira — **Alto**

- **Local:** AD-16; pai AD-2 (emendado).
- **Evidência:** AD-16 aplica a FR-3.7 "e, por cima dela, o teto por nota". O pai AD-2 diz: "Teto Máximo de Risco individual (…) 8–10: 10%", com o excedente redistribuído "apenas entre os ativos elegíveis da mesma Macro Classe". A FR-3.6 diz: "Todo ativo nasce com nota 10 (…) meta dividida igualmente".
- **Por que importa:** numa carteira pequena (UJ-4, "Da filha", com 2 ou 3 ativos), a meta igualitária por ativo passa de 10% com folga. O teto bloqueia, o spillover só circula dentro da classe e a sugestão deixa dinheiro sem destino ou contradiz a meta que o usuário vê. A base do teto (patrimônio da carteira? do usuário?) também não está fixada.
- **Correção sugerida:** decidir a base do teto (por carteira) e a precedência (teto > meta ou meta > teto), ou relaxar o teto quando N ativos × teto < meta da classe. Registrar o resultado na AD-16 com caso de teste de borda.
- **Disposição:** discutir (cálculo financeiro, NFR-3).

### 7. Titular em `family_profiles` sem fonte de CPF nem marcador — **Alto**

- **Local:** AD-9 ("`profile_id` NOT NULL (o titular ganha um registro explícito em `family_profiles`)"); AD-22 / FR-2.11 ("só com o CPF do titular").
- **Evidência:** `family_profiles.cpf_digits` é NOT NULL e único por `master_user_id` (changelog 29). `users` não tem CPF (changelog 07), e o código não tem conceito de titular (busca por `titular|SELF|is_primary` sem resultado).
- **Por que importa:** a migração de `trades` (com `profile_id` nulo) não consegue criar o titular sem CPF. As histórias de onboarding, importação limpa (FR-1.4, "CPF titular pré-preenchido") e downgrade (FR-2.11) vão inventar marcadores diferentes para "titular".
- **Correção sugerida:** fixar (a) quando e onde o CPF do titular é coletado (obrigatório antes do primeiro lançamento ou importação), (b) o marcador (`is_account_holder` ou `relationship = 'TITULAR'`, único por conta) e (c) o comportamento da migração para dados sem CPF.
- **Disposição:** discutir.

### 8. Replay mínimo (usuário, ativo) × série de cota por carteira — **Alto**

- **Local:** AD-10 ("unidade mínima de replay é (usuário, ativo)"), AD-19 (`wallet_quota_daily`), Structural Seed.
- **Evidência:** a cota diária de uma carteira em D depende da posição diária de **todos** os ativos da carteira. A spine não diz se `wallet_positions` é foto atual ou série diária.
- **Por que importa:** se for foto, o replay de um ativo a partir de D não tem como recalcular a cota de D em diante sem reprocessar todos os ativos da carteira, e a "unidade mínima" deixa de valer. Uma história fará replay parcial (cota errada), outra fará replay total (pode estourar a NFR-1).
- **Correção sugerida:** declarar que o motor mantém uma série diária (ou por mudança) de posição por combinação, ou que recalcular a cota amplia o replay para todos os ativos das carteiras afetadas a partir de D. Medir contra a NFR-1.
- **Disposição:** discutir.

### 9. Duas tabelas de preço sem dono de leitura — **Médio**

- **Local:** AD-19.
- **Evidência:** `stock_price` (changelog 04: `company_id`, `price_date`, `DECIMAL(19,2)`), alimentada pela Brapi, continua como "cotação corrente". `market_price_daily` (nova, `NUMERIC(19,4)`, COTAHIST) alimenta a cota. O memlog (linha 36) previa estender `stock_price`.
- **Por que importa:** patrimônio (FR-7.1, FR-1.12, SM-1), GPS e cota podem ler fontes diferentes para o mesmo dia e mostrar números que não fecham. `stock_price` por `company_id` também pode não cobrir FII/ETF/BDR.
- **Correção sugerida:** fixar qual tabela cada leitura usa (posição/patrimônio, GPS, cota) e a regra para "hoje" (Brapi intradiária × fechamento COTAHIST).
- **Disposição:** autofix.

### 10. Push de evento: chave por combinação e watermark semanal indefinido — **Médio**

- **Local:** AD-20.
- **Evidência:** `push_dispatches` usa a chave "usuário + tipo + chave de evento", mas `event_key` inclui carteira, CPF e corretora. O deep link `kerno://eventos/<event_key>` também. A UJ-5 (HGLG11 em 2 carteiras) espera **um** push.
- **Por que importa:** o mesmo desdobramento gera vários pushes. O deep link expõe `profile_id` e aponta para uma combinação só. No push semanal, "renda ainda não notificada" exige um marcador. Ele não pode ser coluna em linhas `AUTOMATICO` (o dono é o motor, AD-11), e o deep link `renda/semana/<sexta>` (semana por data de pagamento) não mostra o provento de sexta que entrou no push da semana seguinte (M4).
- **Correção sugerida:** a chave do push de evento passa a ser ativo + tipo + data-com (anúncio). O watermark semanal fica em `push_dispatches` (lista de ids ou intervalo de `created_at`). A tela de destino mostra "renda notificada neste push", e não a semana calendário.
- **Disposição:** autofix.

### 11. "Pagamentos do dia" sem cursor durável — **Médio**

- **Local:** AD-17.
- **Evidência:** o cursor `processed_at` cobre só os anúncios. Os pagamentos do dia são publicados pela rotina das 05h e não têm cursor próprio. Também não está claro se são publicados quando a fonte externa cai.
- **Por que importa:** se a rotina falhar ou não rodar num dia (pod fora, lock preso), os automáticos daquele dia nunca materializam até outro replay do usuário, ferindo o SM-3 (D+1) e a NFR-5.
- **Correção sugerida:** cursor `last_payment_date_dispatched` no banco (a rotina publica todas as datas de pagamento > cursor e ≤ hoje), desacoplado da disponibilidade da fonte.
- **Disposição:** autofix.

### 12. Corte da migração "de qualquer fonte" × FR-4.5 — **Médio**

- **Local:** AD-14 ("Corte da migração por CPF (…) pela primeira importação de qualquer fonte").
- **Evidência:** a FR-4.5 fala da "primeira importação que **trouxe o histórico** daquele CPF". O pipeline B3 (`trade-extracted`) traz só negociações, sem proventos.
- **Por que importa:** um usuário que importa B3 antes do Kinvo fica com o corte no dia da importação B3 e perde todo provento anterior sem fonte. Também não está definido o corte de CPF só com lançamentos manuais (sem importação): os automáticos começam desde a primeira compra ou não são gerados?
- **Correção sugerida:** o corte vem só de fontes que trazem proventos (KINVO), ou o B3 define um corte provisório que o Kinvo pode recuar. Decidir o padrão para CPF sem importação.
- **Disposição:** discutir.

### 13. Divergências AD-3/4/6 × UX "tratadas fora desta spine" sem dono — **Médio**

- **Local:** Inherited Invariants (linha AD-3, AD-4, AD-6).
- **Evidência:** a spine diz "Divergências entre esses ADs e a UX Kerno Terminal são tratadas fora desta spine". A UX deixa a biometria "opcional, desligada por padrão" (`EXPERIENCE.md`, State Patterns), contra o pai AD-4 ("Desafio biométrico obrigatório"), e diz "Não herdar (…) escala 2.0x" (Inspiration & Anti-patterns), contra o pai AD-6.
- **Por que importa:** quem implementa as telas novas não sabe se segue o AD (binding) ou a UX. A spine declara os ADs válidos e, na mesma linha, admite a contradição.
- **Correção sugerida:** apontar o local e o dono da resolução (emenda do pai AD-4/AD-6, ou correção da UX) e, até lá, dizer qual dos dois prevalece.
- **Disposição:** discutir.

### 14. "`ApiErrorResponse` herdado" não existe no código — **Médio**

- **Local:** Consistency Conventions → Erros REST.
- **Evidência:** nenhuma classe `ApiErrorResponse` em `backend/`. Os erros saem como RFC 7807 `ProblemDetail` em `backend/api/src/main/java/afsdigital/grahamselect/api/common/web/GlobalExceptionHandler.java:36-43`.
- **Por que importa:** as histórias vão criar uma classe nova ou seguir o padrão real, e os contratos 409/422 divergem.
- **Correção sugerida:** trocar por "`ProblemDetail` (RFC 7807) via `GlobalExceptionHandler`" e fixar os campos extras do 422 (posição por carteira) e do 409 (versão atual).
- **Disposição:** autofix.

### 15. Rollback e backup da troca `trades` → livro e do upgrade do broker — **Médio**

- **Local:** AD-24.
- **Evidência:** a ordem de rollout está definida, mas não há passo de reversão. O ambiente é só produção, com deploy na `main`. O broker atual usa `persistence.enabled: false` (`helm/kafka/values.yaml`), e a troca para PVC/4.x descarta mensagens em voo.
- **Por que importa:** se o job de migração ou o primeiro replay falhar em produção, não está definido se `trades` continua como fonte de leitura de reserva, se há backup do MySQL antes do changelog, nem se as imagens anteriores voltam a funcionar contra o esquema novo. Não está claro se há escrita dupla entre "leitura nova" e "remoção das escritas".
- **Correção sugerida:** acrescentar (a) backup lógico antes do changelog do livro, (b) `trades` mantida somente leitura até um marco, (c) compatibilidade do esquema com a versão N-1, (d) janela do upgrade do broker com o pipeline B3 drenado e (e) dizer se há escrita dupla.
- **Disposição:** autofix (texto) / discutir (escrita dupla).

### 16. Dono de cada coluna de `user_ledger_state` e módulo do varredor — **Médio**

- **Local:** AD-13 × AD-11.
- **Evidência:** a AD-11 fixa donos das linhas do livro, mas não de `user_ledger_state`. Não está dito quem grava `status = FAILED` (que consumidor de `ledger-dlq`?) nem em que módulo roda o varredor ShedLock (`shedlock-*` só está em `backend/api/pom.xml:207-213`).
- **Por que importa:** `api` e motor gravam a mesma linha com semânticas diferentes (incrementar `ledger_version`, CAS em `projected_version`, limpar ativos pendentes). Sem dono por coluna, o "limpar só o que processou" corre contra o `api`, que acrescenta ativos.
- **Correção sugerida:** tabela de donos: `api` (`ledger_version`, `recalc_pending_from`, ativos pendentes: append), motor (`projected_version`, remoção condicional dos ativos processados), consumidor da DLQ num módulo definido (`FAILED`). O varredor fica no `api`. Os ativos pendentes ficam em tabela filha, em vez de coluna serializada.
- **Disposição:** autofix.

### 17. Precisão de cota, valor por ação e arredondamento do rateio — **Médio**

- **Local:** AD-15.
- **Evidência:** só "Dinheiro `NUMERIC(19,4)`; quantidade `NUMERIC(24,8)`". A agenda usa `rate DECIMAL(16,6)` (changelog 32). A escala da cota/TWR não está fixada.
- **Por que importa:** uma cota em 4 casas acumula erro no TWR. O valor por ação com mais de 4 casas, gravado como "dinheiro", trunca proventos de FII/JCP. O rateio por combinação, arredondado por carteira, pode não somar o que a corretora pagou por CPF + corretora.
- **Correção sugerida:** fixar a escala da cota (ex.: `NUMERIC(24,10)`), a escala de valor unitário de provento (≥ 8) e a regra do rateio (arredondar o total por CPF + corretora e distribuir a sobra como nos eventos).
- **Disposição:** autofix (com aprovação NFR-3).

### 18. Identidade de ativo não fixada — **Médio**

- **Local:** Consistency Conventions (ausente); AD-9 ("ativo").
- **Evidência:** a FR-1.5 diz que a renda fixa entra "identificada pelo nome". A convenção do pai fala em "Tesouro e Cripto (…) identificadores canônicos imutáveis". A spine não diz como o "ativo" é representado no livro nem se o mapeamento produto→ticker da importação é persistido.
- **Por que importa:** a importação Kinvo, o lançamento manual e a B3 podem gravar o mesmo ativo de jeitos diferentes, gerando posições separadas, chave de evento diferente e duplicatas não detectadas (FR-1.14).
- **Correção sugerida:** convenção de identidade (ticker canônico uppercase, sem sufixo `F` fracionário, para renda variável; id de ativo RF normalizado e catálogo por usuário) e persistência do mapeamento produto→ativo por usuário.
- **Disposição:** autofix.

### 19. Itens do Deferred que deixam histórias divergirem — **Médio**

- **Local:** Deferred.
- **Evidência:**
  - (a) "Esquema físico detalhado (…) fica com as histórias": não decide se as preferências e notas por carteira entram como coluna `wallet_id` em `tb_cerrado_preferences`/`tb_cerrado_asset_grade` ou na nova `cerrado_wallet_settings` (Structural Seed), nem o destino de `allocation_goals` (segunda fonte de metas por macroclasse, changelog 19/31) e da coluna obsoleta `quarantine_corporate_event`.
  - (b) "TWR por CPF/tag (…) entram quando a UX os exigir", enquanto a FR-7.3 já agrupa o painel por CPF e por tag, e a FR-7.1 mostra "desempenho" por grupo.
- **Por que importa:** as histórias de Cerrado/GPS e de painel vão escolher tabelas e métricas diferentes.
- **Correção sugerida:** (a) decidir a tabela canônica das metas por carteira e aposentar `allocation_goals`; (b) fixar o que o agrupamento por CPF/tag mostra neste ciclo (valor e renda, sem TWR, com o rótulo "indisponível").
- **Disposição:** autofix (a) / discutir (b).

### 20. Lacunas na lista de expurgo — **Baixo**

- **Local:** AD-21.
- **Evidência:** a lista não cita a tabela das metas e notas por carteira (`cerrado_wallet_settings`, do seed) nem o registro da declaração de titular (FR-2.5; a UX grava data/hora UTC e versão do texto).
- **Por que importa:** a AGENTS.md exige cobertura em `UserDataPurgeAdapter` e `AccountDeletionIT`. Uma tabela nova pode ficar de fora.
- **Correção sugerida:** acrescentar as duas e fixar onde a declaração é guardada.
- **Disposição:** autofix.

### 21. Observabilidade técnica e correlação ausentes — **Baixo**

- **Local:** AD-12 (envelope), AD-24.
- **Evidência:** o envelope `{eventId, type, schemaVersion, occurredAt, userId?, payload}` não carrega `correlationId` (o pai convenciona `X-Correlation-ID`). Não há métrica de lag de consumidor nem de duração de replay. O memlog (linha 37) registra que hoje não há micrometer/prometheus.
- **Por que importa:** sem isso, não dá para diagnosticar a NFR-1 e a NFR-2 em produção (sem staging) além dos carimbos de domínio.
- **Correção sugerida:** `correlationId` no envelope, propagado do REST ao SSE e ao push. Logs estruturados de duração de replay e lag; alerta via `TeamAlertPort` quando `PENDING` passar de N minutos.
- **Disposição:** autofix.

### 22. Stack: notação contraditória e itens a verificar — **Baixo**

- **Local:** Stack.
- **Evidência:** "`firebase_core` (…) ^5.1 (< 5.2, que exige Dart 3.12)". Em pub, `^5.1.0` aceita 5.2+.
- **Por que importa:** o `pub upgrade` pode puxar uma versão incompatível com Dart 3.11.
- **Correção sugerida:** pinar `">=5.1.0 <5.2.0"`. Itens a confirmar pelo revisor de atualidade: Spring Boot 4.2.0 / kafka-clients 4.4.0, Kafka 4.3.1, ShedLock 7.12.0 (provider jdbc ainda em 5.13.0 em `backend/api/pom.xml:213`), firebase-admin 9.12.0, firebase_messaging 17.1.0, firebase_auth 7.1.0 (bump major sobre o login Google atual, `^5.4.4`), MySQL 8.0 fora do suporte upstream.
- **Disposição:** autofix (pin) / adiar (verificação web).

### 23. Nomes do brownfield errados ou inexistentes — **Baixo**

- **Local:** AD-9, AD-23.
- **Evidência:** `ListManualTradeUseCase` não existe; o nome real é `ListManualTradesUseCase` (`backend/common/.../portfolio/application/usecase/`). `users.last_active_at` não existe (changelog 07/08); a spine trata a coluna como se já existisse.
- **Correção sugerida:** corrigir o nome e marcar `last_active_at` como coluna nova (changelog 47+), com o escritor definido (filtro no `api`).
- **Disposição:** autofix.

### 24. Detalhes operacionais não verificáveis ou abertos — **Baixo**

- **Local:** AD-24, AD-19.
- **Evidência:** "nunca por auto-criação" convive com `KAFKA_AUTO_CREATE_TOPICS_ENABLE=true` (`helm/kafka/templates/deployment.yaml:56`), mantido para os legados, então um nome errado cria um tópico de 1 partição sem erro. O número de partições não está fixado. O horário e o agendador da carga diária do COTAHIST não estão definidos. A licença de uso de dados B3 é questão aberta da UX (OQ 7) e não aparece na spine.
- **Correção sugerida:** declarar os novos tópicos como `NewTopic` e validá-los no startup (falha se o tópico não existir com as partições esperadas). Fixar o cron do COTAHIST e registrar a questão de licença B3 no Deferred com dono.
- **Disposição:** autofix / adiar (licença).

### 25. Emenda do pai AD-2 não commitada e com restos — **Baixo**

- **Local:** Inherited Invariants (AD-2); spine pai.
- **Evidência:** `git diff` mostra a AD-2 do pai alterada no worktree (nota 6 → 10, quarentena por evento removida). No pai continuam o ERD (`TB_CERRADO_ASSET_GRADE.quarantine_corporate_event`) e a linha "Quarentena e Eventos Corporativos (FR-17)" do mapa de capacidades.
- **Por que importa:** o pai é declarado somente leitura e binding para esta spine. A emenda precisa de commit próprio e coerência interna. Sem isso, histórias que leem o pai ainda veem a quarentena por evento.
- **Correção sugerida:** commit separado da emenda do pai (com o marcador de história/tooling adequado), limpar ERD e mapa no pai e citar a emenda na linha AD-2 da spine.
- **Disposição:** discutir.

## Pontos fortes (não exigem ação)

- "Banco é a verdade, Kafka é transporte", com pendência na mesma transação, CAS de versão e varredor: é a decisão certa para NFR-1/NFR-4/NFR-5.
- Único escritor por origem e `ledger_notices` para estados derivados eliminam a classe principal de corrida.
- `CombinationReplayer` único (motor + dry-run) evita prévia e motor com regras diferentes.
- O nome dos tópicos legados confere com o código (`TopicConstants`: `file-uploaded`, `trade-extracted`, `user-data-purged`). O expurgo por CPF reaproveita o padrão `purgeProfileData` e `PurgedSubjectPort` existente.
