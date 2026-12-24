# Revisão independente — Integridade de dados, LGPD e correção financeira (2ª passada)

- **Alvo:** `ARCHITECTURE-SPINE.md` (Kerno — Gestão Operacional de Carteiras, `updated: 2026-12-07`)
- **Lente:** integridade de dados + LGPD + correção financeira (alto risco)
- **Fontes conferidas:** `.memlog.md`; `AGENTS.md`; changelogs `04`, `19`, `20`, `29`, `31`, `32`, `39`, `42`, `43`, `46` e o master em `backend/common/src/main/resources/db/changelog/`; `UserDataPurgeAdapter.java`; `AccountDeletionIT.java`; `AccountPurgeScheduler.java`; `CompositeCorporateEventsCrawler.java`; `LocalB3FileStorage.java` e `KafkaB3FileUploadedConsumer.java`; `FamilyProfileController.java`; `api/src/test/resources/application-test.yml`; `valuation-service/.../BaseRepositoryIT.java`; modelos Dart em `frontend/lib/src/features/portfolio/data/models/`; PRD (FR-1.14, FR-2.1, FR-2.14, FR-2.15, FR-4.11, NFR-7); revisão anterior `reviews/validate-data-integrity-lgpd.md` (2026-12-06) e `reviews/c2-a5-recheck.md`.
- **Data:** 2026-12-08

## Veredito

**Aprovável com ressalvas; não há achado crítico.** A versão atual fechou os três críticos de 2026-12-06: migração sem identidade, rollout sem volta e expurgo × motor. Fechou também quase todos os altos (IR por CPF, determinismo, escalas, chaves, upsert, trava por usuário, frações). Restam **seis achados altos**, todos em pontos onde a spine colide com o esquema real ou deixa um caminho de dado fora das regras:

- o `DROP` de `master_user_id` transforma a unicidade de CPF em global;
- a chave natural de `dividend_announcements` funde parcelas e duplica proventos entre fontes;
- ativos sem cotação não têm regra de patrimônio nem de cota;
- o backfill diário de CPFs inativos fica fora da AD-25;
- `push_dispatch_items` e `ledger_notices` sobrevivem ao expurgo por CPF;
- o `AccountDeletionIT`, do jeito que roda hoje, não consegue provar a lista da AD-21.

Esses seis devem ser fechados antes das histórias de migração do livro, expurgo, agenda e cota.

## Contagem

| Severidade | Qtde |
| --- | --- |
| Crítico | 0 |
| Alto | 6 |
| Médio | 14 |
| Baixo | 9 |

## Situação dos achados de 2026-12-06 (`validate-data-integrity-lgpd.md`)

| # | Tema | Situação | Observação |
| --- | --- | --- | --- |
| 1 | Migração `trades` sem identidade/CPF/origem | **Fechado** | O livro nasce vazio, `owner_user_id` substitui `master_user_id` e o titular é obrigatório (AD-9). A conversão de `family_profiles` gera o DI-1. |
| 2 | Rollout sem paridade/rollback | **Fechado (parcial)** | Release única com backup (AD-24). O rolling update com pods antigos fica aberto (DI-20). |
| 3 | Expurgo × motor ressuscita dados | **Fechado** | Trava `user_ledger_state` + tombstone `FOR SHARE` (AD-25, AD-21). O backfill de inativos escapa (DI-4). |
| 4 | IR por combinação | **Fechado** | Modo fiscal por CPF + ativo (AD-9, AD-14). |
| 5 | Determinismo do replay de D | **Fechado** | AD-15 (custo `NUMERIC(24,8)`, PM derivado, teste de propriedade). |
| 6 | Escalas insuficientes | **Fechado (parcial)** | Escalas definidas. O ponto de arredondamento do provento e o IR do JCP continuam abertos (DI-10). |
| 7 | Índice único em `event_key`/`payment_key` | **Fechado** | `payment_key` ficou sem índice único, que agora vale só para `AUTOMATICO` não travado. O problema passou para a chave do anúncio (DI-2). |
| 8 | Upsert sobre linha travada | **Fechado** | AD-11. |
| 9 | Dedup por `eventId` × republicação | **Fechado (parcial)** | Idempotência por versão. A tabela de `eventId` está no expurgo, mas sem TTL declarado (DI-17). |
| 10 | Rebalanceamento/zumbi | **Fechado** | Transação única sob trava + partições fixas. |
| 11 | Custo da fração | **Fechado** | `pending_fractions`. |
| 12 | Pré-validação sem serialização | **Fechado** | AD-25. |
| 13 | Autorização por objeto / ID de `family_profiles` | **Parcial** | `owner_user_id` resolve o ID. Falta uma regra geral de posse (`id` + `user_id` na mesma query) para os recursos filhos novos, coberta pelo DI-6 (teste). |
| 14 | Lista de expurgo incompleta | **Parcial** | A lista cresceu, mas o Cerrado re-chaveado e a ordem de FK continuam fora (DI-12) e o IT não detecta esquecimentos (DI-6). |
| 15 | Expurgo por CPF em derivados | **Parcial** | A projeção agora é apagada na transação. `ledger_notices`, `push_dispatch_items` e DLQ continuam sem `profile_id` (DI-5, DI-17). |
| 16 | `import_session_rows` sem retenção | **Aberto** | DI-16. |
| 17 | Endurecimento do upload Kinvo | **Parcial** | Tamanho, tipo e zip bomb ok. Faltam XXE, streaming e limpeza em falha (DI-28). |
| 18 | Retenção Kafka/DLQ × TTL do tombstone | **Parcial** | A conta expurgada fica coberta pela ausência de `user_ledger_state`. O CPF ainda depende do TTL de 30 dias (DI-17). |
| 19 | Varredor sem limite/`FAILED` | **Aberto** | A AD-13 não diz que o varredor ignora `FAILED` nem fixa um limite de tentativas. Fora do foco principal; registrado no DI-7. |
| 20 | Tokens FCM | **Aberto** | DI-18. |
| 21 | Cota/TWR: histórico e zeros | **Parcial** | `position_intervals` resolve o histórico. A convenção de fluxo e de patrimônio zero continua aberta (DI-8), e surgiu o caso de ativo sem preço (DI-3). |
| 22 | Normalização da chave FR-1.14 | **Aberto** | DI-19. |
| 23 | Moeda | **Aberto** | DI-26. |
| 24 | Alertas via WhatsApp | **Aberto** | DI-25. |
| 25 | Pagamentos do dia com fonte fora | **Aberto** | DI-27. |
| 26 | Métricas com N pequeno | **Adiado** | DI-29 (mantido como baixo). |

