---
title: "Reconciliação brief → PRD — Kerno: Gestão Operacional de Carteiras"
created: 2026-12-05
brief: ../../briefs/brief-Kerno-2026-12-05/brief.md
prd: ./prd.md
addendum: ./addendum.md
decision_log: ./.memlog.md
---

# Reconciliação brief → PRD

Escopo: tudo o que o brief diz e que está ausente, enfraquecido ou contradito em `prd.md` + `addendum.md`. Nenhum arquivo do PRD foi alterado. Nota: o front matter do PRD cita também `brief-Kerno-2026-12-05/addendum.md` (addendum do brief), que não foi lido nesta passada.

## Lacunas

### L1. Seção "O que diferencia" inteira ausente (posicionamento competitivo)
- **Brief (seção "O que diferencia"):** quatro diferenciais explícitos: (a) "Carteiras por objetivo com vários CPFs na mesma carteira. Segundo a pesquisa, os concorrentes isolam a família em carteiras separadas"; (b) "Seleção item a item na importação. Nenhum concorrente pesquisado documenta isso"; (c) "Proventos automáticos por carteira com regra de data-com explícita, mais uma tela de correção. Isso responde à maior dor dos usuários do Kinvo: números em que não dá para confiar nem corrigir"; (d) "IA, Cerrado e Graham já em produção. O Kinvo não tem esses recursos". Fecha com a tese: "O diferencial é de execução e integração, não tecnológico: o Kinvo pode copiar qualquer item isolado. A aposta está na combinação e na confiabilidade."
- **No PRD:** só (d) aparece, de passagem, na Visão geral. Os diferenciais (a)-(c) e a tese de "combinação + confiabilidade" não aparecem em lugar nenhum; o PRD não diz quais FRs são os que sustentam o posicionamento.
- **Correção sugerida:** acrescentar na Visão geral um parágrafo/lista "Por que o Kerno ganha" com os quatro diferenciais e a tese de execução. Marcar como diferenciais-âncora (para priorização e corte de escopo) F1.3 (seleção item a item), F2.3 (multi-CPF por carteira) e F4+F6 (automático + correção). Isso orienta decisões futuras de corte.

### L2. Seção "Visão" ausente (direção de longo prazo e "feel" do produto)
- **Brief (seção "Visão"):** "o Kerno deixa de ser 'mais um consolidador' e vira o lugar onde a família organiza o patrimônio por objetivo, e onde a IA e o Cerrado trabalham sobre dados em que o usuário confia. Os próximos passos naturais são o cálculo automático de renda fixa, IR por CPF e a importação de outras plataformas, cada um reduzindo um pouco mais o custo de trocar."
- **No PRD:** não existe seção de visão. O backlog lista os itens futuros, mas sem a narrativa de que cada um "reduz o custo de trocar", e sem a ideia de que IA/Cerrado dependem de dados confiáveis (a razão de ser da base operacional). "IR por CPF" virou "IR sobre proventos" no backlog (perde o recorte por CPF).
- **Correção sugerida:** adicionar parágrafo "Visão" curto ao final da Visão geral (ou antes do Escopo) e ordenar o backlog como "próximos passos naturais", mantendo o recorte "IR por CPF".

### L3. Raciocínio do problema comprimido: as dores concretas dos usuários do Kinvo somem
- **Brief (seção "O problema"):** "As principais reclamações contra o Kinvo são valores inflados, duplicatas, proventos desatualizados e histórico alterado depois de atualizações, com correção só pelo suporte"; "cerca de 74% das linhas são proventos e rendimentos; compras e vendas são minoria"; "a primeira impressão seria a de que o Kerno está errado"; tags "não dividem quantidade: não dá para representar 60 PETR4 numa carteira e 40 em outra, e as somas não fecham com o patrimônio".
- **No PRD:** a Visão geral reduz tudo a "confiar nos números, inclusive nos proventos". Ficam de fora: os 74% (que justificam por que proventos importados e a rotina automática são o centro do ciclo, e não periferia), a lista de dores do Kinvo (que é a régua para as contramétricas e para a UJ-3) e o limite das tags atuais (a justificativa técnica de F2). Sem isso, quem ler só o PRD não entende por que FR-4.9 (zero duplicata) e FR-6.x (correção sem suporte) são críticos.
- **Correção sugerida:** acrescentar "Contexto do problema" de 3-4 linhas na Visão geral com: 74% proventos; dores do Kinvo (inflado, duplicata, desatualizado, histórico mutável, correção só por suporte); tags não dividem quantidade.

