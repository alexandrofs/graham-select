---
title: "Reconciliação — ARCHITECTURE-SPINE (Kerno 2026-12-06) × PRD, addendum e UX"
created: 2026-12-06
reviewed: docs/bmad/planning-artifacts/architecture/architecture-Kerno-2026-12-06/ARCHITECTURE-SPINE.md
inputs:
  - docs/bmad/planning-artifacts/prds/prd-Kerno-2026-12-05/prd.md
  - docs/bmad/planning-artifacts/prds/prd-Kerno-2026-12-05/addendum.md
  - docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/EXPERIENCE.md
  - docs/bmad/planning-artifacts/architecture/architecture-graham-select-2026-11-21/ARCHITECTURE-SPINE.md (pai, para os ADs herdados)
verdict: "Não pronta para histórias — 4 lacunas críticas e 8 altas"
---

# Reconciliação da spine com as entradas

## Veredito

A spine cobre bem o núcleo (livro único, replay único, dono por origem, partição por usuário, outbox com `recalc_pending_from`, agenda única, LGPD, planos, métricas pelo domínio). Do addendum, M8, M9, B2, telemetria, push nativo e migração foram decididos. Mas sobraram lacunas em que dois construtores **vão** divergir, e alguns pontos em que a spine contradiz o PRD, o addendum ou a própria regra de dono. Os mais graves: push duplicado por pod, a semana do push que perde os pagamentos de sexta (M4), a chave de evento incompatível com `broker_id` e com proventos importados sem data-com, e os leitores e escritores legados de `trades` (IR/ganho de capital, Open Finance) sem destino.

**Não está pronta para quebrar em histórias.** Ajustar as lacunas críticas e altas antes. Nenhuma exige mudar o paradigma.

Escala: **crítica** = bug garantido ou violação de requisito explícito se seguido ao pé da letra; **alta** = dois construtores divergem em algo que afeta número, dado de usuário ou LGPD; **média** = divergência provável, de impacto localizado.

---

## Críticas

### C1 — Push de evento corporativo enviado por todos os pods (AD-12 × AD-20)

- **Entrada:** FR-5.8 / FR-8.4 (um push após ajustar posições); UX UJ-5 ("recebe o push").
- **Spine:** AD-12 define o consumo de `portfolio` pelo `api` "em broadcast (um consumer group por pod)", para o SSE. AD-20 dispara o push de evento "ao consumir `PosicoesRecalculadas` com causa evento corporativo".
- **Problema:** com N pods, cada pod consome a mensagem e envia o push → N pushes por evento. Além disso, AD-10 declara o replay idempotente e reprocessável: reprocessar ou republicar via varredor (AD-13) gera novo `PosicoesRecalculadas` com a mesma causa → push repetido. E a coalescência pelo menor D (AD-10) funde causas de vários comandos: se a causa "evento corporativo" não for agregada, o push some.
- **Também em aberto:** quais causas disparam push. A UX diz que "Ajustado pela agenda" (correção/cancelamento, FR-4.14) **não gera push**, e um replay disparado por edição do usuário regenera o automático do evento sem ser evento novo.
- **Sugestão:** separar o consumo de push (consumer group único, compartilhado entre os pods) do broadcast de SSE. Deduplicar o push por (usuário, chave de evento) numa tabela de envios, que também entra no expurgo (AD-21). O payload de `PosicoesRecalculadas` carrega a lista de causas agregadas, com "evento aplicado pela primeira vez" distinto de "regenerado" e "corrigido".

### C2 — Semana do push por data de pagamento perde os pagamentos de sexta (M4)

