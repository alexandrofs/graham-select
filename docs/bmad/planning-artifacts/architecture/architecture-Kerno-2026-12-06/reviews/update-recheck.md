# Rechecagem do Update da spine (2026-12-06)

- **Alvo:** `../ARCHITECTURE-SPINE.md`, nos trechos alterados: AD-9 (corretora e ativo), AD-10, AD-11, AD-12, AD-13, AD-14 (`origin_event_key`), AD-18, AD-20, AD-21, AD-25 (nova), Stack (firebase), ER e Deferred.
- **Referência:** `validation-report-2026-12-06.md`, com os achados-alvo C4, C6, A1, A2, A6, A7 e A8.
- **Fora do escopo:** C1, C2, C3, C5, A3, A4 e A5, que são questões abertas de propósito.
- **Modo:** revisão adversarial, sem alterar a spine.

## Veredito

O Update fecha os dois pontos estruturais pedidos:

- **Serialização por usuário:** a AD-25 cria a trava, e a AD-13 compara a versão antes da escrita.
- **Dono do desfazer:** a AD-18 passa o desfazer para o `api`, de forma síncrona.

O Firebase também está corrigido. **A spine ainda não está pronta para virar épicos**, mesmo sem contar as questões abertas, por três motivos:

1. A `origin_event_key` é nula para proventos importados, que não trazem data-com. A supressão por linha travada e a lápide ficam sem efeito justamente no caso que a A1 queria fechar.
2. O push semanal não limita `payment_date` por baixo. Automáticos novos com data antiga entram como renda da semana, o que reabre a A7.
3. A fusão de corretoras reescreve linhas `AUTOMATICO` pelo `api`, o que viola a AD-11, e deixa a `origin_event_key` imutável apontando para a corretora antiga.

Os demais achados são médios ou baixos, de fechamento simples.

## Status por alvo

| Alvo | Status | Comentário |
| --- | --- | --- |
| C4: expurgo × replay | **Parcial** | Todos os escritores travam a mesma linha (AD-25), o tombstone é lido com `FOR SHARE` e o expurgo por CPF incrementa `ledger_version`. Três lacunas: o expurgo por CPF não grava `ledger_pending` (N3); o `AccountDeletionIT` roda em H2, que não reproduz o lock do InnoDB (N5); e o conjunto de contas do CPF é lido antes da trava (N10). |
| C6: versões do Firebase | **Fechado** | A Stack traz 17.0.1 / >=5.1.0 <5.2.0 / 7.0.1, e a Deferred registra o upgrade para Dart 3.12. Fica uma observação (N14). |
| A1: replay desfaz edição/exclusão | **Parcial** | `origin_event_key` imutável, lápide e upsert condicional estão fixados. Não funcionam para provento `IMPORTADO` sem data-com (N1) nem depois de uma fusão de corretoras (N2). |
| A2: serialização por usuário | **Fechado** (com ressalva) | A Rule cobre a trava, a versão que o motor não incrementa, as pendências em linhas, a contagem de duplicatas sob a trava, o `eventId` novo a cada republicação e os donos por coluna. Ressalvas: a corrida do `FAILED` (N6) e a linha de trava ausente durante o rollout (N7). |
| A6: desfazer importação | **Parcial** | O `api` desfaz de forma síncrona e a sessão B3 ganhou estado. Mas só a Kinvo grava `import_session_rows`, então o desfazer não restaura as linhas B3 e Open Finance ignoradas por duplicata (N8). Uma linha B3 reprocessada da DLQ é descartada em silêncio (N11). |
| A7: push semanal | **Parcial** | A chave por anúncio e os itens por push estão fixados, e `IMPORTADO` fica fora. Mas não há limite inferior de data, e as linhas `IMPORTADO` convertidas em `AUTOMATICO` entram no push (N4). |
| A8: identidade de corretora e ativo | **Parcial** | Os resolvers únicos, os aliases e `user_assets` estão fixados. A fusão de corretoras contradiz a AD-11 e a AD-14 (N2), e o tipo de `asset_id` é polimórfico e indefinido (N12). |

## Achados novos

### N1. Provento importado sem data-com fica sem chave de origem · **Alto** · AD-11 × AD-14 × FR-4.8/4.9