---

## Achados

### DI-1 — ALTO — Remover `master_user_id` transforma `uq_family_profiles_master_cpf` em unicidade global de CPF

- **Local:** AD-9 (Dono do perfil), AD-21, FR-2.15
- **Evidência:**
  - `29-create-family-profiles-and-link-trades.yaml` cria `addUniqueConstraint columnNames: master_user_id, cpf_digits` (`uq_family_profiles_master_cpf`).
  - A spine diz: "`master_user_id` é removida em seguida, no mesmo changelog".
  - No MySQL, ao remover uma coluna que faz parte de um índice multicoluna, a coluna sai do índice e o índice continua existindo. O resultado é `UNIQUE(cpf_digits)`.
- **Cenário de falha:**
  - O mesmo CPF não pode mais existir em duas contas, o que viola a FR-2.15 e esvazia o expurgo por CPF "em todas as contas" da AD-21.
  - O onboarding do titular falha com erro de chave duplicada se outra conta já cadastrou aquele CPF. A mensagem de erro revela a um usuário que o CPF dele está cadastrado por terceiros (vazamento).
  - A coluna gerada do "um titular por conta" também precisa referenciar `owner_user_id`.
- **Correção:**
  - Fixar na AD-9 a sequência do changelog: `dropUniqueConstraint uq_family_profiles_master_cpf` e `dropIndex idx_family_profiles_master_user` **antes** do `dropColumn`; depois, `addUniqueConstraint (owner_user_id, cpf_digits)` e um índice em `cpf_digits` (a enumeração por CPF da AD-21 passo 1 precisa dele).
  - Cada passo em changeset próprio, com `preConditions` (`indexExists`/`columnExists`, `onFail: MARK_RAN`).
  - Testar em MySQL com dois `owner_user_id` e o mesmo CPF.

### DI-2 — ALTO — Chave natural do anúncio funde parcelas legítimas e duplica proventos entre fontes

- **Local:** AD-17 (Identidade e reconciliação), AD-15 (ampliação de `rate`), AD-14 (Anúncio)
- **Evidência:**
  - `32-...yaml`: `uq_dividend_announcements_ticker_com_type_rate (ticker, com_date, type, rate)`.
  - A spine diz: "a chave natural segue (ticker, data-com, tipo, taxa)". `payment_date` não faz parte da chave.
  - `CompositeCorporateEventsCrawler.mergeDividends` funde por `record DividendKey(..., BigDecimal rate)`. O `equals` de `BigDecimal` é sensível à escala (`0.5` ≠ `0.50`), contra a regra da AD-15 ("compareTo, nunca equals com escala").
  - A Brapi segue como fonte secundária até o spike (AD-17).
- **Cenário de falha:**
  - **(a) Parcelas:** dividendo declarado com a mesma data-com e a mesma taxa, pago em duas parcelas com datas diferentes (prática recorrente de algumas emissoras). A segunda parcela colide na chave e vira uma "correção de data de pagamento" ou é descartada. O motor gera **um** automático onde havia dois pagamentos, e a renda e o PM (em amortização) ficam errados.
  - **(b) Fontes com precisão diferente:** a CVM com 10 casas e a Brapi com 2 a 6 casas para o mesmo provento produzem duas chaves e dois anúncios, logo dois automáticos para o mesmo pagamento: renda em dobro, push em dobro.
- **Correção:**
  - **Parcelas:** incluir `payment_date` (ou um ordinal de parcela da fonte) na identidade do anúncio de provento. A correção de data de pagamento passa a ser pareada pela regra da AD-17 (sumiu × surgiu), não por igualdade de chave.
  - **Reconciliação entre fontes:** definir uma regra explícita: mesma (ticker/`asset_id`, data-com, tipo) com taxa igual dentro de uma tolerância normalizada (ex.: taxa arredondada a 6 casas por `compareTo`) significa o mesmo anúncio, com presença registrada para ambas as fontes. A divergência acima da tolerância vira alerta no `TeamAlertPort`, e não um segundo anúncio.
  - Teste com fixture real de parcelas e com a mesma fonte em escalas diferentes.