- **Entrada:** addendum M4: "pagamentos de sexta lançados no sábado entram no push da semana seguinte". FR-4.4: automático até D+1 útil. FR-8.1: sexta 18h.
- **Spine:** AD-15: "A 'semana' do push é sábado a sexta pela **data de pagamento**".
- **Contradição:** um provento pago na sexta tem data de pagamento dentro da semana sáb–sex que **já** foi notificada na sexta 18h. No push seguinte, a janela é a próxima sáb–sex, e esse pagamento fica fora dela. Resultado: o pagamento nunca entra em push nenhum, o oposto do que o addendum pede. O mesmo vale para pagamentos de quinta lançados na sexta depois das 18h.
- **Ligada a C2 (alta, mesma raiz):** a spine não diz **quando** a linha automática nasce. Se o replay só cria linhas com `payment_date ≤ hoje`, nada dispara a criação no dia do pagamento: a fan-out só acontece quando a agenda muda (anunciado/corrigido/cancelado), em geral semanas antes. Se o replay cria linhas com pagamento futuro, então "renda recebida", TWR e o push precisam filtrar `payment_date ≤ hoje`, e a UX "Próximos proventos" passa a ler do livro. Os dois caminhos são incompatíveis, e a spine não escolhe.
- **Sugestão:** decidir explicitamente (a) se automáticos com pagamento futuro existem no livro ou se há um gatilho diário "pagamentos de hoje" (fan-out da agenda por `payment_date`); (b) a regra da semana do push: pela data em que o lançamento entrou no livro (`created_at` do automático) ou com uma janela que inclua os pagamentos de sexta, coerente com o M4.

### C3 — Chave de evento incompatível com `broker_id` e com proventos importados sem data-com

- **Entrada:** FR-4.9 (chave = ativo + tipo + data-com + carteira + CPF; para importados sem data-com, a correspondência usa ativo + tipo + carteira + CPF + **data de pagamento**). FR-5.2 (evento calculado por CPF + **corretora**). FR-2.2 (todo lançamento tem corretora).
- **Spine:** AD-9 exige `broker_id` em toda linha. AD-14: a chave é "coluna gerada com índice único, nula para `MANUAL`", então o banco impede duas linhas automáticas ou importadas com a mesma chave.
- **Problemas:**
  1. Um CPF com o mesmo ativo em duas corretoras dentro da mesma carteira gera duas linhas de evento (uma por CPF + corretora, FR-5.2) com a **mesma chave**, que não contém a corretora → violação do índice único. Se o construtor gerar uma linha só, qual `broker_id` ela leva? Para o provento rateado por combinação (carteira + CPF + ativo, que também não tem corretora), o `broker_id` da linha automática fica indefinido.
  2. Provento `IMPORTADO` não tem data-com. A coluna gerada fica nula (ou usa a data de pagamento?), e o índice único não protege o SM-2 (zero duplicatas importado × automático). A chave alternativa da FR-4.9 não aparece na spine.
- **Sugestão:** definir na spine se a corretora entra na chave (ou se automáticos são por CPF + corretora + carteira); definir a regra da chave para importados sem data-com (chave alternativa por data de pagamento, com o índice e a verificação no replay); definir o `broker_id` das linhas automáticas.

### C4 — Leitores e escritores legados de `trades` sem destino (ganho de capital brownfield, Open Finance)

- **Entrada:** addendum: "Ganho de capital: confirmar a funcionalidade existente (brownfield) e adequá-la à combinação carteira + CPF + ativo (FR-2.4)". FR-2.13: preço médio fiscal por CPF fica para o backlog de IR.
- **Spine:** AD-9: "`trades` é aposentada … nenhum código novo lê ou grava `trades`". AD-10 lista ganho de capital como projeção. Nada sobre o código existente.
- **Realidade do código:** leem ou gravam via `TradePort`: `GetTaxMonthlyCapitalGainsUseCase`, `GetTaxAssetDeclarationReportUseCase`, `GetTaxAvailableYearsUseCase` (DARF/IR por CPF, hoje em produção), `GetCustodyPositionsUseCase`, `GetPortfolioSummaryUseCase`, `GetPortfolioEvolutionUseCase`, os use cases de trade manual (com `ManualTradeAuditPort`), `AdminTickerService`, `CustodyTickerRepositoryImpl` (alimenta "ativos que algum usuário possui", base da FR-5.1) e **`SyncOpenFinanceConnectionUseCase`**, um terceiro caminho de escrita que a spine nem cita.
- **Problema:** o item do addendum não foi decidido nem adiado. Aposentar `trades` quebra o IR/DARF existente, e o ganho de capital "por combinação" (FR-2.4) convive com um ganho fiscal por CPF que já existe e a FR-2.13 manda não exibir. Open Finance gravando no livro precisa de uma origem (`IMPORTADO` sem `import_session_id`?), de um dono (AD-11) e de uma regra de duplicata.
- **Sugestão:** decidir o destino de cada leitor (migrar para o livro ou para a projeção, ou desligar a feature fiscal neste ciclo) e do Open Finance (origem, sessão, dedupe). Registrar em Deferred o que ficar de fora.

