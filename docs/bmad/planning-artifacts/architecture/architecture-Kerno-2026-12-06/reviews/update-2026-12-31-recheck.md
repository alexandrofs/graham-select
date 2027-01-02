# Recheck independente do Update 2026-12-31

- **Alvo:** emendas não commitadas da `ARCHITECTURE-SPINE.md` e do PRD (`git diff`), contra os 13 altos de `validation-report-2026-12-08b.md`.
- **Método:** leitura da espinha, do PRD, dos relatórios de origem e conferência pontual em `backend/` e `.github/workflows/`. Nada foi executado. Espinha e PRD não foram alterados.
- **Placar:** 11 fechados, 2 parciais, 0 abertos. 3 problemas altos nas emendas, nenhum crítico.

## Os 13 achados

| # | Achado | Situação | Justificativa |
| --- | --- | --- | --- |
| 1 | Venda antes da compra | Fechado | AD-18 recebe tudo e aplica o conjunto na ordem canônica; a venda recusada vai ao relatório (AD-14) e é reavaliada quando a linha da DLQ chega. |
| 2 | Idempotência por linha | Fechado | Chave única (sessão, `row_no`), `import_row_id` único e estado conferido sob a trava. No código, `row_no` é único por arquivo (`row.getRowNum()` no xlsx, contador global no SINACOR). |
| 3 | Editar e reimportar duplica | Fechado | `source_signature` imutável, casamento por assinatura ou valores correntes, lápide para todo `IMPORTADO`. PRD FR-1.14 alinhado. |
| 4 | Sessão B3 presa | Parcial | Há desfecho terminal e prazo, então não fica presa. Falta o desfecho da linha ilegível (ver A3). |
| 5 | Ordem no mesmo dia | Fechado | Ordem decidida pelo dono, igual na AD-14 e na FR-2.12. Resíduo abaixo de alto: a "data efetiva" da amortização não é dita (presume-se `payment_date`), e o desempate por `created_at`/`id` não está definido para linhas ainda não gravadas (usar `row_no`). |
| 6 | Corretora negativa e mudança sem validação | Parcial | Há compensação e validação ao mover, mas a compensação admite duas leituras (A1) e a validação pode travar a mudança (A2). |
| 7 | Gratuito: venda sem a compra | Fechado | Venda retida na mesma sessão, conforme a decisão do dono; FR-2.11 alinhada. |
| 8 | Substituição do importado | Fechado | Predicado explícito (visível, não travado, pareado, `payment_date` ≥ corte); FR-4.7 alinhada. Resíduo: dizer que CPF sem corte não tem limite inferior também aqui. |
| 9 | Expurgo deixa cota e resumo | Fechado | Carteiras registradas antes de apagar, séries apagadas e recompostas por `COTACAO`. A frase "antes de apagar (passo 4)" está no passo 5; convém movê-la para o 4. |
| 10 | `assets` sem carga e dono | Fechado | Carga a partir de `company`, COTAHIST cria listados, admin é dono da classificação global. |
| 11 | Ninguém cria "Minha carteira" | Fechado | Nasce com `user_ledger_state` (changelog e `OAuth2UserProvisioningConverter`), com `is_default` único e isenta do titular. |
| 12 | CI sem ITs e helm lint | Fechado | A mesma história leva ITs e Helm para o `build.yml` antes de tirar o `push`. Resíduo baixo: a validação do Nginx também só roda no `validate` (o `frontend-ci.yml` não a tem) e não está no parêntese. |
| 13 | Alerta cai no mock | Fechado | Troca o provider no `values.yaml` e o mock em produção registra `ERROR`. O adapter `meta` e os secrets no `deploy.yml` existem. |

## Problemas altos introduzidos

### A1. A compensação entre corretoras tem duas leituras, com corretoras diferentes no resultado (AD-14)

"O replayer abate a falta das corretoras com saldo positivo" não diz se o abatimento é definitivo no momento da venda ou um ajuste sobre o saldo bruto por corretora.

- Sequência: compra 100 em A, venda 100 em B (custódia transferida), compra 100 em B.
- Abatimento definitivo na venda: A = 0, B = 100.
- Saldo bruto compensado na saída: A = 100, B = 0.