### DI-3 — ALTO — Patrimônio e cota de ativos sem cotação (RF, previdência, internacional, cripto) não têm regra

- **Local:** AD-10 (Cota e visão mensal), AD-19 (último parágrafo), AD-9 (Ativo sem ticker)
- **Evidência:**
  - "`wallet_quota_daily` (patrimônio, fluxos e cota por carteira e dia, com intervalos × `market_price_daily`)".
  - "Ativo fora do COTAHIST (cripto) ou dia sem upload cai em 'sem cotação'. Na lacuna, o replay usa o último preço conhecido".
  - Um ativo sem ticker (RF, previdência) nunca tem preço; internacional não está no COTAHIST. A PRD (FR-1.12) já admite RF "sem cálculo de juros".
- **Cenário de falha:** no dia da compra de um CDB de R$ 50 mil, o fluxo de entrada é de R$ 50 mil e o patrimônio do ativo é zero, porque não há preço nenhum, nem último conhecido. A cota da carteira despenca, e o TWR e a rentabilidade mensal ficam permanentemente distorcidos. Isso vale para toda carteira com RF, que é a maioria no público Kinvo. O mesmo acontece no primeiro dia de cripto ou internacional, antes de qualquer cotação.
- **Correção:**
  - Fixar na AD-10/AD-19 a regra de valorização por classe:
    - ativo sem ticker → valor = custo (até os juros de RF, em Deferred);
    - ativo com ticker sem nenhum preço conhecido → valor = custo, marcado "sem cotação";
    - com preço → último fechamento conhecido.
  - Expor a marca por ativo e por dia na leitura.
  - Vetores de teste: compra de RF, cripto sem histórico e dia sem upload.

### DI-4 — ALTO — Backfill diário de CPFs inativos expurga fora da trava da AD-25

- **Local:** AD-21 (Expurgo por CPF), AD-25; `AGENTS.md` ("`AccountPurgeScheduler.purgeInactiveFamilyProfiles` reusa `purgeProfileData`, com guard `FOR UPDATE`")
- **Evidência:**
  - `UserDataPurgeAdapter.purgeInactiveProfiles` trava só `family_profiles ... FOR UPDATE` e chama `purgeProfileData` (linhas 146–185).
  - A AD-21 descreve o expurgo por CPF como procedimento de 7 passos sob a AD-25, com incremento de `ledger_version` e pendência, mas não diz que **todo** caminho que chama `purgeProfileData` (backfill, desvínculo de dependente, canal de privacidade) passa por esse procedimento.
  - O backfill também usa `master_user_id`, que a AD-9 remove.
- **Cenário de falha:** um dependente desativado é expurgado pelo backfill às 03h enquanto o motor está no meio da escrita de um replay do mesmo usuário. Sem `user_ledger_state FOR UPDATE`, o motor grava `position_intervals`/`AUTOMATICO` do perfil depois do `DELETE`, ou o expurgo apaga as linhas do livro sem incrementar a versão e sem gravar pendência. Nos dois casos a projeção fica com posições de um CPF inexistente. É exatamente a corrida que a AD-25 fecha para os outros caminhos.
- **Correção:** declarar na AD-21 que `purgeProfileData` é **o** procedimento de 7 passos, chamado por todos os gatilhos (backfill, desvínculo, canal de privacidade), com a trava em `user_ledger_state` adquirida antes da de `family_profiles` (ver DI-23). O backfill passa a usar `owner_user_id`. Incluir o backfill no IT de concorrência em MySQL da AD-21.

### DI-5 — ALTO — `push_dispatch_items`, `ledger_notices` (e a DLQ) sobrevivem ao expurgo por CPF

- **Local:** AD-20 (Itens do push semanal), AD-11 (Avisos), AD-21 ("As que têm `profile_id` ... entram também no `purgeProfileData`")
- **Evidência:**
  - `push_dispatch_items` guarda "um retrato (ativo, tipo, valor, data), `origin_event_key`/`origin_payment_key` e `ledger_entry_id` anulável (`ON DELETE SET NULL`)". O CPF aparece só como componente textual das chaves, sem coluna `profile_id`.
  - `ledger_notices` tem chave (`user_id`, tipo, `subject_key`) e guarda "valor anterior → novo", também sem `profile_id`.
  - A regra da AD-21 só alcança tabelas que **têm** `profile_id`.
- **Cenário de falha:**
  - O titular do CPF pede exclusão (FR-2.14). Os lançamentos saem, mas o `ON DELETE SET NULL` preserva o retrato.
  - O dono da conta abre `kerno://renda/push/<dispatch_id>` e continua vendo "XPTO11, rendimento, R$ 1.234,56, 15/11" do CPF expurgado.
  - Os avisos de duplicata e de "ajustado pela agenda" daquele CPF também continuam visíveis.
  - Isso viola a NFR-7, que inclui proventos, eventos e sessões de importação.
- **Correção:**
  - Exigir coluna `profile_id` (FK, `NOT NULL` quando o item é de um CPF) em `push_dispatch_items`, `ledger_notices`, `ledger_matches` (via `ledger_entry_id` com `ON DELETE CASCADE`) e em toda tabela que derive dado de um CPF.
  - Trocar o `ON DELETE SET NULL` de `push_dispatch_items` por delete no expurgo por CPF.
  - Cobrir no `AccountDeletionIT` com um item de push e um aviso do CPF expurgado.