**O que diverge.**
- A AD-14 define `origin_event_key` como cópia da `event_key`, que inclui a data-com.
- A FR-4.9 diz que provento importado não traz data-com, então para ele a `event_key` e a `origin_event_key` são nulas. A AD-14 diz que as partes da chave são NOT NULL "quando a chave se aplica", e aqui a chave simplesmente não se aplica.
- A AD-11 suprime o automático por `origin_event_key` de linha travada.
- A AD-14 manda deduplicar importado × automático pela `event_key` corrente "entre linhas não travadas".

**Resultado.** O usuário edita ou exclui um provento importado depois do corte, o que gera uma lápide, e a linha fica travada. A dedupe deixa de enxergar essa linha, porque ela está travada. A supressão também não a pega, porque a chave de origem é nula. O motor então cria o automático, e a renda conta em dobro. A FR-4.7 (substituição do importado) também não tem chave para casar, já que a `payment_key` não aparece em nenhuma regra de dedupe ou supressão.

**Par divergente.** O `api` cumpre a AD-11 (trava a linha) e o motor cumpre a AD-14 (cria o automático porque a chave de origem não existe). Os dois seguem as regras ao pé da letra e mesmo assim divergem.

**Correção.**
1. Acrescentar `origin_payment_key`, imutável e gravada na criação.
2. Fixar que, para proventos, a dedupe importado × automático, a FR-4.7 e a supressão por linha travada ou lápide usam a `payment_key` sempre que a linha não tiver data-com. O motor suprime quando o automático bate com uma linha travada por `origin_event_key` **ou** por `origin_payment_key`.

Isso não depende da composição das chaves, que continua aberta na C1.

### N2. A fusão de corretoras viola a AD-11 e invalida a `origin_event_key` · **Alto** · AD-9 × AD-11 × AD-14

**O que diverge.** "Fundir corretoras reaponta `broker_id`" faz o `api` reescrever linhas `AUTOMATICO` não travadas, e a AD-11 diz que o motor é o único escritor delas. Essa exceção não está listada.

**Resultado.**
- A `event_key` (coluna VIRTUAL) muda, mas a `origin_event_key` imutável continua com a corretora antiga.
- No replay seguinte, o automático existente não casa com a chave recalculada. O motor apaga a linha e cria outra, com id novo e `created_at` novo, o que dispara um novo push (N4).
- As linhas travadas e as lápides com a corretora antiga deixam de suprimir, e o automático volta.
- Um importador que resolveu o alias antigo antes da fusão pode gravar o `broker_id` antigo depois que a fusão enumerou os usuários. Isso é uma leitura fantasma.

**Correção.**
1. Declarar a fusão como exceção explícita da AD-11 e da imutabilidade da AD-14.
2. Executar a fusão em duas etapas:
   - Primeiro, uma transação global reaponta o alias para a corretora sobrevivente, e o `BrokerResolverPort` passa a resolver só para ela.
   - Depois, um job percorre os usuários afetados, um por vez sob a AD-25, e reescreve `broker_id` **e** `origin_event_key`/`origin_payment_key`.
3. Alternativa: compor as chaves com a corretora canônica resolvida via alias, e não com o `broker_id` gravado.

### N3. O expurgo por CPF muda a versão sem gravar pendência · **Médio** · AD-21 × AD-13

**O que diverge.** A AD-21 incrementa `ledger_version` e publica `CpfExpurgado`, mas não diz que grava `ledger_pending`. A AD-13 diz que o motor lê o trabalho do banco, nunca da mensagem.

**Resultado.** Sem pendência, o motor não recalcula as cotas por carteira (`wallet_quota_daily`), que misturam o CPF expurgado com os outros. A regra para avançar `projected_version` sem pendência também não está definida, então o app pode ficar em `recalculating` indefinidamente ou com a cota velha.

**Correção.** O expurgo por CPF insere, na mesma transação, uma pendência para cada ativo do CPF em cada conta (D = data mais antiga) e marca `PENDING`. Fixar também que o motor, sem pendência, apenas iguala `projected_version` sob a trava.

### N4. O push semanal não tem janela por data · **Alto** · AD-20 × AD-11 (FR-4.7) × AD-10 · reabre a A7