### L4. Critério de sucesso ancorado no extrato real do Alex perdeu o caso difícil
- **Brief (Critérios de sucesso):** "O Alex migra o próprio extrato do Kinvo (cerca de 2,2 mil linhas, 9 tipos de ativo e vários CPFs) e o patrimônio por classe fica a menos de 1% do mostrado no Kinvo na mesma data."
- **No PRD:** métrica virou "patrimônio total após migração limpa vs. Kinvo < 1%" (mudança deliberada, ver abaixo), e a UJ-1 foi propositalmente simples (um CPF). O que se perdeu sem decisão registrada: o extrato real multi-CPF, com 9 tipos, como fixture/critério de aceite do caso difícil. Hoje o PRD só testa a migração "limpa"; a migração multi-CPF com vários tipos e atribuição de carteira/CPF por ativo não tem critério mensurável (só o NFR-1 menciona ~2,2 mil linhas, sem os 9 tipos nem vários CPFs).
- **Correção sugerida:** adicionar critério de aceite: "extrato real do Alex (~2,2 mil linhas, 9 tipos, vários CPFs) importa sem erro, com patrimônio total < 1% de diferença e zero duplicatas", como teste de aceitação (não precisa substituir a métrica de produto).

### L5. Corte da migração: brief e PRD podem divergir na borda (data-com x pagamento)
- **Brief (Solução, item 3):** "o histórico importado vale até a data da migração, e a rotina só gera lançamentos dali em diante."
- **No PRD:** FR-4.5 diz "só gera proventos com data-com posterior à data da migração". Isso é mais restrito e muda a semântica: provento com data-com anterior à migração e pagamento posterior não é gerado pela rotina e, por não ter sido pago, também não está no extrato. Resultado: provento devido que não entra em lugar nenhum. O brief fala em lançamentos "dali em diante" (data do lançamento = pagamento). Além disso, FR-1.9 define o corte como "a data da importação", o que gera dúvida quando o extrato termina antes da importação (ex.: extrato exportado dias antes) ou há reimportações.
- **Correção sugerida:** decidir e registrar: corte por data de pagamento (alinhado ao brief) ou por data-com (mais seguro contra duplicata, mas com buraco). Se mantiver data-com, tratar proventos com data-com ≤ corte e pagamento > corte, e definir o corte como a data da última linha do extrato, não a da importação.

### L6. Princípio "o usuário tem a última palavra" virou mecânica, perdeu o tom
- **Brief (Solução, item 3):** "Um lançamento automático que o usuário editou deixa de ser automático, e o recálculo não mexe mais nele: o usuário tem a última palavra." e "o histórico nunca se perde".
- **No PRD:** FR-4.8 e FR-4.7 trazem a mecânica, mas não o princípio. "O histórico nunca se perde" e "o usuário tem a última palavra" são invariantes de produto úteis para decidir casos não previstos (ex.: o que fazer num conflito novo), e não estão escritos como tal.
- **Correção sugerida:** acrescentar uma linha de princípios no topo de F4 (ou nos NFRs): "o sistema nunca descarta dado do usuário sem evento que o substitua; a edição do usuário sempre prevalece sobre a automação".

### L7. Pequenos itens de linguagem/escopo do brief que não chegaram
- **Mapeamento de CDB:** o brief lista "CDB" entre os tipos do Kinvo; FR-1.6 não cita CDB (só "Renda Fixa Pós-Fixada"). Confirmar se CDB cai em "Renda Fixa Pós-Fixada" e dizer isso explicitamente. FR-1.6 também não menciona o subtipo ETF de distribuição, embora FR-4.2 o use.
- **Referência de UX "desfazer como no Smartfolio":** o brief cita o Smartfolio como modelo de "desfazer a sessão inteira"; FR-1.11 tem o comportamento, mas sem a referência. Baixo impacto; manter como nota para o UX.
- **Caso motivador do Alex (compra com a conta da filha para objetivo dele):** o brief usa esse caso para justificar "carteira ≠ CPF". A UJ-4 (Roberto) cobre o cenário parecido (carteira "Da filha" com CPF do pai e da filha), mas não o caso inverso, ativo no CPF da filha numa carteira do pai. FR-2.3 permite, só não está ilustrado. Opcional.
- **Persona "inclusive contas de menores, distribuído por objetivos":** presente na Visão geral/UJ-4, mas a Visão geral do PRD abre a persona para "quem tem um único CPF" (mudança deliberada de ênfase); a frase de sucesso do brief ("migrar numa tarde, ver o patrimônio bater e não precisar mais lançar provento de FII à mão") só está implícita nas UJ-1/UJ-2. Opcional.