### DI-6 — ALTO — `AccountDeletionIT` não consegue provar a lista da AD-21

- **Local:** AD-21 ("O `AccountDeletionIT` segue cobrindo a lista de tabelas"), AD-BROWNFIELD-6, Convenções (IDs)
- **Evidência:**
  - `api/src/test/resources/application-test.yml`: H2 com `spring.liquibase.enabled: false`. O esquema do IT é gerado pelo Hibernate a partir das entidades, não pelos changelogs.
  - `AccountDeletionIT.assertNoOrphansInAnyTable` (linhas 597–619) só varre colunas `user_id`, `master_user_id` e `overridden_by_user_id`.
  - A spine cria tabelas que tendem a ser escritas por JDBC, sem entidade (`ledger_pending`, `ledger_matches`, `position_intervals`, `wallet_quota_daily`); usa `owner_user_id` em `family_profiles` e `assets`; e define `ledger_matches(ledger_entry_id, root_announcement_id)` **sem** `user_id`, contra a convenção de "`user_id BIGINT` ... em toda tabela nova".
- **Cenário de falha:**
  - Uma tabela nova sem entidade JPA nem existe no H2. O IT passa verde e a tabela fica fora do expurgo em produção.
  - `assets.owner_user_id` e `family_profiles.owner_user_id` (pós-migração) não entram na varredura de órfãos.
  - Não há varredura por `profile_id` para o expurgo por CPF.
  - Também não há teste de IDOR: a regra de posse por `user_id` não é verificada em lugar nenhum.
- **Correção:**
  - Mover o `AccountDeletionIT` (ou um irmão `PurgeCoverageIT`) para MySQL com Testcontainers rodando o `db.changelog-master.yaml`, como já faz o `BaseRepositoryIT` do `valuation-service`.
  - Varrer `information_schema` por `user_id`, `owner_user_id`, `master_user_id`, `overridden_by_user_id` **e** `profile_id`, falhando para qualquer tabela fora de uma lista explícita de isenções (`purged_subjects`, tabelas globais).
  - Exigir `user_id` também em `ledger_matches`, `push_dispatch_items` e `pending_fractions`, ou declará-las filhas com `ON DELETE CASCADE` de uma tabela com `user_id`.

### DI-7 — MÉDIO — Pendência `COTACAO` pode ser apagada sem ter sido processada

- **Local:** AD-10 (Pendência só de cota), AD-13
- **Evidência:**
  - "`COTACAO` é apagada pelo motor depois de processada, sem mexer em `ledger_version`".
  - A proteção de versão ("apaga só as pendências com `version ≤ versão lida`") vale só para `ATIVO`, e a `COTACAO` não bloqueia replays em curso.
- **Cenário de falha:**
  1. O motor lê a `COTACAO(user, 2026-12-04)` e calcula sem trava.
  2. Chega o COTAHIST corrigido e o fan-out insere outra `COTACAO` para o mesmo usuário e dia (ou para um dia anterior).
  3. O motor grava e apaga "as `COTACAO` do usuário".
  4. O recálculo com o preço novo se perde, e a cota fica errada sem nenhum `PENDING`.
- **Correção:** a `COTACAO` também leva um carimbo monotônico (id autoincremental ou `created_at` + id), e o motor apaga só as linhas que leu, por PK. A coalescência "por usuário e dia" precisa de uma chave única concreta: como `asset_id` é nulo, um índice único com `asset_id` não deduplica no MySQL. Sugestão: `UNIQUE(user_id, kind, from_date)` só para `COTACAO`, via coluna gerada. Aproveitar para fixar que o varredor ignora `FAILED` e tem limite de tentativas (achado 19 anterior).

### DI-8 — MÉDIO — Convenção de TWR: proventos, fluxos e patrimônio zero continuam indefinidos

- **Local:** AD-10, AD-15 ("divisão por zero vira estado explícito"), AD-19 ("preço ajustado contando provento ... duas vezes")
- **Evidência:**
  - A AD-19 escolhe o preço bruto para não contar provento duas vezes. Isso só é correto se o provento entra na cota como distribuição, e a spine não diz em que data: data-ex ou pagamento.
  - Também não diz se o fluxo é de início ou de fim do dia, nem o que acontece com uma carteira zerada e reaberta.
- **Cenário de falha:**
  - Se o provento não entra na cota, o TWR de uma carteira de FIIs fica subestimado em ~8–10% a.a.
  - Se entra no pagamento, a cota cai na data-ex e só volta semanas depois.
  - Uma carteira vendida inteira e reaberta divide por patrimônio zero, ou recomeça a cota em 1 sem regra.
  - Prévia (dry-run) e motor podem divergir se cada história escolher uma convenção.
- **Correção:** fixar na AD-10:
  - o provento é distribuição na data-com/ex, com valor provisionado;
  - fluxos são de fim de dia;
  - com patrimônio inicial 0, a cota do dia repete a anterior (ou 1 na primeira vez), com estado `SEM_PATRIMONIO`;
  - amortização e restituição são distribuição, não renda.
- Adicionar vetores ao teste de propriedade.

### DI-9 — MÉDIO — Amortização/restituição maior que o custo deixa custo negativo

