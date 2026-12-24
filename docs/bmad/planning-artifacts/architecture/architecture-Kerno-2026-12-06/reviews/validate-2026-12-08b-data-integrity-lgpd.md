# Validação independente — integridade de dados e LGPD (2026-12-08b)

- **Alvo:** `ARCHITECTURE-SPINE.md` (`updated: 2026-12-08`)
- **Fontes conferidas:** changelogs 07, 13, 29, 32, 43, 46; `UserDataPurgeAdapter`; `KafkaTradeExtractedConsumer`; `KafkaTradeExtractionEventPublisher`; `KafkaTradeExtractionDlqConsumer`; `TradeExtractionFailedEvent`; PRD (FR-1.11, FR-1.14, FR-2.8, FR-2.12, FR-2.14, FR-4.11, FR-7.2, NFR-7); revisão `validate-2026-12-08-data-integrity-lgpd.md`.
- **Natureza:** revisão de documento e código, sem execução. Os cenários abaixo são deduzidos das regras, não reproduzidos em teste.

## Veredito

**Aprovável com ressalvas.** Não há achado crítico. Os seis altos da passada anterior (unicidade de CPF, chave do anúncio, valorização sem cotação, backfill fora da trava, retratos de push e avisos, cobertura de expurgo) têm regra na versão atual. Restam **três altos**, que devem ser fechados antes das histórias de B3 no livro e de expurgo.

| Severidade | Qtde |
| --- | --- |
| Crítico | 0 |
| Alto | 3 |
| Médio | 11 |
| Baixo | 6 |

## Altos

### H-1 — Linha de importação não tem idempotência: reentrega duplica o lançamento

- **Local:** AD-18 (Duplicata, B3), AD-12 (Idempotência), AD-9 (aposentadoria de `trades`).
- **Evidência:** hoje a reentrega de `trade-extracted` é barrada por `Trade.id = eventId` e por `uq_trade_deduplication`. A spine não leva nenhum dos dois para o livro. A regra nova manda a contagem de duplicata **excluir as linhas da própria sessão**. AD-12 só deduplica por `eventId` efeitos externos (push), e a versão do tópico `ledger` não cobre o tópico legado.
- **Cenário:** o consumidor grava a linha e cai antes do commit do offset (ou há rebalanceamento, ou a DLQ é reprocessada duas vezes). Na reentrega, o livro "fora da sessão" não tem a linha, e ela entra de novo. Posição, PM, IR e proventos automáticos saem em dobro. O mesmo vale para uma segunda confirmação do Kinvo (duplo clique ou retry HTTP), porque a regra não exige conferir o estado da sessão sob a trava.
- **Correção:** `UNIQUE(import_session_id, source_line_key)` no livro ou em `import_session_rows` (B3 e Kinvo: número da linha; Open Finance: id externo), gravado na mesma transação. Confirmação e desfazer conferem o estado sob a trava (`WHERE state = ?`). IT de reentrega em MySQL.

### H-2 — Venda B3 processada antes da compra é rejeitada em definitivo

- **Local:** AD-14 ("Venda reprovada nunca é aceita"), AD-18 (B3), AD-25; FR-2.12.
- **Evidência:** a B3 grava uma linha por transação. A pré-validação mede a posição na `trade_date` contra o que já está no livro. O publicador atual usa a chave `userId:ticker`, que preserva só a ordem do arquivo, e a spine não exige ordem cronológica.
- **Cenário:** um extrato em ordem decrescente de data, ou um day trade com a venda listada primeiro, ou a compra parada na DLQ. A venda chega sem posição, vai para "não importadas", e a posição fica superestimada, com PM e IR errados. O Kinvo, que valida o lote inteiro, daria outro resultado para os mesmos dados.
- **Correção:** a sessão B3 valida vendas no fechamento, sobre o conjunto completo, ordenado por data com compras antes de vendas no mesmo dia. Alternativa: as linhas ficam em `import_session_rows` e são gravadas numa transação única quando a sessão termina, como no Kinvo. Uma linha da DLQ reabre a avaliação das vendas rejeitadas. A mesma ordem vale para o lote do Open Finance.

### H-3 — Depois do expurgo de CPF, cota e resumo mensal podem manter o patrimônio expurgado

- **Local:** AD-21 (passos 4 e 5), AD-10, AD-13 (`ledger_pending` sem carteira).
- **Evidência:** `wallet_quota_daily` e `wallet_monthly_summary` são por carteira, sem `profile_id`. O passo 4 apaga o livro e a projeção do CPF. O passo 5 grava pendência só por ativo. O motor recalcula "as carteiras afetadas", mas as duas fontes para descobri-las (livro e `position_intervals` do CPF) já foram apagadas.
- **Cenário:** o CPF expurgado era o único na carteira W com o ativo X (ou o único CPF de W). O replay de X não encontra W, e a série de patrimônio, renda e rentabilidade do CPF continua visível. Viola NFR-7/FR-2.14 e deixa números errados.
- **Correção:** na transação do expurgo, antes de apagar, coletar os `wallet_id` do CPF e apagar `wallet_quota_daily`, `wallet_monthly_summary` e `realized_gains` dessas carteiras (ou da conta inteira), com uma pendência que force o recálculo da carteira desde o primeiro lançamento restante (`ledger_pending` com `wallet_id`, ou um `kind = CARTEIRA`). IT: carteira exclusiva do CPF e carteira compartilhada.

