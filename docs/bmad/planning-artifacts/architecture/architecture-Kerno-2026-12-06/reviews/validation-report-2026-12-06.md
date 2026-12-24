# Validação da spine — Kerno: Gestão Operacional de Carteiras

- **Alvo:** `../ARCHITECTURE-SPINE.md` (AD-9..AD-24, `status: final`, altitude feature, brownfield)
- **Data:** 2026-12-06 · **Modo:** Validate (a spine não foi alterada)
- **Gate:** `lint_spine.py` (0 achados) + 4 revisores independentes em paralelo, sem acesso às revisões do fechamento

## Veredito

O núcleo é sólido e deve ser preservado: livro único, um só caminho de mutação, pendência durável no banco e dono por origem. **A spine ainda não está pronta para virar épicos.** Ela não fixa a **identidade dos fatos** (anúncio de provento, evento importado, titular, corretora, ativo), não fixa a **serialização por usuário** entre os escritores do livro, nem um plano verificável de **migração `trades` → livro**. Duas versões fixadas na Stack também quebram o build.

## Números

| Revisor | Crítico | Alto | Médio | Baixo | Relatório |
| --- | --- | --- | --- | --- | --- |
| Lint determinístico | 0 | 0 | 0 | 0 | — |
| Rubric walker | 1 | 7 | 11 | 6 | `validate-rubric.md` |
| Atualidade técnica (obrigatório) | 1 | 2 | 6 | 4 | `validate-tech-currency.md` |
| Adversarial (obrigatório) | 4 | 10 | 10 | 1 | `validate-adversarial.md` |
| Integridade de dados + LGPD | 3 | 9 | 10 | 4 | `validate-data-integrity-lgpd.md` |
| **Total bruto** | **9** | **28** | **37** | **15** | 89 achados → **14 temas** abaixo |

## Críticos (6 temas)

### C1. A chave de evento não identifica o anúncio — AD-14, AD-17, AD-18 · discutir (+ emenda FR-4.9 do PRD)
Os índices únicos de `event_key`/`payment_key` fundem ou rejeitam proventos distintos com mesmo ativo, tipo e data, como dois JCP na mesma data-com ou JCP em parcelas. `dividend_announcements` já inclui `rate` na unicidade (changelog 32), e corrigir a taxa ou a data-com deixa o AUTOMÁTICO órfão. O livro guarda `ex_date`, mas a chave usa data-com.
*Fecha com:* uma identidade estável de anúncio (ID de origem imutável) na chave, multiplicidade explícita e a data canônica escolhida.
Fontes: adversarial 1, 15, 17 · rubric 1, 2 · dados 7.

### C2. Evento corporativo importado do Kinvo é aplicado duas vezes — AD-14, AD-18 · discutir
O extrato Kinvo não traz data-com, então o desdobramento importado não casa com a agenda e a rotina o aplica de novo (100 → 1.600 ações). O corte da migração também não tem semântica nem fonte definidas.
*Fecha com:* uma regra de reconciliação evento importado × agenda (janela e chave sem data-com) e a semântica do corte por fonte.
Fontes: adversarial 2, 9 · rubric 12.

### C3. A projeção só guarda a posição atual — AD-10, AD-17, AD-19 · discutir
O fan-out busca "quem tinha posição na data-com" em `wallet_positions`, que só guarda a posição atual, então quem vendeu depois perde o provento sem aviso. O replay mínimo por (usuário, ativo) também não recalcula a cota/TWR diária por carteira.
*Fecha com:* decidir a granularidade de `wallet_positions` (série diária ou consulta ao livro na data) e a unidade de replay da cota.
Fontes: adversarial 3, 12 · rubric 8 · dados 21.

### C4. Expurgo LGPD × replay: o tombstone é lido sem trava — AD-21, AD-10, AD-11, AD-18 · autofix
O motor lê o tombstone num snapshot REPEATABLE READ anterior ao expurgo, e a confirmação REST da importação nem checa. Um replay ou uma confirmação em voo pode gravar de volta dados de um CPF expurgado, o que viola a LGPD.
*Fecha com:* expurgo, motor, fan-out e confirmação travando a mesma linha `user_ledger_state` (`FOR UPDATE`), e o caso coberto no `AccountDeletionIT`.
Fontes: adversarial 4 · dados 3.

### C5. Migração `trades` → livro sem identidade, paridade nem rollback — AD-9, AD-24 · discutir
- `trades.user_id` e `family_profiles.master_user_id` guardam `google_sub`, não `users.id`.
- O titular precisa de `family_profiles`, mas `cpf_digits` é NOT NULL e `users` não tem CPF.
- `trades` não tem origem nem custos.
- A ordem do rollout troca a leitura antes da migração e do primeiro replay, o que deixa uma janela com carteira vazia e IR zerado.
- Não há verificação de paridade de PM/IR, flag por usuário, backup nem rollback.
- O mapa de consumidores deixa de fora `CustodyTickerRepositoryImpl` (que define o universo do `MarketDataScheduler`), `manual_trade_audits`, `b3_import_status` e as metas.

Fontes: dados 1, 2 · adversarial 8, 25 · rubric 5, 7, 15.

### C6. Versões do Firebase quebram o build — Stack/AD-20 · autofix
`firebase_messaging` 17.1.0 e `firebase_auth` 7.1.0 exigem Dart 3.12, e Flutter 3.41.1 usa Dart 3.11, então o `flutter pub get` falha.
*Fecha com:* `firebase_messaging` 17.0.1, `firebase_core` >=5.1.0 <5.2.0 e `firebase_auth` 7.0.1.
Fontes: tech 1 · rubric 22.