- **Local:** AD-14, AD-15; FR-4.11 ("reduzem o preço médio")
- **Evidência:** a spine não tem guarda para custo ≤ 0 nem regra para o excedente.
- **Cenário de falha:** um FII com custo residual baixo, depois de vendas parciais, recebe uma restituição maior que o custo restante. O custo fica negativo, o PM negativo aparece na tela, o ganho de capital na venda seguinte sai inflado e o modo fiscal diverge do tratamento da Receita: o excedente é tributado como ganho no recebimento.
- **Correção:** a redução de custo é limitada a zero (`clamp`). O excedente vira ganho de capital realizado na data do pagamento (em `realized_gains`, nos dois modos) com aviso. Vetor de teste.

### DI-10 — MÉDIO — Ponto de arredondamento do provento e IR na fonte do JCP ambíguos

- **Local:** AD-15 ("provento por combinação = quantidade × valor por ação, arredondado a centavos uma única vez"), AD-9/AD-14 (uma linha por carteira + CPF + corretora)
- **Evidência:**
  - A unidade da linha automática é carteira + CPF + **corretora**, mas a regra de arredondamento fala em "combinação" (carteira + CPF + ativo).
  - A AD-15 não diz se `net_value` do anúncio × quantidade ou (bruto × quantidade − 15%) arredondado define o líquido do JCP.
  - Também não diz se o lançamento de compra/venda guarda preço unitário, total ou ambos. A unidade em `NUMERIC(19,4)` com quantidade de 8 casas (cripto) perde precisão no total.
- **Cenário de falha:** com 3 corretoras, arredondar por linha ou por combinação dá centavos diferentes. A comparação com o importado na FR-4.5 ("valor líquido mais próximo") e a paridade com o extrato da corretora falham. O IR do JCP difere do informe de rendimentos.
- **Correção:** fixar o ponto: por linha automática (carteira + CPF + corretora), bruto = quantidade × valor por ação (24,10) → centavos `HALF_EVEN`; IR do JCP = 15% do bruto da linha → centavos; líquido = bruto − IR. Gravar bruto, IR e líquido. Para negociação, gravar quantidade, preço unitário (24,10) e total (19,4), com o total como fonte da verdade para custo.

### DI-11 — MÉDIO — Valores `BigDecimal` chegam ao Dart como `double`

- **Local:** AD-15 ("O app Dart só exibe resultados do livro"), Convenções (Frontend)
- **Evidência:**
  - `portfolio_summary_model.dart:13`: `(json['totalEquity'] as num).toDouble()`; `monthly_evolution_model.dart:13–14` faz o mesmo.
  - `pubspec.yaml` não tem pacote decimal.
  - A spine não fixa o contrato JSON de números.
- **Cenário de falha:** quantidades `(24,8)`, cotas `(24,10)` e valores acima de 2^53 centavos de precisão serializados como número JSON perdem dígitos no app. Somas de carteira feitas no Dart (agregação na tela) divergem do backend em centavos, o que contradiz "nunca recalcula".
- **Correção:** convenção: campos monetários, de quantidade e de cota trafegam como **string** decimal no JSON (OpenAPI `type: string, format: decimal`). O Dart os exibe formatados e não soma: totais vêm prontos do backend. Teste de contrato.

### DI-12 — MÉDIO — Re-chaveamento do Cerrado por carteira ignora as tabelas e constraints reais

- **Local:** AD-16, ERD (`wallets ||--o{ cerrado_wallet_settings`), AD-21
- **Evidência:**
  - Não existe `cerrado_wallet_settings`. As tabelas reais são `tb_cerrado_preferences` (`uq_cerrado_preferences_user` em `user_id`), `tb_cerrado_asset_grade` (`uq_cerrado_asset_grade_user_ticker`, por **ticker**), `allocation_goals` (`uq_allocation_goals_user_scope_type_key`, `fk_allocation_goals_tag_id`) e `graham_recommendations` (`user_id VARCHAR(255)`, FK de tag).
  - Pelo AGENTS.md, os esquemas da spine devem conferir os nomes reais.
- **Cenário de falha:** um changelog que só acrescenta `wallet_id` mantém a unicidade por usuário: a segunda carteira não consegue ter preferências nem nota própria. Uma história que "cria a tabela nova" deixa as antigas fora do expurgo. Notas por `ticker` quebram na troca de ticker (AD-9 usa `asset_id`).
- **Correção:**
  - Corrigir o ERD com os nomes reais.
  - Fixar na AD-16 o changelog: `wallet_id CHAR(36)` com FK `ON DELETE CASCADE`; troca das unicidades para (`wallet_id`) e (`wallet_id`, `asset_id`); remoção do escopo por tag e das FKs de tag; `user_id` mantido (e convertido para `BIGINT` em `allocation_goals`/`graham_recommendations`, hoje com `google_sub`) para o expurgo.
  - Incluir essas quatro tabelas explicitamente na lista da AD-21.

### DI-13 — MÉDIO — Exclusão de carteira (FR-2.1) não tem regra de dados

- **Local:** AD-9, AD-10, AD-11, AD-21, AD-25 (nenhuma trata o caso)
- **Evidência:** a FR-2.1 diz que o usuário "cria, renomeia e exclui carteiras". A spine não diz o que acontece com `ledger_entries` (inclusive lápides e travas), `position_intervals`, `wallet_quota_daily`, `pending_fractions`, `ledger_matches`, `push_dispatch_items` e o Cerrado da carteira.
- **Cenário de falha:** um delete por FK em cascata apaga linhas sem passar pela AD-25 e sem pendência. Os automáticos de eventos com rateio entre carteiras (AD-14) ficam com sobras atribuídas a uma carteira inexistente e o grupo congelado se torna inconsistente. Uma FK sem cascade faz a exclusão falhar com 500.
- **Correção:** acrescentar uma regra: a exclusão de carteira roda no `api` sob a AD-25, só com a carteira vazia (sem lançamentos não-lápide) **ou** apagando seus lançamentos com pendência por ativo afetado, D = data mais antiga. Projeção e Cerrado saem na mesma transação. Grupos de evento rateados com a carteira são recalculados pelo replay.