---

## Altas

### A1 — Corrida entre a trava do usuário e o motor (AD-11) viola "o usuário tem a última palavra"

- **Entrada:** Princípio 1; FR-4.8 (o recálculo nunca altera linha travada).
- **Spine:** o `api` grava a trava fora da serialização por partição; o motor apaga automáticos não travados ≥ D e substitui `IMPORTADO` não travado (FR-4.7).
- **Problema:** o motor lê a linha como não travada, o usuário a edita (trava) e o motor a apaga ou substitui → a edição se perde. O caso inverso: o usuário edita um automático que o replay acabou de apagar (404 ou ressurreição). A partição por usuário serializa os **comandos**, não as escritas REST do `api`.
- **Sugestão:** concorrência otimista (`version`) ou `SELECT … FOR UPDATE` por linha/usuário entre o `api` e o motor; o motor reverifica a trava na mesma transação do delete. Definir o comportamento do `api` quando a linha some (409 + reabrir).

### A2 — `INCONSISTENTE` e "ajustado pela agenda": o motor grava em linhas do `api`, e o efeito na posição é indefinido

- **Spine:** AD-14: venda acima da posição detectada no replay "marca a linha `INCONSISTENTE`". Mas AD-11 faz do `api` o único escritor de linhas `MANUAL`/`IMPORTADO`: contradição interna. A spine também não diz o que o replay faz com a posição (ignora a venda? zera? deixa negativa?). O NFR-3 exige estado explícito, e o resultado precisa ser determinístico para o dry-run e para o motor.
- **UX:** "Ajustado pela agenda" mostra "Valor anterior R$ 418,00 → R$ 405,20 · motivo …" e "Cancelado pela empresa" na linha. Como o replay apaga e regenera automáticos ≥ D a cada execução, o valor anterior e o motivo se perdem, e um provento cancelado não tem linha onde mostrar o estado.
- **Sugestão:** separar o estado do replay (inconsistências, ajustes da agenda) numa tabela de **avisos** de dono único (o motor), ligada à chave de evento ou ao id da linha. Fixar a semântica da venda inconsistente na posição. Ver A3.

### A3 — Avisos e pendências sem modelo, dono nem expurgo

- **Entrada:** FR-1.14 e FR-4.12 (possível duplicata, o usuário decide), FR-4.14 (avisa o usuário), FR-6.6; UX: banners com contagem, "fecha só quando resolvidos; não reaparece para itens já vistos", badge em Lançamentos.
- **Spine:** só cita "avisos" em AD-23 e "pendências de RF" em AD-21. Não há tabela de avisos nem de decisões de duplicata ("manter ambos / descartar") que sobreviva ao replay, nem dono. A decisão "manter ambos" precisa impedir que o próximo replay reabra o aviso. A tabela também não está na lista de expurgo da AD-21.
- **Agravante:** automáticos regenerados a cada replay ganham **novos ids** (e novo `created_at`), então avisos, "itens já vistos", seleção na UI, o deep link "lançamento do evento no topo" (UJ-5) e a medição do SM-3 (pontualidade D+1, AD-23) perdem a referência.
- **Sugestão:** AD próprio para avisos (tipos, chave estável, dono, estado resolvido, expurgo) e uma regra de identidade estável para automáticos (id derivado da chave de evento, ou upsert por chave em vez de delete + insert).

### A4 — Estado da sessão de importação com N pods, e "desfazer" que precisa das linhas descartadas

