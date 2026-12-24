---
name: Kerno — Experience Spine
status: final
created: 2026-12-06
updated: 2026-12-24
sources:
  - docs/bmad/planning-artifacts/prds/prd-Kerno-2026-12-05/prd.md
  - docs/bmad/planning-artifacts/briefs/brief-Kerno-2026-12-05/brief.md
  - docs/bmad/planning-artifacts/architecture/architecture-Kerno-2026-12-06/ARCHITECTURE-SPINE.md
  - docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/DESIGN.md
  - docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/.memlog.md
supersedes: docs/bmad/planning-artifacts/ux-designs/ux-graham-select-2026-11-21/EXPERIENCE.md
---

# Kerno — Experience Spine (`EXPERIENCE.md`)

> Como o Kerno funciona: IA, comportamento, estados, interação, acessibilidade e jornadas. Visual em `DESIGN.md` (tokens `{colors.*}`, `{typography.*}`, `{components.*}`). Glossário, FRs e jornadas vêm do PRD 2026-12-05 e não são repetidos aqui. Mocks em `mockups/` são referência de composição; **em conflito, os spines prevalecem**. `[ASSUMPTION]` = não decidido no memlog; `[JURÍDICO]` = texto ou enquadramento a validar por advogado antes do lançamento público.

## Foundation

- **Superfícies:** app Flutter nativo (iOS e Android), Flutter web para desktop e landing pública. App e web têm as mesmas superfícies; a navegação e a densidade diferem (ver Information Architecture e Responsive & Platform).
- **UI system:** nenhum de terceiros. Design system interno **Kerno Terminal** sobre `ThemeData`/Material 3 do Flutter, com `ColorScheme` e `TextTheme` gerados dos tokens de `DESIGN.md` (dark e light). Componentes Material que não seguem o spine (sombras, cantos, ripple colorido) são sobrescritos pelo tema.
- **Flutter web:** chama `SemanticsBinding.instance.ensureSemantics()` no boot, declara `lang="pt-BR"` e é testado com NVDA, VoiceOver (macOS) e só teclado, com zoom do navegador em 200% e 400%. A tecnologia da landing está em Open Questions.
- **Visual:** `DESIGN.md` é a referência única de identidade. A identidade de `ux-graham-select-2026-11-21` está aposentada; superfícies que vinham dela (Kerno IA, Diagrama do Cerrado, Análise Graham, simulação de aporte) continuam com o visual novo.
- **Postura:** consumidor em domínio regulado (CVM, LGPD, CDC). O Kerno descreve e calcula com parâmetros do usuário; não recomenda. Português do Brasil, formatação pt-BR.

## Information Architecture

### Navegação

| Mobile — bottom-nav (`{components.bottom-nav}`) | Web desktop — sidebar (`{components.sidebar-nav}`) |
|---|---|
| Início | Início |
| Carteiras (inclui Importar) | Carteiras |
| Lançamentos | Lançamentos |
| — (Proventos é aba do detalhe de Carteira: Posições · Lançamentos · Proventos) | Proventos |
| Análises (Análise Graham, Diagrama do Cerrado, Kerno IA) | Análises ▾ Análise Graham · Diagrama do Cerrado · Kerno IA |
| — (Importar dentro de Carteiras, com atalho em Perfil) | Importar |
| Perfil (inclui configurações, privacidade e ajuda) | Configurações |

**Seletores globais** (`{components.global-selector}`): **carteira** ("Todas as carteiras" ou uma) e **titular** ("Todos os titulares" ou um). No web ficam na topbar e valem para Início, Lançamentos, Proventos e Análises. No mobile são chips lado a lado no topo do Início; a escolha é compartilhada com Lançamentos e Análises, que mostram um indicador do filtro ativo [ASSUMPTION — ver Open Questions]. Análises exigem uma carteira específica: com "Todas" selecionado, pedem a escolha antes de calcular (FR-3.4).

**Profundidade modal:** no máximo um nível. No mobile, o editor de lançamento, o editor de carteira e o cadastro de titular são **rotas de tela cheia**, não modais; confirmações e o convite do plano abrem sobre elas como o único nível. No web, uma confirmação aberta a partir de um dialog **substitui o conteúdo do dialog** (mesmo nível) e preserva o rascunho [ASSUMPTION].

### Superfícies e cobertura de mock