### DI-14 — MÉDIO — Tabelas globais ainda por `ticker`, não por `asset_id`

- **Local:** AD-19 (`market_price_daily (ticker, data, ...)`), AD-17 (chave natural por ticker), AD-15 (changelog da agenda só amplia `rate`/`net_value`), AD-9 ("A troca de ticker vira alias em `assets` e não muda o `asset_id`")
- **Evidência:** `dividend_announcements.ticker VARCHAR(20)` sem `asset_id` (changelog 32). `market_price_daily` é declarada por ticker. A AD-9 promete que o fan-out e a pendência usam sempre o `asset_id`.
- **Cenário de falha:** depois de uma troca de ticker (comum em grupamento ou reorganização), a série de preços e os anúncios ficam partidos em dois tickers. O replay de cota busca o preço pelo ticker atual e não acha o histórico (cai em "sem cotação" no passado inteiro). Os anúncios antigos não alcançam o `asset_id`, e a supressão por `ledger_matches` falha.
- **Correção:** `market_price_daily(asset_id, data)` e `dividend_announcements.asset_id CHAR(36)` (backfill via `AssetResolverPort`), com o ticker mantido só como dado de origem. A unicidade do anúncio passa a usar `asset_id` (junto com o DI-2).

### DI-15 — MÉDIO — Conta sem `user_ledger_state` (janela de rollout) fica tratada como expurgada para sempre

- **Local:** AD-25 (últimos itens), AD-24 (rollout)
- **Evidência:**
  - "A linha `user_ledger_state` dos usuários existentes nasce no próprio changelog ... A de usuários novos nasce na mesma transação do `OAuth2UserProvisioningConverter`".
  - "Consumidores assíncronos ... que não acham a linha tratam a conta como expurgada e descartam o trabalho".
- **Cenário de falha:** durante o rolling update, um pod `api` antigo provisiona um usuário depois que o changelog rodou no pod novo. Esse usuário nunca ganha a linha: toda escrita REST responde erro e todo consumidor descarta o trabalho dele em silêncio.
- **Correção:** distinguir "expurgado" (tombstone de usuário em `purged_subjects` ou `users` inexistente) de "sem linha". Se o usuário existe, a linha é criada de forma idempotente (`INSERT IGNORE`) antes da trava. Alternativa: deploy `Recreate` para essa release (ver DI-20).

### DI-16 — MÉDIO — `import_session_rows`: retenção, minimização e prévias abandonadas

- **Local:** AD-18, AD-21, NFR-7
- **Evidência:**
  - As linhas parseadas ficam em `import_session_rows` sem prazo.
  - O estado vai de `RECEBENDO` a `CONCLUIDA` e `DESFEITA`. Não há estado nem TTL para a prévia Kinvo nunca confirmada.
  - O desfazer depende das linhas ignoradas por tempo indeterminado.
- **Cenário de falha:** cada upload abandonado deixa uma cópia normalizada do extrato inteiro (todas as operações e proventos, com `profile_id`) para sempre. Isso amplia o raio de vazamento e esvazia o espírito do "xlsx descartado" da NFR-7.
- **Correção:**
  - Estado `PREVIA` (ou `ABANDONADA`) com TTL curto (ex.: 24–72 h) apagado por job ShedLock sob a AD-25.
  - Só colunas normalizadas necessárias (sem texto bruto de célula nem nome de produto livre).
  - Uma janela de desfazer declarada (ex.: 90 dias), após a qual as linhas ignoradas são apagadas e o desfazer some da UI.

### DI-17 — MÉDIO — DLQ e retenção de tópicos × tombstone de CPF; sessão B3 inexistente

- **Local:** AD-12, AD-18 (B3), AD-21, AD-24; `AccountPurgeScheduler.TOMBSTONE_TTL_DAYS = 30`; `AGENTS.md` ("`dlq_messages` só têm `user_id` e ficam fora" do expurgo por CPF)
- **Evidência:**
  - "Uma linha reprocessada da DLQ é aceita em `CONCLUIDA`". A retenção dos tópicos é declarada no Helm sem vínculo com o TTL.
  - O expurgo por CPF não alcança `dlq_messages`, que guarda a linha B3 com valores.
  - A tabela de `eventId` processados está na lista de expurgo, mas sem TTL.
- **Cenário de falha:** passados mais de 30 dias de um expurgo por CPF, um admin reprocessa uma linha B3 da DLQ. O tombstone já expirou, e a spine não define o que acontece se a sessão foi apagada pelo expurgo. Se a FK de `profile_id` não existir (DI-21), a linha volta ao livro. Até lá, a DLQ guarda as operações do CPF expurgado.
- **Correção:**
  - Invariante: retenção de `ledger`, `portfolio`, `market-events`, `*-dlq` e `dlq_messages` menor que o TTL do tombstone.
  - `dlq_messages` ganha `profile_id` e entra no `purgeProfileData`.
  - Reprocessamento com sessão inexistente ou `DESFEITA` é descartado com aviso.
  - TTL da tabela de `eventId` menor ou igual à retenção do tópico.

