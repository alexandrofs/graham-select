# Validação por rubrica — spine "Kerno: Gestão Operacional de Carteiras" (2026-12-08b)

- **Alvo:** `ARCHITECTURE-SPINE.md` (altitude feature, 460 linhas, ~76 KB)
- **Método:** leitura da spine, do PRD, do addendum e da spine pai; conferência pontual em `backend/`, `frontend/`, `helm/` e `.github/workflows/`. As revisões anteriores em `reviews/` não foram lidas.
- **Limite:** versões de dependências não foram reconferidas na web. Só conferi o que está no repositório e no cache Maven local.

## Veredito

**Aprovada com correções obrigatórias.** Não há achado crítico. A espinha dorsal (livro único, motor único, pendência durável, trava por usuário, dono por origem) é sólida, e a emenda "uma carteira por CPF + corretora + ativo" está coerente entre AD-9, AD-14, AD-15, AD-21 e o PRD (FR-1.4, FR-2.4, FR-5.2, FR-6.3). Os 6 achados altos devem ser fechados antes de gerar épicos e histórias. A spine também deixou de ser um contrato enxuto.

| Severidade | Qtde |
| --- | --- |
| critical | 0 |
| high | 6 |
| medium | 8 |
| low | 7 |

## Rubrica

| Critério | Resultado |
| --- | --- |
| Fixa os pontos reais de divergência | Parcial: H1, H2, H5, M3, M4 |
| Regras aplicáveis e que evitam a divergência declarada | Parcial: H1, H4, H5 |
| Deferred não permite divergência | Passa. Nenhum item de Deferred gera divergência relevante (ver L7) |
| Tecnologia nomeada e atual | Passa no que é verificável no repositório (Java 25, Spring Boot 4.2.0, kafka-clients 4.4.0, ShedLock 7.12.0 × 5.13.0, Kafka 3.7.0, Graph v21.0) |
| Ratifica o brownfield | Parcial: H2, H6 |
| Cobre as capacidades do PRD | Parcial: H3, M1, M2 |
| Não enfraquece a spine pai | Passa (as emendas de AD-2 estão refletidas no pai; ver L5) |
| Todas as dimensões decididas, adiadas ou abertas | Parcial: M6 |
| Contrato enxuto | Não passa: M8 |

## High

### H1 — Venda importada validada linha a linha depende da ordem de chegada
**AD-14 (l.166), AD-18 (l.262-264), AD-25 (l.341)**

- A pré-validação mede a posição contra o livro, e "venda reprovada nunca é aceita".
- Na B3, cada `trade-extracted` é uma transação própria. A chave é `userId:ticker` (`KafkaTradeExtractionEventPublisher`) e a ordem é a das linhas do arquivo. Se a venda vier antes da compra (arquivo em ordem decrescente de data, ou compra reprocessada da DLQ), uma venda legítima é recusada de forma definitiva.
- O Kinvo confirma numa só transação, mas a spine não diz se valida o lote inteiro em ordem de data. O mesmo extrato pode dar resultados diferentes por fonte.
- Também não está dito o destino de uma venda B3 reprovada (DLQ, `import_session_rows` ou aviso). A AD-14 só fala em 422, e a FR-2.12 manda para o relatório.

**Correção:** numa importação, a pré-validação vale sobre o conjunto do lote, ordenado por `trade_date` (compras antes de vendas no mesmo dia). Na B3, as vendas são avaliadas no fechamento da sessão (ou ficam retidas em `import_session_rows` até lá). A venda reprovada vai para `import_session_rows` com o motivo, nunca para a DLQ.

### H2 — `assets` é uma tabela nova sem carga inicial e sem dono da classificação
**AD-9 (l.91), AD-19 (l.270-272), AD-10 (l.118), AD-16**

- Não existe tabela `assets` nos changelogs. Hoje a classe está em `company.asset_class` e em `trades.asset_class`, e `trades` é aposentada.
- A spine não diz onde ficam a macroclasse e o subtipo (FR-1.6, FR-4.2), quem os grava e se o usuário pode corrigi-los. Cerrado, tipos de provento permitidos, filtro Graham e valorização de RF dependem disso. Importação, F3, F4 e F7 podem divergir.
- "Fonte externa nunca cria ativo de renda variável": sem carga inicial, o upload do COTAHIST descarta o histórico de tickers que ninguém tem ainda. Quem importar depois fica "sem cotação" no TWR (FR-1.12, FR-7.2). Além disso, quase todo ticker do primeiro usuário nasce `verified = false` e dispara alerta.
- A relação de `assets` com `company`, `stock_price` e `tb_market_ticker_quarantine` não está definida.

**Correção:** declarar `assets` como tabela nova, com `macro_class` e `subtype` (dono e regra de edição), carga inicial por changelog a partir de `company`, e uma regra para o COTAHIST (por exemplo, o upload do admin cria os ativos listados, como fonte verificada).

