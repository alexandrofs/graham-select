# Revisão do par de spines (rubric walker) — Kerno (ux-Kerno-2026-12-06)

- **DESIGN.md:** `docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/DESIGN.md`
- **EXPERIENCE.md:** `docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/EXPERIENCE.md`
- **Fontes conferidas:** `prds/prd-Kerno-2026-12-05/prd.md`, `.memlog.md` (canônico), `mockups/*.png`, `.claude/skills/bmad-ux/references/design-md-spec.md`
- **Data:** 2026-12-06
- **Severidade:** blocker / major / minor (equivalência com a rubrica: blocker = critical, major = high/medium, minor = low). A severidade reflete o impacto para quem consome os spines (arquitetura e histórias), e não a dificuldade da correção.

## Veredito geral

O par está bem estruturado e quase todo rastreável. Todas as cores têm hex e par light/dark, todas as referências `{path.to.token}` resolvem, as cinco UJs do PRD aparecem com protagonista, passos numerados e clímax, e as decisões do memlog estão refletidas na maior parte. Duas combinações de cor, porém, contradizem o piso WCAG 2.2 AA que o memlog fixa (linha 19): o texto do origin-badge no dark e as barras `data-neutral`. Além disso, há lacunas de superfície e de estado em áreas financeiras sensíveis: avisos de reconciliação da agenda, criação de carteira/CPF durante a importação e estados de borda da sugestão de aporte. Também faltam specs dos componentes transversais (banner, dialog, bottom sheet). Nenhum desses pontos exige refazer o trabalho, mas todos precisam ser resolvidos antes de `status: final`.

**Contagem:** 2 blockers · 9 majors · 11 minors.

## Veredito por categoria

| # | Categoria | Veredito |
|---|---|---|
| 1 | Cobertura de fluxos | adequate |
| 2 | Completude de tokens | thin |
| 3 | Cobertura de componentes | thin |
| 4 | Cobertura de estados | thin |
| 5 | Cobertura de referências visuais | adequate |
| 6 | Bloat e sobrespecificação | strong |
| 7 | Disciplina de herança | adequate |
| 8 | Aderência de forma | adequate |
| — | Consistência com o memlog | adequate (2 violações do piso AA; demais decisões refletidas) |
| — | Fechamento de superfícies | thin |

---

## Blockers