### DI-18 — MÉDIO — Tokens de push: unicidade, troca de conta e conteúdo da notificação

- **Local:** AD-20, AD-21
- **Evidência:** "Tokens ficam em `push_device_tokens` e são removidos quando o token é inválido". Não há unicidade por token, nem remoção no logout, nem regra para o corpo da mensagem. O item do push guarda "valor".
- **Cenário de falha:**
  - Em aparelho compartilhado ou com troca de conta no app, o token fica nas duas contas, e a conta B recebe "você recebeu R$ X" da conta A (dado financeiro de terceiro).
  - O valor aparece na tela bloqueada e trafega pela FCM.
  - O token é dado pessoal (identificador de dispositivo) e fica órfão após o logout.
- **Correção:** `UNIQUE(token)` com reatribuição ao último usuário autenticado; remoção no logout e no expurgo; payload FCM sem valores nem ticker (apenas "Sua renda da semana chegou" + `dispatch_id`), com o detalhe carregado no app após checagem de posse.

### DI-19 — MÉDIO — Chave de duplicata da FR-1.14 sem normalização única entre fontes

- **Local:** AD-18 (Duplicata), AD-15
- **Evidência:** "usa a chave da FR-1.14, por multiplicidade" (ativo, CPF, corretora, data, tipo, quantidade, preço). Não há função canônica de normalização: escala, `compareTo`, ticker fracionário `F`, data de negócio × liquidação.
- **Cenário de falha:** o Kinvo traz o preço 12,345 e a B3 traz 12,35. A mesma operação entra duas vezes, com posição e IR em dobro. Ou o `equals` com escala trata 10 e 10,00 como diferentes.
- **Correção:** uma função única em `common` que normaliza cada campo (preço na escala do livro, `HALF_EVEN`; quantidade `(24,8)`; `asset_id` e `broker_id` resolvidos; `compareTo`), usada por Kinvo, B3, Open Finance e edição em lote, testada com amostras reais das três fontes.

### DI-20 — MÉDIO — Changelog do livro: atomicidade, pods antigos e colunas geradas

- **Local:** AD-9 (Dono do perfil "no mesmo changelog"), AD-14 (colunas geradas VIRTUAL), AD-24 (release única), AD-BROWNFIELD-3
- **Evidência:**
  - Os passos "cria `owner_user_id`, preenche por JOIN, apaga órfãos, remove `master_user_id`" envolvem DDL não transacional no MySQL.
  - `trades` fica "somente leitura" sem mecanismo de imposição.
  - `api` e `valuation-service` executam o mesmo master (AGENTS.md).
  - A spine não fixa a estratégia de deploy, e os templates Helm não declaram `strategy`, o que significa RollingUpdate por padrão.
- **Cenário de falha:**
  - Uma falha no meio do changeset deixa a coluna criada e o changeset não marcado. O boot seguinte falha no `addColumn`, e os dois serviços ficam em crash loop.
  - Pods antigos ainda vivos escrevem em `trades` ou em `family_profiles.master_user_id` (já removida) e recebem erro SQL ou gravam onde o livro não lê.
  - O join apaga como "órfãos" perfis cujo `master_user_id` contenha `users.id` em texto: o próprio `AccountDeletionIT` insere assim (linha 196).
- **Correção:**
  - Um changeset por passo, cada um com `preConditions` e `onFail: MARK_RAN`.
  - O join também casa `CAST(users.id AS CHAR) = master_user_id`, com contagem de órfãos logada antes do `DELETE`.
  - Colunas geradas e índices funcionais em `sql` com `dbms: mysql`.
  - Deploy com `strategy: Recreate` (ou escala zero dos pods antigos) na release do livro.
  - `trades` somente leitura via `REVOKE`/trigger ou remoção dos repositórios de escrita no mesmo release.

### DI-21 — BAIXO — FK de `profile_id` no livro e na projeção não está declarada

- **Local:** AD-9, Convenções (IDs)
- **Evidência:** a FK para `family_profiles` só é declarada em `import_session_rows` (AD-18). Em `ledger_entries`, `position_intervals`, `pending_fractions` e `profile_migration_cutoff` a coluna é só `profile_id NOT NULL`.
- **Cenário de falha:** depois que o tombstone expira, um escritor tardio grava linhas com um `profile_id` inexistente.
- **Correção:** FK `CHAR(36)` para `family_profiles.id` em toda tabela com `profile_id`, com a ordem de deleção do expurgo explícita (filhos → pais).

### DI-22 — BAIXO — "Hoje" do motor precisa vir do calendário B3 com `Clock`

- **Local:** AD-14 ("materializa com data de pagamento ≤ hoje"; "data-ex ≤ hoje"), AD-15; AGENTS.md (UTC por padrão)
- **Evidência:** a regra geral do repositório é `ZoneOffset.UTC`. Entre 21h e 24h em São Paulo, a data UTC já é o dia seguinte.
- **Cenário de falha:** um replay às 22h `America/Sao_Paulo` materializa os proventos de amanhã. O teste de propriedade fica dependente do relógio.
- **Correção:** `B3CalendarPort.today()` sobre um `Clock` injetado, com zona `America/Sao_Paulo`, como única fonte de "hoje" do motor e do dry-run.