### H3 — Carteira padrão contradiz o titular obrigatório e não tem criador
**AD-9 (l.80, l.81, l.85), AD-25 (l.343); FR-2.7**

- A FR-2.7 diz que todo usuário começa com "Minha carteira". A AD-9 exige o CPF do titular "antes de criar a primeira carteira", com 422 sem ele.
- Nenhum AD diz quem cria a carteira padrão (provisionamento OAuth2, changelog para usuários existentes, ou criação tardia junto do titular), nem como ela é marcada e protegida (unicidade, não excluível).
- B3, Open Finance e a exclusão de carteira pressupõem que ela existe.

**Correção:** criar a carteira padrão junto com `user_ledger_state` (changelog + `OAuth2UserProvisioningConverter`), com índice único de padrão por usuário, e tirar "carteira" da exigência de titular. A alternativa é emendar a FR-2.7.

### H4 — Sessão B3 pode nunca chegar a `CONCLUIDA`
**AD-18 (l.262-263), AD-9 (l.84)**

- A sessão conclui "quando todas as linhas do arquivo foram gravadas ou foram para a DLQ".
- Há linhas que não são nem uma coisa nem outra: duplicata ignorada, recusa por plano gratuito (explicitamente fora da DLQ), venda reprovada (H1) e perfil expurgado.
- Uma sessão presa em `RECEBENDO` não pode ser desfeita e não encerra a medição do NFR-1.

**Correção:** concluir quando toda linha tiver um desfecho terminal (gravada, duplicata, recusada com motivo ou DLQ), com contagem esperada gravada na sessão e um limite de tempo no varredor.

### H5 — Predicado de substituição do importado (FR-4.7) não está fixado
**AD-11 (l.130), AD-14 (l.186, l.195-197)**

- A AD-14 só diz "segue a FR-4.5 e a FR-4.7".
- Automáticos nascem só com pagamento ≥ corte, e o histórico importado fica quase todo antes do corte. Não está dito se o replay a partir de D substitui um `IMPORTADO` anterior ao corte quando a agenda tem o anúncio, se só substitui a partir do corte, ou se exige que o lançamento esteja no intervalo recalculado.
- As três leituras são defensáveis e mudam o histórico de renda (princípio "O histórico nunca se perde").

**Correção:** escrever o predicado exato na AD-14 (por exemplo: "substitui só `IMPORTADO` com `payment_date` ≥ corte do CPF, dentro do intervalo do replay, com par em `ledger_matches`"), com vetores de teste.

### H6 — Suspender o `push` do `deploy.yml` tira os ITs do CI durante o épico mais arriscado
**AD-24 (l.328-329), AD-14 (l.204), AD-21 (l.297, l.307)**

- No brownfield, os `*IT` da `api` e o lint do Helm só rodam no job `validate` do `deploy.yml`. O `build.yml` roda apenas `mvn test`, que pula os ITs.
- Sem o gatilho `push`, "as histórias entram na `main` normalmente, com o CI" passa a significar sem ITs.
- A spine promete E2E com MySQL + Kafka no CI, mas nenhum workflow executa os ITs do `valuation-service` (o módulo não tem failsafe), onde vive o motor.

**Correção:** a mesma história que tira o gatilho move o `validate` para o `build.yml` (ou um workflow de PR) e adiciona a execução dos ITs de `api` e `valuation-service` com Testcontainers.

## Medium

### M1 — Rendimento que capitaliza: spine contra PRD e contra o próprio push
**AD-10 (l.118), AD-20 (l.283-287); glossário e FR-1.16**

- A AD-10 diz que o rendimento que capitaliza "não é renda". O glossário do PRD define renda recebida como tudo menos amortização e restituição.
- A lista "Nunca entram" da AD-20 não o exclui, então um aniversário de poupança manual iria para o push semanal.
- O "subtipo do provento" não aparece na FR-4.2 nem nos enums.

**Correção:** definir "renda recebida" num único predicado em `common`, usado por push, painel e métricas, nomear o subtipo e ajustar o glossário do PRD.

### M2 — Duplicata aproximada da FR-1.14 sem regra
**AD-18 (l.264)**

A spine só trata a chave exata. "Possivelmente duplicadas" (data a até 3 dias úteis, decisão na prévia) não aparece: falta dizer onde se calcula, como a decisão é persistida em `import_session_rows` e o que fazem B3 e Open Finance, que não têm prévia.

**Correção:** acrescentar a regra em `common` e o comportamento por fonte.

### M3 — Destino das tabelas do Cerrado
**AD-16 (l.224), Structural Seed (l.392), AD-21 (l.296)**

- Não está dito se `tb_cerrado_preferences` e `tb_cerrado_asset_grade` (chaveadas por usuário e ticker) são re-chaveadas ou substituídas.
- `cerrado_wallet_settings` só existe no ERD e falta na lista de expurgo.
- A nota por ativo precisa de `asset_id` (AD-9).