## Mudanças deliberadas (registradas no memlog)

| Brief | PRD | Origem |
|---|---|---|
| Critério "patrimônio por classe a menos de 1%" | "Patrimônio total < 1%"; conferência só pelo total; aviso de dólar/data de cotação quando não bate; ganho de capital/rendimentos corretos mas fora da conferência com o Kinvo | memlog (decisões de UJ-1 e métrica de migração) |
| Sem push | Push semanal de rendimentos (sexta 18h BRT), push de evento corporativo, opt-out por tipo, só nativo Android/iPhone (web não recebe); exige infra nova (FCM/APNs) | memlog (change de escopo, F8), addendum "Push nativo" |
| "Migração dos dados atuais: lançamentos sem carteira e metas por tag" dentro do escopo | Sem usuários em produção: vira só migration Liquibase técnica, sem fluxo de usuário | memlog; addendum "Migração de dados existentes" |
| Sem planos | Plano gratuito = 1 carteira e 1 CPF; pago ilimitado; convite ao pago; regra de downgrade (só a principal editável) | memlog (monetização) |
| Rotina de proventos "ações e FIIs" | Inclui BDRs; valor líquido; amortização/restituição reduzem preço médio e não contam como rendimento; ETF de distribuição em Ações BR | memlog; addendum |
| Metas só por macroclasse | Metas também por ativo via nota/peso (método Cerrado), todo ativo nasce com nota 10; sugestão classe mais desbalanceada → ativo mais distante, Graham/IA como filtro | memlog |
| Visão consolidada com "alocação contra a meta e proventos" | Adiciona desempenho comparativo por TWR (mês, ano, 12 meses, desde o início) | memlog |
| CPF de terceiros: brief não trata consentimento | Adulto sem aceite; menor segue fluxo existente; pendente de validação LGPD | memlog; NOTE FOR PM |
| Sem transferência entre carteiras | Explicitamente fora; divisão resulta dos lançamentos | memlog |
| Backlog do brief | Adiciona agente de IA de diagnóstico, exportação de lançamentos e transferência entre carteiras | memlog; addendum |
| Brief: tela de lançamentos com filtro/edição/exclusão | Adiciona confirmação antes de excluir, ações em lote, acesso a duplicatas e pendências de renda fixa | memlog |
| Brief: importação | Adiciona dedupe com outras fontes (FR-1.14), pendências de RF (FR-1.15/1.16), importação parcial com relatório (FR-1.13), produto desconhecido → informar ou ignorar | memlog |
| Brief: sem conflito manual x automático | Aviso de possível duplicata (FR-4.12), sem substituir sozinho | memlog |

## Cobertura OK (resumo)

- Resumo executivo e as 5 frentes → F1, F2/F3, F4/F5, F6, F7 (F8 extra).
- Seleção item a item, CPF titular + carteira de destino, confirmação de mapeamento, macroclasses com subtipo, origem "importado", desfazer sessão inteira → FR-1.3 a 1.11.
- Carteira como recipiente (lançamento = 1 carteira + 1 CPF, multi-CPF, mesmo ativo em várias carteiras, soma = patrimônio), tags como lente transversal → FR-2.2 a 2.6.
- Metas e Cerrado por carteira; sugestão de aporte "desta carteira" → F3.
- Regras de proventos: direito pela data-com, lançamento na data de pagamento, rateio por carteira+CPF, lançamento direto sem confirmação, recálculo com apagar/recriar, preservação do importado sem evento na agenda, edição vira manual, renda fixa manual → FR-4.1 a 4.9.
- Eventos corporativos (desdobramento, bonificação, grupamento) com mesma regra de data-com/rateio → F5.
- Tela de lançamentos com todos os filtros listados → FR-6.1 a 6.8.
- Visão de todas as carteiras agrupável por carteira/CPF/tag → FR-7.1, 7.3.
- Critérios de sucesso: zero duplicatas, D+1, < 30 min → Métricas e NFR-4.
- Fora de escopo do brief preservado integralmente → seção Escopo.
- Público-alvo (investidor PF de longo prazo, família, menores) → Visão geral e UJ-4.