## Médios

- **M-1 — Reimportação depois de edição ou exclusão (AD-18, AD-11).** A duplicata compara os valores correntes. Um importado com preço ou data editados não casa, e reimportar o extrato cria a segunda compra. As lápides "contam na multiplicidade" só está escrito para fatos de evento; um provento excluído pode voltar. Comparar pela chave de origem imutável da linha e contar lápides para todos os tipos.
- **M-2 — Instantâneo do InnoDB no expurgo de CPF (AD-21, passos 1 a 5).** O passo 1 é uma leitura simples dentro da transação, o que fixa o snapshot em REPEATABLE READ. A reenumeração do passo 3 e o levantamento de ativos do passo 5 não veem o que foi confirmado antes das travas. Fazer o passo 1 fora da transação, ou usar `READ COMMITTED` ou leituras travantes, e começar pela trava (AD-25).
- **M-3 — DLQ e legados no expurgo por CPF (AD-21).** `dlq_messages.originalPayload` guarda a operação, e a tabela não tem `profile_id`, embora o evento tenha. `ingestion_audits` também fica de fora. O tombstone dura 30 dias, e um reprocessamento posterior não tem regra para sessão ou perfil inexistente. Os tópicos legados carregam valores, sem retenção vinculada ao TTL. Adicionar `profile_id`, FK para `family_profiles`, retenção menor que o TTL e descarte no reprocessamento.
- **M-4 — Resíduo do CPF em ativos próprios (AD-9, AD-21).** `assets` com `owner_user_id` e `asset_aliases` não têm `profile_id`. Nomes de produtos de RF e previdência usados só pelo CPF expurgado ficam na conta. Apagar os que ficarem sem referência.
- **M-5 — Canal de privacidade sem desenho (AD-21; FR-2.14).** Não há regra para a **lista dos dados** guardados sobre o CPF, nem para quem dispara o expurgo entre contas (autorização admin, CPF fora de URL e log, registro do atendimento sem PII).
- **M-6 — `import_session_rows` sem retenção (AD-18).** Uma prévia abandonada guarda o extrato inteiro para sempre, e não há estado para ela. Criar `PREVIA` com TTL e uma janela declarada para desfazer.
- **M-7 — Fusão de corretoras e união de ativos sem estado de job (AD-9).** Entre a etapa global e o job por usuário, importações resolvem para o sobrevivente e não casam com as linhas antigas (duplicata). Uma queda do job deixa usuários pela metade. Persistir a operação e o cursor, e fazer a deduplicação considerar o id absorvido até o fim.
- **M-8 — Rolling update na release do livro (AD-24, AD-25).** Os dois serviços rodam o mesmo master, e pods antigos continuam vivos depois do drop de `master_user_id` e de `trades` somente leitura. Um usuário provisionado por pod antigo fica sem `user_ledger_state` e passa a ser tratado como expurgado. Exigir `Recreate` ou escala zero, e criar a linha de forma idempotente quando `users` existe e não há tombstone. Documentar que restaurar o backup obriga a reaplicar expurgos feitos depois dele.
- **M-9 — Proventos e amortização na cota e no custo (AD-10, AD-14).** A FR-7.2 diz que proventos são retorno, mas a spine não fixa a data (ex ou pagamento), o momento do fluxo nem o patrimônio zero. Não há guarda para amortização maior que o custo (custo e PM negativos). Fixar as convenções, limitar o custo a zero e tratar o excedente como ganho.
- **M-10 — Tokens e conteúdo do push (AD-20).** Falta unicidade por token, reatribuição na troca de conta, remoção no logout e payload sem valores. Em aparelho compartilhado, uma conta pode receber renda de outra.
- **M-11 — Contrato numérico com o app (AD-15).** `NUMERIC(24,8)` e `(24,10)` sem regra de serialização; os modelos atuais usam `double`. Trafegar como string decimal, com totais vindos do backend.

## Baixos

- **L-1:** `event_key` e `payment_key` dizem "CPF"; fixar `profile_id`. Se alguém usar `cpf_digits`, o índice único colide entre contas (FR-2.15).
- **L-2:** FK de `profile_id` no livro e na projeção não está declarada, nem a ordem de exclusão (filhos antes dos pais).
- **L-3:** `relationship` é texto livre hoje; um `TITULAR` preexistente repetido quebra a coluna gerada única. Normalizar no changeset anterior.
- **L-4:** `UserDataPurgeAdapter` loga `tabela.coluna=valor`, inclusive `google_sub`; o `KafkaTradeExtractedConsumer` loga ticker e data por usuário. Na migração, logar só IDs técnicos e contagens.
- **L-5:** Aliases de corretora e ativos `verified = false` vêm de texto do arquivo do usuário, ficam em tabelas globais e vão para o `TeamAlertPort`. Sanitizar e não enviar o texto bruto.
- **L-6:** "Hoje" do motor e do dry-run deve vir de um `Clock` em `America/Sao_Paulo`; a regra de materialização não diz.

## Preservar

- Trava única por usuário com tombstone lido por `FOR SHARE` (AD-25).
- CAS de versão e exclusão de pendências por `id` + `seq` (AD-13).
- `PurgeCoverageIT` em MySQL varrendo o `information_schema` (AD-21).
- Chaves de origem imutáveis e índice único só em `AUTOMATICO` não travado (AD-14).
- Sequência do changelog de `family_profiles` (AD-9).
