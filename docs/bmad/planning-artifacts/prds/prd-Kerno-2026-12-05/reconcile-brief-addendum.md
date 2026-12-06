# Reconciliação: addendum do brief vs. PRD + addendum do PRD

Entrada: `briefs/brief-Kerno-2026-12-05/addendum.md` (panorama competitivo, estrutura do xlsx do Kinvo, notas para PRD/arquitetura).
Comparado com: `prd.md`, `addendum.md` (PRD) e `.memlog.md`. O PRD não foi editado.

## Lacunas

Prioridade: A = pode causar defeito financeiro ou ambiguidade de implementação; M = deveria ser explicitado; B = melhoria.

### L1 (A) Eventos importados podem ser reaplicados pela rotina (FR-5.7 omite o corte da migração)
- **Entrada:** "Estrutura do extrato" > Descrição: o histórico traz `Bonificação X%`, `Desdobramento 1 para N` e `Grupamento N para 1`. Notas para PRD > rotina de consolidação.
- **PRD:** FR-4.5 (a rotina só gera proventos com data-com posterior à migração) vale só para proventos. FR-5.7 manda eventos seguirem "FR-4.6 a FR-4.9 e FR-4.12" e **não cita FR-4.5**. FR-5.1/5.2 não têm corte equivalente.
- **Falta:** nada impede que um desdobramento já importado do Kinvo (origem importado) seja reaplicado pela rotina diária e duplique a quantidade. FR-4.9 só ajuda se o evento for identificado como o mesmo.
- **Correção sugerida:** incluir FR-4.5 na lista de FR-5.7, ou criar um FR-5.x próprio: "a rotina só aplica eventos com data-com posterior à migração; evento importado é a fonte do histórico anterior". Acrescentar o critério de identidade de evento (ativo + tipo + data-com + proporção). **Onde:** PRD.

### L2 (A) Mapeamento das colunas de valor do xlsx não está definido
- **Entrada:** colunas Valor, Quantidade, Custo (raro), Câmbio (vazio), Valor Total, Conexão (vazia); Data como texto `dd/mm/aaaa`; "todos os valores são positivos".
- **PRD:** FR-1.7 cobre a direção pelo texto da Descrição. Nenhum requisito diz como Valor, Valor Total, Quantidade e Custo viram preço, quantidade, valor líquido de provento e custo. Também não diz qual coluna é líquida ou bruta, nem o que fazer quando Valor Total ≠ Valor × Quantidade.
- **Falta:** o documento é a única fonte desse conhecimento e o NFR-3 exige correção financeira. Também falta definir:
  - a origem do custo atribuído de uma bonificação (FR-5.4), que provavelmente vem da coluna Custo, que é "rara";
  - o tratamento de Câmbio vazio em BDR;
  - o parsing da data como texto, sem fuso;
  - que Conexão, Câmbio e colunas vazias são ignoradas sem erro.
- **Correção sugerida:** seção "Mapeamento do extrato Kinvo" no addendum do PRD, em tabela coluna → campo → regra, com "a confirmar contra o arquivo real". No PRD, um FR curto: linhas com valores incoerentes (quantidade ou valor zero, Valor Total divergente) caem no relatório de FR-1.13. **Onde:** addendum (tabela) + 1 FR no PRD.

### L3 (A) NFR-3 (aprovação humana + E2E) não cobre a importação
- **Entrada:** Notas para PRD, rotina de proventos "passa pelas regras de aprovação humana e E2E do AGENTS.md". O AGENTS.md também exige isso para ingestão.
- **PRD:** NFR-3 lista rateio, data-com, eventos, preço médio, TWR e recálculo. Não lista o parser/conversor do extrato (sinais, quantidade, custo, eventos parametrizados), que é ingestão e cálculo de posição.
- **Correção sugerida:** acrescentar "importação do extrato (sinais, quantidades, custo, eventos parametrizados)" ao NFR-3. **Onde:** PRD.