**O que diverge.** O critério da AD-20 é "criadas depois do push anterior e `payment_date` ≤ sexta", sem limite inferior. Por isso entram no push:
- os automáticos que a FR-4.7 cria ao substituir um `IMPORTADO` (delete + insert gera uma linha nova com data antiga). Isso contorna a regra "IMPORTADO nunca entra";
- os automáticos retroativos criados por uma edição no passado (FR-4.6);
- todos os automáticos do primeiro replay de usuários migrados;
- no primeiro push de um usuário sem push anterior, todo o histórico.

A AD-20 também não exclui AMORTIZACAO e RESTITUICAO_CAPITAL, que a FR-4.11 proíbe no push semanal.

**Correção.**
1. Exigir `payment_date` dentro da semana do push: (sexta anterior, sexta], no calendário B3.
2. Excluir os tipos da FR-4.11 e as lápides.
3. Uma linha que substitui um `IMPORTADO` herda o carimbo "já histórico" e não entra.
4. Sem push anterior, a janela é só a semana corrente.

### N5. Deadlock entre expurgos e teste de concorrência em H2 · **Médio** · AD-25 × AD-21

**Deadlock.** A AD-25 manda todo escritor, os expurgos inclusive, ler o tombstone com `FOR SHARE` depois da trava. Em REPEATABLE READ, o InnoDB trava o intervalo do índice `uq_purged_subjects_type_id` quando o tombstone não existe. Dois expurgos de contas disjuntas (que não se serializam pela trava de usuário) seguram esse lock de intervalo compartilhado e depois inserem o próprio tombstone. Cada inserção espera o lock do outro, e o resultado é um deadlock clássico (S-gap × insert intention). O expurgo é síncrono no REST, então o usuário recebe erro.

**Teste.** A AD-21 confia a prova ao `AccountDeletionIT`, que roda em H2 (AGENTS.md). O H2 não tem lock de intervalo nem a semântica de `FOR SHARE` do InnoDB.

**Correção.**
1. Os expurgos não fazem o `FOR SHARE`: só gravam o tombstone.
2. Toda transação sob a AD-25 tem retry em deadlock.
3. Os cenários de concorrência do `AccountDeletionIT` passam a rodar em MySQL com Testcontainers, como as chaves da AD-14.

### N6. `FAILED` tardio sobrescreve `OK` · **Médio** · AD-13

**O que diverge.**
1. O consumidor de `ledger-dlq` marca `FAILED` sem nenhuma guarda.
2. Uma mensagem de uma versão antiga cai na DLQ.
3. Enquanto isso, um replay mais novo conclui e marca `OK`.
4. O `FAILED` chega depois.

O app mostra "falhou" com a projeção em dia, e o "Tentar de novo" vira ruído.

**Correção.** O consumidor de `ledger-dlq` marca `FAILED` sob a AD-25 e só se `projected_version < ledger_version`.

### N7. A linha de trava pode não existir durante o rollout · **Médio** · AD-25 × AD-24 × AD-9

**O que diverge.** A AD-25 trata a linha `user_ledger_state` ausente como conta expurgada: o escritor descarta o trabalho. Mas ela admite que a linha seja criada "na migração". A AD-9 e a AD-24 põem o `api` com a leitura nova no ar **antes** do job de migração. Entre o deploy e o job, os lançamentos dos usuários existentes seriam descartados em silêncio.

**Correção.**
1. Criar as linhas `user_ledger_state` no próprio changelog, com `INSERT … SELECT FROM users`, de forma idempotente.
2. Criar a linha na mesma transação do `OAuth2UserProvisioningConverter`.
3. Linha ausente devolve erro explícito, não um descarte silencioso.

### N8. Desfazer não restaura as linhas B3 e Open Finance ignoradas · **Médio** · AD-18

**O que diverge.** O desfazer reinsere a partir de `import_session_rows`, mas a regra só manda a Kinvo gravar essas linhas. A dedupe vale também para B3 e Open Finance. Exemplo: uma sessão B3 posterior ignorou linhas que casavam com a Kinvo. Ao desfazer a Kinvo, essas linhas se perdem.

O desfazer também não diz o que fazer quando a sessão posterior já foi desfeita.

**Correção.** Toda fonte grava em `import_session_rows` as linhas ignoradas por duplicata. A reinserção pula sessões `DESFEITA` e recontra a multiplicidade sob a trava.

### N9. `push_dispatch_items` referencia linhas que o motor apaga · **Médio** · AD-20 × AD-11 × AD-14