- **Entrada:** FR-1.11: desfazer "reavalia as importações posteriores que deixaram de importar linhas por duplicata com ela". NFR-7/M9: xlsx descartado após o processamento. SM-5 (< 30 min do upload à confirmação). UX: "sair da tela não cancela", e "+ Nova carteira/Novo titular" voltam "com a prévia intacta".
- **Spine:** AD-18: arquivo "em memória ou em temporário durante a sessão", descartado na confirmação ou na expiração; estado da prévia em `import_sessions`.
- **Problemas:**
  1. O `api` tem N pods (diagrama de deploy). Arquivo ou linhas parseadas em memória ou em disco local de um pod não sobrevivem a um request roteado para outro pod. Um construtor guarda as linhas em memória e quebra; outro as persiste.
  2. Reavaliar importações posteriores depois de um desfazer exige as linhas puladas por duplicata daquelas sessões, mas o arquivo já foi descartado. Sem persistir essas linhas, a FR-1.11 é inimplementável.
  3. TTL da sessão não definido (precisa cobrir ≥ 30 min de SM-5 e a navegação para criar carteira/titular).
- **Sugestão:** fixar que as linhas parseadas (não o xlsx) vivem no banco (`import_session_rows`), com TTL e limpeza por ShedLock; as linhas puladas por duplicata ficam retidas enquanto a sessão existir; tudo no expurgo. Deixar explícito que "xlsx descartado" ≠ "linhas normalizadas retidas" (texto para NFR-7/LGPD).

### A5 — Falha do replay: `recalculating: true` para sempre

- **Entrada:** UX UJ-3: "Falha no recálculo → erro local com 'Tentar de novo'; a edição salva não se perde".
- **Spine:** AD-12 manda o comando para `ledger-dlq`; AD-13 mantém `recalc_pending_from` até o motor concluir, e o varredor republica pendências antigas.
- **Problema:** um comando venenoso (bug de domínio, dado inválido) fica em loop varredor → DLQ, e a UI mostra "Recalculando…" indefinidamente. Não há estado `falhou`, nem tentativa máxima, nem endpoint de "Tentar de novo", nem alerta ao time.
- **Sugestão:** `user_ledger_state` com estado (`PENDENTE`/`FALHOU`, tentativas, último erro técnico sem PII), limite de republicação, exposição na leitura (`recalcFailed`) e um endpoint de retry.

### A6 — Lançamento manual de evento corporativo sem carteira (FR-5.6 × AD-9)

- **Entrada:** FR-5.6: o evento manual é informado por CPF + corretora e "vale para todas as carteiras daquele CPF + corretora que tinham o ativo na data-com".
- **Spine:** AD-9 exige `wallet_id` em toda linha; a chave de evento inclui a carteira e é nula para `MANUAL`.
- **Problema:** uma linha com qual `wallet_id`? Ou o `api` expande em N linhas, uma por carteira, e aí editar ou excluir uma delas desalinha as outras? Ou o motor expande (e o dono vira o motor, contra AD-11)? A duplicata manual × automático (FR-5.7 → FR-4.12) também depende dessa forma.
- **Sugestão:** decidir a forma: `wallet_id` anulável só para eventos manuais, com rateio no replay, ou expansão pelo `api` com um `group_id`.

### A7 — Painel por titular, por tag e "Todas as carteiras": TWR sem série

- **Entrada:** FR-7.3 (agrupar o painel por carteira, CPF ou tag); FR-7.1 (desempenho); UX Início (TWR do patrimônio total, "Diferença vs CDI", benchmarks CDI e Ibovespa com fonte e período).
- **Spine:** AD-10 e AD-19 só preveem a "série diária de cota **por carteira**".
- **Problema:** o TWR de um titular, de uma tag ou do patrimônio total não sai da soma das cotas das carteiras; precisa de série própria ou de cálculo on-read com fluxo de caixa por grupo. Dois construtores divergem (um esconde o desempenho no agrupamento, outro calcula de outro jeito no `api`, contra o "um único motor"). Os benchmarks CDI e Ibovespa trazem uma fonte de dados nova (BCB/B3) que não está na spine nem em Deferred.
- **Sugestão:** decidir as séries de cota (carteira, titular, total; tag = filtro sem TWR?) e a fonte e persistência dos benchmarks, ou registrar como Deferred com o comportamento da UI.

### A8 — Expurgo por CPF e o direito de acesso do titular