### L4 (M) Produtos sem ticker (Poupança, Conta Corrente, Previdência, Fundo, Tesouro) não têm caminho definido
- **Entrada:** "Ticker: só o nome do produto, que precisa ser mapeado"; 88 produtos distintos; quatro tipos novos (Fundo, Previdência, Poupança, Conta Corrente).
- **PRD:** FR-1.5 diz que o Kerno sugere o ticker e, para produto desconhecido, o usuário informa o ativo ou ignora. O memlog (linha 49) tinha "produto sem ticker vira ativo RF por nome" como inferência, e a linha 53 a substituiu por "informar ou ignorar".
- **Falta:** poupança e conta corrente nunca terão ticker, e o "ignorar" derruba o patrimônio. Não está dito se esses produtos viram ativo de Renda Fixa identificado pelo nome (com subtipo) sem ação do usuário. Isso afeta a métrica de 30 min e a de produtos ignorados.
- **Correção sugerida:** FR dizendo que produtos de tipo sem ticker (Poupança, Conta Corrente, Previdência, Fundo, Tesouro, RF) são criados como ativo de RF pelo nome e subtipo, pré-selecionados na prévia. O ticker só é exigido para Ação, BDR e FII. **Onde:** PRD.

### L5 (M) Expurgo por CPF em carteira com vários CPFs
- **Entrada:** "o CPF do lançamento é o titular legal, que importa para IR e LGPD; a carteira representa a intenção do investidor".
- **PRD:** FR-2.2 e FR-2.3 dão o modelo. NFR-7 manda expurgar carteiras e proventos "por CPF". Falta o efeito: expurgar um CPF remove só os lançamentos daquele CPF e a carteira compartilhada permanece (reconsolidada). Falta também a justificativa de que o CPF do lançamento é o titular legal e a carteira é só agrupamento.
- **Correção sugerida:** uma frase em NFR-7. No addendum, o racional e as notas de arquitetura:
  - `UserDataPurgeAdapter` e `AccountDeletionIT` cobrindo as tabelas novas (carteiras, sessões de importação, pendências);
  - `purgeProfileData` só cobre tabelas com `profile_id`;
  - tombstones em `purged_subjects`, consultados via `PurgedSubjectPort` pela rotina e pelos consumers Kafka.
- **Onde:** PRD (NFR-7) + addendum.

### L6 (M) Menor de idade: consentimento (changelog 43) e comportamento sem consentimento
- **Entrada:** "Carteiras com CPF de menor reaproveitam o consentimento de menores (changelog 43)".
- **PRD:** FR-2.5 e NFR-7 dizem "segue o fluxo existente", sem referenciar o changelog 43. O PRD também não diz o que acontece com lançamento, importação ou provento automático para um CPF de menor sem consentimento (bloquear, reter ou aceitar).
- **Correção sugerida:** no addendum, citar o changelog 43 e registrar a decisão pendente: bloquear lançamentos e proventos automáticos de CPF de menor até haver consentimento válido, ou aceitar e restringir a visibilidade. **Onde:** addendum, com uma linha em "Questões em aberto" do PRD.

### L7 (M) Fonte `dividend_announcements` e destino das metas por tag (changelog 31) só em parte no addendum do PRD
- **Entrada:** Notas para PRD: usar `dividend_announcements` como fonte de eventos de mercado, cruzar com a posição por carteira + CPF na data-com e gerar os lançamentos; migrar o escopo de `allocation_goals` e `graham_recommendations` de tag para carteira e "definir o destino das metas por tag existentes".
- **PRD:** FR-4.3 e FR-5.1 dizem "agenda de mercado". O addendum cita `DividendAnnouncement` e `CorporateEventType`, mas não a tabela `dividend_announcements`, e deixa GRUPAMENTO, AMORTIZACAO e RESTITUICAO_CAPITAL apenas como "faltam". A seção "Migração de dados existentes" cita o changelog 31 mas não diz qual é o destino (carteira padrão? descarte?) nem cobre o escopo de `graham_recommendations` no modelo novo.
- **Correção sugerida:** no addendum, escrever que `dividend_announcements` é a fonte única de proventos e eventos, e que o destino de qualquer meta por tag residual é a carteira padrão ou descarte (decisão técnica, já que não há usuários em produção). Citar o changelog 31 e lembrar que a migration é nova, incremental e idempotente, porque `api` e `valuation-service` rodam o mesmo changelog. **Onde:** addendum.