## Altos (8 temas)

| # | Tema | ADs | Disposição | Fontes |
| --- | --- | --- | --- | --- |
| A1 | **Replay desfaz edição/exclusão de AUTOMÁTICO.** A exclusão é recriada, a edição muda a chave e gera duplicata, e o upsert `ON DUPLICATE KEY UPDATE` passa por cima de `user_edited`. Fecha com chave de origem imutável, lápide travada e upsert condicional. | AD-11, AD-14 | autofix | rubric 3 · adv 11, 20 · dados 8 |
| A2 | **Sem serialização por usuário.** Escrita de AUTOMÁTICO incrementa `ledger_version` e o replay entra em laço. A pendência em linha única perde o D rebaixado. Os escritores concorrentes (Kinvo, B3, Open Finance, edição) duplicam linhas. Num rebalanceamento, dois replays intercalam escritas. O lock de importação é por sessão, não por usuário. A dedupe por `eventId` engole os retries. Falta dono para cada coluna de `user_ledger_state`. | AD-9, AD-11, AD-12, AD-13 | autofix | adv 5, 6, 7, 21 · dados 9, 10, 12 · rubric 16 |
| A3 | **Precisão e IR.** O PM por carteira vira regressão fiscal, porque a Receita exige PM por CPF. O replay a partir de D com PM gravado em 4 casas diverge do replay completo. 4 casas não bastam para valor de provento por ação, proporções de evento e cota. A fração de evento não baixa o custo. A escala de `BigDecimal` diverge na deduplicação. | AD-9, AD-14, AD-15 | discutir | dados 4, 5, 6, 11 · adv 13, 18 · rubric 17 |
| A4 | **Fontes externas.** A B3 proíbe a coleta automatizada do COTAHIST (AD-19). O plano gratuito da Brapi não traz proventos, a cobertura de desdobramento e grupamento não foi confirmada, e o adapter usa a rota v1. | AD-17, AD-19 | discutir | tech 2, 3 |
| A5 | **Teto por nota do pai AD-2 × nota padrão 10 por carteira.** Carteiras pequenas não conseguem atingir a meta igualitária da FR-3.6. A emenda do pai AD-2 também não foi commitada e deixou restos. | AD-16, pai AD-2 | discutir | rubric 6, 25 |
| A6 | **Desfazer importação** como comando do motor viola o dono por origem. Falta definir desfazer e `confirmed_at` na sessão B3 assíncrona. | AD-11, AD-18 | autofix | rubric 4 · adv 22 |
| A7 | **Push semanal** sem janela notificaria todo o histórico importado. Falta definir a granularidade da chave de push de evento. | AD-20 | autofix | adv 10, 15 · rubric 10 |
| A8 | **Identidade de corretora e de ativo sem dono.** A base CPF+corretora e as chaves divergem entre importadores, e ativo sem ticker (RF) não tem unidade de replay. | AD-9, AD-14, AD-18 | autofix | adv 14, 23 · rubric 18 · dados 22 |

## Médios e baixos (resumo; detalhes nos relatórios)

- **LGPD:**
  - a lista de expurgo está incompleta (tabelas do Cerrado re-chaveadas, tabela de dedupe, DLQ);
  - `import_session_rows` não tem retenção;
  - a retenção do Kafka passa do TTL de 30 dias do tombstone;
  - o mesmo token FCM pode ficar em duas contas;
  - alertas por WhatsApp e métricas com N pequeno podem expor dados.
- **Segurança:**
  - falta fixar a autorização por objeto (IDOR);
  - o upload do xlsx precisa de proteção contra XXE, limites e parse em streaming.
- **Operação:**
  - fixar o broker Kafka em 4.4.0;
  - `helm/kafka` não tem PVC;
  - o E2E com Testcontainers MySQL + Kafka não existe no CI;
  - a imagem MySQL de teste difere da produção;
  - o restore no HeatWave cai em 8.4;
  - o `mysql-connector-j` 8.2.0 sobrescreve o do Boot;
  - o desalinhamento do ShedLock deveria ser pré-condição;
  - falta observabilidade e correlação técnica.
- **Brownfield:** `ApiErrorResponse` não existe (o código usa `ProblemDetail`), e nomes como `ListManualTradeUseCase` e `users.last_active_at` estão errados ou ausentes.
- **Deferred:** "esquema físico fica com as histórias" e "TWR por CPF/tag" permitem divergência. As divergências AD-3/4/6 × UX estão sem dono.
- **Outros:**
  - duas tabelas de preço sem dono de leitura;
  - "pagamentos do dia" sem cursor durável (SM-3);
  - datas de negócio por fonte (Open Finance em UTC, liquidação no Kinvo);
  - moeda de ativos internacionais;
  - varredor sem limite de tentativas.

## Pontos fortes (preservar)

- O livro único com projeção reconstruída por replay determinístico.
- O banco como verdade, com a pendência gravada antes de publicar.
- O dono por origem (AD-11) e o caminho único de mutação (AD-10).
- O particionamento por usuário.
- O envelope operacional explicitado: sem staging, E2E local e `TeamAlertPort` sobre WhatsApp.
- A Stack conferida contra o projeto na maior parte.

## Próximo passo sugerido

Fazer um **Update** da spine (mantendo os IDs AD-9..AD-24) em três etapas:

1. **Autofix imediato:** C4, C6, A1, A2, A6, A7, A8.
2. **Decisões suas** (uma por vez): C1, C2, C3, C5, A3 (IR por CPF), A4 (fontes), A5 (teto do pai).
3. **Emenda upstream:** FR-4.9 do PRD e o commit da emenda do pai AD-2.