### B1 — Origin badge (dark) reprova AA: 4,40:1 (Tokens / Acessibilidade)
**Onde:** DESIGN.md L178–184 (`components.origin-badge`: fill `{colors.hairline}` #1E2630, texto `{colors.text-muted}` #7C8B9E, `{typography.number-sm}` 13px) e L407. A tabela de contraste (L330–345) não lista esse par.
**Problema:** #7C8B9E sobre #1E2630 dá cerca de **4,40:1**, abaixo de 4,5:1 para texto de 13px. O badge aparece em toda linha de lançamento (FR-6.5), o que contraria a decisão canônica do memlog L19 (WCAG 2.2 AA) e a afirmação de EXPERIENCE L149. O light passa (#374151 sobre #CFD8E3 ≈ 7,2:1).
**Correção:** clarear o texto do badge no dark (por exemplo, um token `origin-badge-text` ≈ #8A99AC ou `{colors.text}` a 80%) ou usar fill transparente com borda hairline e texto `text-muted` sobre canvas/surface (5,6/5,2). Incluir a linha "Origin badge" na tabela de contraste.

### B2 — Barras `data-neutral` abaixo de 3:1 nos dois temas (Tokens / Acessibilidade)
**Onde:** DESIGN.md L30 (`data-neutral` #334155), L47 (`data-neutral-light` #CBD5E1), L245–247 (`bar-chart.bar`), L402; EXPERIENCE.md L149 ("marcas de gráfico 3:1").
**Problema:** as barras dos meses anteriores em Renda recebida são marcas de dado que informam valor (WCAG 1.4.11). As razões medidas foram #334155 sobre surface #12171D ≈ **1,7:1** e #CBD5E1 sobre surface-light #FAFBFD ≈ **1,4:1**. Os dois tokens também estão marcados `[ASSUMPTION]`, ou seja, não foram decididos no memlog.
**Correção:** subir `data-neutral` para ≥3:1 (dark ≈ #5A6878, que é o valor de `control-border`; light ≈ #8492A6), ou manter o tom e acrescentar rótulo de valor ou contorno `control-border` em cada barra. Registrar a decisão no memlog e incluir a linha na tabela de contraste.

---

## Majors

### M1 — Avisos de reconciliação da agenda sem superfície (Fechamento de superfícies)
**Onde:** EXPERIENCE.md IA L45–63 e State Patterns L127–128. Fonte: PRD FR-4.14, FR-5.7 ("ajusta ou remove os automáticos não travados **e avisa o usuário**").
**Problema:** quando a agenda corrige ou cancela um provento ou evento já lançado, o PRD exige que o usuário seja avisado. Nenhuma superfície, estado ou jornada cobre esse aviso. As superfícies #7 e #8 tratam só de duplicata e de pendência de renda fixa. Sem isso, o lançamento muda "sozinho", contrariando o princípio "o histórico nunca se perde / confiança".
**Correção:** criar o estado "Provento/evento ajustado pela agenda" em Lançamentos: banner na mesma família de #7, linha com marca de ajuste mostrando valor anterior → novo e motivo. Ligar à UJ-3 ou à UJ-5 como caminho de falha. Definir se gera push (FR-8 não prevê; deixar explícito que não gera).

### M2 — Criação de carteira/CPF durante a atribuição na importação não especificada (Fluxos / Superfícies)
**Onde:** EXPERIENCE.md L56 (#10 Importar), UJ-4 L196–197. Fonte: PRD FR-1.4, FR-1.11 ("Carteiras e CPFs criados na sessão"), FR-2.5, FR-2.10.
**Problema:** na UJ-4, o passo 1 atribui carteira e titular por corretora, e só o passo 2 cadastra o CPF da esposa (com declaração). A ordem é impossível se o CPF ainda não existe. O spine não diz se a importação permite criar carteira ou CPF inline, onde fica a declaração de administração nem como o convite do plano (#16) se encaixa sem perder a atribuição.
**Correção:** detalhar o passo de atribuição em #10 com a ação "+ Nova carteira" / "+ Novo titular" inline (com a declaração de FR-2.5 e o fluxo de menores) e reordenar os passos da UJ-4. Declarar que o convite #16 preserva o estado da prévia.

### M3 — Tokens de componente com valores em prosa, não resolvíveis, e sem variante light (Completude de tokens)
**Onde:** DESIGN.md L162–167 (`pill-tinted.fill/border/foreground` em prosa), L190–195 (`nav-item-active.fill` "accent a 15%…"), L242 (`line-chart.area`), L253 (`allocation-bar.segments` sem `{}`), L256 (`allocation-meta-row.fill: 'cor da macroclasse'`), L168–177 (`type-pill` com pares ad hoc `compra-light-text`). Componentes como `card`, `global-selector`, `bottom-nav`, `sidebar-nav`, `text-input` e `dropdown-menu` referenciam apenas tokens dark.
**Problema:** quem gera `ThemeData` a partir do frontmatter (EXPERIENCE L21) não consegue resolver opacidades em prosa nem saber como o componente se comporta no light. A convenção "sufixo -light" (L14) cobre `colors`, mas não está declarada para `components`.
**Correção:** criar tokens de opacidade (por exemplo, `opacity.tint-dark: 0.15`, `opacity.tint-light: 0.10`, `opacity.tint-border: 0.30`) e usar referências como `{colors.accent}` + `{opacity.tint-dark}`. Listar os segmentos como referências. Declarar explicitamente no frontmatter ou em Colors que todo `{colors.x}` em componente resolve para `{colors.x-light}` no tema claro, com exceções explícitas (ex.: texto de pill → `-text-light`).

### M4 — Componentes transversais sem spec visual nem comportamental (Cobertura de componentes)
**Onde:** EXPERIENCE.md L103 (Editor de lançamento), L115–133 (banner, skeleton, faixa "Recalculando…", faixa "Sem conexão", selo "Somente leitura"), L98 (barra de ação da seleção múltipla), L133 (toggle de notificação), L141 (dialog de confirmação), L107 / DESIGN L417 (botão destrutivo `[ASSUMPTION]`), L56 (upload/dropzone e progresso por etapa), DESIGN L400 (hero de patrimônio sem token).
**Problema:** esses elementos aparecem em estados e fluxos críticos, mas não têm linha em DESIGN.md → Components (anatomia, cor, token) nem regra de comportamento em EXPERIENCE.md → Component Patterns. Banner e dialog de confirmação, por exemplo, sustentam FR-6.6, FR-6.7 e FR-1.11.
**Correção:** adicionar a DESIGN.md (frontmatter e Components) as entradas `banner` (info/aviso, sem coral para pendências, conforme Do's L430), `dialog`, `bottom-sheet`, `skeleton`, `status-strip`, `selection-action-bar`, `toggle`, `file-dropzone`, `step-progress`, `button-destructive`, `readonly-badge` e `hero-patrimonio`. Adicionar uma linha comportamental de cada uma em Component Patterns.

### M5 — Estados de borda ausentes em superfícies financeiras e de importação (Cobertura de estados)
**Onde:** EXPERIENCE.md State Patterns L111–133; superfícies #3, #10, #11, #12, #13, #14, #15.
**Problema:** faltam estados exigidos pelo PRD e pelas armadilhas do projeto (AGENTS.md: guardas de divisão por zero, LPA/VPA ≤ 0, patrimônio zero):
- #11 Sugestão de aporte: valor ≤ 0 ou não finito; carteira sem meta definida; nenhum ativo elegível (todas as ações mal avaliadas por Graham, FR-3.7); aporte maior que todo o desbalanceamento.
- #13 Graham: "valor intrínseco indisponível" (LPA ou VPA ≤ 0).
- #12 Cerrado: classe sem notas (FR-3.6, divisão igual).
- #14 Kerno IA: carregando, erro e carteira vazia.
- #10 Importar: arquivo inteiro inválido ou não reconhecido como "Extrato Carteira" (FR-1.13); confirmação de "Desfazer" listando os lançamentos editados (FR-1.11).
- #3 Carteiras: excluir a carteira padrão (FR-2.7) e excluir carteira com lançamentos (FR-2.8); lista vazia.
- Push: permissão negada pelo SO (EXPERIENCE L221 só trata do momento do pedido).
- Patrimônio zero / TWR indefinido em Início e Carteira.
**Correção:** acrescentar uma linha por estado, com copy em tom terminal e cor neutra (não coral) quando não for erro.

### M6 — Regra "sem modal sobre modal" conflita com os fluxos (Interaction Primitives)
**Onde:** EXPERIENCE.md L41 e L143 (proibição), L103 (editor = bottom sheet / dialog), L141 (confirmação de exclusão), L91 e L132 (convite #16 ao escolher 2º CPF), L97 (filtro no mobile = bottom sheet).
**Problema:** excluir de dentro do editor, escolher um 2º CPF no editor (que dispara o convite #16) ou escolher carteira/CPF por bottom sheet a partir do editor gera dois níveis de modal. A regra e os fluxos se contradizem.
**Correção:** definir a exceção (confirmação e convite substituem o editor preservando o rascunho) ou trocar o editor mobile por rota de tela cheia, em vez de bottom sheet. Registrar a decisão no memlog.

### M7 — Linguagem regulatória: mock de IA recomenda, e o rodapé da IA e da sugestão não está definido (Visual / Voice)
**Onde:** `mockups/inicio-mobile-dark.png` (card IA: "Considere direcionar os próximos aportes para Ações BR ou Internacional"); EXPERIENCE.md L81 e L106; DESIGN.md L419 e L422.
**Problema:** o texto do mock é linguagem de recomendação, contra a regra da Voice (L81). O `ai-insight-card` exige "rodapé regulatório", mas o texto não está definido. O `regulatory-footnote` (L422) cobre só rentabilidade e landing, e não a IA nem a Sugestão de aporte (#11).
**Correção:** registrar a divergência do mock em DESIGN.md L296 ("o copy do card de IA no mock não vale"). Definir o rodapé da IA e da #11 (por exemplo, "Diagnóstico automatizado. Não é recomendação de investimento.") e estender a regra do `regulatory-footnote` a essas superfícies. A lente regulatória CVM (memlog L30) deve confirmar o texto.

### M8 — Escopo do seletor global no mobile ambíguo; mock não mostra o chip de titular (IA / memlog)
**Onde:** EXPERIENCE.md L39; DESIGN.md L376; memlog L29; `mockups/inicio-mobile-*.png`.
**Problema:** no web, os seletores valem para Início, Lançamentos, Proventos e Análises. No mobile, os chips ficam "no topo do Início", e o spine não diz se a escolha persiste e filtra as abas Lançamentos e Análises, nem onde trocá-la fora do Início. O mock do Início mostra só "Todas as carteiras", sem o chip de titular decidido no memlog L29, e a divergência não está registrada em DESIGN L296.
**Correção:** declarar se o seletor no mobile é global (estado compartilhado entre abas, com indicador em Lançamentos e Análises) ou local ao Início. Registrar a ausência do chip de titular nos mocks como defeito ("vale o spine").

### M9 — Superfícies sem entrada: autenticação/onboarding e edição de carteira/meta (Fechamento de superfícies)
**Onde:** EXPERIENCE.md UJ-1 L165 ("cria a conta"), IA L45–63; #3 L49 ("criar/renomear/excluir"); PRD FR-2.1 (objetivo opcional), FR-3.1 e FR-3.5.
**Problema:** a UJ-1 passa por criação de conta e login, mas não há superfície para isso na IA. Criar ou renomear carteira (nome + objetivo) e definir a meta por macroclasse aparecem só como verbo em #3 e #12, sem superfície de edição nem jornada que chegue a elas. A UJ-4 pressupõe a meta já definida.
**Correção:** acrescentar à tabela de superfícies "Entrar/Criar conta" (com handoff landing → importação) e "Editor de carteira (nome, objetivo, meta por macroclasse)". Ligar o editor de carteira à UJ-4 (antes do passo 4) ou abrir uma pergunta em Open Questions se a jornada não existir no PRD. Não inventar fluxo.

---

## Minors

- **m1 — UJ-2: clímax deslocado** (EXPERIENCE L176–179). O passo 2 abre o detalhe da renda da semana, mas o clímax descreve o card do Início, que não está na tela. O PRD situa a vitória no momento de ver a renda entrar. *Correção:* colocar o clímax no detalhe (#9), por exemplo com o total em `display-number` e o comparativo da semana, e mencionar o card do Início como desdobramento.
- **m2 — Chaves de tipografia fora do spec** (DESIGN L89, L95, L101, L108: `fontFeature`, `textTransform`). O design-md-spec admite `fontFamily`, `fontSize`, `fontWeight`, `lineHeight` e `letterSpacing`. *Correção:* mover `tnum` e caixa alta para o prose de Typography, ou confirmar que o lint do Stitch e dos consumidores aceita essas chaves.
- **m3 — Terminologia inconsistente.** "Todos os CPFs" (filter-chip, DESIGN L416, mock da carteira) × "Todos os titulares" (global-selector, EXPERIENCE L39). "Análise por IA" × "Kerno IA" (DESIGN L419, mock). Type-pill "Evento corporativo" (DESIGN L406) × rótulo "Desdobramento" no mock. *Correção:* fixar um termo por conceito (glossário: "Titular/CPF") e declarar que o type-pill mostra o subtipo do evento.
- **m4 — Mock da carteira (light) diverge do spine sem registro.** (a) "Editado por você" aparece num lançamento de origem **Manual** (ITUB4), mas EXPERIENCE L98 e FR-4.8 falam de importado/automático: falta definir se o manual editado recebe a trava. (b) A linha 3 do ITUB4 quebra ("BTG · Ricardo / •***.456"), contra DESIGN L409/L435. (c) O FAB tem "+" duplicado (já registrado). *Correção:* registrar (a) e (b) em DESIGN L296 e decidir (a) no memlog.
- **m5 — Foundation × IA** (EXPERIENCE L20 "mesma IA em app e web" × L29–37, onde Proventos e Importar mudam de lugar). *Correção:* reescrever como "mesmas superfícies; navegação difere (ver tabela)".
- **m6 — Tags e agrupamento sem superfície** (PRD FR-2.6, FR-7.3; EXPERIENCE L48 cita "agrupar por carteira/CPF/tag"). Não há componente de agrupamento, filtro por tag em Lançamentos nem lugar para gerir tags. *Correção:* especificar o controle de agrupamento (segmented?) e decidir onde as tags são geridas, ou registrar a ausência como Open Question.
- **m7 — Componentes de DESIGN sem regra comportamental:** `bar-chart` (toque no mês? leva ao #9?), `card`, `ticker` (toque abre o ativo?), `button-secondary`, `dropdown-menu` (teclado já citado em L140, mas sem linha própria). *Correção:* acrescentar linhas curtas em Component Patterns.
- **m8 — Cores não decididas que afetam implementação:** evento em âmbar = FIIs (Open Q1, DESIGN L176/L406) e séries CDI/IBOV sem token (DESIGN L401 `[ASSUMPTION]`). *Correção:* tokenizar `series-benchmark-1/2` e resolver Open Q1 no memlog antes de finalizar.
- **m9 — Valores sem token:** sombra light `rgba(17,24,39,.12)` (DESIGN L384, `[ASSUMPTION]`) e estados âmbar/coral do `sync-status` (L420). *Correção:* adicionar `components.dropdown-menu.shadow-light` e `sync-status.dot-warn/dot-error`.
- **m10 — Seção "Inspiration & Anti-patterns" ausente, embora acionada.** O memlog (L12–13) registra direções rejeitadas (A Warm Stone, C Private-Banking, D Swiss) e o Kinvo como referência competitiva. A lista "Banidos" (EXPERIENCE L143) cobre só parte do assunto. *Correção:* criar a seção curta com o que foi rejeitado e por quê, e o que não copiar do Kinvo (correção via suporte, histórico alterado).
- **m11 — Volume de `[ASSUMPTION]` e Open Questions ainda não triados.** São 13 tags em EXPERIENCE e 10 em DESIGN, incluindo persistência do seletor, badge da nav, comportamento offline, momento do pedido de push, prioridade de colunas e override de tema. *Correção:* triar no Finalize. Bloqueiam fase: offline (edição desabilitada?) e momento do pedido de push. O resto pode ir para o memlog.

---

## Notas por categoria

### 1. Cobertura de fluxos — adequate
Conferido: UJ-1 a UJ-5 do PRD com nome literal, protagonista (Marcos/Roberto), passos numerados, clímax e caminho de falha. Problemas: UJ-4 com ordem de passos impossível (M2), clímax deslocado na UJ-2 (m1) e reconciliação da agenda sem caminho de falha (M1). As jornadas não cobrem desfazer importação (FR-1.11) nem gestão de carteira e meta (M9).

### 2. Completude de tokens — thin
Todas as cores têm hex e par light (strong nesse ponto). Todas as referências `{…}` em prose e em EXPERIENCE resolvem (verificado: `components.*` citados em EXPERIENCE existem no frontmatter; `{spacing.touch-target}`, `{typography.display-number}`, `{colors.control-border}`, `{colors.accent-light}` também). O veredito cai para thin por causa das duas falhas de contraste (B1, B2), dos valores em prosa e da falta de mapeamento light dos componentes (M3).

### 3. Cobertura de componentes — thin
Os 30 componentes do frontmatter têm prose em DESIGN, e a maioria tem regra em EXPERIENCE. Os elementos transversais usados por estados e fluxos (banner, dialog, bottom sheet, skeleton, faixas, barra de seleção, destrutivo, upload, progresso) não têm spec (M4). Alguns componentes de DESIGN não têm regra comportamental (m7).

### 4. Cobertura de estados — thin
Início, Carteira e Lançamentos estão bem cobertos (frio, vazio, recalculando, defasado, offline, erro local, duplicata, pendência, somente leitura). As superfícies spine-only de análise e aporte, Importar (arquivo inválido, desfazer), Carteiras (exclusão bloqueada) e a permissão de push negada não têm estados (M5).

### 5. Cobertura de referências visuais — adequate
Os 8 PNGs de `mockups/` estão linkados inline (DESIGN L291–294, L400, L404, L410; EXPERIENCE L47–50). Não há órfãos. `imports/` está vazio. "Os spines prevalecem" aparece em DESIGN L277 e EXPERIENCE L16 (a rubrica pede uma vez; é aceitável). As divergências dos mocks estão registradas em parte (DESIGN L296, L410, L411, L418); faltam as de M7, M8 e m4.

### 6. Bloat e sobrespecificação — strong
Os spines não repetem FRs nem personas: citam os IDs. As tabelas são usadas onde cabem. A tabela de contraste se paga. As seções inventadas (Theming, Open Questions) são justificadas.

### 7. Disciplina de herança — adequate
Os `sources` resolvem (PRD, brief e memlog existem; `supersedes` aponta para arquivos existentes em `ux-graham-select-2026-11-21/`). Nomes de UJs literais. Glossário: "Editado por você" está justificado (L83). As inconsistências estão em m3.

### 8. Aderência de forma — adequate
DESIGN.md segue a ordem canônica completa (Brand & Style → … → Do's and Don'ts). EXPERIENCE.md tem todos os defaults obrigatórios e Responsive & Platform. Inspiration & Anti-patterns está ausente embora acionada (m10).

## Consistência com o memlog (canônico)

| Decisão do memlog | Status nos spines |
|---|---|
| L6 ruptura total com 2026-11-21 | ✓ DESIGN L3, L277; EXPERIENCE L22 |
| L13 direção B Dark Data-Terminal (mono para números, Space Grotesk, cantos 4–6px, hairlines) | ✓ |
| L17 negativo coral | ✓ `negative` / `negative-light` |
| L18 / L25 dark-first + light completo; tema segue o SO, dark quando indefinido | ✓ DESIGN L285; EXPERIENCE L227–228 |
| L19 WCAG 2.2 AA | ✗ **violado** em B1 (origin-badge) e B2 (data-neutral) |
| L20 / L26 matizes distintos por macroclasse; Internacional violeta | ✓ |
| L21–22 B5 dark e B7 Alabaster oficiais | ✓ hex conferidos. `info-light` #0369A1 vem de B6 (memlog L22 só diz "azul info escuro"); aceitável, mas vale registrar a procedência |
| L24 jornadas e protagonistas do PRD | ✓ |
| L28 ajustar contraste light com variantes -text | ✓ DESIGN L49–52, L350–351 |
| L29 IA mobile (Importar em Carteiras + atalho em Perfil; Proventos como aba; chip de titular no Início) | ✓ no texto; ✗ não registrado que os mocks não têm o chip de titular (M8) |

## Fechamento de superfícies

**Necessidade do PRD → superfície:** cobertas F1 (#10, #7, #8), F2 (#3, #4, #15, #16), F3 (#11, #12, #13), F4 (#9, #6), F5 (#6, #17), F6 (#5, #6), F7 (#2) e F8 (#17, #15). **Sem superfície:** avisos de reconciliação FR-4.14 / FR-5.7 (M1); criação inline de carteira/CPF na importação (M2); autenticação/onboarding e editor de carteira/meta (M9); gestão de tags e agrupamento FR-2.6 / FR-7.3 (m6). FR-2.14 (canal de privacidade) fica fora da UI do app, e isso pode ser declarado.

**Superfície → jornada:** todas as 17 superfícies citam uma UJ. As ligações fracas são #3 Carteiras (UJ-4 não passa pela lista), #12 / #13 / #14 (a UJ-4 só toca a #11 diretamente) e #16 (só em caminho de falha). São aceitáveis; recomenda-se explicitar na UJ-4 o passo em que Roberto define a meta (M9).

## Notas mecânicas

- O frontmatter de DESIGN usa `status: draft`. EXPERIENCE `name` = "Kerno — Experience Spine". As datas estão coerentes.
- Não há Mermaid nos spines.
- `components.type-pill` mistura variantes e sufixos (`compra-light-text`, `evento-light-text`) num padrão diferente de `lock-badge.text-light` e `origin-badge.foreground-light`. Convém padronizar o sufixo (M3).
- `typography.headline` diz "escala maior na landing" (DESIGN L359), mas não existe token para o headline da landing.
- Contraste conferido por amostragem: `control-border` dark 3,40:1 sobre canvas ✓; origin-badge dark 4,40:1 ✗; `data-neutral` 1,7:1 (dark) e 1,4:1 (light) ✗.