- **Entrada:** FR-2.14: o titular pede "a lista dos dados guardados sobre ele **ou** a exclusão"; a exclusão vale "em todas as contas". FR-2.15: o mesmo CPF em várias contas.
- **Spine:** AD-21 trata só a exclusão, como "um comando no `ledger`", tópico com chave `userId`.
- **Problemas:** (1) o expurgo de um CPF cadastrado em K contas exige K comandos (um por `userId`, para manter a ordem por partição), e falta definir quem resolve CPF → contas e como; (2) o relatório de acesso por CPF entre contas não tem caminho (endpoint admin? processo manual?); (3) os registros de declaração (abaixo, M3) e as tabelas de avisos e de envios de push precisam entrar na lista.
- **Sugestão:** explicitar o fan-out CPF → contas e o caminho do relatório de acesso (mesmo que operacional/admin).

---

## Médias

### M1 — NFR-2 (terminar antes do pregão) e SM-3 sem prazo nem monitoração ponta a ponta

AD-17 fixa o início (05h) e o alerta de fonte indisponível, mas a rotina só termina quando a fan-out e os replays assíncronos concluem no `valuation-service`. Não há prazo (abertura às 10h), métrica de conclusão nem alerta de atraso. A UX também pede o status da agenda para o usuário (`sync-status` com "ATRASADA"/"FALHA" e última atualização de cotações e agenda), que exige carimbos expostos por API; a AD-17 só alerta o time.

### M2 — NFR-1: o que é "consolidada" (posições × cotas)

A AD-13 mede até `PosicoesRecalculadas`. A série diária de cota desde o primeiro lançamento (anos de histórico, ~2,2 mil linhas) faz parte do mesmo replay ou é recalculada depois? Se faz parte, o orçamento de 30 s precisa cobri-la; se não, o hero mostra patrimônio consolidado com TWR ainda "recalculando". Definir o escopo do evento e se há dois estágios.

### M3 — Declaração do titular e aceite de termos versionados

A UX exige registrar data/hora UTC e **versão** do texto aceito na declaração de titular adulto ou responsável legal (exibida como "Declaração aceita em dd/mm/aaaa (versão X)") e no aceite de Termos/Política. É um dado de prova LGPD, não previsto na spine, sem tabela, versionamento de textos nem regra de expurgo (se o CPF é expurgado, a prova do consentimento fica?). Dois construtores divergem (coluna em `family_profiles` × tabela de aceites).

### M4 — Contrato do push: deep link, payload e valores na tela bloqueada