| # | Superfície | Chega por | Entrega | Mock | Jornada |
|---|---|---|---|---|---|
| 1 | Landing pública | URL pública | Proposta, CTA "Migrar meu histórico", avisos, identificação do fornecedor | [`landing-dark`](mockups/landing-dark.png) · [`landing-light`](mockups/landing-light.png) | UJ-1 |
| 2 | Entrar / Criar conta | CTA da landing; app sem sessão | Login com aceite de Termos e Política | spine-only | UJ-1 |
| 3 | Início — visão de todas as carteiras (F7) | Raiz pós-login | Patrimônio, variação, rentabilidade TWR, alocação, renda recebida, próximos proventos, Kerno IA; agrupar por carteira / titular / tag | [`inicio-mobile-dark`](mockups/inicio-mobile-dark.png) · [`inicio-mobile-light`](mockups/inicio-mobile-light.png) · [`dashboard-web-dark`](mockups/dashboard-web-dark.png) · [`dashboard-web-light`](mockups/dashboard-web-light.png) | UJ-1, UJ-4 |
| 4 | Carteiras (lista) | Aba/sidebar | Valor, desempenho, alocação vs meta e renda por carteira; "+ Nova carteira"; entrada de Importar (mobile) | spine-only | UJ-4 |
| 5 | Editor de carteira | "+ Nova carteira"; menu ⋮ da carteira; atribuição na importação | Nome, objetivo, meta por macroclasse | spine-only | UJ-4 |
| 6 | Carteira (detalhe) | Lista; seletor | Patrimônio, rentabilidade, meta vs atual, abas Posições · Lançamentos · Proventos, FAB "+ Lançamento" | [`carteira-lancamentos-mobile-dark`](mockups/carteira-lancamentos-mobile-dark.png) · [`carteira-lancamentos-mobile-light`](mockups/carteira-lancamentos-mobile-light.png) | UJ-4, UJ-5 |
| 7 | Lançamentos (todos) | Aba/sidebar | Lista filtrável (FR-6.2), seleção múltipla, banners de avisos | spine-only (linha herda do mock da carteira) | UJ-3 |
| 8 | Editor de lançamento | FAB; toque na linha | Criar/editar compra, venda, provento, evento | spine-only | UJ-3, UJ-4 |
| 9 | Avisos | Banners em Lançamentos | Possíveis duplicatas; proventos/eventos ajustados ou cancelados pela agenda; lançamentos movidos de carteira pelo Kerno | spine-only | UJ-1, UJ-5 (falha) |
| 10 | Pendências de renda fixa | Banner em Lançamentos; resultado da importação | Indexador e vencimento | spine-only | UJ-1 |
| 11 | Proventos / Renda recebida | Sidebar (web); aba Proventos da carteira (mobile); card Renda recebida; push | Renda por período, próximos proventos, **detalhe da renda da semana** | spine-only | UJ-2 |
| 12 | Importar (Kinvo) | Sidebar (web); Carteiras e atalho em Perfil (mobile) | Upload → prévia → atribuição (com criação de carteira/titular) → tickers → confirmar → resultado; histórico com "Desfazer" | [`importar-previa-mobile-dark`](mockups/importar-previa-mobile-dark.png) · [`importar-previa-mobile-light`](mockups/importar-previa-mobile-light.png) (etapa Prévia) | UJ-1, UJ-4 |
| 13 | Simulação de aporte | Carteira; link no card Kerno IA | Distribuição do aporte pela meta da carteira (FR-3.7) | spine-only | UJ-4 |
| 14 | Diagrama do Cerrado | Análises | Meta por macroclasse e notas por ativo, por carteira | spine-only | UJ-4 |
| 15 | Análise Graham | Análises | Valor intrínseco (fórmula de Graham) e margem calculada, por carteira | spine-only | UJ-4 |
| 16 | Kerno IA | Análises; card no Início | Descrição da carteira vs meta do usuário | spine-only | UJ-4 |
| 17 | Perfil / Configurações | Aba/sidebar | Titulares, tema, notificações por tipo, plano, **Segurança e privacidade** (modo privacidade, desbloqueio biométrico, canal do titular FR-2.14), ajuda | spine-only | UJ-2, UJ-4 |
| 18 | Cadastro de titular | Perfil › Titulares; "+ Novo titular" na importação e no editor | Nome, CPF, declaração de autorização ou representação legal | spine-only | UJ-4 |
| 19 | Convite para o plano pago | 2ª carteira ou 2º titular no plano gratuito | Limite, preço, renovação e cancelamento (FR-2.10) | spine-only | UJ-4 |
| 20 | Push nativo | SO (Android/iOS) | Renda da semana; evento corporativo ajustado | — (sistema) | UJ-2, UJ-5 |