### DI-23 — BAIXO — Expurgo por CPF trava `family_profiles` antes de `user_ledger_state`

- **Local:** AD-21 passos 1–2; AD-25 ("Toda transação ... começa com `SELECT … FROM user_ledger_state … FOR UPDATE`")
- **Evidência:** o expurgo faz leitura travante de `family_profiles` e depois trava as contas. Um escritor trava `user_ledger_state` e depois, pela FK de `profile_id` (DI-21) e pelo `FOR SHARE` do tombstone, toma lock compartilhado em `family_profiles`.
- **Cenário de falha:** a ordem invertida produz deadlock previsível sob carga. O retry da AD-25 resolve, mas o expurgo pode demorar ou estourar o timeout do canal de privacidade.
- **Correção:** enumerar as contas por leitura não travante, travar `user_ledger_state` em ordem crescente e então reenumerar com trava (o passo 3 já prevê "reenumera").

### DI-24 — BAIXO — Push semanal: provento de sexta lançado no sábado nunca é notificado; chave usa "anúncio"

- **Local:** AD-20 (Semanal; Prevents)
- **Evidência:** a regra exige `payment_date` na semana do push **e** criação depois do push anterior. Um provento manual de sexta criado no sábado não está na semana seguinte, e nunca entra, contra o Prevents ("provento de sexta lançado no sábado sem push"). `push_dispatches` usa "usuário + tipo + anúncio ou semana", enquanto o evento corporativo é por anúncio **raiz**.
- **Correção:** incluir proventos com `payment_date` ≤ esta sexta criados depois do push anterior e ainda não notificados (`push_dispatch_items` garante a unicidade). Escrever `root_announcement_id` na chave de `push_dispatches`.

### DI-25 — BAIXO — Alertas ao time e logs com identificadores

- **Local:** AD-24 (`TeamAlertPort` sobre WhatsApp), AD-9 (alias desconhecido avisa o `TeamAlertPort`), AD-BROWNFIELD-5
- **Evidência:** o alias de corretora vem de texto livre do arquivo do usuário. `UserDataPurgeAdapter.deleteQuietlyInternal` loga `{}.{}={}` com o `google_sub` (linha 227), e a spine passa esse adapter para `users.id`.
- **Correção:** alertas só com contagens e IDs opacos (sem alias bruto, ticker ou valores do usuário); logs do expurgo só com `users.id` e contagens.

### DI-26 — BAIXO — Moeda dos lançamentos internacionais (aberto desde 2026-12-06)

- **Local:** AD-9, AD-15; PRD FR-1.12 ("cotação do dólar")
- **Evidência:** o livro não tem moeda nem câmbio.
- **Correção:** declarar o livro sempre em BRL, convertido na importação com a taxa registrada na linha, ou incluir `currency` + `fx_rate`. Ligar ao DI-3 para a valorização.

### DI-27 — BAIXO — Pagamentos do dia dependem da fonte disponível (aberto)

- **Local:** AD-17
- **Evidência:** "Com a fonte indisponível, a rotina avisa ... e o cursor fica para o próximo ciclo". A spine não separa a publicação dos pagamentos do dia, já conhecidos em `dividend_announcements`.
- **Correção:** publicar os pagamentos do dia a partir da tabela local sempre. Só o sync depende da fonte.

### DI-28 — BAIXO — Endurecimento e limpeza de uploads (Kinvo, COTAHIST, B3)

- **Local:** AD-18, AD-19
- **Evidência:**
  - O Kinvo é "descartado logo após o parse", sem dizer o caminho de falha.
  - O COTAHIST não tem regra de retenção. Um zip anual é grande, e o parse síncrono no `api` também é um risco.
  - `LocalB3FileStorage` grava em disco e só o consumidor apaga (`KafkaB3FileUploadedConsumer:60,121`). Se a mensagem nunca for consumida, o arquivo B3, que é PII, fica no volume.
- **Correção:**
  - Parse em streaming (SAX/`XSSF` event), DTD/entidades externas desabilitados, teto de linhas e células.
  - Arquivo temporário em diretório dedicado, removido em `finally`.
  - Job de limpeza de arquivos órfãos com idade > N horas.
  - COTAHIST apagado após o processamento.

### DI-29 — BAIXO — Métricas de produto com N pequeno (adiado)

- **Local:** AD-23
- **Correção:** suprimir células com N < 5 no `GET /api/v1/admin/product-metrics`.

---

## Pontos fortes (preservar)

- A trava única por usuário (AD-25), com tombstone lido por `FOR SHARE` e expurgo de conta que apaga `user_ledger_state`, dá um sinal de "conta expurgada" que não depende do TTL do tombstone.
- O CAS de versão em transação única (AD-13), com pendências apagadas por `version ≤ lida`, é robusto para `ATIVO`. Só falta estendê-lo a `COTACAO` (DI-7).
- Escalas e determinismo (AD-15): custo `(24,8)` com PM derivado, proporção como fração inteira, `compareTo` e teste de propriedade "replay do zero = replay de D".
- Chaves de origem imutáveis, com índice único restrito a `AUTOMATICO` não travado e testado em MySQL (AD-14).
- Kafka sem CPF nem valores no payload (AD-12), e Kafka como transporte com o banco como verdade.
- A decisão de não migrar `trades` (sem usuários em produção) elimina o maior risco da revisão anterior.