As duas cumprem "nenhuma negativa, soma = líquido". Proventos, eventos e frações automáticos saem em corretoras diferentes, o que muda a `payment_key`, o pareamento com o importado (risco de renda em dobro) e o arredondamento das frações.

**Correção mínima:** acrescentar "o abatimento é feito no ponto da venda, na ordem canônica, e é definitivo: o saldo por corretora nunca fica negativo, e uma compra posterior em B soma a partir de zero". Vetor de teste com essa sequência.

### A2. A validação ao mover pode travar a combinação, e a fusão não é coberta (AD-14 × AD-9, FR-6.3/6.8/2.8)

Com 100 compradas em A e vendidas em B na mesma carteira, mover só a posição A deixa a origem em −100, e mover só a B deixa o destino em −100. Ambas respondem 422. A mudança só passa se as duas forem juntas e validadas pelo estado final. A espinha não diz isso: uma história valida posição por posição (a edição em lote da FR-6.8 também falha, e a carteira não pode ser esvaziada para excluir), outra valida o conjunto.

A fusão de corretoras e a união de ativos também movem linhas entre carteiras (`CARTEIRA_MOVIDA`), num job que não pode responder 422, e a regra não diz o que acontece se uma combinação ficar negativa.

**Correção mínima:** "a validação vale sobre o estado final da operação inteira; se falhar, o 422 lista as outras posições na corretora da combinação que precisam ir junto, e o app oferece movê-las. O job de fusão e união não valida: move e deixa o aviso `INCONSISTENTE`."

### A3. `expected_rows` não diz se conta as linhas ilegíveis (AD-18 × FR-1.13, NFR-1)

No código, a linha que o extrator não lê não vira `trade-extracted`: vai para o tópico de DLQ (`ProcessB3FileUseCase.handleExtractionFailure`). Se a história do extrator gravar `expected_rows` como o total do arquivo e a do consumidor contar só os `trade-extracted`, todo arquivo com uma linha ruim só é aplicado quando o prazo vence, e nada aparece na carteira até lá. O `outcome` também não tem valor para essa linha no relatório.

Há ainda uma corrida: hoje o extrator só sabe o total depois de publicar as linhas. Se o último `trade-extracted` for consumido antes de `expected_rows` ser gravado, ninguém dispara a aplicação até o varredor.

**Correção mínima:** "o extrator grava as linhas ilegíveis em `import_session_rows` como `RECUSADA` (motivo), elas contam para `expected_rows`, e a condição de aplicação é verificada tanto na chegada de cada linha quanto na gravação de `expected_rows`." A reaplicação após reprocessamento da DLQ já cobre `RECUSADA`.

## Nota menor no PRD

A FR-2.12 nova diz "coberta pelo saldo da carteira". A carteira pode reunir vários CPFs; o texto deve dizer "da combinação carteira + CPF + ativo", como na AD-14.

## Conferência das correções (A1, A2, A3, FR-2.12)

- **A1: fechado.** Abatimento definitivo no ponto da venda, com o vetor obrigatório.
- **A2: fechado.** Validação sobre o estado final, 422 lista o que mover junto, fusão e união não validam.
- **A3: fechado** (contagem e corrida). Achados 4 e 6 passam a fechados.
- **FR-2.12: fechado.**

**Alto exposto pela correção de A3 (AD-18).** A linha ilegível já ocupa (sessão, `row_no`) como `RECUSADA`, e o reprocessamento da DLQ publica `trade-extracted` com o mesmo `row_no` (`DlqManagementService` preserva `lineNumber` e `correlationId`). Um consumidor que trate a chave repetida como reentrega descarta a linha corrigida, e a DLQ fica `RESOLVED`: a compra some sem aviso. Outro que sobrescreva sempre pode reabrir uma linha `GRAVADA`.

**Correção mínima:** "uma linha com conteúdo substitui a `RECUSADA` por ilegível ou a `NAO_RECEBIDA` do mesmo `row_no`, voltando a `PENDENTE`; nos demais casos a repetição é ignorada."