### L8 (M) Ordem de lançamentos no mesmo dia (Data sem hora)
- **Entrada:** Data em texto `dd/mm/aaaa`, sem hora, e ~2,2 mil linhas em vários anos.
- **PRD:** FR-4.3 e FR-5.2 usam "fim da data-com". Não há regra de desempate para lançamentos importados no mesmo dia (compra e desdobramento na mesma data, por exemplo), o que muda quantidade e preço médio.
- **Correção sugerida:** definir a ordem de processamento no mesmo dia (p.ex. compras e vendas antes de eventos, ou a ordem do arquivo) e registrá-la no addendum, com um vetor de teste. **Onde:** addendum, com um critério no PRD (F1).

### L9 (M) Normalização de instituição: casos além do exemplo
- **Entrada:** grafias "Banco Inter" e "BANCO INTER " (caixa e espaço final) e "Clear Corretora" e "Clear CTVM S/A".
- **PRD:** FR-1.8 cita apenas o exemplo da Clear. Falta dizer que a normalização tolera caixa, espaços e sufixos societários, e o que fazer com instituição desconhecida (manter o texto original, não bloquear).
- **Correção sugerida:** ampliar FR-1.8 com "caixa, espaços e sufixos societários" e "instituição não reconhecida é mantida como veio". **Onde:** PRD (uma frase).

### L10 (M) Dores do concorrente sem resposta explícita
- **Entrada:** "perda de histórico depois de atualizações" e "importar na carteira errada gera duplicatas que só o suporte corrige".
- **PRD:** o segundo ponto está coberto (FR-1.11, FR-1.14, FR-6.8). O primeiro não tem requisito de preservação do histórico nem de cópia de segurança. NFR-4 só cobre idempotência.
- **Correção sugerida:** NFR de integridade: nenhuma atualização do Kerno altera ou apaga lançamentos manuais ou importados fora de fluxos explícitos (recálculo FR-4.6/4.7, desfazer FR-1.11). **Onde:** PRD.

### L11 (B) Diferenciais de mercado não aparecem na Visão geral
- **Entrada:** "Lacunas observadas no mercado": tags no lugar de carteiras; seleção item a item na importação; multi-CPF real; eventos corporativos automáticos.
- **PRD:** os quatro estão implementados (FR-2.6, FR-1.3, F2, F5), mas a Visão geral só cita IA, Cerrado e Graham como diferenciais. Quem lê o PRD não vê a ligação com a pesquisa.
- **Correção sugerida:** uma frase na Visão geral ou nota no addendum ligando os quatro itens ao panorama competitivo. **Onde:** PRD (curto) ou addendum.

### L12 (B) Preço e limites do plano gratuito vs. concorrente
- **Entrada:** Kinvo Premium R$ 179,90/ano; Free limitado a ~10 ativos detalhados; relatórios PDF/Excel só no Premium; Investidor10 PRO ~R$ 238,80/ano.
- **PRD:** FR-2.9 limita o plano gratuito a 1 carteira e 1 CPF, sem teto de ativos, e não diz isso. Não há nota de preço de referência.
- **Correção sugerida:** declarar que o gratuito não limita o número de ativos (diferença deliberada em relação ao Kinvo) e registrar no addendum a referência de preço. **Onde:** PRD (uma linha em F2) + addendum.

### L13 (B) Come-cotas, notas de corretagem e IR
- **Entrada:** Kinvo trata come-cotas às vezes manualmente; Gorila importa notas de corretagem e prints.
- **PRD:** o escopo "Fora" cita IR sobre proventos e importação de Gorila/Status Invest. Não cita come-cotas (fundos) nem notas de corretagem.
- **Correção sugerida:** acrescentar "come-cotas e notas de corretagem" ao backlog. **Onde:** PRD (Escopo > Fora).