Superfícies sem mock **por decisão do usuário** (construídas só a partir dos spines): Editor de lançamento (#8), Cadastro de titular (#18), Simulação de aporte (#13) e detalhe da renda da semana (#11).

Fora do app: o pedido do titular de CPF cadastrado por outra pessoa (FR-2.14) chega pelo link "Privacidade" do rodapé da landing e de Perfil. Gestão de tags está em Open Questions.

## Voice and Tone

Microcopy. Voz de marca em `DESIGN.md` → Brand & Style. Tom de terminal: curto, factual, com o número na frente. **O Kerno descreve e calcula; não recomenda.**

**Termos de UI fixos:** Posição na corretora (titular + corretora + ativo; todos os lançamentos dela ficam numa única carteira, FR-2.4), Valor sem destino, Lançamento, Provento, Renda recebida, Evento corporativo, Data-com, Carteira, **Titular** (o CPF aparece mascarado ao lado), Corretora, Importado / Manual / Automático, "Editado por você" (a marca *editado pelo usuário* do PRD), **Kerno IA** (não "Análise por IA"). Type-pill de evento mostra o tipo específico ("Desdobramento", "Bonificação", "Grupamento").

| Do | Don't |
|---|---|
| "Patrimônio total" · "Renda recebida (líquida)" · "Próximos proventos" | "Seu dinheiro rendeu! 🎉" |
| "Confirmar importação" | "Vamos lá!" |
| "Carteira consolidada. Patrimônio: R$ 612.480,30." | "Importação realizada com sucesso!" |
| "Diferença de R$ 1.240,00 em Renda Fixa. Possíveis causas: cotação do dólar, data das cotações, renda fixa sem cálculo de juros." | "Erro de divergência" |
| "Editado por você — nenhuma rotina altera este lançamento." | "Bloqueado" |
| "Excluir lançamento? PETR4, 100 × R$ 36,40. Os proventos automáticos de PETR4 desde 18/03 serão recalculados." | "Tem certeza?" |
| "Venda maior que a posição. Você tem 60 PETR4 em Aposentadoria e 40 em Da filha." | "Quantidade inválida" |
| "PETR4 pela XP (Roberto) está em Aposentadoria. Os lançamentos dessa posição ficam nessa carteira." | "Carteira inválida" |
| "Somente leitura: esta posição aceita só venda." | "Sem permissão" |
| "Sem cotação em 12/03 — usado o último preço conhecido." | Esconder a lacuna |
| "Renda fixa fora do cálculo de rentabilidade." | Mostrar 0% |
| "Rentabilidade 12M (sem renda fixa)" · "Diferença vs CDI: +2,3 p.p." | "Alpha" |
| "Análise Graham" · "Valor intrínseco (fórmula de Graham)" · "Margem calculada" | "Oportunidades", "preço justo", "mal avaliado", "barato" |
| "Simulação de aporte" · "Distribuição do aporte pela sua meta" · "Simular" | "Sugestão", "Recomendação", "Onde investir" |
| "Fora da simulação: VALE3 — cotação acima do valor intrínseco pela fórmula de Graham (filtro ativo)." | "VALE3 está cara" |
| Push: "Renda da semana: R$ 1.058,50 — HGLG11, KNRI11, PETR4." (ver Open Questions sobre valores na tela bloqueada) | Push com oferta, plano pago ou chamada para aporte |

**Kerno IA — só descritiva.** Descreve o desvio entre a alocação atual e a meta que **o usuário definiu** para aquela carteira. Nunca usa imperativo nem verbos de ação dirigidos ao usuário (direcione, considere, aporte, compre, venda, reduza, aumente), nunca sugere ativo ou classe, nunca menciona tributação.
- Exemplo: "Renda Fixa está em 32,0%, 2,0 p.p. acima da meta de 30,0% que você definiu para Aposentadoria. Abaixo da meta: Ações BR (−1,6 p.p.) e FIIs (−1,4 p.p.)."
- O backend aplica uma lista de termos proibidos ao texto gerado e, se algum aparecer, cai num texto descritivo padrão montado só com os números [ASSUMPTION de implementação].
- Com "Todas as carteiras": "Escolha uma carteira para ver a descrição em relação à meta dela." Nenhum texto é gerado.

## Textos regulatórios e da landing

Textos fixos, todos sujeitos a validação [JURÍDICO]. Onde aparecem: `{components.regulatory-footnote}`, `{components.regulatory-banner}`, `{components.info-tip}` e `{components.ai-insight-card}`.

**Avisos:**
- Rentabilidade (rodapé e info-tip): "Rentabilidade passada não garante resultados futuros." (redação do memlog; ver Open Questions).
- Info-tip de rentabilidade: "Rentabilidade ponderada no tempo (TWR), com proventos, sem renda fixa."
- Kerno IA (rodapé do card): "Texto gerado por IA a partir das metas que você definiu. Descreve a carteira, não recomenda investimentos."
- Banner de Análises: "Ferramentas de cálculo sobre parâmetros definidos por você. O Kerno não é consultor nem analista de valores mobiliários e não recomenda investimentos."
- Simulação de aporte (acima do resultado): "Cálculo automático com as metas e notas que você definiu para *Aposentadoria*. O Kerno não avalia se estes ativos são adequados ao seu perfil e não recomenda compra."
- Landing: "O Kerno não realiza recomendação de investimento." + aviso de rentabilidade, logo abaixo do mockup e no rodapé.
- Mockup da landing: selo "DADOS ILUSTRATIVOS" + "Valores fictícios, apenas para demonstrar a interface. Não representam resultados de usuários."
- Benchmarks: legenda com fonte e período, ex.: "CDI acumulado (fonte: B3/BCB) e Ibovespa (fonte: B3), 06/12/2025–06/12/2026".
- Cotações: "Cotações com atraso" durante o pregão; detalhe no sync-status: "Fontes: dados públicos da CVM e Brapi. Cotações com atraso durante o pregão." [JURÍDICO: licença de dados B3]

**Claims da landing** (substituem o texto do mock):
- Hero: "Seu patrimônio inteiro, organizado com rigor de terminal." Subtítulo: "Migre do Kinvo numa tarde, organize carteiras por objetivo com vários titulares e tenha proventos de ações e FIIs lançados automaticamente, com histórico preservado e diferenças explicadas."
- Faixa de provas: "Proventos de ações, FIIs e ETFs lançados automaticamente" · "Migração pensada para caber numa tarde" · "Vários titulares na mesma carteira". O número "74%" só volta com base amostral documentada.
- Card Importação: "Importação ativo a ativo do Kinvo, com conferência do preço médio e das datas."
- Card Graham: título "Análise Graham"; "Calcula o valor intrínseco pela fórmula de Benjamin Graham e a margem em relação à cotação, com dados contábeis públicos." Rodapé "Margem configurável".
- Card Cerrado: "Dê notas aos seus ativos com critérios que você escolhe e transforme-as em metas de alocação."
- Card Kerno IA: "Descreve como a sua carteira está em relação à meta que você definiu." Rodapé "Aderência à sua meta".
- Rodapé: razão social, CNPJ, endereço e contato do fornecedor [JURÍDICO — dados a preencher], links Termos · Privacidade · Canal do titular de dados, copyright com ano corrente. Marca pública "Kerno" (não "Kerno Terminal", não versão).

## Component Patterns

Comportamental. Visual em `DESIGN.md` → Components.

| Componente | Regras |
|---|---|
| `{components.global-selector}` | Seleção persiste por dispositivo [ASSUMPTION]. Trocar recarrega a superfície atual sem navegar e anuncia o filtro ativo. Plano gratuito: só "Minha carteira" e o titular da conta; escolher outro abre o convite (#19). |
| `{components.bottom-nav}` / `{components.sidebar-nav}` | Tocar no item ativo volta ao topo da raiz. Badge numérico só em Lançamentos quando há avisos ou pendências [ASSUMPTION]. Nome acessível = rótulo visível; `selected: true` no item ativo. |
| `{components.card}` | Título é cabeçalho semântico. O card inteiro não é clicável, salvo quando tem um destino único (ex.: Renda recebida → #11). |
| `{components.hero-patrimonio}` / `{components.kpi-tile}` | Toque no patrimônio abre a carteira/visão correspondente. Rentabilidade sempre TWR, rotulada "(sem renda fixa)" quando houver renda fixa, com linha "Renda fixa (R$ …, x%) fora do cálculo". "Diferença vs CDI" só em períodos ≥ 12 meses ou "desde o início" [ASSUMPTION]. |
| `{components.info-tip}` | Toque/foco abre popover com a definição; fecha com `Esc`, toque fora ou botão "Fechar"; não some sozinho. |
| `{components.line-chart}` | Toque/hover mostra data + valor. Semântica ajustável: deslizar para cima/baixo (leitor de tela) percorre os pontos ("março de 2026, 1 milhão, 284 mil reais"). Botão "Ver como tabela" em mobile e web. Trechos "sem cotação" marcados. |
| `{components.bar-chart}` | Toque num mês abre a renda daquele mês em #11. Leitor de tela lê "mês, valor" e "atual" no mês corrente. |
| `{components.allocation-bar}` / `{components.allocation-meta-row}` | Exposta como lista semântica ("Ações BR 34 por cento…"). Web: hover/foco no segmento mostra classe e %. Toque na classe filtra Posições. Meta vs atual só com carteira específica. |
| `{components.segmented-control}` | Troca a aba interna sem mudar a rota raiz; preserva filtros por aba. |
| `{components.filter-chip}` | Abre `{components.dropdown-menu}` (web) ou `{components.bottom-sheet}` (mobile) com multisseleção; filtros combinam (FR-6.2), inclusive tag; chip ativo mostra contagem; "Limpar filtros" visível com filtro aplicado. |
| `{components.ledger-row}` | Toque abre o editor. Seleção múltipla: long-press (mobile), checkbox (web) **ou** ação "Selecionar" no menu da linha e em ações semânticas. Lançamento importado/automático editado ganha `{components.lock-badge}`; manual não. |
| `{components.ticker}` | Na Carteira, toque abre a posição do ativo (combinação carteira + titular + ativo) [ASSUMPTION]. |
| `{components.origin-badge}` / `{components.type-pill}` | Informativos, não interativos; são também opções de filtro. |
| `{components.lock-badge}` | Não interativo. A explicação ("nenhuma rotina altera este lançamento") aparece no editor. |
| `{components.selection-action-bar}` | Aparece com ≥1 selecionado; "Mover de carteira" e "Excluir" fazem um único recálculo ao final (FR-6.8); "Cancelar" sai da seleção. **Mover** leva a posição na corretora inteira de cada linha selecionada: antes de aplicar, a confirmação lista as posições e o total de lançamentos afetados, inclusive os não selecionados (FR-6.3). |
| `{components.fab-lancamento}` | Abre o editor com carteira, titular e corretora pré-preenchidos pelo contexto [ASSUMPTION]. Some ao rolar para baixo (sem slide com "Reduzir movimento"); continua alcançável por foco/leitor; some quando o foco está na última linha para não cobri-la. "+ Lançamento" também no menu ⋮ do header. Em carteira somente leitura continua disponível só para registrar venda (ver State Patterns). |
| Editor de lançamento (rota) | Tipo primeiro; campos mudam por tipo (provento: tipos por classe, FR-4.2; evento: proporção e data-com). Valida venda > posição antes de salvar (FR-2.12). "+ Novo titular"/"+ Nova carteira" inline levam a #18/#5 e voltam com o rascunho preservado. Salvar dispara recálculo visível. |
| Editor de lançamento — campo Carteira | Em **provento e evento manuais** (FR-4.1, FR-5.6), se a posição na corretora já existe, a carteira aparece preenchida e não editável, com o motivo; se não existe, o usuário escolhe. Em **compra e venda novas**, escolher carteira diferente da posição bloqueia o salvamento e mostra a carteira atual, com a ação "Usar [carteira]" [ASSUMPTION]. |
| Editor de lançamento — mudança em lançamento existente | Trocar a **carteira** move todos os lançamentos da posição na corretora, inclusive proventos e eventos; a confirmação diz quantos (FR-6.3). Trocar **titular, corretora ou ativo** leva o lançamento para a carteira da posição de destino; a confirmação informa a carteira quando ela mudar. |
| Editor de carteira (rota) | Nome (obrigatório), objetivo (opcional), meta por macroclasse que soma 100% (o total aparece ao vivo; salvar bloqueado até 100%) [ASSUMPTION]. "Minha carteira" não tem "Excluir". |
| Cadastro de titular (rota) | Nome, CPF (validado), data de nascimento. Antes de salvar, exige a **declaração** (ver State Patterns e UJ-4). O CPF fica mascarado depois de salvo; nunca informa se já existe em outra conta. |
| `{components.text-input}` | Teclado adequado (numérico para valor/quantidade; seletor de data); formatação pt-BR ao sair do campo; erro só após interação ou ao salvar, com mensagem textual. |
| `{components.checkbox}` / `{components.toggle}` | Checkbox de declaração nasce desmarcada. Toggle de notificação aplica na hora e anuncia o novo estado. |
| `{components.data-table}` | Ordena ao ativar o cabeçalho (clique, `Enter`/`Espaço`); nome truncado mostra o completo em tooltip; linha abre a posição; tabela focável e rolável por teclado. |
| `{components.ai-insight-card}` | Gera texto só com carteira específica; sem nomes, CPFs ou corretoras no prompt (só percentuais e metas) [JURÍDICO: provedor externo]. "Simular aporte pela minha meta →" abre #13 com a mesma carteira. |
| Simulação de aporte (#13) | Valor do aporte → linhas "ITUB4 — R$ 1.200,00 · leva Ações BR de 38,4% para 39,6% (meta 40,0%)". Filtro Graham visível e desligável pelo usuário; ativos fora da simulação listados com o motivo em linguagem matemática. O valor que um ativo não pode receber passa aos outros ativos da mesma classe, até o teto de risco de cada um, e depois à próxima classe; o que não couber aparece numa linha final "Valor sem destino: R$ …" com o motivo (FR-3.7). A soma das linhas é sempre o valor informado. |
| `{components.banner}` | Mostra contagem + ação ("Revisar"); fecha só quando os itens forem resolvidos; não reaparece para itens já vistos [ASSUMPTION]. |
| `{components.regulatory-banner}` | Fixo no topo de Análises e de #13; não dispensável. |
| `{components.dialog}` / `{components.bottom-sheet}` | Um nível. Fecham por `Esc`, botão "Fechar" e toque fora (exceto confirmações destrutivas, que exigem escolha). Foco vai ao título ao abrir e volta ao gatilho ao fechar. |
| `{components.button-primary}` / `{components.button-secondary}` / `{components.button-destructive}` | Um primário por tela/sheet. Destrutivo só dentro de confirmação descritiva; sem "digite o nome para excluir". |
| `{components.dropdown-menu}` | Setas navegam, `Enter` seleciona, `Esc` fecha e devolve o foco. |
| `{components.file-dropzone}` | Aceita só .xlsx; arquivo errado é recusado na hora com o motivo. O arquivo é descartado depois de processado (NFR-7). |
| `{components.step-progress}` | Anuncia cada etapa (não cada %); sair da tela não cancela [ASSUMPTION]. |
| `{components.privacy-toggle}` | Liga/desliga o modo privacidade de qualquer tela que mostre valores; vale para o app inteiro e persiste no dispositivo [ASSUMPTION]. Também em Perfil › Segurança e privacidade. Anuncia "Valores ocultos" / "Valores visíveis". |
| `{components.masked-value}` | Substitui valores em R$ (patrimônio, saldos, renda, lançamentos, eixo do gráfico); percentuais, quantidades e tickers continuam visíveis [ASSUMPTION]. Leitor de tela lê "valor oculto". Edição de lançamento mostra o valor real enquanto o editor está aberto [ASSUMPTION]. |
| `{components.sync-status}` | Toque mostra última atualização de cotações e da agenda de mercado e as fontes. |
| `{components.regulatory-footnote}` | Presente em toda tela com rentabilidade, na landing, no card Kerno IA e em #13; texto real, alcançável por leitor de tela. |

## State Patterns

| Estado | Onde | Tratamento |
|---|---|---|
| Carregamento frio | Início, Carteira, Lançamentos, Análises | `{components.skeleton}` com a forma do conteúdo; sem spinner de tela cheia. |
| Vazio — sem lançamentos | Início, Carteira | "Nenhum lançamento ainda." + primário "Importar do Kinvo" e secundário "+ Lançamento". |
| Vazio — só a carteira padrão | Carteiras | "Minha carteira" + "+ Nova carteira" (convite no plano gratuito). |
| Vazio — filtro | Lançamentos | "Nenhum lançamento com esses filtros." + "Limpar filtros". |
| Vazio — semana sem renda | #11 | "Nenhuma renda recebida nesta semana." (sem push, FR-8.2). |
| Patrimônio zero / TWR indefinido | Início, Carteira | Patrimônio "R$ 0,00"; rentabilidade "indisponível — sem histórico suficiente"; nunca "NaN", "∞" ou 0% inventado. |
| Arquivo inválido | Importar | Arquivo que não é xlsx ou não é o "Extrato Carteira": "Este arquivo não parece ser o Extrato Carteira do Kinvo." + como exportar + "Escolher outro arquivo". Nada é importado. |
| Importação processando | Importar | `{components.step-progress}` (lendo → atribuindo → consolidando); meta ≤ 30 s (NFR-1). |
| Linhas não importadas | Resultado | Lista com motivo por linha (FR-1.13); o restante é importado. Inclui venda maior que a posição (FR-2.12) e, no plano gratuito, linha que não é venda de uma posição em carteira somente leitura ("Carteira somente leitura no seu plano"). |
| Posição já em outra carteira | Importar › prévia | O ativo mostra "Entra em [carteira]: PETR4 pela XP já está lá", sem opção de trocar na prévia; a mudança de carteira é feita depois, em Lançamentos (FR-1.4, FR-6.3). |
| Corte da migração | Importar › prévia | Quando o arquivo traz histórico de proventos e eventos, por titular: "Proventos automáticos de [titular] a partir de dd/mm/aaaa. Antes dessa data vale o histórico importado." (FR-4.5). Info-tip explica que eventos corporativos são conferidos a partir de 5 dias úteis antes (FR-5.7). |
| Diferença vs Kinvo | Resultado | Diferença por macroclasse + causas possíveis (FR-1.12); tom informativo, nunca coral. |
| Desfazer importação | Histórico de importações | Confirmação que lista os lançamentos editados depois (FR-1.11) e diz que carteiras e titulares criados continuam. |
| Recalculando | Carteira, Lançamentos, Início | `{components.status-strip}` "Recalculando carteira…"; valores afetados em `{colors.text-muted}` com estado semântico "valor sendo recalculado"; anúncio polite ao concluir. |
| Ajustado pela agenda | Lançamentos (banner + linha) | Quando a agenda corrige ou cancela um provento/evento não travado (FR-4.14, FR-5.7): banner "2 proventos ajustados pela agenda de mercado"; na linha, "Valor anterior R$ 418,00 → R$ 405,20 · motivo: correção do valor anunciado" ou "Cancelado pela empresa". Não gera push. |
| Movido de carteira pelo Kerno | Lançamentos (banner + linha) | Quando uma fusão de corretoras ou união de ativos junta posições que estavam em carteiras diferentes: banner "N lançamentos mudaram de carteira"; "Revisar" mostra ativo, carteira anterior → atual e o motivo. O aviso sai quando o usuário o marca como visto [ASSUMPTION]. |
| Possível duplicata | Lançamentos; prévia da importação | Banner com contagem → lista para decidir (manter ambos / descartar). |
| Pendência de renda fixa | Lançamentos; resultado | Banner "N aplicações sem indexador ou vencimento" → formulário. |
| Origem | Linha de lançamento | `{components.origin-badge}` sempre: Importado · Manual · Automático. |
| Editado por você | Linha de lançamento | `{components.lock-badge}` ao lado da origem (não a substitui). |
| Preço ausente | Posições, Graham, Simulação | "Sem cotação" na célula; a posição usa o último preço conhecido marcado; se nunca houve cotação, o ativo fica fora de cálculos de margem e simulação com o motivo. |
| Graham indisponível | #15, #13 | LPA ou VPA ≤ 0: "Valor intrínseco indisponível: LPA ou VPA menor ou igual a zero." Ação fora da simulação com esse motivo (FR-3.7). |
| Simulação inválida | #13 | Valor ≤ 0 ou não numérico: erro inline. Carteira sem meta: "Defina a meta desta carteira para simular." → #5. Nenhum ativo elegível: "Nenhum ativo elegível com os filtros atuais." Aporte que não cabe na meta ou nos tetos: distribui o possível e mostra "Valor sem destino: R$ …". |
| Cerrado sem notas | #14 | Classe sem notas alteradas: "Meta dividida igualmente entre N ativos (nota 10)." (FR-3.6). |
| Kerno IA | #16 / card | Carregando: skeleton de 3 linhas. Erro: "Não foi possível gerar a descrição." + "Tentar de novo". Carteira vazia ou sem meta: "Defina uma meta para esta carteira para ver a descrição." |
| Dado defasado | Todas com cotação | "Atualizado dd/mm hh:mm" (topbar web, header mobile); "Cotações com atraso" durante o pregão; "sem cotação" no período afetado (FR-7.2). |
| Offline (mobile) | Global | Último dado em cache com o carimbo "Atualizado …" e status-strip "Sem conexão"; edição e importação desabilitadas com o motivo [ASSUMPTION — ver Open Questions]. Perda e retorno de conexão anunciados. |
| Erro de carga | Qualquer card | Erro local ("Não foi possível carregar a renda recebida." + "Tentar de novo"); demais cards seguem. |
| Erro de validação | Editores | Inline no campo (`{components.text-input}` com borda e texto `{colors.negative}`); foco vai ao primeiro erro. |
| Declaração pendente | Cadastro de titular | "Salvar" desabilitado até a declaração ser marcada; texto explica por quê. |
| Titular cadastrado | Perfil › Titulares | Nome + CPF mascarado + "Declaração aceita em dd/mm/aaaa (versão X)". |
| Excluir carteira | Carteiras | Padrão: sem ação de excluir. Com lançamentos: "Mova ou exclua os N lançamentos desta carteira antes de excluí-la." Proventos e eventos automáticos e lançamentos já excluídos não impedem: passam para "Minha carteira" (FR-2.8). |
| Somente leitura (downgrade) | Carteiras não padrão (FR-2.11) | `{components.readonly-badge}` no header. **Permitidos:** venda (manual ou importada, com a validação da FR-2.12), excluir, resolver duplicata e desfazer importação. **Bloqueados, com explicação:** compra, provento e evento manuais, editar e mover. Editar um lançamento de fora para uma posição dessa carteira também é bloqueado. Proventos e eventos automáticos continuam chegando. No editor aberto por essa carteira, só o tipo Venda fica habilitado [ASSUMPTION]. |
| Limite do plano | 2ª carteira / 2º titular | Convite (#19) com preço, periodicidade, renovação automática e como cancelar; o que foi digitado não se perde. |
| Modo privacidade ligado | Global | Valores em R$ como `{components.masked-value}`; ícone do `{components.privacy-toggle}` ativo no header/topbar. |
| Bloqueio biométrico | App nativo (opcional, desligado por padrão [ASSUMPTION]) | Ligado em Perfil › Segurança e privacidade: ao abrir o app (e ao voltar após um tempo em segundo plano [ASSUMPTION: 2 min]) pede Face ID / digital; alternativa sempre pelo PIN do SO; falha ou cancelamento mantém o conteúdo oculto com "Desbloquear". Não existe no web. |
| Biometria indisponível | Perfil › Segurança e privacidade | Opção desabilitada com o motivo ("Configure a biometria no sistema"). |
| Push negado pelo SO | Perfil › Notificações | "Notificações desativadas no sistema." + "Abrir ajustes". A informação continua no app. |
| Push desligado | Perfil › Notificações | Toggle por tipo (FR-8.5). |

## Interaction Primitives

- Toque/clique para agir. Long-press (mobile) só para seleção múltipla, sempre com alternativa no menu da linha.
- Pull-to-refresh nas raízes de Início, Carteira e Lançamentos, com ação "Atualizar" equivalente no menu e nas ações semânticas.
- Sem swipe em linhas: exclusão sempre por confirmação explícita (FR-6.7).
- Bottom sheets fecham por botão "Fechar" visível, além do arrasto.
- Web: tooltips aparecem em hover e foco, persistem enquanto o ponteiro está sobre eles e fecham com `Esc`; `Tab` segue a ordem de leitura; tabelas e gráficos operáveis por teclado.
- Foco nunca fica encoberto por bottom-nav, FAB, topbar ou status-strip (`ensureVisible`/scroll padding com esses insets).
- Movimento: transições ≤ 200 ms; sem números "contando"; com "Reduzir movimento", skeleton estático, FAB sem slide e gráfico sem animação de entrada; nenhuma animação em loop.
- **Banidos:** carrosséis, confete/celebração, gamificação, push com chamada de aporte, modal sobre modal, verificação cognitiva em login ou exclusão.

## Accessibility Floor

Comportamental. Contraste em `DESIGN.md` → Colors.

- WCAG 2.2 AA em app, web e landing: texto 4,5:1, componentes e marcas de gráfico 3:1.
- Alvos ≥ 44 × 44 px (`{spacing.touch-target}`) em todo controle, inclusive chips, períodos, cabeçalho ordenável, link "Simular aporte", info-tip e checkbox; ≥ 8px entre alvos.
- **Escala de fonte do sistema até 200%:** nada é reduzido abaixo da escala pedida; `display-number` quebra conforme `DESIGN.md` → Layout; ledger-row empilha os badges a partir de 1,3; tabelas viram lista. Rótulos da bottom-nav também ficam acessíveis por long-press (visualizador de conteúdo ampliado).
- **Formatador semântico pt-BR único** (Dart), usado em todo `Semantics(label:)` de número; o leitor nunca lê o texto visual cru de um valor. Coberto por testes unitários. Regras:
  - sinal: "mais 14,2 por cento", "menos 0,37 por cento"; zero sem sinal; NaN/infinito → "indisponível";
  - moeda: "1 milhão, 284 mil, 530 reais e 12 centavos";
  - pontos percentuais: "2 pontos percentuais";
  - datas: "18 de março" / "18 de março de 2026";
  - quantidade × preço: "100 a 36 reais e 40 centavos";
  - CPF: "CPF final 23";
  - abreviações: DIV → "Dividendos", JCP → "Juros sobre capital próprio", REND → "Rendimentos";
  - ticker: letras soletradas + número por extenso ("H G L G onze");
  - `locale: pt-BR` declarado.
- CPF sempre mascarado na UI como `•••.•••.•••-23` (só os dígitos verificadores) [ASSUMPTION]; completo só no cadastro do titular, atrás de "Mostrar".
- Cor nunca é a única pista: sinais em valores, texto em tipos e estados, nome na legenda, indicador sólido + peso 600 no item ativo, "ATRASADA"/"FALHA" no sync-status, links sublinhados no meio de texto.
- Foco visível em todo controle com `{components.focus-indicator}` (anel `{colors.focus-ring}` com offset), inclusive sobre botões accent.
- **Mensagens de status** anunciadas (polite): recálculo iniciado e concluído, etapa da importação, resultado da importação, perda e retorno de conexão, erro local de card, banners novos.
- Semântica estrutural: títulos de card e de tela como cabeçalhos; no web, landmarks de navegação, conteúdo principal e rodapé; o rodapé regulatório é texto real.
- Gráficos: resumo textual (valor final, variação, período), semântica ajustável e "Ver como tabela" em todas as plataformas.
- Mockup do hero da landing: imagem decorativa com texto alternativo "Exemplo ilustrativo da tela do Kerno"; elementos internos fora da árvore acessível.
- Autenticação sem teste cognitivo; aceita gerenciador de senhas e passkeys; se houver biometria, sempre com o PIN do SO como alternativa.
- Ajuda: "Ajuda e suporte" em Perfil (mobile), "?" na topbar (web) e link no rodapé da landing, sempre na mesma posição.
- Alto contraste do sistema (`MediaQuery.highContrast`): hairline passa a `{colors.control-border}`, `text-muted` passa a `text` [ASSUMPTION].

## Key Flows

Nomes e protagonistas do PRD 2026-12-05. Regras de cálculo ficam no PRD; aqui, o que Marcos e Roberto veem.

### UJ-1 — Marcos troca de app numa tarde

1. Marcos chega pela landing e toca "Migrar meu histórico".
2. Em #2 entra com a conta; abaixo do botão: "Ao continuar, você aceita os Termos de Uso e declara ciência da Política de Privacidade." A versão e a data do aceite ficam registradas [JURÍDICO].
3. Cai no Início vazio, que oferece "Importar do Kinvo".
4. Envia o "Extrato Carteira" (xlsx). A prévia agrupa por ativo (movimentações, período, posição resultante), com filtros "Todos · Com atenção · Já existentes" e seleção ativo a ativo. A prévia mostra o corte da migração por titular (FR-4.5). Ref.: [`mockups/importar-previa-mobile-dark.png`](mockups/importar-previa-mobile-dark.png).
5. Importação limpa: titular e "Minha carteira" pré-preenchidos; os tickers sugeridos vêm resolvidos e ele só confere.
6. Toca **Confirmar importação**; vê o progresso por etapa.
7. Em até 30 s, o resultado mostra o patrimônio total consolidado.
8. **Clímax:** o número bate com o Kinvo — "Carteira consolidada" — e o Início aparece preenchido, com renda recebida histórica e próximos proventos.

Falha: arquivo inválido → mensagem com como exportar, nada importado. Diferença → tabela por macroclasse com causas possíveis (FR-1.12). Linhas não lidas → lista com motivo. Produto sem ticker → informar o ativo ou "Ignorar", avisando que o patrimônio deixará de bater. Renda fixa incompleta → banner de pendências.

### UJ-2 — A sexta-feira da renda

1. Sexta, 18h, chega o push nativo com a renda recebida na semana e os ativos que pagaram.
2. Marcos toca; o app abre direto no detalhe da renda da semana (#11).
3. **Clímax:** o total da semana em `{typography.display-number}`, líquido (FR-4.10), e a lista por ativo (ticker, tipo, carteira, valor) — renda que entrou sem ele lançar nada. Sem chamada para aporte.
4. Ao voltar, o card "Renda recebida" do Início mostra o mês corrente destacado.

Falha/limites: semana sem renda → nenhum push. Só web → sem push; a mesma informação está em Proventos. Push desligado ou negado → Perfil › Notificações.

### UJ-3 — O número que não confere

1. Marcos nota que um valor difere da corretora.
2. Abre Lançamentos, filtra pelo ativo (e pela origem, se quiser).
3. Toca na linha; o editor abre com todos os campos editáveis.
4. Corrige o valor ou exclui (com confirmação que descreve o recálculo).
5. A carteira mostra "Recalculando carteira…" e atualiza.
6. **Clímax:** a linha volta com "Editado por você" ao lado da origem, e o número bate com a corretora — sem suporte.

Falha: venda maior que a posição → bloqueio com quanto ele tem em cada carteira. Falha no recálculo → erro local com "Tentar de novo"; a edição salva não se perde. Lançamento ajustado pela agenda → banner "ajustado pela agenda" com valor anterior e novo; se Marcos discordar, edita e o lançamento fica travado.

### UJ-4 — Roberto e as duas carteiras da família

1. **Titulares.** Em Perfil › Titulares (ou "+ Novo titular" durante a importação), Roberto cadastra a esposa e a filha:
   - adulta: checkbox obrigatória, desmarcada: "Declaro que administro os investimentos de **[Nome]** e tenho autorização dela para registrar no Kerno os dados de investimento ligados a este CPF. Ela pode pedir a exclusão desses dados a qualquer momento em [canal de privacidade]." [JURÍDICO];
   - menor (pela data de nascimento): checkbox obrigatória: "Sou pai, mãe ou responsável legal de **[Nome]** e autorizo o tratamento dos dados de investimento ligados ao CPF dele(a) no Kerno, para organizar a carteira da família." + link "Como tratamos dados de menores" [JURÍDICO], seguindo o fluxo de consentimento de menores existente;
   - o Kerno registra data/hora (UTC) e versão do texto aceito; o titular passa a mostrar "Declaração aceita em dd/mm/aaaa (versão X)".
2. **Carteiras.** Cria "Aposentadoria" e "Da filha" no editor de carteira (nome, objetivo, meta por macroclasse) — ou inline na importação.
3. **Importação.** Atribui titular e carteira por corretora e ajusta ativo a ativo onde precisa (herança sessão → corretora → ativo). Onde a posição na corretora já está em outra carteira, a prévia mostra a carteira em que as linhas vão entrar. Se faltar uma carteira ou titular, "+ Nova carteira"/"+ Novo titular" abrem #5/#18 e voltam com a prévia intacta.
4. No dia a dia, abre o Início agrupado por carteira e compara Aposentadoria e Da filha (TWR, alocação vs meta, renda).
5. No dia do aporte, abre Aposentadoria, vê meta vs atual e toca "Simular aporte"; informa o valor.
6. **Clímax:** a simulação distribui o valor entre os ativos **desta carteira** que levam a alocação mais perto da meta que ele definiu, com o critério por linha e, se sobrar, o valor sem destino; ações fora do filtro Graham aparecem listadas com o motivo matemático.

Falha: plano gratuito ao escolher 2ª carteira ou 2º titular → convite (#19) com preço e renovação, sem perder a atribuição feita. Declaração não marcada → titular não é salvo. Lançou no titular errado → edita em Lançamentos. Carteira sem meta → simulação pede a meta primeiro.

### UJ-5 — O desdobramento que ninguém precisou lançar

1. De madrugada, o Kerno identifica o desdobramento de HGLG11 e ajusta as posições de Roberto nas duas carteiras.
2. Roberto recebe o push nativo "Desdobramento de HGLG11 — posições já ajustadas."
3. Ao tocar, abre a carteira com o lançamento do evento no topo de Lançamentos (type-pill "Desdobramento", origem "Automático").
4. **Clímax:** as quantidades novas e o preço médio ajustado aparecem; o patrimônio no hero é o mesmo de antes.

Falha: fração que não forma cota inteira → nota no lançamento: a fração e o custo proporcional ficam pendentes de leilão, e o valor recebido é lançado à mão como venda da fração (FR-5.5). Evento cancelado ou corrigido pela agenda depois → estado "Ajustado pela agenda" em Lançamentos.

## Responsive & Platform

| Faixa | Comportamento |
|---|---|
| < 600 px (mobile) | Bottom-nav 5 itens; coluna única; editores como rotas de tela cheia; listas em `{components.ledger-row}`. |
| 600–1023 px [ASSUMPTION] | Sidebar recolhida a ícones (com nome acessível e tooltip); grid de 2 colunas; tabelas viram ledger-rows. |
| ≥ 1024 px (web desktop) | Sidebar completa + topbar com seletores globais; KPIs em 4 colunas; `{components.data-table}`; editores em dialog. Colunas de menor prioridade saem antes de cortar: Cotação → Preço médio → Carteira [ASSUMPTION]. |

- **Push só nativo** (Android/iOS). O pedido de permissão vem depois da primeira importação concluída [ASSUMPTION], precedido de uma tela de contexto: "Avisamos às sextas quando houver renda recebida e quando um evento corporativo ajustar suas posições. Nada de ofertas." Os pushes deste ciclo nunca contêm oferta, plano pago ou ativo que o usuário não tenha.
- Upload do xlsx: seletor do SO no mobile; arrastar-e-soltar + seletor no web.
- Landing: em mobile, o hero empilha (texto acima do mockup ilustrativo).

## Theming

- Dark e light (Alabaster) completos em todas as superfícies; mesma estrutura, só tokens trocam (`DESIGN.md` → Colors).
- **Padrão: segue o sistema operacional; dark quando indefinido.** Perfil oferece Sistema · Escuro · Claro [ASSUMPTION: override manual].
- A landing light mantém o mockup do hero em dark.
- Troca de tema ao vivo, sem reiniciar o app.

## Inspiration & Anti-patterns

- **Direção escolhida:** B — Dark Data-Terminal (memlog). Rejeitadas: A Warm Stone Ledger (light quente, alabastro + verde floresta), C Dark Private-Banking (champagne + serif editorial) e D Swiss Institutional Light (cobalto/navy); B6 Light Crisp White perdeu para B7 Alabaster como contraparte light.
- **Não copiar do Kinvo:** correção só pelo suporte, histórico alterado por atualização sem aviso, duplicatas silenciosas. No Kerno, o usuário corrige sozinho, a trava "Editado por você" protege a edição e todo ajuste automático é visível.
- **Não herdar da identidade 2026-11-21:** paleta, fontes, escala 2.0x e tratamento visual CVM (as proteções regulatórias foram reespecificadas aqui).

## Open Questions

Não bloqueantes; registradas no memlog.

1. **Seletores no mobile:** os chips do Início valem também para Lançamentos e Análises (estado global, hoje assumido) ou só para o Início?
2. **Offline:** confirmar que edição e importação ficam desabilitadas sem conexão.
3. **Momento do pedido de permissão de push:** confirmar "após a primeira importação concluída".
4. **Valores no push na tela bloqueada** [JURÍDICO]: o push semanal soma renda de todos os titulares (inclusive menores). O PRD (FR-8.1) pede o total; a revisão regulatória sugere padrão sem valor e opção "Mostrar valores nas notificações".
5. **Redação do aviso de rentabilidade** [JURÍDICO]: manter "Rentabilidade passada não garante resultados futuros." (memlog) ou adotar "Rentabilidade passada não é garantia de rentabilidade futura." (redação de mercado).
6. **Kerno IA e provedor externo** [JURÍDICO]: transferência internacional; existência de um toggle "Usar Kerno IA" em Perfil.
7. **Licença B3** [JURÍDICO]: exibir Ibovespa e cotações exige licença? Uso dos nomes "B3"/"CVM" na UI.
8. **Base legal do CPF de outro adulto** [JURÍDICO] (PRD, questões em aberto) e **conduta quando o menor completa 18 anos** [JURÍDICO].
9. **Identificação do fornecedor** [JURÍDICO]: razão social, CNPJ, endereço e contato para o rodapé.
10. **Gestão de tags** (FR-2.6, FR-7.3): onde o usuário cria e edita tags? Filtro e agrupamento por tag já estão previstos.
11. **Tecnologia da landing:** HTML/CSS estático (melhor para SEO e acessibilidade) ou Flutter web?
12. **Tamanhos tipográficos** do frontmatter foram lidos dos mocks; validar no Flutter com a escala do sistema.