**O que diverge.** O motor apaga automáticos não travados quando eles deixam de valer, por cancelamento ou por posição zerada na data-com. O usuário também apaga linhas `MANUAL` fisicamente.

**Resultado.** Com FK RESTRICT, a escrita do replay falha e a pendência vira `FAILED`. Com CASCADE, o deep link `kerno://renda/push/<id>` muda de conteúdo. A linha recriada depois ganha id novo e é notificada de novo.

**Correção.** `push_dispatch_items` guarda um retrato do item (ativo, tipo, valor, data) mais `ledger_entry_id` anulável (`ON DELETE SET NULL`), e a regra "nenhuma linha em dois pushes" passa a usar `origin_event_key`/`origin_payment_key`, e não o id.

### N10. Conjunto de contas do CPF lido antes da trava · **Baixo** · AD-21 × AD-25

**O que diverge.** O expurgo por CPF precisa enumerar as contas com aquele CPF antes de travá-las. Uma conta que cadastre o mesmo CPF entre a enumeração e o commit fica fora do expurgo.

**Correção.** Enumerar com leitura travante em `family_profiles` (por `cpf_digits`) e reenumerar depois de adquirir as travas. Se o conjunto cresceu, abortar e repetir.

### N11. Linha B3 reprocessada da DLQ é descartada · **Baixo** · AD-18

**O que diverge.** A sessão vira `CONCLUIDA` quando as linhas foram gravadas **ou foram para a DLQ**. Um reprocessamento posterior acha a sessão fora de `RECEBENDO` e descarta a linha sem aviso.

**Correção.** Aceitar a linha reprocessada da DLQ em `CONCLUIDA`, ou abrir uma sessão-filha, e registrar `ledger_notices` quando ela for descartada.

### N12. Tipo de `asset_id` indefinido · **Baixo** · AD-9 × AD-10 × AD-17

**O que diverge.** O `asset_id` de renda variável é o ticker, e o de renda fixa é o id de `user_assets`. O ER não tem um catálogo global de ativos. A coluna fica polimórfica, sem FK. O fan-out por ticker e a `ledger_pending.asset_id` podem usar representações diferentes. Uma troca de ticker quebra a identidade do ativo.

**Correção.** Fixar uma representação única: um `assets` global com id, mais `user_assets` como subtipo, ou um prefixo tipado. Tratar a troca de ticker via alias.

### N13. I/O externo e criação global sob a trava · **Baixo** · AD-25 × AD-20 × AD-9

**O que diverge.**
- A Rule não proíbe o envio FCM dentro da transação travada.
- A criação de `brokers`/`broker_aliases` (globais) para um alias desconhecido acontece dentro da trava de um usuário. Duas importações com aliases novos em ordens diferentes podem se bloquear em lock de intervalo.

**Correção.**
1. Commitar `push_dispatches` e enviar o push fora da trava.
2. Resolver ou criar a corretora numa transação própria **antes** de pegar a trava do usuário.

### N14. Observação sobre a Stack · **Baixo**

**O que diverge.** O `pubspec.yaml` atual usa `firebase_core ^3.11.0` e `firebase_auth ^5.4.4`. Ir para 5.1 / 7.0.1 são dois saltos de major no login Google existente. A spine não registra esse impacto, que não é do escopo dela.

**Correção.** Abrir uma história própria de upgrade do Firebase, com regressão de login.

## Contradições verificadas sem achado

- **AD-25 × AD-13 (motor calcula fora da trava):** são coerentes. As duas fixam o cálculo sem trava e a escrita sob a trava, condicionada a `ledger_version`.
  - Recomenda-se só que a leitura de versão, pendências e livro aconteça num único snapshot READ ONLY.
  - A pré-validação de venda em lote (Kinvo) roda o replay dentro da trava, o que é aceitável porque a trava é por usuário.
- **AD-11 × AD-21:** o expurgo é exceção explícita nas duas.
- **Donos de `user_ledger_state`:** são consistentes, exceto pela N6. A criação e a remoção da linha também ficam sem dono listado na AD-13, embora a AD-25 e a AD-21 as cubram.
- **Ordem de trava:** sempre crescente por `user_id`, sem ciclo entre contas. O único ciclo encontrado é o da N5, que acontece em `purged_subjects`.