### L14 (B) Sem arquivo real versionado: fixtures de teste e tratamento do upload
- **Entrada:** "o arquivo não foi versionado"; só a estrutura foi analisada.
- **PRD:** não há requisito ou nota sobre fixtures. Também não há nota sobre o tratamento do arquivo enviado (retenção do xlsx original após o parse, sanitização do nome com `Paths.get(filename).getFileName()` exigida pelo AGENTS.md).
- **Correção sugerida:** nota no addendum: gerar um xlsx sintético com as 9 tipos, as descrições e as grafias de instituição, sem dados reais; decidir se o arquivo original é descartado após o parse (LGPD). **Onde:** addendum.

## Mudanças deliberadas (memlog)

- **Sem migração funcional de dados existentes** (memlog 40): o brief pedia definir o destino das metas por tag atuais. O PRD trata só como migração técnica de esquema (addendum, "Migração de dados existentes"). Ver L7 apenas para a explicitação do destino técnico.
- **Métrica de patrimônio < 1% do Kinvo** (memlog 21) substitui o critério por classe do brief.
- **FR-1.5: produto sem ticker** passou de "vira ativo RF por nome" (memlog 49, inferência) para "informar o ativo ou ignorar" (memlog 53). O efeito sobre poupança e conta corrente está em L4.
- **CPF de adulto sem aceite** (memlog 35): decisão deliberada, mantida com `[NOTE FOR PM]` sobre a base legal LGPD.
- **Itens fora do ciclo** (backlog): cálculo automático de juros de RF (FR-1.16 define o valor como aplicações + rendimentos − resgates); exportação de lançamentos (memlog 67; o Kinvo cobra exportação PDF/Excel no Premium); transferência entre carteiras (memlog 36); importação de Gorila e Status Invest; IR sobre proventos; agente de IA de diagnóstico (memlog 27).
- **Push só nativo**, sem web (memlog 71), com infraestrutura nova (addendum, "Push nativo").
- **Nota padrão 10** por ativo (memlog 73), no lugar de "média da classe" (memlog 66).
- **Mapeamento de tipos para macroclasses:** Fundo, Previdência, Poupança e Conta Corrente entram em Renda Fixa com subtipo (FR-1.6), resolvendo o aviso do brief de que não existiam nas cinco macroclasses.
- **Plano gratuito:** 1 carteira e 1 CPF; plano pago ilimitado; downgrade deixa só a carteira padrão editável (memlog 58 a 63).

## Cobertura OK (curta)

- Acentos corrompidos no cabeçalho: FR-1.1. Sinais positivos e direção pela Descrição: FR-1.7. Proporção lida do texto da Descrição: FR-1.7.
- Nove tipos do Kinvo para cinco macroclasses: FR-1.6. Normalização de instituição: FR-1.8.
- CPF, carteira, ticker e RF sem indexador/vencimento ausentes no arquivo: FR-1.4, FR-1.5, FR-1.15.
- ~74% do arquivo são proventos: FR-1.9 e FR-4.5/4.7 (histórico importado preservado); NFR-1 com ~2,2 mil linhas.
- Duplicatas por carteira errada e correção só pelo suporte: FR-1.11 (desfazer sessão), FR-1.14 (reimportação), FR-6.8.
- Proventos desatualizados e eventos corporativos manuais no concorrente: FR-4.4 (D+1), F5, NFR-5.
- Metas por carteira em vez de por tag: FR-3.1, FR-3.4, FR-2.6 (tags só como filtro).
- Carteira com vários CPFs e mesmo ativo em várias carteiras: FR-2.2 e FR-2.3.
- Rotina de proventos por carteira + CPF na data-com: FR-4.3. Aprovação humana e E2E: NFR-3, exceto a importação (L3).
- Idempotência da importação e da rotina: NFR-4, FR-4.9.