FR-8.3 e a UX pedem que o toque abra o "detalhe da renda **desta** semana" (#11) e, no evento, a carteira com o lançamento no topo. A AD-20 não define o payload (rota `go_router`, identificador da semana, `wallet_id`, id ou chave do lançamento — ver A3 sobre ids instáveis) nem o comportamento com o app fechado. A Open Question 4 da UX (valores na tela bloqueada, renda de menores) pode virar preferência "Mostrar valores nas notificações", que mudaria `preferências de push` e o payload. Registrar como Deferred com dono ou decidir.

### M5 — M9 parcialmente endereçado: limites e validação do xlsx

A AD-18 diz "tamanho e tipo limitados" sem valores nem método. O xlsx é um ZIP: falta a proteção contra zip bomb e expansão (limites de inflate/entradas no parser, p.ex. `ZipSecureFile` do POI), a validação por conteúdo (assinatura ZIP + estrutura OOXML) além da extensão, e um teto de linhas coerente com o NFR-1. Os valores precisam ir para o Helm (AD-BROWNFIELD-4).

### M6 — Pipeline B3 e `profile_migration_cutoff`

A AD-BROWNFIELD-2 faz o pipeline B3 gravar `IMPORTADO`, mas não diz: em que carteira (padrão?), com qual `import_session_id` (a FR-1.11 desfaz por sessão), se uma importação B3 define o corte do CPF (FR-4.5 fala em "primeira importação que trouxe o histórico"), nem se passa pelo dry-run e pela checagem de plano. Também falta o escritor do `profile_migration_cutoff` (o `api` na confirmação; quem o recalcula no desfazer da FR-1.11, o `api` ou o motor?).

### M7 — AD-22: a exceção do somente leitura não está na regra

A FR-2.11 permite, em carteira somente leitura, excluir lançamentos, resolver duplicatas e desfazer importações, mas proíbe mover para a carteira padrão; só a padrão é editável e só com o CPF do titular da conta. A AD-22 diz apenas "limites checados na escrita", sem a matriz de operações permitidas. Construtores divergem (um bloqueia tudo, outro libera tudo).

### M8 — ADs herdados do pai que contradizem a UX nova

A spine herda o AD-3, o AD-4 e o AD-6 do pai sem ressalva, mas a UX 2026-12-06 diverge:
- **AD-3 (IA):** o esquema de saída do pai tem 4 blocos, incluindo `racionalDoPlanoDeAporte` e `pontosFortes`; a UX exige a Kerno IA "só descritiva" do desvio contra a meta, sem sugerir ativo ou classe e sem texto com "Todas as carteiras". O cache por `portfolio_state_hash` também precisa passar a ser por carteira.
- **AD-4 (biometria):** o pai exige desafio biométrico **obrigatório** na abertura; a UX o torna opcional, desligado por padrão.
- **AD-6:** o pai exige alvos de 48 dp e contraste 7:1 (AAA) em números; a UX adota 44 px e AA. A UX também declara que não herda a "escala 2.0x" da identidade antiga, enquanto a spine herda a AD-6 por "escala até 2.0x" (mesmo valor, 200%; só precisa de uma referência única).
Registrar como "Alterado por" (como foi feito com o AD-2) ou alinhar a UX.

### M9 — Offline e cache local no app

A UX define o comportamento offline: último dado em cache com o carimbo "Atualizado …", edição e importação desabilitadas. A spine não diz se o app persiste a projeção localmente, onde (cifrado? relação com o modo privacidade e a biometria do AD-4) nem como limpa o cache no expurgo da conta e no logout. A Open Question 2 da UX ainda está aberta, mas a decisão de persistir dados financeiros no dispositivo é arquitetural.

### M10 — Pré-validação de venda > posição (FR-2.12) com projeção pendente

A AD-14 coloca o dry-run do `CombinationReplayer` no `api` para a pré-validação. Mas não diz contra o quê: a projeção (que pode estar `recalculating`) ou um replay a partir do livro? Com recálculo pendente, a projeção dá falso bloqueio ou falsa liberação; o replay no `api` em toda gravação tem custo. Fixar: o dry-run lê o livro (fonte da verdade) da combinação afetada.

---

## O que foi conferido e está coberto

- **Addendum, "Itens adiados para a arquitetura":** M8 concorrência → AD-10/AD-12 (resta A1); M9 upload → AD-18 (resta M5 e A4); M4 push × D+1 → AD-15 (**contradito**, C2); B2 calendário → AD-15 + `B3CalendarPort` (fonte dos feriados em Deferred, ok); ganho de capital brownfield → **não endereçado** (C4); telemetria → AD-23 (resta a identidade dos automáticos, A3).
- **Push nativo:** AD-20 (resta C1 e M4). **Migração de dados:** AD-9 (de `trades`) e AD-16 (metas por tag), ok; a migração dos dados de `allocation_goals`/`graham_recommendations` para metas por carteira não está explícita, mas é coberta por AD-BROWNFIELD-3 e AD-16.
- NFR-3 (precisão, não finitos), NFR-4 (idempotência por `eventId` + replay determinístico), NFR-5 (cursor intacto + alerta), NFR-6 (origem, trava, sessão), NFR-7 (lista de tabelas; restam A3, A8, M3), FR-2.9..2.11 (AD-22; resta M7), FR-3.x (AD-16), FR-4.10 (líquido), FR-4.13 (BDR fora: implícito na agenda, ok), FR-7.2 "sem cotação" (AD-19).

## Prioridade de ajuste

1. C1, C2, C3, C4: decidir antes de qualquer história de F4, F5, F8 ou da migração de `trades`.
2. A1–A5: entram como regras na AD-11, na AD-13 e numa AD nova de avisos.
3. A6–A8 e as médias: decidir ou mover explicitamente para Deferred com dono.