**Correção:** nomear as tabelas finais, a chave (`wallet_id`, `asset_id`) e incluí-las na AD-21.

### M4 — Contrato REST das features novas sem convenção
**Consistency Conventions (l.347-355), AD-BROWNFIELD-1**

O repositório mistura OpenAPI gerado e controllers manuais (com remoção de stubs pelo `maven-antrun-plugin`). A spine não diz qual vale para `wallets`, `ledger` e importação, nem o formato de paginação, filtro (FR-6.2) e edição em lote. Backend e app podem divergir.

**Correção:** uma linha de convenção para a origem do contrato e a paginação.

### M5 — Planos: o que é "pago" e o que o gratuito pode mover
**AD-22 (l.313), AD-9 (l.82-84); FR-2.9 a FR-2.11**

- `CommercialPlan` tem `FOUNDER_LIFETIME`, `PRO_TRIAL` e `FREE`. A spine não mapeia quais são pagos nem trata a expiração do trial.
- A proibição de mover lançamentos de carteira somente leitura para a padrão (FR-2.11) não está na AD-9 "Mudar de carteira", nem a exceção do vínculo vazio.

**Correção:** um predicado único de plano em `common` e a proibição explícita.

### M6 — Operação: dimensões em silêncio
**AD-24**

Não há decisão, adiamento ou pergunta aberta sobre:

- detecção de rotina que não rodou ou não terminou antes do pregão (NFR-2) e de atraso do consumidor `ledger` (NFR-1);
- réplicas e concorrência do `valuation-service` frente ao NFR-1 (hoje 1 réplica);
- backup recorrente do MySQL (só há o backup do rollout);
- retenção de `import_session_rows`, `push_dispatches`, `ledger_notices` e da tabela de `eventId`.

**Correção:** decidir ou listar em Deferred, com gatilho.

### M7 — FR-4.12 por carteira contra casamento por corretora
**AD-14 (l.193, l.195); FR-4.12**

A FR-4.12 considera compatível o manual com mesmo ativo, carteira, CPF e data de pagamento. A `payment_key` usa corretora. Um manual lançado com outra corretora da mesma carteira gera o automático e não avisa nada, o que o PRD proíbe.

**Correção:** emendar a FR-4.12 ou acrescentar o aviso por carteira.

### M8 — A spine virou especificação de implementação
**Geral (AD-9 l.74-106, AD-14 l.161-204, AD-16 l.228-230, AD-17, AD-21, AD-24)**

São ~76 KB para um documento que deveria ser um contrato de invariantes. O pai tem 29 KB, e o PRD, 35 KB. Há conteúdo de história:

- sequência de changesets e nomes de índices (AD-9, AD-17);
- tabela de consumidores de `trades`;
- vetores numéricos de teste (AD-16);
- candidatos do spike (AD-17);
- história de upgrade do Firebase (AD-20);
- procedimento de hotfix (AD-24).

Os parágrafos longos com exceções encadeadas (vínculo, vínculo vazio, plano) são onde um implementador vai divergir, e cada emenda aumenta o risco de contradição.

**Correção:** manter em cada AD a invariante e o "Prevents", e mover mecânica, DDL, casos de teste e planos de rollout para um companion (`implementation-notes.md`) referenciado por AD. Quebrar a AD-9 (livro, vínculo de carteira, identidades, titular, aposentadoria de `trades`) e a AD-14.

## Low

- **L1 — AD-9 (l.81):** "O vínculo não é apagado enquanto existir" não faz sentido. Provavelmente é "enquanto existir qualquer linha da posição". Corrigir e dizer quando pode ser apagado.
- **L2 — AD-9 (l.78):** `broker_id` não é declarado NOT NULL, mas é parte de chaves e a FR-2.2 o exige.
- **L3 — Structural Seed (l.374-406):** o ERD omite `ledger_matches`, `realized_gains`, `pending_fractions`, `announcement_source_presence` e as ligações de `brokers`/`assets` com `broker_position_wallets`. A relação `ledger_entries ||--o| event_applications` e as demais seguem coerentes.
- **L4 — AD-12 (l.145):** a chave de `CotacoesAtualizadas` em `market-events` não está definida (a tabela só trata `asset_id` e vencimentos por data).
- **L5 — Herança:** as escalas `NUMERIC(24,8)`/`(24,10)` e `CHAR(36)` divergem das convenções do pai sem registro como emenda. `X-Correlation-ID` (pai) não aparece no envelope Kafka.
- **L6 — FR-2.5:** a declaração de autorização para o CPF de outro adulto não tem onde ser persistida na arquitetura.
- **L7 — Deferred (l.457):** "TWR por CPF/tag" adiado convive com a FR-7.3 (agrupar painel por CPF/tag). Dizer que esses agrupamentos mostram só valor e renda, sem rentabilidade.
